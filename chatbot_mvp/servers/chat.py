import logging

from fastapi import APIRouter, Request, HTTPException
from pydantic import BaseModel
from retriever import fetch_candidates, pick_relevant

log = logging.getLogger(__name__)
router = APIRouter()


class RetrieveReq(BaseModel):
    query: str
    n_results: int = 10


@router.post("/retrieve")
async def retrieve(request: Request):
    # 1. 스프링에서 보낸 원본 데이터
    raw_body = await request.body()
    log.info(f"Raw body: {raw_body.decode('utf-8')}")

    # 바디가 아예 비어있는 경우
    if not raw_body:
        log.error("요청 바디가 없습니다. (Java 측 확인 필요)")
        raise HTTPException(status_code=400, detail="요청 바디가 없습니다.")

    # 2. JSON 파싱 및 Pydantic 객체로 변환
    try:
        body_json = await request.json()
        req = RetrieveReq(**body_json)
    except Exception as e:
        log.error("JSON 파싱 에러 또는 파라미터 누락", exc_info=True)
        raise HTTPException(status_code=422, detail="JSON 형식이 잘못되었습니다.")

    log.info(f"매핑 결과 : query='{req.query}', n_results={req.n_results}")

    # 3. 기존 검색 로직
    try:
        candidates = fetch_candidates(req.query, req.n_results)
        picked = pick_relevant(candidates, req.n_results)
        return {"candidates": [_to_reference(c, i) for i, c in enumerate(picked)]}
    except Exception as e:
        log.error("벡터 DB 검색 중 오류 발생", exc_info=True)
        raise HTTPException(status_code=500, detail=str(e))
        

def _to_reference(c: dict, rank: int) -> dict:
    return {
        "kind": c.get("kind", "doc"),
        "source": c.get("source"),
        "similarity": round(float(c.get("similarity") or 0.0), 4),
        "question": c.get("question"),
        "answer": c.get("answer"),
        "answer_speaker": c.get("answer_speaker") or None,
        "answer_time": c.get("answer_time") or None,
        "cohort": None,
        "rank": rank,
    }