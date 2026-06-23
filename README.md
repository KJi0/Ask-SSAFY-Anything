# SSAFY_Final_Gwangju_02_곽지영_김선유_박소영



## 1. 프로젝트 개요

### 1-1. 프로젝트명
- **SSAFYBot** _(추후 변경 예정)_
- SSAFY 지원(예정)자들 대상

### 1-2. 프로젝트 소개
- 왜 이 주제를 선택했는지
- 기존 서비스의 불편한 점
- 해결하고 싶은 문제

### 1-3. 프로젝트 기간
- `26.05.15 ~ 26.06.26` (6주)

### 1-4. 팀 구성

| 이름 | 담당 | 역할 |
|------|------|------|
| 박소영 | DB, 프런트 | 팀장 |
| 곽지영 | 백엔드, git | 팀원 |
| 김선유 | AI, 문서 | 팀원 |

---

## 2. 주요 기능

- 이메일 회원가입
- 로그인
- 소셜(카카오) 로그인
- 내 정보 조회
- 내 정보 수정
- 회원 탈퇴
- 질문답변
- 피드백

---

## 3. 기술 스택

| 분류 | 기술 |
|------|------|
| **Frontend** | Vue 3, Vite, Pinia (CSS 재사용) |
| **Backend** | Spring Boot, Java, MyBatis, JWT + Kakao OAuth |
| **Database** | MySQL |
| **Infra** | AWS EC2, Docker |
| **Web Server** | Nginx Reverse Proxy
| **AI** | Gemini API, Chroma DB |
| **협업 도구** | GitLab / GitHub, Notion, Jira |

---

## 4. 구조 및 설계

* **Server URL:** `https://askssafy.cloud`
* 추후 인프라 아키텍처 다이어그램 삽입

```text
사용자 브라우저
   |
   | HTTPS
   v
Gabia Domain (askssafy.cloud)
   |
   v
AWS EC2
   |
   v
Nginx Reverse Proxy (:80 / :443)
   |
   v
Spring Boot App Container (:8080)
   |
   |---------------------> Amazon RDS MySQL
   |
   | Docker Internal Network
   v
FastAPI RAG Container (:8000)
   |
   |---------------------> ChromaDB Vector Store
   |---------------------> Gemini API
```

---

## 5. 개발 일정

| 일정 | 내용 | 비고 |
|------|------|------|
| 26/05/15 ~ 22 | MVP 개발 | 유저 로그인, CRUD, 챗봇 |
| 26/05/26 ~ 27 | MVP 배포 인프라 구축 | Server, Domain |
| 26/05/28 ~ 06/01 | MVP 배포 및 피드백 수집 | |
| 26/06/01 ~ | 피드백 기반 회의 후 일정 재수립 | |
<img width="741" height="1146" alt="Image" src="https://github.com/user-attachments/assets/171d21b1-7b9c-438f-922e-eb0351049a4c" />

---

## 6. 기대효과

6-1.  5Why?

- Why 1: 싸피 정보는 대외비가 많고, 사무국에 문의해도 형식적인 정보만 얻을 수 있다.
- Why 2: 코테나 면접 준비 방법 노하우, 에세이 작성 요령같은 팁들을 얻고 싶다.
- Why 3: 웹사이트나 블로그 서칭하면 나오긴 하는데… 당장 시험 목전에 두고 하나하나 찾기 어렵다
- Why 4: 오픈카톡방의 정보는 내가 입장한 시점 이후에만 볼 수 있다, 그래서 같은 질문이 채팅방 내에서 반복됨
- Why 5:

6-2. 아이디어 구체화

| 누구를 위한? | 싸피 지원준비자 |
| --- | --- |
| 무엇을? | 웹검색 정보, 오픈톡방 Q&A, 공식사이트 정보 등을 활용한 LLM 답변  |
| 어떻게? | RAG기반 챗봇 |
| 왜 필요한가? | 편리함, 실제 교육수료생들의 꿀팁과 노하우를 빠르게 찾을 수 있음 |
| 차별점? | 기존에 없던 프로덕트, 빠른 정보 획득 / 피드백, 로그 분석을 통한 지속적인 정확도 개선 |