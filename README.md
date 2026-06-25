

# 📌 Ask SSAFY Anything

> **SSAFY 지원자와 지원 예정자를 위한 AI 챗봇**

공식 자료와 실제 지원자들의 경험을 기반으로, SSAFY 준비 과정에서 필요한 정보를 빠르게 제공하는 **RAG 기반 AI 챗봇 서비스**입니다.

<video controls src="docs/Ask SSAFY Anything!.mp4" title="simulation"></video>

---

# 📖 프로젝트 개요

## 프로젝트 소개

SSAFY 지원을 준비하는 과정에서 전형 정보, 캠퍼스 생활, 시험 준비 방법 등 다양한 정보를 빠르게 찾기 어렵다는 문제를 해결하기 위해 기획했습니다.

공식적으로 공개된 SSAFY 관련 자료와 지원자 커뮤니티에서 반복적으로 등장하는 질문 데이터를 기반으로 RAG 구조를 구성했으며, 사용자가 궁금한 내용을 질문하면 AI가 관련 정보를 검색하고 답변을 제공합니다.

이를 통해 사용자는 흩어져 있는 정보를 직접 찾아다니지 않고, 챗봇을 통해 필요한 정보를 빠르게 확인할 수 있습니다.

---

## 프로젝트 기간

**2026.05.15 ~ 2026.06.26 (6주)**

---

## 팀 구성

| 이름  | 담당             | 역할 |
| --- | -------------- | -- |
| 박소영 | DB, Frontend   | 팀장 |
| 곽지영 | Backend, Infra | 팀원 |
| 김선유 | AI, 문서         | 팀원 |

---

# ✨ 주요 기능

### 1. 이메일 및 카카오 소셜 로그인

![alt text](docs/gif/feat1.gif)


### 2. 사용자 가이드 제공

![alt text](docs/gif/feat2.gif)

### 3. AI 챗봇 질의응답

3-1. SSAFY 관련 질문

![alt text](docs/gif/feat3-1.gif)


3-2. SSAFY와 **관련 없는 질문**

![alt text](docs/gif/feat3-2.gif)


### 4. 답변 피드백 수집

![alt text](docs/gif/feat4.gif)


### 5. 다크모드 지원

![alt text](docs/gif/feat5.gif)


### 6. 채팅 세션 저장 및 조회

![alt text](docs/gif/feat6.gif)


### 7. 사용자 건의사항 제출

![alt text](docs/gif/feat7.gif)


### 8. 회원 탈퇴

![alt text](docs/gif/feat8.gif)


▶ [전체 시연 영상 보기](docs/demo.mp4)


---

# 🛠 기술 스택

| 분류                | 기술                                              |
| ----------------- | ----------------------------------------------- |
| **Frontend**      | Vue 3, Vite, Pinia, HTML/CSS                    |
| **Backend**       | Spring Boot, Java 21, MyBatis, JWT, Kakao OAuth |
| **Database**      | MySQL, AWS RDS                                  |
| **AI / RAG**      | FastAPI, Gemini API, ChromaDB                   |
| **Infra**         | AWS EC2, Docker Compose                         |
| **Web Server**    | Nginx Reverse Proxy                             |
| **CI/CD**         | GitLab CI/CD, GitLab Runner                     |
| **Collaboration** | GitLab, Jira, Notion                            |

---

# 🏗 시스템 아키텍처

**Server URL**

```
https://askssafy.cloud
```

> Architecture Diagram

<p align="center">
  <img src="docs/architecture-diagram.png" width="600">
</p>

> Sequence Diagram

<p align="center">
  <img src="docs/sequence-diagram.png" width="1000">
</p>

### 동작 과정

1. 사용자가 `askssafy.cloud`로 접속합니다.
2. Nginx Reverse Proxy가 요청을 Spring Boot 서버로 전달합니다.
3. Spring Boot는 인증, 회원 관리, 채팅 세션, 피드백 등의 기능을 처리합니다.
4. AI 답변이 필요한 경우 FastAPI 기반 RAG 서버를 호출합니다.
5. ChromaDB에서 관련 문서를 검색한 뒤 Gemini API를 이용해 최종 답변을 생성합니다.
6. 데이터는 AWS RDS(MySQL)에 저장됩니다.

### 배포

* GitLab Runner 기반 CI/CD
* `master` 브랜치 반영 시 자동 배포
* Docker Compose를 이용한 컨테이너 재빌드 및 재기동

---

# 📅 개발 일정

| 일정            | 내용              |
| ------------- | --------------- |
| 05/15 ~ 05/30 | MVP 개발          |
| 05/31 ~ 06/05 | 배포 인프라 구축       |
| 06/20 ~ 06/22 | MVP 배포 및 피드백 수집 |
| 06/22 ~ 06/26 | 피드백 기반 기능 개선    |

---

# 💡 기대 효과

## Why?

* SSAFY 관련 실질적인 정보를 한곳에서 확인할 수 있습니다.
* 코딩테스트, 면접, 에세이 등 합격 노하우를 빠르게 찾을 수 있습니다.
* 웹 검색에 소요되는 시간을 줄일 수 있습니다.
* 오픈채팅방에서 반복되는 질문을 효율적으로 해결할 수 있습니다.
* 정보 탐색 시간을 줄여 준비에 더욱 집중할 수 있습니다.

---

## 아이디어 구체화

| 구분        | 내용                                                 |
| --------- | -------------------------------------------------- |
| **대상**    | SSAFY 지원 준비자                                       |
| **제공 기능** | 웹 검색 정보, 오픈채팅 Q&A, 공식 자료 기반 AI 답변                  |
| **구현 방식** | RAG 기반 AI 챗봇                                       |
| **필요성**   | 정보 탐색 시간을 줄이고 실질적인 준비에 집중할 수 있도록 지원                |
| **차별점**   | 다양한 정보원을 통합한 답변 제공, 사용자 피드백 및 로그 분석을 통한 지속적인 품질 개선 |
