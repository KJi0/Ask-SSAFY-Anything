import logging
from typing import Optional

from fastapi import APIRouter, Body, Query
from pydantic import BaseModel

import models
from retriever import fetch_candidates, pick_relevant, format_context

log = logging.getLogger(__name__)
router = APIRouter()


class ChatMessage(BaseModel):
    role: str       # "user" | "model"
    content: str


class ChatReq(BaseModel):
    message: Optional[str] = None
    history: Optional[list[ChatMessage]] = None


# ── /chat ────────────────────────────────────────────────
@router.post("/chat")
def chat(req: ChatReq):
    """Gemini에 직접 질문합니다 (RAG 없음)."""
    try:
        if req.history:
            gemini_history = _to_gemini_history(req.history[:-1])
            last_message   = req.history[-1].content
            chat_session   = models.gemini_client.start_chat(history=gemini_history)
            res = chat_session.send_message(last_message)
        else:
            res = models.gemini_client.generate_content(req.message or "")
        return {"answer": getattr(res, "text", "") or ""}
    except Exception as exc:
        log.exception("Gemini chat 호출 실패: %s", exc)
        return {"answer": f"Gemini API 호출에 실패했습니다: {exc}"}


# ── /integrated-chat ─────────────────────────────────────
from fastapi import APIRouter, Body, Query, Request

@router.post("/integrated-chat")
async def integrated_chat(
    request: Request,
    req: Optional[ChatReq] = Body(None),
    message: Optional[str] = Query(None),
    n_results: int = Query(3, ge=1, le=8),
    debug: bool    = Query(False),
):
    raw = await request.body()

    log.info("[DEBUG] req=%s, message=%s", req, message)
    log.info("[DEBUG] method: %s", request.method)
    log.info("[DEBUG] headers: %s", dict(request.headers))
    log.info("[DEBUG] raw body: %s", raw)
    """RAG(검색 + 생성) 통합 채팅. history 또는 단일 message 모두 지원."""

    query = _last_user_message(req) or message or ""
    if not query.strip():
        return {"answer": "message is required.", "source": None}

    candidates = fetch_candidates(query, n_results)
    picked     = pick_relevant(candidates, n_results)
    log.info("[RAG] 쿼리: '%s...' | 후보=%d, 채택=%d",
             query[:50], len(candidates), len(picked))

    best = picked[0] if picked else (candidates[0] if candidates else None)
    if best is None:
        return {"answer": "관련된 내용을 찾을 수 없습니다.", "source": None}

    # 유사도 매우 높은 Q&A → LLM 없이 바로 반환
    if best["kind"] == "qa" and best["similarity"] >= 0.72 and best.get("answer"):
        payload = {"answer": best["answer"], "source": best["source"]}
        if debug:
            payload["candidates"] = _debug_list(candidates)
            payload["picked"]     = _debug_list(picked)
        return payload

    context    = "\n\n".join(format_context(p) for p in picked[:n_results]) if picked else "(검색결과 없음)"
    source_tag = ", ".join(sorted({p["source"] for p in picked})) if picked else "일반 지식"

    system_prompt = f"""
당신은 사용자의 질문과 유사한 질문을 검색해서 답변을 해주는 Q&A 챗봇입니다.
아래의 [참고 문서] 내용을 바탕으로 사용자의 질문에 답변하세요.
문서에 없는 내용은 지어내지 말고, 일반 지식으로 답변하되 문서에 없다는 점을 언급해주세요.

[참고문서]
{context}
""".strip()

    try:
        if req and req.history and len(req.history) > 1:
            gemini_history = _to_gemini_history(req.history[:-1])
            chat_session   = models.gemini_client.start_chat(history=gemini_history)
            res = chat_session.send_message(
                f"{system_prompt}\n\n[사용자 질문]\n{query}"
            )
        else:
            res = models.gemini_client.generate_content(
                f"{system_prompt}\n\n[사용자 질문]\n{query}"
            )
    except Exception as exc:
        log.exception("Gemini integrated-chat 호출 실패: %s", exc)
        return {"answer": f"Gemini API 호출에 실패했습니다: {exc}", "source": None}

    answer = getattr(res, "text", "") or ""
    log.info("[RAG 응답] %s...", answer[:80])

    payload = {"answer": answer, "source": source_tag}
    if debug:
        payload["candidates"] = _debug_list(candidates)
        payload["picked"]     = _debug_list(picked)
    return payload


# ── 헬퍼 ─────────────────────────────────────────────────
def _last_user_message(req: Optional[ChatReq]) -> str:
    if not req:
        return ""
    if req.history:
        for msg in reversed(req.history):
            if msg.role == "user":
                return msg.content
    return req.message or ""


def _to_gemini_history(messages: list[ChatMessage]) -> list[dict]:
    return [
        {"role": msg.role, "parts": [msg.content]}
        for msg in messages
    ]


def _debug_list(items: list[dict]) -> list[dict]:
    return [
        {"source": c["source"], "kind": c["kind"], "similarity": round(c["similarity"], 4)}
        for c in items
    ]