# SsafyBot MVP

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

#### Example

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