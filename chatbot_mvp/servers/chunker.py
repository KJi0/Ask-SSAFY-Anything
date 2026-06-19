"""
텍스트 파싱, 청킹, Q&A 페어 추출을 담당합니다.
"""
import json
import hashlib
import io
import logging
import re
from datetime import datetime
from pathlib import Path
from typing import Optional

import numpy as np
import pypdf

import models
from config import (
    CACHE_DIR, CHAT_LINE_RE, CHUNK_SIZE, COALESCE_GAP_SECONDS,
    DATA_DIR, ENCODE_BATCH, EXCLUDED_SPEAKERS, OVERLAP, PAIR_WINDOW, QA_PAIR_THRESHOLD,
    QUESTION_KEYWORDS, QUESTION_THRESHOLD, STRONG_QUESTION_MIN_LEN,
    SYSTEM_NOTICE_RE,
)

log = logging.getLogger(__name__)


# ── 유틸 ─────────────────────────────────────────────────
def normalize_text(text: str) -> str:
    return re.sub(r"\s+", " ", text or "").strip()


def make_record_id(source: str, kind: str, text: str, answer: str = "") -> str:
    base = f"{source}|{kind}|{normalize_text(text)}|{normalize_text(answer)}"
    return hashlib.sha1(base.encode("utf-8")).hexdigest()


def _normalize(vecs: np.ndarray) -> np.ndarray:
    arr = np.asarray(vecs, dtype=np.float32)
    if arr.ndim == 1:
        return arr / (np.linalg.norm(arr) + 1e-12)
    return arr / (np.linalg.norm(arr, axis=1, keepdims=True) + 1e-12)


# ── 텍스트 추출 ──────────────────────────────────────────
def extract_text(file_path: Path | None = None,
                 content: bytes | None = None,
                 file_ext: str | None = None) -> str:
    def _read_pdf(reader: pypdf.PdfReader) -> str:
        return "\n".join(p.extract_text() or "" for p in reader.pages)

    if file_path:
        if file_path.suffix.lower() == ".pdf":
            return _read_pdf(pypdf.PdfReader(file_path))
        return file_path.read_text(encoding="utf-8", errors="ignore")

    if content is not None and file_ext:
        if file_ext == ".pdf":
            return _read_pdf(pypdf.PdfReader(io.BytesIO(content)))
        return content.decode("utf-8", errors="ignore")

    return ""


# ── 청킹 ─────────────────────────────────────────────────
def chunk_text(text: str, size: int = CHUNK_SIZE, overlap: int = OVERLAP) -> list[str]:
    if overlap >= size:
        raise ValueError("overlap must be less than size")
    chunks, start = [], 0
    while start < len(text):
        chunks.append(text[start:start + size])
        start += size - overlap
    return chunks


def semantic_chunk(text: str, threshold: float = 0.7) -> list[str]:
    if not text or not text.strip():
        return []
    sentences = [s.strip() for s in text.split(".") if s.strip()]
    if len(sentences) <= 1:
        return [text.strip()]

    embs = _normalize(models.chunk_model.encode(sentences, batch_size=ENCODE_BATCH))
    chunks, current = [], [sentences[0]]
    for i in range(1, len(sentences)):
        if float(np.dot(embs[i - 1], embs[i])) > threshold:
            current.append(sentences[i])
        else:
            chunks.append(". ".join(current) + ".")
            current = [sentences[i]]
    chunks.append(". ".join(current) + ".")
    return [c for c in chunks if c.strip()]


# ── 카카오 채팅 파싱 ─────────────────────────────────────
def _parse_kakao_timestamp(ts: str) -> Optional[datetime]:
    m = re.match(
        r"(\d{4})\.\s*(\d{1,2})\.\s*(\d{1,2})\.\s*(오전|오후)\s*(\d{1,2}):(\d{2})", ts
    )
    if not m:
        return None
    year, month, day, ampm, hour, minute = m.groups()
    hour = int(hour) % 12 + (12 if ampm == "오후" else 0)
    try:
        return datetime(int(year), int(month), int(day), hour, int(minute))
    except ValueError:
        return None


def _is_system_message(msg: dict) -> bool:
    speaker = (msg.get("speaker") or "").strip()
    content = (msg.get("content") or "").strip()
    return speaker.upper() == "SYSTEM" or speaker == "방장봇" or bool(SYSTEM_NOTICE_RE.search(content))


def _is_excluded_speaker(msg: dict) -> bool:
    """config.EXCLUDED_SPEAKERS 에 포함된 화자면 True (색인에서 완전 제외)."""
    return (msg.get("speaker") or "").strip() in EXCLUDED_SPEAKERS


def parse_chat_messages(text: str, source_name: str) -> list[dict]:
    messages, current = [], None
    for raw in text.splitlines():
        stripped = raw.strip()
        if not stripped or stripped == "메시지가 삭제되었습니다.":
            continue
        m = CHAT_LINE_RE.match(stripped)
        if m:
            if current:
                messages.append(current)
            speaker = (m.group("speaker") or "").strip()
            current = {
                "timestamp": m.group("timestamp").strip(),
                "speaker":   speaker if speaker else "SYSTEM",
                "content":   (m.group("content") or "").strip(),
                "source":    source_name,
            }
        elif current:
            current["content"] = f"{current['content']} {stripped}".strip()
    if current:
        messages.append(current)
    return messages


def coalesce_messages(messages: list[dict],
                      max_gap: int = COALESCE_GAP_SECONDS) -> list[dict]:
    cleaned = [
        dict(m) for m in messages
        if not _is_system_message(m)
        and not _is_excluded_speaker(m)
        and (m.get("content") or "").strip()
    ]
    if not cleaned:
        return []
    result = [cleaned[0]]
    for msg in cleaned[1:]:
        prev = result[-1]
        same = (msg.get("speaker") or "") == (prev.get("speaker") or "")
        t0 = _parse_kakao_timestamp(prev.get("timestamp", ""))
        t1 = _parse_kakao_timestamp(msg.get("timestamp", ""))
        within = t0 and t1 and 0 <= (t1 - t0).total_seconds() <= max_gap
        if same and within:
            prev["content"] = f"{prev['content']} {msg['content']}".strip()
        else:
            result.append(msg)
    return result


# ── 질문 판별 ────────────────────────────────────────────
def question_score(text: str) -> float:
    normalized = normalize_text(text)
    if not normalized or len(normalized) < 2:
        return 0.0

    score = 0.0
    if "?" in normalized:
        score += 0.65
    score += min(sum(1 for k in QUESTION_KEYWORDS if k in normalized) * 0.08, 0.32)
    if normalized.endswith(("요", "나요", "가요", "죠", "까요", "지", "니", "인가요")):
        score += 0.08

    if models.question_template_embeddings is not None:
        vec = _normalize(models.chunk_model.encode([normalized], batch_size=ENCODE_BATCH))[0]
        sim = float(np.max(np.dot(models.question_template_embeddings, vec)))
        score += 0.32 if sim >= 0.48 else (0.18 if sim >= 0.38 else 0.0)

    return max(0.0, min(score, 1.0))


def is_question(text: str) -> bool:
    return question_score(text) >= QUESTION_THRESHOLD


# ── Q&A 페어 추출 ────────────────────────────────────────
def build_qa_pairs(messages: list[dict], source_name: str) -> list[dict]:
    records = []
    for idx, msg in enumerate(messages):
        if _is_system_message(msg):
            continue
        q_text = (msg.get("content") or "").strip()
        if not is_question(q_text):
            continue

        # 답변 후보 수집
        candidates = []
        for ci in range(idx + 1, min(idx + 1 + PAIR_WINDOW, len(messages))):
            cand = messages[ci]
            c_text = (cand.get("content") or "").strip()
            if not c_text or _is_system_message(cand):
                continue
            if (cand.get("speaker") or "") == (msg.get("speaker") or ""):
                continue
            if is_question(c_text) and len(c_text) >= STRONG_QUESTION_MIN_LEN:
                break
            candidates.append((ci, cand, c_text))

        if not candidates:
            continue

        c_texts = [t for _, _, t in candidates]

        q_vec  = _normalize(models.qa_bi_encoder.encode([f"query: {q_text}"], batch_size=ENCODE_BATCH))[0]
        a_vecs = _normalize(models.qa_bi_encoder.encode([f"passage: {t}" for t in c_texts], batch_size=ENCODE_BATCH))
        bi_scores = a_vecs @ q_vec

        ce_raw    = models.qa_cross_encoder.predict([(q_text, t) for t in c_texts], batch_size=ENCODE_BATCH)
        ce_scores = 1.0 / (1.0 + np.exp(-np.asarray(ce_raw, dtype=np.float32)))

        best = None
        for i, (ci, cand, _) in enumerate(candidates):
            prox  = 1.0 - ((ci - idx - 1) / max(PAIR_WINDOW, 1))
            score = float(ce_scores[i]) * 0.7 + float(bi_scores[i]) * 0.2 + prox * 0.1
            if best is None or score > best["score"]:
                best = {"cand": cand, "score": score,
                        "ce": float(ce_scores[i]), "bi": float(bi_scores[i])}

        if best["score"] < QA_PAIR_THRESHOLD:
            continue

        a_msg = best["cand"]
        records.append({
            "id":               make_record_id(source_name, "qa", q_text, a_msg.get("content", "")),
            "kind":             "qa",
            "text":             q_text,
            "question":         q_text,
            "answer":           (a_msg.get("content") or "").strip(),
            "source":           source_name,
            "question_speaker": msg.get("speaker", ""),
            "answer_speaker":   a_msg.get("speaker", ""),
            "question_time":    msg.get("timestamp", ""),
            "answer_time":      a_msg.get("timestamp", ""),
            "pair_score":       round(best["score"], 4),
            "ce_score":         round(best["ce"], 4),
            "bi_score":         round(best["bi"], 4),
        })
    return records


def build_doc_records(text: str, source_name: str) -> list[dict]:
    chunks = semantic_chunk(text)
    if len(chunks) <= 1 or any(len(c) > CHUNK_SIZE * 2 for c in chunks):
        chunks = chunk_text(text)
    records = []
    for i, chunk in enumerate(chunks):
        normalized = normalize_text(chunk)
        if not normalized:
            continue
        records.append({
            "id":          make_record_id(source_name, "doc", f"{i}:{normalized}"),
            "kind":        "doc",
            "text":        normalized,
            "source":      source_name,
            "chunk_index": i,
        })
    return records


QA_PATTERN = re.compile(r"\[Q\]\s*(.+?)\s*\[A\]\s*(.+)", re.DOTALL)


def build_records_from_curated_json(file_path: Path) -> list[dict]:
    """
    사람이 직접 정제한 curated JSON을 record 리스트로 변환한다.
    형식: [{"id": "...", "metadata": {...}, "document": "..."}]
    type=="QnA"인 항목은 "[Q] ... [A] ..." 패턴을 question/answer로 분리하고,
    나머지는 doc kind로 처리해 document 전체를 question 필드에 담는다
    (retriever.format_context, BotService.formatCandidate의 기존 컨벤션과 동일).
    """
    source_name = file_path.relative_to(DATA_DIR).as_posix()
    items = json.loads(file_path.read_text(encoding="utf-8"))

    records = []
    for item in items:
        meta = item.get("metadata", {})
        document = item["document"]
        is_qa = meta.get("type") == "QnA"

        record = {
            "id": item["id"],
            "kind": "qa" if is_qa else "doc",
            "text": document,
            "source": meta.get("source", source_name),
        }

        if is_qa:
            m = QA_PATTERN.match(document)
            if m:
                record["question"] = m.group(1).strip()
                record["answer"] = m.group(2).strip()
            else:
                log.warning("[Q]/[A] 패턴을 찾지 못함 (id=%s) — 전체 텍스트를 question으로 사용", item["id"])
                record["question"] = document
                record["answer"] = ""
        else:
            record["question"] = document

        records.append(record)

    return records


def build_records_from_file(file_path: Path) -> list[dict]:
    if file_path.suffix.lower() == ".json":
        return build_records_from_curated_json(file_path)

    text = extract_text(file_path=file_path)
    if not text.strip():
        return []
    source_name = file_path.relative_to(DATA_DIR).as_posix()
    messages = coalesce_messages(parse_chat_messages(text, source_name))
    qa = build_qa_pairs(messages, source_name)
    return qa if qa else build_doc_records(text, source_name)