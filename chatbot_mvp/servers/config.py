import os
import re
import sys
from pathlib import Path


def load_env_file(dotenv_path: Path) -> None:
    if not dotenv_path.exists():
        return
    for raw_line in dotenv_path.read_text(encoding="utf-8").splitlines():
        line = raw_line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        key, value = line.split("=", 1)
        os.environ.setdefault(key.strip(), value.strip().strip('"').strip("'"))


load_env_file(Path(__file__).resolve().parent.parent / ".env")

# 삭제: GMS_KEY, GEMINI_API_KEY, GEMINI_MODEL, GEMINI_API_BASE_URL,
#       GEMINI_MODEL_FALLBACKS, GOOGLE_API_KEY, GOOGLE_CSE_ID, SERPER_API_KEY
#   → Gemini/웹검색 호출이 모두 Java로 이전되어 Python에서는 불필요.

# ── 경로 ────────────────────────────────────────────────
BASE_DIR = Path(__file__).resolve().parent.parent
DATA_DIR = BASE_DIR / "data"
CACHE_DIR = DATA_DIR / "_processed"
QA_CACHE_FILE = CACHE_DIR / "qa_pairs.json"
CHROMA_DB_PATH = str(BASE_DIR / "chroma_data")

DATA_DIR.mkdir(parents=True, exist_ok=True)
CACHE_DIR.mkdir(parents=True, exist_ok=True)

# ── 모델 이름 ────────────────────────────────────────────
RAG_MODEL_NAME = "paraphrase-multilingual-MiniLM-L12-v2"
SEMANTIC_CHUNK_MODEL = "all-MiniLM-L6-v2"
QA_BI_ENCODER_MODEL = "intfloat/multilingual-e5-small"
QA_CROSS_ENCODER_MODEL = "cross-encoder/mmarco-mMiniLMv2-L12-H384-v1"

# ── 청킹 ────────────────────────────────────────────────
CHUNK_SIZE = 500
OVERLAP = 150
ENCODE_BATCH = 1025

# ── 검색 / Q&A 페어링 ────────────────────────────────────
SIMILARITY_THRESHOLD = 0.50
QUESTION_THRESHOLD = 0.56
PAIR_WINDOW = 10
QA_PAIR_THRESHOLD = 0.30
COALESCE_GAP_SECONDS = 60
STRONG_QUESTION_MIN_LEN = 15

# ── 기타 ────────────────────────────────────────────────
RAG_SKIP_INDEX_ON_STARTUP: bool = (
    os.getenv("RAG_SKIP_INDEX_ON_STARTUP", "").strip().lower() in {"1", "true", "yes", "y"}
)

# uvicorn 워커 프로세스 수 (다중화로 CPU 동시성 확보).
# 주의: 워커마다 임베딩/크로스인코더 모델과 Chroma 핸들이 각각 메모리에 복제된다.
#       GPU 사용 시 워커 수만큼 VRAM을 점유하므로 OOM 위험 → 환경에 맞게 조절할 것.
RAG_WORKERS: int = max(1, int(os.getenv("RAG_WORKERS", "2")))
ALLOWED_EXTENSIONS = {".txt", ".md", ".pdf", ".json"}

# ── 색인 제외 화자 ───────────────────────────────────────
# 여기 이름이 포함된 화자의 카카오 채팅 메시지는 질문·답변 어느 쪽으로도
# 색인되지 않는다(완전 제외). 쉼표로 여러 명 지정.
#   예) EXCLUDED_SPEAKERS="홍길동,김싸피"
# 환경변수 또는 --EXCLUDED_SPEAKERS "홍길동,김싸피" 인자로 덮어쓸 수 있다.
# 주의: data.json 같은 정제(익명화)된 curated JSON에는 화자 정보가 없어
#       이 필터가 적용되지 않는다. 원본 .txt 채팅 파싱 경로에만 동작한다.
EXCLUDED_SPEAKERS: set[str] = {
    s.strip() for s in os.getenv("EXCLUDED_SPEAKERS", "").split(",") if s.strip()
}

# ── 질문 판별용 상수 ─────────────────────────────────────
QUESTION_TEMPLATES = [
    "이건 어떻게 해야 하나요?",
    "왜 이렇게 되는 건가요?",
    "어떤 방법이 있나요?",
    "이 문제는 어떻게 푸나요?",
    "맞는 방식인가요?",
    "이렇게 해도 되나요?",
    "무엇을 먼저 해야 하나요?",
    "이 경우에는 어떻게 처리하나요?",
]
QUESTION_KEYWORDS = [
    "?", "요?", "나요?", "죠?", "어떻게", "어디", "언제", "누가", "뭐", "어떤",
    "되나요", "될까요", "가능", "맞나요", "볼까요", "왜",
]

SYSTEM_NOTICE_RE = re.compile(
    r"(님이 들어왔습니다|님이 나갔습니다|메시지가 삭제되었습니다|방장봇)"
)
CHAT_LINE_RE = re.compile(
    r"^(?P<timestamp>\d{4}\.\s*\d{1,2}\.\s*\d{1,2}\.\s*(?:오전|오후)\s*\d{1,2}:\d{2})"
    r"(?:,\s*(?P<speaker>.*?))?\s*:\s*(?P<content>.*)$"
)


# ── 커맨드 라인 인자로 설정 덮어쓰기 ─────────────────────────
def _override_config_with_args():
    args = sys.argv[1:]
    i = 0
    while i < len(args):
        arg = args[i]
        if arg.startswith("--"):
            key = arg[2:]
            if i + 1 < len(args) and not args[i + 1].startswith("--"):
                val_str = args[i + 1]
                if key in globals():
                    orig_val = globals()[key]
                    try:
                        if isinstance(orig_val, bool):
                            globals()[key] = val_str.lower() in {"1", "true", "yes", "y"}
                        elif isinstance(orig_val, int):
                            globals()[key] = int(val_str)
                        elif isinstance(orig_val, float):
                            globals()[key] = float(val_str)
                        elif isinstance(orig_val, set):
                            globals()[key] = {s.strip() for s in val_str.split(",") if s.strip()}
                        elif isinstance(orig_val, str):
                            globals()[key] = str(val_str)
                    except ValueError:
                        pass
                i += 2
            else:
                if key in globals() and isinstance(globals()[key], bool):
                    globals()[key] = True
                i += 1
        else:
            i += 1


_override_config_with_args()