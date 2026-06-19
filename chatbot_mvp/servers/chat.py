import logging

from fastapi import APIRouter, HTTPException
from pydantic import BaseModel
from retriever import fetch_candidates, pick_relevant

log = logging.getLogger(__name__)
router = APIRouter()


class RetrieveReq(BaseModel):
    query: str
    n_results: int = 10


@router.post("/retrieve")
def retrieve(req: RetrieveReq):
    # 동기(def) 핸들러: FastAPI가 이 함수를 스레드풀에서 실행하므로
    # 무거운 임베딩/벡터검색(fetch_candidates)이 이벤트 루프를 막지 않는다.
    # 빈 바디(422)·JSON 형식 오류(422) 검증은 FastAPI/Pydantic이 자동 처리한다.
    log.info(f"매핑 결과 : query='{req.query}', n_results={req.n_results}")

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