# from contextlib import asynccontextmanager
# from datetime import datetime
# import hashlib
# import json
# import os
# import re
# from fastapi import Body, FastAPI, UploadFile, File, Request, Query
# from fastapi.middleware.cors import CORSMiddleware
# from fastapi.responses import RedirectResponse
# from pydantic import BaseModel
# from sentence_transformers import SentenceTransformer, CrossEncoder
# import numpy as np
# from pathlib import Path
# import chromadb
# import pypdf
# import io
# import shutil
# import logging
# from fastapi import FastAPI, Header, Form
# from pydantic import BaseModel
# from typing import Optional
# import google.generativeai as genai
#
# # ==========================================
# # [로깅 설정]
# # ==========================================
# logging.basicConfig(
#     level=logging.INFO,
#     format="%(asctime)s [%(levelname)s] %(message)s",
#     datefmt="%H:%M:%S"
# )
# log = logging.getLogger(__name__)
#
#
# def load_env_file(dotenv_path: Path) -> None:
#     if not dotenv_path.exists():
#         return
#
#     for raw_line in dotenv_path.read_text(encoding="utf-8").splitlines():
#         line = raw_line.strip()
#         if not line or line.startswith("#") or "=" not in line:
#             continue
#
#         key, value = line.split("=", 1)
#         os.environ.setdefault(key.strip(), value.strip().strip('"').strip("'"))
#
#
# load_env_file(Path(__file__).resolve().parent.parent / ".env")
#
# # ==========================================
# # [설정 영역] 사용자 환경에 맞게 수정하세요.
# # ==========================================
# GEMINI_API_KEY = os.getenv("GEMINI_API_KEY", "").strip()
# GEMINI_MODEL = os.getenv("GEMINI_MODEL", "gemini-1.5-flash-latest")   # 사용할 Gemini 모델명
# RAG_SKIP_INDEX_ON_STARTUP = os.getenv("RAG_SKIP_INDEX_ON_STARTUP", "").strip().lower() in {"1", "true", "yes", "y"}
# GEMINI_MODEL_FALLBACKS = [
#     GEMINI_MODEL,
#     "gemini-2.5-flash",
#     "gemini-2.0-flash",
#     "gemini-1.5-flash",
#     "gemini-1.5-pro",
# ]
#
# # 데이터를 읽어올 폴더 경로 (프로젝트 루트의 data 폴더를 사용)
# DATA_DIR = Path(__file__).resolve().parent.parent / "data"
# DATA_DIR.mkdir(parents=True, exist_ok=True)
# CACHE_DIR = DATA_DIR / "_processed"
# CACHE_DIR.mkdir(parents=True, exist_ok=True)
# QA_CACHE_FILE = CACHE_DIR / "qa_pairs.json"
#
# # 전체 흐름 요약:
# # - data/ 폴더에 있는 채팅 로그(또는 문서)를 1회 전처리하여 Q&A 페어를 추출하거나
# #   일반 문서 청크로 변환한 뒤 ChromaDB에 색인합니다.
# # - 전처리 결과는 `data/_processed/qa_pairs.json`에 캐시되어 재시작 시 재사용됩니다.
# # - 질문 판별은 '하이브리드' 방식(단순 규칙 + 의미 유사도)을 사용하여 후보를 선별합니다.
# # - 검색 시에는 가능한 한 Q&A 레코드를 우선으로 선택하여 직접적인 A를 반환하고,
# #   그렇지 않으면 문서 청크를 컨텍스트로 사용합니다.
#
#
# # RAG_MODEL_NAME = 'distiluse-base-multilingual-cased-v2' # 임베딩 모델
# RAG_MODEL_NAME = 'paraphrase-multilingual-MiniLM-L12-v2'
# SEMANTIC_CHUNK_MODEL_NAME = "all-MiniLM-L6-v2"
#
# # Q&A 페어링 전용 모델
# # - bi-encoder: E5 계열 비대칭 검색 모델("query:"/"passage:" 프리픽스로 학습됨, 다국어/한국어 지원)
# # - cross-encoder: Q-A 페어 직접 채점용 re-ranker (multilingual MS-MARCO 학습)
# QA_BI_ENCODER_MODEL = "intfloat/multilingual-e5-small"
# QA_CROSS_ENCODER_MODEL = "cross-encoder/mmarco-mMiniLMv2-L12-H384-v1"
#
# CHUNK_SIZE = 500               # 텍스트를 자를 단위 (글자 수)
# OVERLAP = 150                   # 청킹 시 겹치는 문자열 길이
#
# SIMILARITY_THRESHOLD = 0.5    # 검색 결과로 인정할 최소 유사도 점수
# QUESTION_THRESHOLD = 0.56      # 질문 후보로 인정할 최소 유사도 점수
# PAIR_WINDOW = 10                # 질문 뒤에서 답변 후보를 찾을 메시지 수
# QA_PAIR_THRESHOLD = 0.30       # Q&A 페어 채택 최소 점수 (ce*0.7 + bi*0.2 + prox*0.1, 0~1)
# COALESCE_GAP_SECONDS = 60      # 같은 화자 연속 메시지 병합 시 허용 최대 시간 간격(초)
# STRONG_QUESTION_MIN_LEN = 15   # 답변 탐색을 중단시킬 '명백한 새 질문'의 최소 글자 수
#
# ENCODE_BATCH_SIZE = 64         # 임베딩 인코딩 시 배치 크기 (CPU: 32-64, GPU: 64-128)
# CHROMA_DB_PATH = "./chroma_data" # ChromaDB 저장 경로
# # ==========================================
#
# # [전역 변수] 서버 실행 중 메모리에 유지될 변수들
# DB = []                     # 문서 내용과 출처를 담을 리스트
# DB_EMBEDDINGS = None        # Numpy 검색을 위한 벡터 데이터
# rag_model = None            # 임베딩 모델 (텍스트 -> 벡터 변환)
# openai_client = None        # Gemini GenerativeModel 객체
# collection = None           # ChromaDB 컬렉션 객체
# chunk_model = None          # semantic chunking용 문장 임베딩 모델
# qa_bi_encoder = None        # Q&A 페어링용 비대칭 임베딩 모델 (E5 계열)
# qa_cross_encoder = None     # Q&A 페어링용 cross-encoder (re-ranker)
# question_template_embeddings = None
#
# CHAT_LINE_RE = re.compile(
#     r"^(?P<timestamp>\d{4}\.\s*\d{1,2}\.\s*\d{1,2}\.\s*(?:오전|오후)\s*\d{1,2}:\d{2})(?:,\s*(?P<speaker>.*?))?\s*:\s*(?P<content>.*)$"
# )
# SYSTEM_NOTICE_RE = re.compile(r"(님이 들어왔습니다|님이 나갔습니다|메시지가 삭제되었습니다|방장봇)")
# QUESTION_TEMPLATES = [
#     "이건 어떻게 해야 하나요?",
#     "왜 이렇게 되는 건가요?",
#     "어떤 방법이 있나요?",
#     "이 문제는 어떻게 푸나요?",
#     "맞는 방식인가요?",
#     "이렇게 해도 되나요?",
#     "무엇을 먼저 해야 하나요?",
#     "이 경우에는 어떻게 처리하나요?",
# ]
# QUESTION_KEYWORDS = [
#     "?", "요?", "나요?", "죠?","어떻게", "어디", "언제", "누가", "뭐", "어떤",
#     "되나요", "될까요", "가능", "맞나요", "볼까요", "왜"
# ]
#
# # 하이브리드 질문 판별(변경 포인트)
# # - 단순 패턴('?','왜',의문사 등)과 의미 기반 템플릿 유사도를 결합해 질문 점수를 계산합니다.
# # - 이렇게 하면 '?' 없는 암묵적 질문도 일부 포착할 수 있고, 잡음(인사·리액션)은 낮게 평가됩니다.
#
#
# def resolve_gemini_model() -> str:
#     """현재 API 키에서 generateContent를 지원하는 모델을 우선순위대로 찾습니다."""
#     try:
#         models = list(genai.list_models())
#         available = set()
#         # collect both full and short names for flexible matching
#         for model in models:
#             name = getattr(model, "name", "")
#             short = name.split("/")[-1]
#             methods = getattr(model, "supported_generation_methods", [])
#             if "generateContent" in methods:
#                 if name:
#                     available.add(name)
#                 if short:
#                     available.add(short)
#     except Exception as exc:
#         log.warning("Gemini 모델 목록 조회 실패, 기본 후보를 사용합니다: %s", exc)
#         available = set()
#
#     # Try exact match first
#     for candidate in GEMINI_MODEL_FALLBACKS:
#         if candidate in available:
#             return candidate
#
#     # Try substring/contains matches (e.g., fallback 'gemini-1.5' vs 'models/gemini-1.5')
#     for candidate in GEMINI_MODEL_FALLBACKS:
#         for av in available:
#             if candidate in av or av in candidate:
#                 return av
#
#     # If any available model supports generateContent, return one
#     if available:
#         return sorted(available)[0]
#
#     # Fallback to configured list if nothing discovered
#     return GEMINI_MODEL_FALLBACKS[0]
#
#
# def build_source_manifest() -> list[dict]:
#     """data 폴더의 현재 상태를 재처리 기준으로 사용할 수 있게 요약합니다."""
#     files = []
#     allowed_extensions = {".txt", ".md", ".pdf"}
#
#     for file_path in sorted(DATA_DIR.rglob("*")):
#         if not file_path.is_file():
#             continue
#         if CACHE_DIR in file_path.parents:
#             continue
#         if file_path.suffix.lower() not in allowed_extensions:
#             continue
#
#         stat = file_path.stat()
#         files.append({
#             "path": file_path.relative_to(DATA_DIR).as_posix(),
#             "size": stat.st_size,
#             "mtime": int(stat.st_mtime),
#         })
#     return files
#
#
# def normalize_text_for_hash(text: str) -> str:
#     return re.sub(r"\s+", " ", text or "").strip()
#
#
# def make_record_id(source: str, kind: str, text: str, answer: str = "") -> str:
#     base = f"{source}|{kind}|{normalize_text_for_hash(text)}|{normalize_text_for_hash(answer)}"
#     return hashlib.sha1(base.encode("utf-8")).hexdigest()
#
#
# def load_qa_cache() -> Optional[dict]:
#     if not QA_CACHE_FILE.exists():
#         return None
#
#     try:
#         return json.loads(QA_CACHE_FILE.read_text(encoding="utf-8"))
#     except Exception as exc:
#         log.warning("Q&A 캐시 읽기 실패, 재생성합니다: %s", exc)
#         return None
#
#
# def save_qa_cache(payload: dict) -> None:
#     CACHE_DIR.mkdir(parents=True, exist_ok=True)
#     QA_CACHE_FILE.write_text(json.dumps(payload, ensure_ascii=False, indent=2), encoding="utf-8")
#
#
# def init_question_template_embeddings() -> None:
#     global question_template_embeddings
#     question_template_embeddings = normalize(chunk_model.encode(QUESTION_TEMPLATES, batch_size=ENCODE_BATCH_SIZE))
#
#
# def is_system_message(message: dict) -> bool:
#     speaker = (message.get("speaker") or "").strip()
#     content = (message.get("content") or "").strip()
#     if speaker.upper() == "SYSTEM":
#         return True
#     if speaker == "방장봇":
#         return True
#     return bool(SYSTEM_NOTICE_RE.search(content))
#
#
# def parse_kakao_timestamp(timestamp: str) -> Optional[datetime]:
#     """카카오 timestamp 'YYYY. M. D. 오전/오후 H:MM' → datetime."""
#     if not timestamp:
#         return None
#     match = re.match(
#         r"(\d{4})\.\s*(\d{1,2})\.\s*(\d{1,2})\.\s*(오전|오후)\s*(\d{1,2}):(\d{2})",
#         timestamp,
#     )
#     if not match:
#         return None
#     year, month, day, ampm, hour, minute = match.groups()
#     hour = int(hour) % 12
#     if ampm == "오후":
#         hour += 12
#     try:
#         return datetime(int(year), int(month), int(day), hour, int(minute))
#     except ValueError:
#         return None
#
#
# def coalesce_messages(messages: list[dict], max_gap_seconds: int = COALESCE_GAP_SECONDS) -> list[dict]:
#     """시스템 메시지 제거 + 동일 화자의 시간 근접 연속 메시지 병합.
#
#     설계:
#     - 카톡에선 답변/질문이 짧은 간격으로 여러 메시지에 쪼개지는 경우가 많음.
#       → 시간 갭 max_gap_seconds 이내의 같은 화자 발언은 한 메시지로 합쳐
#         cross-encoder가 더 풍부한 컨텍스트로 채점하도록 함.
#     - 방장봇 환영문/입장·퇴장 같은 시스템 메시지는 사전에 제거하여
#       PAIR_WINDOW를 잠식하지 않도록 함.
#     """
#     cleaned = []
#     for msg in messages:
#         if is_system_message(msg):
#             continue
#         if not (msg.get("content") or "").strip():
#             continue
#         cleaned.append(dict(msg))
#
#     if not cleaned:
#         return cleaned
#
#     coalesced = [cleaned[0]]
#     for msg in cleaned[1:]:
#         prev = coalesced[-1]
#         same_speaker = (msg.get("speaker") or "") == (prev.get("speaker") or "")
#         prev_ts = parse_kakao_timestamp(prev.get("timestamp", ""))
#         curr_ts = parse_kakao_timestamp(msg.get("timestamp", ""))
#         within_gap = (
#             prev_ts is not None
#             and curr_ts is not None
#             and 0 <= (curr_ts - prev_ts).total_seconds() <= max_gap_seconds
#         )
#         if same_speaker and within_gap:
#             prev["content"] = f"{prev['content']} {msg['content']}".strip()
#         else:
#             coalesced.append(msg)
#     return coalesced
#
#
# def parse_chat_messages(text: str, source_name: str) -> list[dict]:
#     """카카오톡 내보내기 텍스트를 메시지 단위로 파싱합니다.
#
#     변경점 설명:
#     - 원본 채팅을 'timestamp, speaker : content' 단위로 분해합니다.
#     - multi-line 메시지도 하나의 메시지로 합칩니다.
#     - 시스템 메시지(입장/퇴장/삭제)는 이후 필터링에서 제외됩니다.
#     """
#     messages = []
#     current = None
#
#     for raw_line in text.splitlines():
#         stripped = raw_line.strip()
#         if not stripped or stripped == "메시지가 삭제되었습니다.":
#             continue
#
#         match = CHAT_LINE_RE.match(stripped)
#         if match:
#             if current:
#                 messages.append(current)
#
#             speaker = (match.group("speaker") or "").strip()
#             current = {
#                 "timestamp": match.group("timestamp").strip(),
#                 "speaker": speaker if speaker else "SYSTEM",
#                 "content": (match.group("content") or "").strip(),
#                 "source": source_name,
#             }
#             continue
#
#         if current:
#             current["content"] = f"{current['content']} {stripped}".strip()
#
#     if current:
#         messages.append(current)
#
#     return messages
#
#
# def question_score(text: str) -> float:
#     """규칙 기반 점수와 의미적 유사도(템플릿) 합성으로 질문 확률을 계산합니다.
#
#     변경점 설명:
#     - 물음표 유무에 높은 가중치를 줍니다.
#     - 의문사 키워드 히트 수로 보완 점수를 추가합니다.
#     - 미리 정의한 `QUESTION_TEMPLATES`와의 임베딩 유사도로 의미 기반 점수를 더합니다.
#     - 채팅 특유의 리액션(ㅋㅋ, ㅎㅎ 등)은 점수에서 일부 감산하여 잡음을 줄입니다.
#     """
#     normalized = normalize_text_for_hash(text)
#     if not normalized or len(normalized) < 2:
#         return 0.0
#
#     score = 0.0
#
#     if "?" in normalized:
#         score += 0.65
#
#     keyword_hits = sum(1 for keyword in QUESTION_KEYWORDS if keyword in normalized)
#     score += min(keyword_hits * 0.08, 0.32)
#
#     if normalized.endswith(("요", "나요", "가요", "죠", "까요", "지", "니", "인가요")):
#         score += 0.08
#
#     if question_template_embeddings is not None:
#         vector = normalize(chunk_model.encode([normalized], batch_size=ENCODE_BATCH_SIZE))[0]
#         semantic_sim = float(np.max(np.dot(question_template_embeddings, vector)))
#         if semantic_sim >= 0.48:
#             score += 0.32
#         elif semantic_sim >= 0.38:
#             score += 0.18
#
#     return max(0.0, min(score, 1.0))
#
#
# def is_question_candidate(text: str) -> bool:
#     return question_score(text) >= QUESTION_THRESHOLD
#
#
# def build_records_from_file(file_path: Path) -> list[dict]:
#     text = extract_text(file_path=file_path)
#     if not text.strip():
#         return []
#
#     source_name = file_path.relative_to(DATA_DIR).as_posix()
#     messages = parse_chat_messages(text, source_name)
#     # 시스템 메시지(방장봇 환영 등) 제거 + 같은 화자의 연속 메시지 병합
#     messages = coalesce_messages(messages)
#     qa_records = build_qa_pairs(messages, source_name)
#
#     if qa_records:
#         return qa_records
#
#     return build_doc_records(text, source_name)
#
#
# def build_doc_records(text: str, source_name: str) -> list[dict]:
#     chunks = semantic_chunk(text)
#     if len(chunks) <= 1 or any(len(chunk) > CHUNK_SIZE * 2 for chunk in chunks):
#         chunks = chunk_text(text)
#
#     records = []
#     for index, chunk in enumerate(chunks):
#         normalized = re.sub(r"\s+", " ", chunk).strip()
#         if not normalized:
#             continue
#         records.append({
#             "id": make_record_id(source_name, "doc", f"{index}:{normalized}"),
#             "kind": "doc",
#             "text": normalized,
#             "source": source_name,
#             "chunk_index": index,
#         })
#
#     return records
#
#
# def build_qa_pairs(messages: list[dict], source_name: str) -> list[dict]:
#     """질문 메시지와 이어지는 답변 메시지를 묶어 Q&A 레코드를 만듭니다.
#
#     설계 (개선판):
#     - 질문 후보 뒤 PAIR_WINDOW 메시지에서 답변 후보를 수집합니다.
#     - 답변 후보는 다른 화자, 비시스템 메시지, 질문 후보가 아닌 것만 통과합니다.
#     - 점수는 세 신호의 가중합:
#         1) cross-encoder 관련성(0.7) — Q-A 비대칭 페어를 직접 채점하는 re-ranker
#         2) 비대칭 bi-encoder(E5) 코사인(0.2) — query/passage 프리픽스로 비대칭 검색 학습된 모델
#         3) 시간적 근접성(0.1)
#     - 후보 텍스트는 질문당 한 번만 배치 인코딩 → 인코딩 중복 호출 제거.
#     - 페어 스코어가 QA_PAIR_THRESHOLD 미만이면 폐기 (정확도 우선).
#     """
#     qa_records = []
#
#     for index, message in enumerate(messages):
#         if is_system_message(message):
#             continue
#
#         question_text = (message.get("content") or "").strip()
#         if not is_question_candidate(question_text):
#             continue
#
#         # 1) 윈도우 내 유효 답변 후보 수집
#         # 변경:
#         # - "후보가 질문스러우면 무조건 스킵" 필터 제거 → "그렇죠?" 같은 rhetorical 답변도 cross-encoder가 평가
#         # - 단, 명백한 새 질문(질문 점수 통과 + 길이 STRONG_QUESTION_MIN_LEN 이상)이 등장하면
#         #   현재 질문의 탐색을 break하여 다음 질문의 답변을 가로채지 않도록 함
#         valid_candidates = []
#         search_end = min(index + 1 + PAIR_WINDOW, len(messages))
#         for candidate_index in range(index + 1, search_end):
#             candidate = messages[candidate_index]
#             candidate_text = (candidate.get("content") or "").strip()
#
#             if not candidate_text:
#                 continue
#             if is_system_message(candidate):
#                 continue
#             if (candidate.get("speaker") or "").strip() == (message.get("speaker") or "").strip():
#                 continue
#
#             # 다른 사람이 새 토픽의 질문을 던지면 이후 발언은 그 질문에 대한 응답일 가능성이 높음
#             if is_question_candidate(candidate_text) and len(candidate_text) >= STRONG_QUESTION_MIN_LEN:
#                 break
#
#             valid_candidates.append((candidate_index, candidate, candidate_text))
#
#         if not valid_candidates:
#             continue
#
#         candidate_texts = [text for _, _, text in valid_candidates]
#
#         # 2) 비대칭 bi-encoder 점수 (E5: "query:" / "passage:" 프리픽스로 인코딩)
#         q_vec = normalize(qa_bi_encoder.encode(
#             [f"query: {question_text}"], batch_size=ENCODE_BATCH_SIZE
#         ))[0]
#         a_vecs = normalize(qa_bi_encoder.encode(
#             [f"passage: {text}" for text in candidate_texts],
#             batch_size=ENCODE_BATCH_SIZE,
#         ))
#         bi_scores = a_vecs @ q_vec  # 정규화 후 내적 = 코사인 유사도
#
#         # 3) Cross-encoder 관련성 점수 (Q-A 페어 직접 입력)
#         ce_raw = qa_cross_encoder.predict(
#             [(question_text, text) for text in candidate_texts],
#             batch_size=ENCODE_BATCH_SIZE,
#         )
#         # MS-MARCO 학습 cross-encoder 출력은 logit이라 [0,1] 범위가 아님 → 시그모이드로 정규화
#         ce_scores = 1.0 / (1.0 + np.exp(-np.asarray(ce_raw, dtype=np.float32)))
#
#         # 4) 점수 결합 후 최고 후보 선택
#         best = None
#         for i, (c_idx, candidate, _) in enumerate(valid_candidates):
#             proximity = 1.0 - ((c_idx - index - 1) / max(PAIR_WINDOW, 1))
#             pair_score = (
#                 float(ce_scores[i]) * 0.7
#                 + float(bi_scores[i]) * 0.2
#                 + proximity * 0.1
#             )
#             if best is None or pair_score > best["pair_score"]:
#                 best = {
#                     "candidate": candidate,
#                     "pair_score": pair_score,
#                     "ce_score": float(ce_scores[i]),
#                     "bi_score": float(bi_scores[i]),
#                 }
#
#         if best["pair_score"] < QA_PAIR_THRESHOLD:
#             continue
#
#         answer_message = best["candidate"]
#         qa_records.append({
#             "id": make_record_id(source_name, "qa", question_text, answer_message.get("content", "")),
#             "kind": "qa",
#             "text": question_text,
#             "question": question_text,
#             "answer": answer_message.get("content", "").strip(),
#             "source": source_name,
#             "question_speaker": message.get("speaker", ""),
#             "answer_speaker": answer_message.get("speaker", ""),
#             "question_time": message.get("timestamp", ""),
#             "answer_time": answer_message.get("timestamp", ""),
#             "pair_score": round(best["pair_score"], 4),
#             "ce_score": round(best["ce_score"], 4),
#             "bi_score": round(best["bi_score"], 4),
#         })
#
#     return qa_records
#
#
#
# def add_records_to_collection(records: list[dict]) -> int:
#     """문서/QA 레코드를 Chroma와 메모리 캐시에 동시에 저장합니다."""
#     global DB, DB_EMBEDDINGS
#
#     if not records:
#         return 0
#
#     unique_records = []
#     seen_ids = set()
#     for record in records:
#         record_id = record["id"]
#         if record_id in seen_ids:
#             continue
#         seen_ids.add(record_id)
#         unique_records.append(record)
#     records = unique_records
#
#     texts = [record["text"] for record in records]
#     embeddings = normalize(rag_model.encode(texts, batch_size=ENCODE_BATCH_SIZE))
#
#     collection.upsert(
#         documents=texts,
#         embeddings=embeddings.tolist(),
#         metadatas=[{
#             "source": record.get("source", ""),
#             "kind": record.get("kind", "doc"),
#             "answer": record.get("answer", ""),
#             "question": record.get("question", ""),
#             "question_speaker": record.get("question_speaker", ""),
#             "answer_speaker": record.get("answer_speaker", ""),
#             "question_time": record.get("question_time", ""),
#             "answer_time": record.get("answer_time", ""),
#             "pair_score": record.get("pair_score", 0.0),
#         } for record in records],
#         ids=[record["id"] for record in records],
#     )
#
#     DB.extend(records)
#     if DB_EMBEDDINGS is None or len(DB_EMBEDDINGS) == 0:
#         DB_EMBEDDINGS = embeddings
#     else:
#         DB_EMBEDDINGS = np.vstack([DB_EMBEDDINGS, embeddings])
#
#     return len(records)
#
# # 1. 서버 시작 시 호출: 인덱스 재생성 또는 캐시 로드
# def rebuild_or_load_index(force_rebuild: bool = False) -> None:
#     # 인덱스는 벡터DB 검색을 위한 인덱스
#     """캐시가 유효하면 캐시를 사용하고, 아니면 data 폴더를 재색인합니다.
#
#     설명:
#     - `build_source_manifest()`로 data 폴더의 파일 목록/수정시간을 캡처합니다.
#     - 캐시(`qa_pairs.json`)에 저장된 manifest와 동일하면 재처리를 건너뜁니다.
#     - force_rebuild=True 이면 항상 재색인합니다(예: 업로드 후 호출).
#     - 재색인 시 ChromaDB를 재생성하고 모든 레코드를 업서트합니다.
#     """
#     global DB, DB_EMBEDDINGS, collection
#
#     manifest = build_source_manifest()
#     cache_payload = load_qa_cache()
#     cache_matches = bool(cache_payload and cache_payload.get("manifest") == manifest)
#
#     chroma_path = Path(CHROMA_DB_PATH)
#
#     # NOTE:
#     # Windows에서는 ChromaDB의 sqlite 파일이 계속해서 열려 있을 수 있어서, 디렉토리 제거 시 PermissionError가 발생할 수 있습니다.
#     # 이를 피하기 위해 필요할 때만 연결을 시도하고, 연결 실패 시 재생성하도록 합니다.
#     # 캐시가 일치하면 기존 DB를 열어서 재사용을 시도합니다. 열기에 실패하면 재생성으로 넘어갑니다.
#
#     if not force_rebuild and cache_matches:
#         try:
#             chroma_client = chromadb.PersistentClient(path=CHROMA_DB_PATH)
#             collection = chroma_client.get_or_create_collection("ssafy_docs", metadata={"hnsw:space": "cosine"})
#             if collection.count() > 0:
#                 DB = cache_payload.get("records", [])
#                 DB_EMBEDDINGS = None
#                 log.info("Q&A 인덱스 재사용: 캐시와 ChromaDB가 최신 상태입니다.")
#                 return
#         except Exception as exc:
#             log.warning("ChromaDB 열기 실패(잠금 등). 재생성 시도합니다: %s", exc)
#
#     # If we need to rebuild (force or cache mismatch), remove existing chroma folder
#     if force_rebuild or not cache_matches:
#         if chroma_path.exists():
#             try:
#                 shutil.rmtree(chroma_path)
#             except Exception as exc:
#                 # If deletion fails (locked file), log and continue; we'll attempt to recreate client
#                 log.warning("chroma_data 제거 실패(잠금 혹은 권한): %s", exc)
#         chroma_path.mkdir(parents=True, exist_ok=True)
#         chroma_client = chromadb.PersistentClient(path=CHROMA_DB_PATH)
#         collection = chroma_client.create_collection("ssafy_docs", metadata={"hnsw:space": "cosine"})
#         DB = []
#         DB_EMBEDDINGS = None
#
#         records = []
#         for file_path in sorted(DATA_DIR.rglob("*")):
#             if not file_path.is_file():
#                 continue
#             if CACHE_DIR in file_path.parents:
#                 continue
#             if file_path.suffix.lower() not in {".txt", ".md", ".pdf"}:
#                 continue
#
#             try:
#                 # Q&A 페어 레코드 / 일반 문서 청크 레코드 생성합니다.
#                 file_records = build_records_from_file(file_path)
#                 if not file_records:
#                     log.warning("[스킵] '%s' - 색인할 내용이 없습니다.", file_path.name)
#                     continue
#
#                 records.extend(file_records)
#                 log.info("[파일 로드] '%s' → %d개 레코드 생성", file_path.name, len(file_records))
#             except Exception as exc:
#                 log.error("[로드 실패] '%s': %s", file_path.name, exc)
#
#         add_records_to_collection(records)
#         save_qa_cache({"manifest": manifest, "records": records})
#         log.info("새 Q&A 캐시 생성 완료: %d개 레코드", len(records))
#         return
#
#     if cache_payload and cache_payload.get("records"):
#         records = cache_payload["records"]
#         DB = records
#         DB_EMBEDDINGS = None
#         if collection.count() == 0:
#             log.info("ChromaDB가 비어 있어 캐시에서 복원합니다.")
#             add_records_to_collection(records)
#         return
#
#     DB = []
#     DB_EMBEDDINGS = None
#
#
# def fetch_candidates(query_text: str, n_results: int = 5) -> list[dict]:
#     # query -> 벡터 -> Chroma 검색 -> 메타데이터를 포함한 후보 목록 반환
#     if collection is None:
#         return []
#
#     query_vector = normalize(rag_model.encode([query_text]))
#     results = collection.query(query_embeddings=query_vector.tolist(), n_results=max(n_results * 3, 10))
#     docs = results.get("documents", [[]])[0]
#     metas = results.get("metadatas", [[]])[0]
#     dists = results.get("distances", [[]])[0]
#
#     candidates = []
#     for doc, meta, dist in zip(docs, metas, dists):
#         similarity = 1.0 - float(dist)
#         candidates.append({
#             "similarity": similarity,
#             "kind": meta.get("kind", "doc"),
#             "source": meta.get("source"),
#             "text": doc,
#             "question": meta.get("question") or doc,
#             "answer": meta.get("answer") or "",
#             "question_speaker": meta.get("question_speaker") or "",
#             "answer_speaker": meta.get("answer_speaker") or "",
#             "question_time": meta.get("question_time") or "",
#             "answer_time": meta.get("answer_time") or "",
#             "pair_score": float(meta.get("pair_score") or 0.0),
#         })
#
#     candidates.sort(key=lambda item: item["similarity"], reverse=True)
#     return candidates
#
#
# def pick_relevant_candidates(candidates: list[dict], n_results: int) -> list[dict]:
#     # 후보 중 Q&A(kind=='qa') 레코드를 우선 선택합니다.
#     # 이유: 이미 사람-사람 매칭으로 추출된 답변(A)이 있으면 사용자에게 직접 보여주는 것이
#     # 문서 청크보다 더 정확한 응답을 줄 가능성이 높습니다.
#     qa_hits = [candidate for candidate in candidates if candidate["kind"] == "qa" and candidate["similarity"] >= SIMILARITY_THRESHOLD]
#     if qa_hits:
#         return qa_hits[:n_results]
#
#     doc_hits = [candidate for candidate in candidates if candidate["similarity"] >= SIMILARITY_THRESHOLD]
#     if doc_hits:
#         return doc_hits[:n_results]
#
#     return candidates[:n_results]
#
#
# def format_context_block(candidate: dict) -> str:
#     if candidate["kind"] == "qa":
#         return (
#             f"[질문 출처: {candidate['source']} | 유사도: {candidate['similarity']:.2f}]\n"
#             f"Q. {candidate['question']}\n"
#             f"A. {candidate['answer']}"
#         )
#
#     return f"[문서 출처: {candidate['source']} | 유사도: {candidate['similarity']:.2f}]\n{candidate['text']}"
#
#
# def answer_from_candidate(candidate: dict) -> str:
#     if candidate["kind"] == "qa" and candidate.get("answer"):
#         return candidate["answer"]
#     return candidate["text"]
#
# # ==========================================
# # [헬퍼 함수] 중복 로직을 재사용하기 위한 함수들
# # ==========================================
# def extract_text(file_path=None, content=None, file_ext=None):
#     """파일에서 텍스트를 추출합니다. (PDF 또는 텍스트 파일)"""
#
#     def read_pdf(reader: pypdf.PdfReader) -> str:
#         # ✅ extract_text()가 None을 반환하는 PDF가 종종 있음 -> 안전 처리
#         texts = []
#         for p in reader.pages:
#             texts.append(p.extract_text() or "")
#         return "\n".join(texts)
#
#     if file_path:
#         ext = file_path.suffix.lower()
#         if ext == ".pdf":
#             return read_pdf(pypdf.PdfReader(file_path))
#         return file_path.read_text(encoding="utf-8", errors="ignore")
#
#     if content is not None and file_ext:
#         if file_ext == ".pdf":
#             return read_pdf(pypdf.PdfReader(io.BytesIO(content)))
#         return content.decode("utf-8", errors="ignore")
#
#     return ""
#
# def chunk_text(text, size=CHUNK_SIZE, overlap=OVERLAP):
#     """텍스트를 지정된 크기로 분할하며 겹치는 부분을 포함합니다."""
#     if overlap >= size:
#         raise ValueError("Overlap must be less than chunk size")
#     chunks = []
#     start = 0
#     while start < len(text):
#         end = start + size
#         chunks.append(text[start:end])
#         start += size - overlap
#     return chunks
#
#
# # 2. 문장을 쪼개서 청크 생성
# def semantic_chunk(text, threshold=0.7):
#     """문장 간 임베딩 유사도로 의미 단위 청크를 생성합니다."""
#     if not text or not text.strip():
#         return []
#
#     # 마침표 기준으로 1차 분리 후 빈 문장 제거
#     raw_sentences = [s.strip() for s in text.split(".") if s.strip()]
#     if len(raw_sentences) <= 1:
#         return [text.strip()]
#
#     embeddings = normalize(chunk_model.encode(raw_sentences, batch_size=ENCODE_BATCH_SIZE))
#
#     chunks = []
#     current_chunk = [raw_sentences[0]]
#
#     for i in range(1, len(raw_sentences)):
#         sim = float(np.dot(embeddings[i - 1], embeddings[i]))
#
#         if sim > threshold:
#             current_chunk.append(raw_sentences[i])
#         else:
#             chunks.append(". ".join(current_chunk).strip() + ".")
#             current_chunk = [raw_sentences[i]]
#
#     chunks.append(". ".join(current_chunk).strip() + ".")
#     return [c for c in chunks if c.strip()]
#
# def normalize(vecs):
#     """
#     L2 정규화 (1D/2D 모두 지원)
#     - vecs: (d,) 또는 (n, d)
#     """
#     arr = np.asarray(vecs, dtype=np.float32)
#
#     # 1D 벡터면 (1, d)로 바꿔서 처리
#     if arr.ndim == 1:
#         denom = np.linalg.norm(arr) + 1e-12
#         return arr / denom
#
#     # 2D 배치면 행 단위로 정규화
#     denom = np.linalg.norm(arr, axis=1, keepdims=True) + 1e-12
#     return arr / denom
#
# # 3. 각 청크를 임베딩 벡터로 바꾸고, 메모리DB와 벡터DB에 저장
# def add_to_db(chunks, source):
#     """청크들을 DB와 ChromaDB에 추가합니다."""
#     global DB, DB_EMBEDDINGS
#     start_id = len(DB)
#     new_items = [{"id": str(start_id + i), "text": c, "source": source} for i, c in enumerate(chunks)]
#     DB.extend(new_items)
#
#     log.info(f"[임베딩] '{source}' → {len(chunks)}개 청크 벡터화 시작 (ID {start_id}~{start_id+len(chunks)-1})")
#
#     # 검색 기능을 위한 임베딩 백터 생성
#     new_embeddings = rag_model.encode([item["text"] for item in new_items], batch_size=ENCODE_BATCH_SIZE)
#     new_embeddings = normalize(new_embeddings)
#
#     if DB_EMBEDDINGS is None or len(DB_EMBEDDINGS) == 0:
#         DB_EMBEDDINGS = new_embeddings
#     else:
#         DB_EMBEDDINGS = np.vstack([DB_EMBEDDINGS, new_embeddings])
#
#     # chromaDB에 임베딩 벡터 저장
#     collection.add(
#         documents=[item["text"] for item in new_items],
#         embeddings=new_embeddings.tolist(),
#         metadatas=[{"source": item["source"]} for item in new_items],
#         ids=[item["id"] for item in new_items]
#     )
#
#     log.info(f"[임베딩 완료] '{source}' → ChromaDB 저장 완료 / 전체 DB: {len(DB)}개 청크")
#     return len(new_items)
#
#
# def reset_chroma_db():
#     """애플리케이션 시작 시 Chroma 저장소와 메모리 캐시를 초기화합니다."""
#     global DB, DB_EMBEDDINGS
#
#     DB = []
#     DB_EMBEDDINGS = None
#
#     chroma_path = Path(CHROMA_DB_PATH)
#     if chroma_path.exists():
#         shutil.rmtree(chroma_path)
#     chroma_path.mkdir(parents=True, exist_ok=True)
#
#
# # ==========================================
# # [서버 수명주기] 시작 시 1회 실행되는 초기화 로직
# # ==========================================
# @asynccontextmanager
# async def lifespan(app: FastAPI):
#     global DB, DB_EMBEDDINGS, rag_model, openai_client, collection, chunk_model
#     global qa_bi_encoder, qa_cross_encoder
#
#     # 1. 각종 클라이언트 및 모델 로딩
#     log.info("1. AI 모델 및 클라이언트 초기화 중...")
#     if not GEMINI_API_KEY:
#         log.warning("GEMINI_API_KEY가 설정되지 않았습니다. Gemini 호출은 실패합니다.")
#     genai.configure(api_key=GEMINI_API_KEY)
#     resolved_model = resolve_gemini_model()
#     log.info("Gemini 모델 선택: %s", resolved_model)
#     openai_client = genai.GenerativeModel(resolved_model)
#     rag_model = SentenceTransformer(RAG_MODEL_NAME)
#     chunk_model = SentenceTransformer(SEMANTIC_CHUNK_MODEL_NAME)
#     log.info("Q&A 페어링 모델 로딩: bi=%s, cross=%s", QA_BI_ENCODER_MODEL, QA_CROSS_ENCODER_MODEL)
#     qa_bi_encoder = SentenceTransformer(QA_BI_ENCODER_MODEL)
#     qa_cross_encoder = CrossEncoder(QA_CROSS_ENCODER_MODEL)
#
#     init_question_template_embeddings()
#     if RAG_SKIP_INDEX_ON_STARTUP:
#         log.info("RAG_SKIP_INDEX_ON_STARTUP=true: skip index loading/rebuild.")
#     else:
#         rebuild_or_load_index(force_rebuild=False)
#
#     log.info(f"2. 인덱스 준비 완료! (총 {len(DB)}개 레코드)")
#     log.info("준비 완료! 서버가 시작되었습니다.")
#     yield # 서버 가동
#     print("서버가 종료됩니다.")
#
#
# app = FastAPI(lifespan=lifespan)
#
# # TODO: 01. CORS 설정 (모든 요청 허용) - 실행되는 포트 확인 필요
#
# app.add_middleware(
#     CORSMiddleware,
#     # Allow local development origins and browser preflight requests.
#     # Use '*' during development; tighten in production.
#     allow_origins=["*"],
#     allow_credentials=True,
#     allow_methods=["*"],
#     allow_headers=["*"]
# )
#
#
# # ==========================================
# # [API 0] CORS 확인
# # ==========================================
#
# # JSON용 모델
# class JsonReq(BaseModel):
#     message: str
#
# # 1. Simple Request - form 파라미터
# @app.post("/simpleparam")
# def simple_param(message: str = Form(...)):
#     print("simple_param 동작: " + message)
#     return {
#         "type": "simple_request",
#         "message": f"받은 메시지: {message}",
#         "preflight": "불필요 (application/x-www-form-urlencoded)"
#     }
#
# # 2. Preflight 필요 - JSON
# @app.post("/simplejson")
# def simple_json(req: JsonReq):
#     print("simple_json 동작: " + req.message)
#     return {
#         "type": "preflight_request",
#         "message": f"받은 메시지: {req.message}",
#         "preflight": "필요 (application/json)"
#     }
#
# # 요청 데이터 구조 정의
# class ChatReq(BaseModel): message: str
#
# # ==========================================
# # [API 1] 일반 채팅 (GPT 그대로 사용)
# # ==========================================
# @app.post("/chat")
# def chat(req: ChatReq):
#     try:
#         res = openai_client.generate_content(req.message)
#         return {"answer": getattr(res, "text", "") or ""}
#     except Exception as exc:
#         log.exception("Gemini chat 호출 실패: %s", exc)
#         return {
#             "answer": f"Gemini API 호출에 실패했습니다: {exc}"
#         }
#
#
# # ==========================================
# # [API 2] 파일 업로드 (동적 문서 추가)
# # ==========================================
# @app.post("/upload")
# async def upload_file(request: Request, file: UploadFile = File(...)):
#     # 허용된 파일 확장자 검사
#     allowed_extensions = {".txt", ".md", ".pdf"}
#     file_ext = Path(file.filename).suffix.lower()
#
#     if file_ext not in allowed_extensions:
#         return {
#             "success": False,
#             "message": f"지원하지 않는 파일 형식입니다. ({', '.join(allowed_extensions)} 만 허용)"
#         }
#
#     try:
#         content = await file.read()
#         # 파일을 data 폴더에도 저장 (서버 재시작 시에도 유지)
#         save_path = DATA_DIR / file.filename
#         with open(save_path, "wb") as f:
#             f.write(content)
#
#         text = extract_text(file_path=save_path)
#         if not text.strip():
#            return {"success": False, "message": "파일에 내용이 없습니다."}
#
#         log.info(f"[업로드] '{file.filename}' ({len(content):,} bytes, {len(text):,}자 추출)")
#         rebuild_or_load_index(force_rebuild=True)
#
#         # Referer 헤더가 있으면 원래 페이지로 리다이렉트
#         referer = request.headers.get("referer")
#         x_requested_with = request.headers.get("X-Requested-With")
#         if x_requested_with == "XMLHttpRequest":
#             return {
#                 "success": True,
#                 "message": f"'{file.filename}' 업로드 완료! 인덱스를 다시 생성했습니다.",
#                 "chunks_added": None
#         }
#         else :
#             return RedirectResponse(url=referer, status_code=303)
#
#     except Exception as e:
#         return {"success": False, "message": f"파일 처리 중 오류 발생: {str(e)}"}
#
#
#
# # ==========================================
# # [API 3] 단순 검색 (Numpy cosine similarity)
# # - debug/top_k 옵션은 교육용 디버깅에 매우 유용(검색 후보를 눈으로 확인 가능)
# # ==========================================
# @app.post("/search")
# def search(
#     req: ChatReq,
#     top_k: int = Query(5, ge=1, le=20),
#     debug: bool = Query(True)
# ):
#     if collection is None:
#         return {"answer": "DB가 비어있습니다. data 폴더에 문서를 넣거나 upload 하세요.", "score": None, "source": None}
#
#     candidates = fetch_candidates(req.message, top_k)
#     if not candidates:
#         return {"answer": "DB가 비어있습니다. data 폴더에 문서를 넣거나 upload 하세요.", "score": None, "source": None}
#
#     ranked = candidates[:top_k]
#
#     log.info(f"[검색] 쿼리: '{req.message[:50]}{'...' if len(req.message)>50 else ''}' | top_k={top_k}")
#     log.info("─" * 50)
#     for rank, candidate in enumerate(ranked, start=1):
#         passed = "O" if candidate['similarity'] >= SIMILARITY_THRESHOLD else "X"
#         preview = candidate['answer'] if candidate['kind'] == 'qa' and candidate.get('answer') else candidate['text']
#         log.info(f"  [{rank}위] 유사도: {candidate['similarity']:.4f} (임계값 {passed}) | 출처: {candidate['source']}")
#         log.info(f"       내용: {preview[:80]}{'...' if len(preview)>80 else ''}")
#     log.info("─" * 50)
#
#     best = ranked[0]
#     is_valid = best["similarity"] >= SIMILARITY_THRESHOLD
#     log.info(f"[검색 결과] 최고 유사도: {best['similarity']:.4f} → {'채택' if is_valid else '임계값 미달 (관련 문서 없음)'}")
#
#     return {
#         "answer": answer_from_candidate(best) if is_valid else "관련된 내용을 찾을 수 없습니다.",
#         "score": best["similarity"],
#         "source": best["source"] if is_valid else None,
#         "candidates": [
#             {
#                 "rank": rank + 1,
#                 "score": round(candidate["similarity"], 4),
#                 "kind": candidate["kind"],
#                 "source": candidate["source"],
#                 "question": candidate["question"],
#                 "answer": candidate["answer"],
#             }
#             for rank, candidate in enumerate(ranked)
#         ] if debug else None
#     }
#
#
# # ==========================================
# # [API 4] 통합 채팅 (RAG: 검색 + 생성)
# # - n_results=1 → 3으로 상향 (한 청크가 빗나가도 안전)
# # - threshold 통과한 청크만 컨텍스트에 포함
# # ==========================================
# @app.post("/integrated-chat")
# def integrated_chat(
#     req: Optional[ChatReq] = Body(None),
#     message: Optional[str] = Query(None),
#     n_results: int = Query(3, ge=1, le=8),
#     debug: bool = Query(False)
# ):
#     query_text = (req.message if req else message) or ""
#     if not query_text.strip():
#         return {
#             "answer": "message is required.",
#             "source": None,
#         }
#
#     candidates = fetch_candidates(query_text, n_results)
#     picked = pick_relevant_candidates(candidates, n_results)
#
#     log.info(f"[RAG 검색] 쿼리: '{query_text[:50]}{'...' if len(query_text)>50 else ''}' | n_results={n_results}")
#     log.info("─" * 50)
#     for candidate in candidates[:n_results]:
#         passed = "O" if candidate["similarity"] >= SIMILARITY_THRESHOLD else "X"
#         preview = candidate["answer"] if candidate["kind"] == "qa" and candidate.get("answer") else candidate["text"]
#         log.info(f"  유사도: {candidate['similarity']:.4f} (임계값 {passed}) | 출처: {candidate.get('source')}")
#         log.info(f"  내용: {preview[:80]}{'...' if len(preview)>80 else ''}")
#     log.info("─" * 50)
#
#     best = picked[0] if picked else (candidates[0] if candidates else None)
#     if best is None:
#         return {
#             "answer": "관련된 내용을 찾을 수 없습니다.",
#             "source": None,
#         }
#
#     if best["kind"] == "qa" and best["similarity"] >= 0.72 and best.get("answer"):
#         answer_text = best["answer"]
#         payload = {"answer": answer_text, "source": best["source"]}
#         if debug:
#             payload["candidates"] = [
#                 {"source": c["source"], "kind": c["kind"], "similarity": round(c["similarity"], 4)}
#                 for c in candidates
#             ]
#             payload["picked"] = [
#                 {"source": p["source"], "kind": p["kind"], "similarity": round(p["similarity"], 4)}
#                 for p in picked
#             ]
#         return payload
#
#     if picked:
#         context = "\n\n".join([format_context_block(p) for p in picked[:n_results]])
#         source_tag = ", ".join(sorted({p["source"] for p in picked}))
#     else:
#         context = "(검색결과 없음)"
#         source_tag = "ChatGPT 일반 지식"
#
#     prompt = f"""
# 당신은 사용자의 질문과 유사한 질문을 검색해서 답변을 해주는 Q&A 챗봇입니다.
# 아래의 [참고 문서] 내용을 바탕으로 사용자의 질문에 답변하세요.
# 문서에 없는 내용은 지어내지 말고, 일반 지식으로 답변하되
# 문서에 없다는 점을 언급해주세요.
#
# [참고문서]
# {context}
#
# [사용자 질문]
# {query_text}
# """.strip()
#
#     try:
#         res = openai_client.generate_content(prompt)
#     except Exception as exc:
#         log.exception("Gemini integrated-chat 호출 실패: %s", exc)
#         return {
#             "answer": f"Gemini API 호출에 실패했습니다: {exc}",
#             "source": None
#         }
#
#     log.info(f"[RAG 결과] 채택된 레코드: {len(picked)}개 | 출처: {source_tag}")
#     answer_text = getattr(res, "text", "") or ""
#     log.info(f"[GPT 응답] {answer_text[:100]}{'...' if len(answer_text)>100 else ''}")
#
#     payload = {"answer": answer_text, "source": source_tag}
#     if debug:
#         payload["candidates"] = [{"source": c["source"], "kind": c["kind"], "similarity": round(c["similarity"], 4)} for c in candidates]
#         payload["picked"] = [{"source": p["source"], "kind": p["kind"], "similarity": round(p["similarity"], 4)} for p in picked]
#     return payload
#
#
# if __name__ == "__main__":
#     import uvicorn
#     # 0.0.0.0은 외부 접속을 허용한다는 의미입니다.
#     uvicorn.run(app, host="0.0.0.0", port=8000)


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