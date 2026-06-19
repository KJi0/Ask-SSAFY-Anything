import logging
from contextlib import asynccontextmanager

from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware

import models
from config import RAG_SKIP_INDEX_ON_STARTUP, RAG_WORKERS
from indexer import load_index
from models import init_models
from chat import router

# 삭제: /simpleparam, /simplejson 디버그 엔드포인트 (CORS 확인용, 더 이상 불필요)
# 삭제: JsonReq (위 엔드포인트에서만 사용)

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

app.include_router(router)


if __name__ == "__main__":
    import uvicorn
    # 워커 다중화를 쓰려면 app 객체가 아닌 import 문자열("main:app")을 넘겨야 한다.
    # 각 워커는 lifespan에서 모델을 독립적으로 로드하므로 메모리가 워커 수만큼 늘어난다.
    uvicorn.run("main:app", host="0.0.0.0", port=8000, workers=RAG_WORKERS)