import logging
from contextlib import asynccontextmanager
from typing import Optional

from fastapi import FastAPI, Form
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel

import models
from config import RAG_SKIP_INDEX_ON_STARTUP
from indexer import load_index
from models import init_models
from chat import router

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s [%(levelname)s] %(name)s — %(message)s",
    datefmt="%H:%M:%S",
)
log = logging.getLogger(__name__)


@asynccontextmanager
async def lifespan(app: FastAPI):
    log.info("=== 서버 초기화 시작 ===")
    init_models()

    if RAG_SKIP_INDEX_ON_STARTUP:
        log.info("RAG_SKIP_INDEX_ON_STARTUP=true: 색인 로드를 건너뜁니다.")
    else:
        load_index()
        log.info("색인 준비 완료 — %d개 레코드", len(models.DB))

    log.info("=== 서버 준비 완료 ===")
    yield
    log.info("서버가 종료됩니다.")


app = FastAPI(lifespan=lifespan)

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

# ── 라우터 등록 ──────────────────────────────────────────
app.include_router(router)


# ── CORS 확인용 헬퍼 엔드포인트 ──────────────────────────
class JsonReq(BaseModel):
    message: str


@app.post("/simpleparam")
def simple_param(message: str = Form(...)):
    return {"type": "simple_request", "message": f"받은 메시지: {message}"}


@app.post("/simplejson")
def simple_json(req: JsonReq):
    return {"type": "preflight_request", "message": f"받은 메시지: {req.message}"}


if __name__ == "__main__":
    import uvicorn
    uvicorn.run(app, host="0.0.0.0", port=8000)