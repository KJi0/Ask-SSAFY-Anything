import logging
from typing import Optional

from duckduckgo_search import DDGS
from fastapi import APIRouter, Body, Query, Request
from pydantic import BaseModel

import models
from retriever import fetch_candidates, pick_relevant, format_context
import requests
from bs4 import BeautifulSoup
import re
import config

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
    answer = ""
    if not query.strip():
        return {"answer": "message is required.", "source": None}
    if _is_conversation_recall_query(query):
        return {
            "answer": _conversation_recall_answer(req),
            "source": "conversation",
            "references": [],
        }

    # For debug
    candidates, picked = [], []
    source_tag = ""
    references: list[dict] = []   # 답변이 근거한 출처(구조화). 백엔드 qa_references 저장용.

    # 1. SSAFY 공식 사이트 크롤링
    log.info("[RAG] 1단계: SSAFY 공식 사이트 게시판 크롤링")
    ssafy_context = _ssafy_integrated_crawl(query, max_results=5)
    
    if ssafy_context:
        source_tag = "ssafy.com (Crawled)"
        references = [_tier_reference("crawl", source_tag)]
        prompt = f"""
당신은 Q&A 챗봇입니다. 아래 [참고 자료]는 SSAFY 게시판을 직접 크롤링한 결과입니다. 이를 바탕으로 질문에 답변하세요.

규칙:
- 참고 자료의 내용을 바탕으로 정확하고 자연스러운 문장으로 답변하세요.
- 참고 자료에 관련 내용이 없으면 "게시판에서 관련 정보를 찾을 수 없습니다."라고만 출력하세요.
- 답변은 한국어로 작성하세요.

[참고 자료]
{ssafy_context}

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
        except Exception as exc:
            log.exception("Gemini 호출 실패: %s", exc)
            return {"answer": f"Gemini API 호출에 실패했습니다: {exc}", "source": None}

    # 2. 벡터 DB 검색 (조건문 수정: 1단계 프롬프트와 동일한 문구로 체크)
    if not answer or "게시판에서 관련 정보를 찾을 수 없습니다" in answer:
        log.info("[RAG] 2단계: 내부 문서(Vector DB) 검색")
        candidates = fetch_candidates(query, n_results)
        picked = pick_relevant(candidates, n_results)
        best_score = picked[0]["similarity"] if picked else 0.0
        has_vdb_context = best_score >= WEB_SEARCH_THRESHOLD

        log.info("[RAG] 쿼리: '%s...' | 후보=%d, 채택=%d, 최고유사도=%.4f, 문서사용=%s",
                 query[:50], len(candidates), len(picked), best_score, has_vdb_context)
        if has_vdb_context:
            context    = "\n\n".join(format_context(p) for p in picked[:n_results])
            source_tag = ", ".join(sorted({p["source"] for p in picked}))
            references = [_candidate_to_reference(p, i) for i, p in enumerate(picked[:n_results])]
            prompt = f"""
            당신은 SSAFY(삼성청년SW아카데미)에 관련한 정보를 제공하는 Q&A 챗봇입니다. 아래 [참고 자료]들을 바탕으로 질문에 답변하세요.
            - `[문서 출처: ...]`: SSAFY 공식 가이드/안내 문서입니다. 신뢰할 수 있는 사실로 취급해 명확하게 답변하세요.
            - `[질문 출처: ...]`: 실제 오픈채팅방 대화 기록입니다. 사람들의 의견·추측이므로 참고용으로 활용하세요.
            규칙:
            - 문서 자료에 답이 있으면 그 내용을 우선해 사실 위주로 정확하게 답변하세요.
            - 문서 자료에 없고 채팅 자료만 있으면, 대화 문맥·추측·의견을 종합해 "대화 내역에 따르면 확실하지는 않으나~", "사람들의 의견으로는~"과 같이 유연하게 답변하세요.
            - 채팅 말투(초성, 은어, 구어체 등)를 그대로 출력하지 말고, 정중하고 자연스러운 문장으로 요약·재작성하세요.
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
            except Exception as exc:
                log.exception("Gemini 호출 실패: %s", exc)
                return {"answer": f"Gemini API 호출에 실패했습니다: {exc}", "source": None}
        else:
            answer = "내부 문서에서 찾을 수 없습니다"

    # 3. 기타 웹 검색 (안전장치 추가: 1단계, 2단계 실패 문구를 모두 검사)
    if not answer or "내부 문서에서 찾을 수 없습니다" in answer or "게시판에서 관련 정보를 찾을 수 없습니다" in answer:
        log.info("[RAG] 3단계: 일반 웹 검색")
        web_context = _general_web_search(query, n_results)
        if web_context:
            source_tag = "Web Search"
            references = [_tier_reference("web", source_tag)]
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
            # 4. 최종 Fallback
            log.info("[RAG] 모든 검색 실패. Gemini 직접 호출")
            source_tag = "Gemini"
            references = [_tier_reference("llm", source_tag)]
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

    payload = {"answer": answer, "source": source_tag, "references": references}
    if debug:
        payload["candidates"] = _debug_list(candidates)
        payload["picked"]     = _debug_list(picked)
    return payload


# ── 헬퍼 ─────────────────────────────────────────────────

def _tier_reference(kind: str, source: str) -> dict:
    """크롤링/웹/LLM 단계처럼 후보별 구조가 없는 출처용 단일 reference."""
    return {
        "kind":           kind,
        "source":         source,
        "similarity":     None,
        "question":       None,
        "answer":         None,
        "answer_speaker": None,
        "answer_time":    None,
        "cohort":         None,
        "rank":           0,
    }


def _candidate_to_reference(c: dict, rank: int) -> dict:
    """벡터DB 후보(qa/doc)를 reference 형태로 변환. 화자/시간 메타데이터 포함."""
    return {
        "kind":           c.get("kind", "doc"),
        "source":         c.get("source"),
        "similarity":     round(float(c.get("similarity") or 0.0), 4),
        "question":       c.get("question"),
        "answer":         c.get("answer"),
        "answer_speaker": c.get("answer_speaker") or None,
        "answer_time":    c.get("answer_time") or None,
        "cohort":         None,   # 기수: 인덱싱 단계에서 추가 필요(현재 미지원)
        "rank":           rank,
    }


def _ssafy_integrated_crawl(query: str, max_results: int = 5) -> str:
    """
    SSAFY 공식 사이트의 '공지사항'과 'FAQ' 게시판을 크롤링합니다.
    공지사항의 경우 상세 페이지까지 직접 들어가 본문 내용을 수집하여 반환합니다.
    """
    target_urls = [
        {
            "name": "공지사항", 
            "url": "https://www.ssafy.com/ksp/servlet/swp.board.controller.SwpBoardServlet",
            "params": {"p_process": "select-board-list", "p_tabseq": "226504"},
            "tabseq": "226504"
        },
        {
            "name": "FAQ", 
            "url": "https://www.ssafy.com/ksp/servlet/swp.faq.controller.SwpFaqServlet",
            "params": {
                "p_process": "select-faq-list",
                "p_receipt_seq": "",
                "p_menu_cd": "",
                "p_content_cd": "",
                "p_param1": ""
            } 
        }
    ]
    
    headers = {
        "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
    }
    
    results = []
    
    for target in target_urls:
        if len(results) >= max_results:
            break
            
        try:
            response = requests.get(target["url"], headers=headers, params=target.get("params", {}), timeout=5)
            response.raise_for_status()
            soup = BeautifulSoup(response.text, 'html.parser')
            
            # FAQ 게시판
            if target["name"] == "FAQ":
                faq_items = soup.select('li') 
                for item in faq_items:
                    q_tag = item.select_one('div.faq_q span.subject')
                    a_tag = item.select_one('div.faq_a div.content')
                    
                    if q_tag and a_tag:
                        question = q_tag.get_text(strip=True)
                        answer = a_tag.get_text(separator='\n', strip=True)
                        
                        if "1:1문의 하기" in answer:
                            answer = answer.split("1:1문의 하기")[0].strip()
                        
                        results.append(f"[FAQ] Q: {question}\n답변: {answer}\n")
                        
                    if len(results) >= max_results:
                        break

            # 공지사항 게시판
            elif target["name"] == "공지사항":
                list_items = soup.select('li')
                
                for li in list_items:
                    a_tag = li.select_one('span.td1 a')
                    if not a_tag: 
                        continue
                    
                    title = a_tag.get_text(strip=True)
                    href_attr = a_tag.get('href', '')
                    board_id_match = re.search(r'goViewPage\((\d+)\)', href_attr)
                    
                    if not board_id_match: 
                        continue
                    
                    board_seq = board_id_match.group(1)
                    
                    final_url = (
                        f"{target['url']}"
                        f"?p_process=select-board-view"
                        f"&p_tabseq={target.get('tabseq', '226504')}"
                        f"&p_seq={board_seq}"
                    )
                    
                    content_text = "본문을 불러오지 못했습니다."
                    try:
                        detail_res = requests.get(final_url, headers=headers, timeout=5)
                        detail_res.raise_for_status()
                        detail_soup = BeautifulSoup(detail_res.text, 'html.parser')
                        
                        detail_content = detail_soup.select_one('div.content') 
                        
                        if detail_content:
                            content_text = detail_content.get_text(separator='\n', strip=True)
                    except Exception as detail_err:
                        log.warning(f"공지사항 상세 본문 수집 실패 (seq={board_seq}): {detail_err}")
                    
                    results.append(
                        f"[{target['name']}] 제목: {title}\n"
                        f"링크: {final_url}\n"
                        f"본문 내용:\n{content_text}\n"
                    )
                    
                    if len(results) >= max_results:
                        break
                        
        except Exception as exc:
            log.warning(f"SSAFY {target['name']} 크롤링 실패: {exc}")
            continue

    if not results:
        return ""
        
    log.info("SSAFY 공지사항/FAQ 본문 통합 크롤링 완료")
    return "\n\n".join(results)


def _general_web_search(query: str, max_results: int = 3) -> str:
    """일반 웹 검색을 수행하여 컨텍스트 문자열로 반환"""

    # api_key = config.GOOGLE_API_KEY
    api_key = config.SERPER_API_KEY
    # cse_id = config.GOOGLE_CSE_ID

    if not api_key: # or not cse_id:
        log.warning("[RAG] Serper API Key가 config에 설정되지 않았습니다.")
        return ""
    
    # url = "https://www.googleapis.com/customsearch/v1"
    # params = {
    #     "q": query,
    #     "key": api_key,
    #     "cx": cse_id,
    #     "num": max_results, 
    #     "hl": "ko"          
    # }

    url = "https://google.serper.dev/search"
    payload = {
        "q": query,
        "num": max_results,
        "gl": "kr", 
        "hl": "ko" 
    }
    headers = {
        'X-API-KEY': api_key,
        'Content-Type': 'application/json'
    }

    try:
        # 기존 덕덕고
        # with DDGS() as ddgs:
        #     results = list(ddgs.text(query, region="kr-kr", max_results=max_results))
        # if not results:
        #     return ""
        # log.info("일반 웹 검색 결과 %d개", len(results))
        # return "\n\n".join(
        #     f"[{r['title']}]({r['href']})\n{r['body']}"
        #     for r in results
        # )

        # response = requests.get(url, params=params, timeout=5)
        response = requests.post(url, headers=headers, json=payload, timeout=5)
        response.raise_for_status()
        search_data = response.json()
        
        
        # 검색 결과가 없는 경우
        # if "items" not in search_data:
        if "organic" not in search_data:
            log.info("일반 웹 검색 결과가 없습니다.")
            return ""
            
        # results = search_data["items"]
        results = search_data["organic"]
        log.info("일반 웹 검색 결과 %d개", len(results))
        
        # RAG 컨텍스트 문자열 조립
        return "\n\n".join(
            f"[{item.get('title', '제목 없음')}]({item.get('link', '')})\n{item.get('snippet', '')}"
            for item in results[:max_results]
        )
        
    except Exception as exc:
        log.warning("일반 웹 검색 실패: %s", exc)
        return ""
    


def _last_user_message(req: Optional[ChatReq]) -> str:
    if not req:
        return ""
    if req.history:
        for msg in reversed(req.history):
            if msg.role == "user":
                return msg.content
    return req.message or ""


def _is_conversation_recall_query(query: str) -> bool:
    normalized = query.replace(" ", "")
    recall_words = ("아까", "방금", "이전", "전에", "직전", "최근")
    asked_words = ("뭐라고물", "무엇을물", "질문", "물어봤")
    return any(word in normalized for word in recall_words) and any(word in normalized for word in asked_words)


def _conversation_recall_answer(req: Optional[ChatReq]) -> str:
    if not req or not req.history:
        return "이전 대화 기록을 확인할 수 없습니다."

    previous_user_messages = [
        msg.content.strip()
        for msg in req.history[:-1]
        if msg.role == "user" and msg.content and msg.content.strip()
    ]
    if not previous_user_messages:
        return "이전 사용자 질문을 찾을 수 없습니다."

    last_questions = previous_user_messages[-3:]
    if len(last_questions) == 1:
        return f"바로 전에는 이렇게 물어보셨어요.\n\n- {last_questions[0]}"
    lines = "\n".join(f"- {question}" for question in last_questions)
    return f"최근에는 이런 질문을 하셨어요.\n\n{lines}"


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
