"""
전역 모델 및 DB 인스턴스를 관리합니다.
lifespan 이벤트에서 init_models()를 호출해 초기화합니다.
"""
import logging
import numpy as np
import torch
from sentence_transformers import SentenceTransformer, CrossEncoder
import google.generativeai as genai

from config import (
    GEMINI_API_KEY, GEMINI_MODEL_FALLBACKS,
    RAG_MODEL_NAME, SEMANTIC_CHUNK_MODEL,
    QA_BI_ENCODER_MODEL, QA_CROSS_ENCODER_MODEL,
    ENCODE_BATCH, QUESTION_TEMPLATES,
)

log = logging.getLogger(__name__)

# ── 전역 인스턴스 ────────────────────────────────────────
DB: list[dict]               = []
DB_EMBEDDINGS: np.ndarray | None = None

rag_model:        SentenceTransformer | None = None
chunk_model:      SentenceTransformer | None = None
qa_bi_encoder:    SentenceTransformer | None = None
qa_cross_encoder: CrossEncoder | None        = None
gemini_client:    genai.GenerativeModel | None = None
collection = None   # chromadb.Collection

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
    """서버 시작 시 1회 호출 — 모든 모델과 Gemini 클라이언트를 로드합니다."""
    global rag_model, chunk_model, qa_bi_encoder, qa_cross_encoder
    global gemini_client, question_template_embeddings

    if not GEMINI_API_KEY:
        log.warning("GEMINI_API_KEY가 설정되지 않았습니다. Gemini 호출은 실패합니다.")

    genai.configure(api_key=GEMINI_API_KEY)
    resolved = _resolve_gemini_model()
    log.info("Gemini 모델 선택: %s", resolved)
    gemini_client = genai.GenerativeModel(resolved)

    device = _get_device()

    log.info("임베딩 모델 로딩 중... (device=%s)", device)
    rag_model   = SentenceTransformer(RAG_MODEL_NAME,       device=device)
    chunk_model = SentenceTransformer(SEMANTIC_CHUNK_MODEL, device=device)

    log.info("Q&A 페어링 모델 로딩: bi=%s, cross=%s", QA_BI_ENCODER_MODEL, QA_CROSS_ENCODER_MODEL)
    qa_bi_encoder    = SentenceTransformer(QA_BI_ENCODER_MODEL,  device=device)
    qa_cross_encoder = CrossEncoder(QA_CROSS_ENCODER_MODEL,      device=device)

    question_template_embeddings = _normalize(
        chunk_model.encode(QUESTION_TEMPLATES, batch_size=ENCODE_BATCH)
    )
    log.info("모든 모델 로딩 완료.")


def _resolve_gemini_model() -> str:
    try:
        available = set()
        for m in genai.list_models():
            name  = getattr(m, "name", "")
            short = name.split("/")[-1]
            if "generateContent" in getattr(m, "supported_generation_methods", []):
                available.update(filter(None, [name, short]))
    except Exception as exc:
        log.warning("Gemini 모델 목록 조회 실패: %s", exc)
        available = set()

    for candidate in GEMINI_MODEL_FALLBACKS:
        if candidate in available:
            return candidate
    for candidate in GEMINI_MODEL_FALLBACKS:
        for av in available:
            if candidate in av or av in candidate:
                return av
    return GEMINI_MODEL_FALLBACKS[0]


def _normalize(vecs: np.ndarray) -> np.ndarray:
    arr = np.asarray(vecs, dtype=np.float32)
    if arr.ndim == 1:
        return arr / (np.linalg.norm(arr) + 1e-12)
    return arr / (np.linalg.norm(arr, axis=1, keepdims=True) + 1e-12)