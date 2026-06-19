"""
임베딩/리랭킹 모델과 ChromaDB 컬렉션을 관리한다.
lifespan 이벤트에서 init_models()를 호출해 초기화한다.

Gemini 클라이언트는 Java(Spring AI)로 이전되어 이 모듈에서는 더 이상 사용하지 않는다.
"""
import logging

import numpy as np
import torch
from sentence_transformers import SentenceTransformer, CrossEncoder

from config import (
    RAG_MODEL_NAME, SEMANTIC_CHUNK_MODEL,
    QA_BI_ENCODER_MODEL, QA_CROSS_ENCODER_MODEL,
    ENCODE_BATCH, QUESTION_TEMPLATES,
)

# 삭제: GmsGeminiClient, GmsGeminiChat 클래스 (Java GeminiService → Spring AI ChatClient로 대체)
# 삭제: gemini_client 전역, _resolve_gemini_model()
# 삭제: GEMINI_API_KEY 등 config import (config.py에서도 관련 상수 제거)

log = logging.getLogger(__name__)

# ── 전역 인스턴스 ────────────────────────────────────────
DB: list[dict] = []
DB_EMBEDDINGS: np.ndarray | None = None

rag_model: SentenceTransformer | None = None
chunk_model: SentenceTransformer | None = None
qa_bi_encoder: SentenceTransformer | None = None
qa_cross_encoder: CrossEncoder | None = None
collection = None  # chromadb.Collection

question_template_embeddings: np.ndarray | None = None


# ── 디바이스 감지 ────────────────────────────────────────
def _get_device() -> str:
    if torch.cuda.is_available():
        name = torch.cuda.get_device_name(0)
        log.info("GPU 감지: %s → cuda 사용", name)
        return "cuda"
    log.info("GPU 없음 → cpu 사용")
    return "cpu"


# ── 초기화 ───────────────────────────────────────────────
def init_models() -> None:
    """서버 시작 시 1회 호출 — 질의(검색)에 필요한 임베딩 모델만 로드한다.

    색인 전용 모델(chunk_model, qa_bi_encoder, qa_cross_encoder)은 메모리를 크게
    차지하지만 검색 경로에서는 쓰이지 않는다. 소형 인스턴스(2GB)의 OOM/스왑을 피하려
    여기서 올리지 않고, 실제 색인이 필요할 때 ensure_index_models()로 lazy 로드한다.
    """
    global rag_model

    device = _get_device()
    log.info("질의용 임베딩 모델 로딩 중... (device=%s)", device)
    rag_model = SentenceTransformer(RAG_MODEL_NAME, device=device)
    log.info("질의용 모델 로딩 완료.")


def ensure_index_models() -> None:
    """색인(청킹/Q&A 페어링)에 필요한 모델을 lazy 로드한다.

    이미 로드돼 있으면 즉시 반환. 색인은 드물게 일어나므로 평소 런타임 메모리에서
    이 모델들(~1GB)을 제외하기 위함이다. _index_file() 등 색인 진입점에서 호출한다.
    """
    global chunk_model, qa_bi_encoder, qa_cross_encoder, question_template_embeddings
    if chunk_model is not None:
        return

    device = _get_device()
    log.info("색인용 모델 로딩 중... (device=%s)", device)
    chunk_model = SentenceTransformer(SEMANTIC_CHUNK_MODEL, device=device)

    log.info("Q&A 페어링 모델 로딩: bi=%s, cross=%s", QA_BI_ENCODER_MODEL, QA_CROSS_ENCODER_MODEL)
    qa_bi_encoder = SentenceTransformer(QA_BI_ENCODER_MODEL, device=device)
    qa_cross_encoder = CrossEncoder(QA_CROSS_ENCODER_MODEL, device=device)

    question_template_embeddings = _normalize(
        chunk_model.encode(QUESTION_TEMPLATES, batch_size=ENCODE_BATCH)
    )
    log.info("색인용 모델 로딩 완료.")


def _normalize(vecs: np.ndarray) -> np.ndarray:
    arr = np.asarray(vecs, dtype=np.float32)
    if arr.ndim == 1:
        return arr / (np.linalg.norm(arr) + 1e-12)
    return arr / (np.linalg.norm(arr, axis=1, keepdims=True) + 1e-12)