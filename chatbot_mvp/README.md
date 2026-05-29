# GEMINI-API

## 개요

 - `/data` 하위 문서 VectorDB 변환 -> Google Gemini RAG

- 적절한 내용이 없을 경우 DuckDuckGo 웹 서치로 Fallback

## API 엔드포인트

FastAPI 사용

### 1. `/chat` (Direct Gemini Chat) ~~현재는 사용하지 않음~~

### 2. `/integrated-chat` (RAG + Web Search Chat)

RAG, 웹서치 Fallback

- **Method**: `POST`
- **Query Parameters**:
  - `message` (string, optional): 사용자 질문
  - `n_results` (int, optional, default: 3): 검색된 문서 중 답변 생성에 사용할 상위 문서 개수 ~~현재 10으로 올려둠~~

### Example
**0. 서버 시작**
```bash
cd \SsafyBot\chatbot_mvp\servers
python -m venv ssafybot
.\ssafybot\Scripts\activate
pip install torch # make sure the torch supports GPU
pip install -r requirements.txt
# plain run
python main.py
# for usiung arguments, example 
python main.py --GEMINI_API_KEY your_key --SERPER_API_KEY your_key
```
RAG 및 Q&A 관련
* SIMILARITY_THRESHOLD - 답변으로 사용할 수 있는 최소 유사도 임계값 (기본 0.5)
* QUESTION_THRESHOLD - 특정 메세지가 질문인지 판단 (기본 0.56)
* PAIR_WINDOW - 문맥 파악을 위한 최신 채팅 개수 (기본 10)
* QA_PAIR_THRESHOLD - 질문-답변 페어 유사도 임계값(기본 0.30)

파싱 및 청킹 설정
* CHUNK_SIZE - 청크 한 조각 크기 (기본 500)
* OVERLAP - 문맥 보존을 위해 앞뒤 조각 간 겹치는 글자 수 (기본 150)
* ENCODE_BATCH - 배치 사이즈 (기본 1024)

AI모델 설정
* RAG_MODEL_NAME - RAG 모델 이름 (paraphrase-multilingual-MiniLM-L12-v2)
* SEMANTIC_CHUNK_MODEL - (not 글자) 문장 간 유사도 계산 모델 (all-MiniLM-L6-v2)
* QA_BI_ENCODER_MODEL - Q&A 초기 연관성 계산 모델 (intfloat/multilingual-e5-small)
* QA_CROSS_ENCODER_MODEL - Q&A 정밀도 계산 모델 (cross-encoder/mmarco-mMiniLMv2-L12-H384-v1)

서버 및 API 관련
* GMS_KEY - SSAFY GMS Gemini API key
* GEMINI_API_KEY - optional fallback when GMS_KEY is not set
* GEMINI_API_BASE_URL (https://gms.ssafy.io/gmsapi/generativelanguage.googleapis.com/v1beta)
* GEMINI_MODEL (gemini-2.5-flash-lite)
* RAG_SKIP_INDEX_ON_STARTUP - vectorDB 없데이트 없이 바로 서버 시작 (store true)
* GOOGLE_API_KEY : 3단계 검색 시 사용
* ~~GOOGLE_CSE_ID  : 3단계 검색 시 사용~~
* SERPER_API_KEY : 3단계 검색 시 사용

### Example

**1. 간단한 질문**
```bash
"http://localhost:8080/ask?question=전공자%20이번에%20난이도%20어땠나요"
```

**2. 대화 기록(History) 사용**
- history session에 저장, clear시 새 채팅 시작
```bash
"http://localhost:8080/clear"
```

## RAG 및 Fallback

1.  **VectorDB 검색**: `/data` 내용 기반으로 구축된 VectorDB에서 사용자 질문과 관련성 높은 문서 검색

2.  **관련성 판단**: 검색된 문서 중 관련성이 가장 높은 문서의 유사도 점수가 `WEB_SEARCH_THRESHOLD` (현재 `0.65`) 이상일 경우에만 내부 문서 사용

3.  **RAG 답변 생성**: 2번이 참이면 검색된 문서들을 컨텍스트로 Gemini 모델 호출

4.  **웹 검색 Fallback**: 2번이 거짓이면 DuckDuckGo 웹 검색 수행

5.  **최종 Fallback**: 내부 문서 검색과 웹 검색 모두 실패할 경우, 질문을 Gemini에 직접 전달하여 일반적인 지식 기반 답변 생성
