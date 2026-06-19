"""
ChromaDB 색인 관리 모듈.

핵심 변경: 증분 업데이트(incremental indexing)
- 파일별로 manifest(경로·크기·mtime)를 저장하고,
  변경/추가된 파일만 재색인, 삭제된 파일의 레코드만 제거합니다.
- 전체 재색인(force_rebuild=True)은 /upload API나 명시적 호출에서만 사용합니다.
"""
import json
import logging
import shutil
from pathlib import Path

import chromadb
import numpy as np

import models
from chunker import build_records_from_file
from config import (
    ALLOWED_EXTENSIONS, CACHE_DIR, CHROMA_DB_PATH,
    DATA_DIR, ENCODE_BATCH, QA_CACHE_FILE,
)

log = logging.getLogger(__name__)


# ── manifest / 캐시 ──────────────────────────────────────
def build_source_manifest() -> dict[str, dict]:
    """data/ 폴더의 파일별 메타(size, mtime)를 딕셔너리로 반환합니다."""
    result = {}
    for fp in sorted(DATA_DIR.rglob("*")):
        if not fp.is_file():
            continue
        if CACHE_DIR in fp.parents:
            continue
        if fp.suffix.lower() not in ALLOWED_EXTENSIONS:
            continue
        stat = fp.stat()
        key  = fp.relative_to(DATA_DIR).as_posix()
        result[key] = {"size": stat.st_size, "mtime": int(stat.st_mtime)}
    return result


def load_cache() -> dict | None:
    if not QA_CACHE_FILE.exists():
        return None
    try:
        return json.loads(QA_CACHE_FILE.read_text(encoding="utf-8"))
    except Exception as exc:
        log.warning("캐시 읽기 실패, 재생성합니다: %s", exc)
        return None


def save_cache(manifest: dict, records: list[dict]) -> None:
    CACHE_DIR.mkdir(parents=True, exist_ok=True)
    QA_CACHE_FILE.write_text(
        json.dumps({"manifest": manifest, "records": records}, ensure_ascii=False, indent=2),
        encoding="utf-8",
    )


# ── ChromaDB 헬퍼 ────────────────────────────────────────
def _normalize(vecs: np.ndarray) -> np.ndarray:
    arr = np.asarray(vecs, dtype=np.float32)
    if arr.ndim == 1:
        return arr / (np.linalg.norm(arr) + 1e-12)
    return arr / (np.linalg.norm(arr, axis=1, keepdims=True) + 1e-12)


def _upsert_records(records: list[dict]) -> None:
    """레코드 목록을 ChromaDB와 메모리 DB에 저장합니다."""
    if not records:
        return

    # 중복 id 제거
    seen, unique = set(), []
    for r in records:
        if r["id"] not in seen:
            seen.add(r["id"])
            unique.append(r)

    texts      = [r["text"] for r in unique]
    embeddings = _normalize(models.rag_model.encode(texts, batch_size=ENCODE_BATCH))

    models.collection.upsert(
        documents=texts,
        embeddings=embeddings.tolist(),
        metadatas=[{
            "source":           r.get("source", ""),
            "kind":             r.get("kind", "doc"),
            "answer":           r.get("answer", ""),
            "question":         r.get("question", ""),
            "question_speaker": r.get("question_speaker", ""),
            "answer_speaker":   r.get("answer_speaker", ""),
            "question_time":    r.get("question_time", ""),
            "answer_time":      r.get("answer_time", ""),
            "pair_score":       r.get("pair_score", 0.0),
        } for r in unique],
        ids=[r["id"] for r in unique],
    )

    models.DB.extend(unique)
    if models.DB_EMBEDDINGS is None or len(models.DB_EMBEDDINGS) == 0:
        models.DB_EMBEDDINGS = embeddings
    else:
        models.DB_EMBEDDINGS = np.vstack([models.DB_EMBEDDINGS, embeddings])


def _delete_records_by_source(source: str) -> None:
    """특정 source의 레코드를 ChromaDB와 메모리 DB에서 모두 제거합니다."""
    # ChromaDB: where 필터로 삭제
    try:
        result = models.collection.get(where={"source": source})
        ids_to_delete = result.get("ids", [])
        if ids_to_delete:
            models.collection.delete(ids=ids_to_delete)
            log.info("[삭제] '%s' → %d개 레코드 제거", source, len(ids_to_delete))
    except Exception as exc:
        log.warning("ChromaDB 삭제 중 오류 (%s): %s", source, exc)

    # 메모리 DB
    before = len(models.DB)
    models.DB[:] = [r for r in models.DB if r.get("source") != source]
    models.DB_EMBEDDINGS = None   # 재계산이 복잡하므로 무효화
    log.debug("메모리 DB: %d → %d 레코드", before, len(models.DB))


def _open_or_create_collection(reset: bool = False):
    chroma_path = Path(CHROMA_DB_PATH)
    if reset:
        if chroma_path.exists():
            try:
                shutil.rmtree(chroma_path)
            except Exception as exc:
                log.warning("chroma_data 제거 실패: %s", exc)
        chroma_path.mkdir(parents=True, exist_ok=True)
        client = chromadb.PersistentClient(path=CHROMA_DB_PATH)
        return client.create_collection("ssafy_docs", metadata={"hnsw:space": "cosine"})

    chroma_path.mkdir(parents=True, exist_ok=True)
    client = chromadb.PersistentClient(path=CHROMA_DB_PATH)
    return client.get_or_create_collection("ssafy_docs", metadata={"hnsw:space": "cosine"})


def _index_file(fp: Path) -> list[dict]:
    source = fp.relative_to(DATA_DIR).as_posix()
    try:
        # 청킹/Q&A 페어링 모델은 색인 시에만 필요 → 여기서 lazy 로드.
        models.ensure_index_models()
        records = build_records_from_file(fp)
        if records:
            log.info("[색인] '%s' → %d개 레코드", source, len(records))
        else:
            log.warning("[스킵] '%s' — 색인할 내용이 없습니다.", source)
        return records
    except Exception as exc:
        log.error("[실패] '%s': %s", source, exc)
        return []


# ── 공개 API ─────────────────────────────────────────────
def rebuild_index() -> None:
    """전체 재색인 (force_rebuild). 업로드 후 또는 명시적 호출 시 사용."""
    log.info("전체 재색인 시작...")
    models.DB.clear()
    models.DB_EMBEDDINGS = None
    models.collection = _open_or_create_collection(reset=True)

    all_records: list[dict] = []
    for fp in sorted(DATA_DIR.rglob("*")):
        if not fp.is_file() or CACHE_DIR in fp.parents:
            continue
        if fp.suffix.lower() not in ALLOWED_EXTENSIONS:
            continue
        all_records.extend(_index_file(fp))

    _upsert_records(all_records)
    save_cache(build_source_manifest(), all_records)
    log.info("전체 재색인 완료: %d개 레코드", len(all_records))


def incremental_update() -> None:
    """
    증분 업데이트 — 변경/추가된 파일만 재색인, 삭제된 파일 레코드만 제거.

    동작:
    1. 현재 manifest vs 캐시 manifest 비교
    2. 삭제된 파일 → ChromaDB에서 해당 source 레코드 제거
    3. 추가/변경된 파일 → 기존 레코드 제거 후 재색인
    4. 변경 없으면 캐시 재사용
    """
    current_manifest = build_source_manifest()
    cache = load_cache()
    cached_manifest: dict = cache.get("manifest", {}) if cache else {}
    cached_records: list  = cache.get("records", [])  if cache else []

    added   = [k for k in current_manifest if k not in cached_manifest]
    removed = [k for k in cached_manifest  if k not in current_manifest]
    changed = [
        k for k in current_manifest
        if k in cached_manifest and current_manifest[k] != cached_manifest[k]
    ]

    if not added and not removed and not changed:
        log.info("변경된 파일 없음 — 캐시 재사용")
        return

    log.info("증분 업데이트: 추가=%d, 삭제=%d, 변경=%d", len(added), len(removed), len(changed))

    # ChromaDB 열기 (기존 유지)
    try:
        models.collection = _open_or_create_collection(reset=False)
        if models.collection.count() == 0 and cached_records:
            log.info("ChromaDB가 비어있어 캐시에서 전체 복원합니다.")
            models.DB.clear()
            models.DB_EMBEDDINGS = None
            _upsert_records(cached_records)
    except Exception as exc:
        log.warning("ChromaDB 열기 실패, 전체 재색인으로 전환: %s", exc)
        rebuild_index()
        return

    # 삭제된 파일 처리
    for source in removed:
        _delete_records_by_source(source)

    # 변경된 파일 처리 (기존 레코드 제거 → 재색인)
    for source in changed:
        _delete_records_by_source(source)

    # 추가/변경 파일 색인
    new_records: list[dict] = []
    for source in added + changed:
        fp = DATA_DIR / source
        if fp.exists():
            new_records.extend(_index_file(fp))

    _upsert_records(new_records)

    # 캐시 갱신: 삭제된 source 제거 + 새 레코드 추가
    surviving = [r for r in cached_records if r.get("source") not in removed + changed]
    all_records = surviving + new_records
    save_cache(current_manifest, all_records)
    # log.info("증분 업데이트 완료: 전체 %d개 레코드", len(models.collection.count() if models.collection else 0))
    log.info("증분 업데이트 완료: 전체 %d개 레코드", models.collection.count() if models.collection else 0)


def load_index() -> None:
    """
    서버 시작 시 호출.
    캐시/ChromaDB가 최신이면 재사용, 아니면 증분 업데이트를 수행합니다.
    """
    current_manifest = build_source_manifest()
    cache = load_cache()

    # ChromaDB를 열 수 있고 캐시 manifest가 완전히 일치하면 바로 반환
    if cache and cache.get("manifest") == current_manifest:
        try:
            models.collection = _open_or_create_collection(reset=False)
            if models.collection.count() > 0:
                models.DB[:] = cache.get("records", [])
                models.DB_EMBEDDINGS = None
                log.info("인덱스 최신 상태 — 캐시 재사용 (%d개 레코드)", len(models.DB))
                return
        except Exception as exc:
            log.warning("ChromaDB 열기 실패: %s", exc)

    # 변경이 있으면 증분 업데이트
    incremental_update()