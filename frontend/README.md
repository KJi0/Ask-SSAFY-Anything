# SSAFYBot Frontend (Vue 3)

기존 바닐라 JS 프론트엔드(`index.html` + `script_v3.js`)를 **Vue 3 + Vite**로 이전한 것입니다.
디자인은 기존 `style.css`를 그대로 재사용하며, 백엔드 API/카카오 로그인 흐름은 동일합니다.

## 스택

- Vue 3 (Composition API, `<script setup>`)
- Vite 6 (빌드 / 개발 서버 + HMR)
- Pinia (상태 관리) — `auth`, `chat`, `ui` 스토어
- Vue Router는 사용하지 않음: 화면은 로그인 게이트 ↔ 챗봇으로 전환될 뿐 별도 URL 라우트가 없어
  Pinia 상태로 전환합니다. 덕분에 서버 측 SPA fallback 설정이 필요 없습니다.

## 구조

```
frontend/
├─ index.html               # Vite 진입점 (#app + 다크모드 깜박임 방지 인라인 스크립트)
├─ public/                  # 빌드 시 그대로 복사되는 정적 파일
│  ├─ style.css             # 기존 디자인 (Vue 앱 + 아래 정적 페이지가 공유)
│  ├─ privacy.html          # 개인정보처리방침 (정적 페이지로 유지)
│  └─ kakao-callback.html   # 카카오 redirect URI 대상 페이지 (경로 불변 필수)
└─ src/
   ├─ main.js
   ├─ App.vue
   ├─ api/client.js         # fetch 래퍼 (Authorization 헤더 자동 첨부)
   ├─ utils/markdown.js     # 경량 마크다운 렌더러(XSS 안전) + 피드백 상수/날짜 포맷
   ├─ stores/               # auth.js / chat.js / ui.js (Pinia)
   └─ components/           # AuthGate, ChatStage, Sidebar, ChatShell,
                            # ChatMessage, FeedbackWidget, SuggestionModal, GuideModal
```

> `kakao-callback.html`은 카카오 개발자 콘솔에 등록된 redirect URI(`/kakao-callback.html`)와
> 경로가 정확히 일치해야 하므로 정적 페이지로 그대로 둡니다. `privacy.html`도 단순 정적 페이지라 유지합니다.

## 개발

```bash
# 프론트엔드만 (HMR). /api·/ask 는 vite.config.js proxy 로 :8080 에 전달
npm install
npm run dev            # http://localhost:5173

# 빌드
npm run build          # frontend/dist 생성
```

백엔드까지 함께 띄우려면 저장소 루트의 `start-dev.ps1`을 실행하세요
(FastAPI :8000, Spring Boot :8080, Vite :5173 세 창이 뜹니다).

## 빌드 / 배포 통합

- 별도 npm 명령 없이 **`mvn package`(또는 Docker 빌드) 한 번**으로 전체가 빌드됩니다.
- `pom.xml`의 `frontend-maven-plugin`이 Node를 내려받아 `npm ci` + `vite build`를 실행하고,
  `maven-resources-plugin`이 `frontend/dist`를 `target/classes/static`으로 복사해 Spring Boot jar에 포함시킵니다.
- 따라서 운영 환경에서는 기존과 동일하게 **Spring Boot가 동일 오리진(:8080)에서 SPA와 API를 함께 서빙**합니다.
  (Nginx 리버스 프록시·카카오 redirect URI 변경 불필요)
- `mvn spring-boot:run`도 `test-compile`까지 실행하므로 :8080 에서 빌드된 SPA가 그대로 서빙됩니다.
