"""
전역 모델 및 DB 인스턴스를 관리합니다.
lifespan 이벤트에서 init_models()를 호출해 초기화합니다.
"""
import logging
import numpy as np
import requests
import torch
from sentence_transformers import SentenceTransformer, CrossEncoder
from types import SimpleNamespace

from config import (
    GEMINI_API_BASE_URL, GEMINI_API_KEY, GEMINI_MODEL,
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
gemini_client = None
collection = None   # chromadb.Collection

question_template_embeddings: np.ndarray | None = None


class GmsGeminiClient:
    def __init__(self, api_key: str, model: str, base_url: str):
        self.api_key = api_key
        self.model = model
        self.base_url = base_url

    def generate_content(self, prompt: str):
        return self._generate([self._content("user", prompt)])

    def start_chat(self, history: list[dict] | None = None):
        return GmsGeminiChat(self, history or [])

    def _generate(self, contents: list[dict]):
        if not self.api_key:
            raise RuntimeError("GMS_KEY or GEMINI_API_KEY environment variable is not set.")

        response = requests.post(
            f"{self.base_url}/models/{self.model}:generateContent",
            headers={
                "Content-Type": "application/json",
                "x-goog-api-key": self.api_key,
            },
            json={"contents": contents},
            timeout=60,
        )
        response.raise_for_status()
        data = response.json()
        parts = data.get("candidates", [{}])[0].get("content", {}).get("parts", [])
        text = "".join(part.get("text", "") for part in parts)
        return SimpleNamespace(text=text)

    def _content(self, role: str, text: str):
        return {
            "role": "model" if role == "model" else "user",
            "parts": [{"text": text}],
        }


class GmsGeminiChat:
    def __init__(self, client: GmsGeminiClient, history: list[dict]):
        self.client = client
        self.history = [self._normalize_content(item) for item in history]

    def send_message(self, message: str):
        contents = [*self.history, self.client._content("user", message)]
        response = self.client._generate(contents)
        self.history = [*contents, self.client._content("model", response.text)]
        return response

    def _normalize_content(self, item: dict):
        parts = []
        for part in item.get("parts", []):
            parts.append({"text": part} if isinstance(part, str) else part)
        return {
            "role": "model" if item.get("role") == "model" else "user",
            "parts": parts,
        }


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

    resolved = _resolve_gemini_model()
    log.info("Gemini 모델 선택: %s", resolved)
    gemini_client = GmsGeminiClient(GEMINI_API_KEY, resolved, GEMINI_API_BASE_URL)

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
    return GEMINI_MODEL


def _normalize(vecs: np.ndarray) -> np.ndarray:
    arr = np.asarray(vecs, dtype=np.float32)
    if arr.ndim == 1:
        return arr / (np.linalg.norm(arr) + 1e-12)
    return arr / (np.linalg.norm(arr, axis=1, keepdims=True) + 1e-12)
