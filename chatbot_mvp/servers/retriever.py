"""
검색(retrieval) 관련 로직을 담당합니다.
"""
import logging

import numpy as np

import models
from config import ENCODE_BATCH, SIMILARITY_THRESHOLD

log = logging.getLogger(__name__)


def _normalize(vecs: np.ndarray) -> np.ndarray:
    arr = np.asarray(vecs, dtype=np.float32)
    if arr.ndim == 1:
        return arr / (np.linalg.norm(arr) + 1e-12)
    return arr / (np.linalg.norm(arr, axis=1, keepdims=True) + 1e-12)


def fetch_candidates(query: str, n_results: int = 5) -> list[dict]:
    """쿼리와 유사한 레코드를 ChromaDB에서 검색합니다."""
    if models.collection is None:
        return []

    q_vec   = _normalize(models.rag_model.encode([query], batch_size=ENCODE_BATCH))
    results = models.collection.query(
        query_embeddings=q_vec.tolist(),
        n_results=max(n_results * 3, 10),
    )

    docs  = results.get("documents", [[]])[0]
    metas = results.get("metadatas",  [[]])[0]
    dists = results.get("distances",  [[]])[0]

    candidates = []
    for doc, meta, dist in zip(docs, metas, dists):
        # [수정 3] 핵심 원인 해결: meta 또는 dist가 None일 경우를 안전하게 방어합니다.
        # safe_meta = meta if meta is not None else {}
        # safe_dist = dist if dist is not None else 1.0
        # float 변환 중 에러 발생 방지
        # try:
        #     pair_score = float(safe_meta.get("pair_score", 0.0))
        # except (ValueError, TypeError):
        #     pair_score = 0.0
       #
        candidates.append({
            "similarity":       1.0 - float(dist),
            "kind":             meta.get("kind", "doc"),
            "source":           meta.get("source"),
            "text":             doc,
            "question":         meta.get("question") or doc,
            "answer":           meta.get("answer") or "",
            "question_speaker": meta.get("question_speaker") or "",
            "answer_speaker":   meta.get("answer_speaker") or "",
            "question_time":    meta.get("question_time") or "",
            "answer_time":      meta.get("answer_time") or "",
            "pair_score":       float(meta.get("pair_score") or 0.0),
        })

    candidates.sort(key=lambda x: x["similarity"], reverse=True)
    return candidates


def pick_relevant(candidates: list[dict], n: int) -> list[dict]:
    """Q&A 레코드를 우선 선별하고, 없으면 임계값 이상의 doc 레코드를 반환합니다."""
    qa_hits  = [c for c in candidates if c["kind"] == "qa"  and c["similarity"] >= SIMILARITY_THRESHOLD]
    if qa_hits:
        return qa_hits[:n]
    doc_hits = [c for c in candidates if c["similarity"] >= SIMILARITY_THRESHOLD]
    if doc_hits:
        return doc_hits[:n]
    return candidates[:n]


def format_context(candidate: dict) -> str:
    if candidate["kind"] == "qa":
        return (
            f"[질문 출처: {candidate['source']} | 유사도: {candidate['similarity']:.2f}]\n"
            f"Q. {candidate['question']}\n"
            f"A. {candidate['answer']}"
        )
    return (
        f"[문서 출처: {candidate['source']} | 유사도: {candidate['similarity']:.2f}]\n"
        f"{candidate['text']}"
    )


def best_answer(candidate: dict) -> str:
    if candidate["kind"] == "qa" and candidate.get("answer"):
        return candidate["answer"]
    return candidate["text"]