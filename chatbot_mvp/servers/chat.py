import logging
from typing import Optional

from duckduckgo_search import DDGS
from fastapi import APIRouter, Body, Query, Request
from pydantic import BaseModel

import models
from retriever import fetch_candidates, pick_relevant, format_context

log = logging.getLogger(__name__)
router = APIRouter()

WEB_SEARCH_THRESHOLD = 0.65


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
@router.post("/integrated-chat")
async def integrated_chat(
    request: Request,
    req: Optional[ChatReq] = Body(None),
    message: Optional[str] = Query(None),
    n_results: int = Query(3, ge=1, le=20),
    debug: bool    = Query(False),
):
    """RAG(검색 + 생성) 통합 채팅. 문서 없으면 DuckDuckGo 웹 검색으로 fallback."""

    query = _last_user_message(req) or message or ""
    if not query.strip():
        return {"answer": "message is required.", "source": None}

    # RAG 검색
    candidates = fetch_candidates(query, n_results)
    picked     = pick_relevant(candidates, n_results)
    best_score = picked[0]["similarity"] if picked else 0.0
    has_context = best_score >= WEB_SEARCH_THRESHOLD

    log.info("[RAG] 쿼리: '%s...' | 후보=%d, 채택=%d, 최고유사도=%.4f, 문서사용=%s",
             query[:50], len(candidates), len(picked), best_score, has_context)

    # 1. 내부 문서(RAG)로 먼저 시도
    answer = ""
    source_tag = ""
    fallback_to_web = False

    if has_context:
        context    = "\n\n".join(format_context(p) for p in picked[:n_results])
        source_tag = ", ".join(sorted({p["source"] for p in picked}))
        prompt = f"""
당신은 오픈채팅방 대화 내역 기반 Q&A 챗봇입니다. 아래 [참고 자료]는 실제 채팅방 대화 기록입니다. 이를 바탕으로 질문에 답변하세요.

규칙:
- [참고 자료]에 포함된 사람들의 대화 문맥, 추측, 의견을 종합하여 답변을 생성하세요. 정확한 팩트가 아니더라도 대화방의 분위기나 사람들의 생각을 전달해주면 됩니다.
- 질문에 대한 명확한 답이 없더라도, "대화 내역에 따르면 확실히 알려진 바는 없으나~", "사람들의 추측으로는~"과 같이 유연하게 답변을 구성하세요.
- 채팅 말투(초성, 은어, 구어체 등)를 그대로 출력하지 마시고, 정중하고 자연스러운 문장으로 요약 및 재작성하세요.
- [참고 자료]에 질문과 관련된 주제나 단어가 **아예 존재하지 않을 때만** "내부 문서에서 찾을 수 없습니다"라고만 출력하세요.
- 답변은 한국어로 작성하세요.

[참고 자료]
{context}

[질문]
{query}
""".strip()

        try:
            if req and req.history and len(req.history) > 1:
                gemini_history = _to_gemini_history(req.history[:-1])
                chat_session   = models.gemini_client.start_chat(history=gemini_history)
                res = chat_session.send_message(prompt)
            else:
                res = models.gemini_client.generate_content(prompt)
            
            answer = getattr(res, "text", "") or ""
            
            # 내부 문서로 답변을 찾을 수 없는 경우 Fallback 플래그 설정
            if "내부 문서에서 찾을 수 없습니다" in answer:
                fallback_to_web = True
                log.info("[RAG] 내부 문서에서 답변을 찾지 못해 자동 웹 검색으로 전환합니다.")

        except Exception as exc:
            log.exception("Gemini 호출 실패: %s", exc)
            return {"answer": f"Gemini API 호출에 실패했습니다: {exc}", "source": None}

    # 2. 내부 문서가 부족하거나 답변 생성에 실패한 경우 웹 검색 Fallback
    if not has_context or fallback_to_web:
        web_context = _web_search(query)
        if web_context:
            source_tag = "Web Search"
            prompt = f"""
당신은 Q&A 챗봇입니다. 내부 문서에서 관련 정보를 찾지 못해 웹 검색 결과를 참고합니다.
아래 검색 결과를 바탕으로 한국어로 자연스럽게 답변하고, 출처 링크도 알려주세요.
만약 검색 결과가 질문과 전혀 무관하다면, 검색 결과를 무시하고 당신의 기본 지식을 바탕으로 답변하세요.

[웹 검색 결과]
{web_context}

[질문]
{query}
""".strip()
        else:
            source_tag = "Gemini"
            prompt = f"다음 질문에 한국어로 답변하세요: {query}"

        try:
            if req and req.history and len(req.history) > 1:
                gemini_history = _to_gemini_history(req.history[:-1])
                chat_session   = models.gemini_client.start_chat(history=gemini_history)
                res = chat_session.send_message(prompt)
            else:
                res = models.gemini_client.generate_content(prompt)
            
            answer = getattr(res, "text", "") or ""
            
        except Exception as exc:
            log.exception("Gemini 호출 실패: %s", exc)
            return {"answer": f"Gemini API 호출에 실패했습니다: {exc}", "source": None}

    log.info("[응답] source=%s | %s...", source_tag, answer[:80])

    payload = {"answer": answer, "source": source_tag}
    if debug:
        payload["candidates"] = _debug_list(candidates)
        payload["picked"]     = _debug_list(picked)
    return payload


# ── 헬퍼 ─────────────────────────────────────────────────
def _web_search(query: str, max_results: int = 3) -> str:
    try:
        with DDGS() as ddgs:
            results = list(ddgs.text(query, region="kr-kr", max_results=max_results))
        if not results:
            return ""
        return "\n\n".join(
            f"[{r['title']}]({r['href']})\n{r['body']}"
            for r in results
        )
    except Exception as exc:
        log.warning("웹 검색 실패: %s", exc)
        return ""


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