let activeSessionId = null;

// 봇 답변에 대한 피드백이 아직 안 남겨졌으면 true → 다음 질문 전송 차단.
let feedbackPending = false;

const FEEDBACK_REASONS = [
  ["NOT_FOUND", "원하는 정보 못찾음"],
  ["WRONG_ANSWER", "틀린 답변 신고"],
  ["UNCLEAR_SOURCE", "출처 불분명"],
  ["LOW_TRUST", "신뢰도 낮음"],
];

const FEEDBACK_REASON_LABEL = {
  NOT_FOUND: "원하는 정보 못찾음",
  WRONG_ANSWER: "틀린 답변 신고",
  UNCLEAR_SOURCE: "출처 불분명",
  LOW_TRUST: "신뢰도 낮음",
};

function authHeaders(extraHeaders = {}) {
  const token = localStorage.getItem("accessToken");
  return token
    ? { ...extraHeaders, Authorization: "Bearer " + token }
    : extraHeaders;
}

// 로그인 게이트의 로그인/회원가입 탭 전환
function showAuthTab(tab) {
  const isLogin = tab === "login";
  document
    .getElementById("tab-login")
    .classList.toggle("active", isLogin);
  document
    .getElementById("tab-signup")
    .classList.toggle("active", !isLogin);
  document
    .getElementById("login-form")
    .classList.toggle("hidden", !isLogin);
  document
    .getElementById("signup-form")
    .classList.toggle("hidden", isLogin);
}

// 모바일 채팅목록 드롭다운 열기/닫기 (웹에서는 CSS상 토글 버튼이 숨겨져 영향 없음)
// open 생략 시 토글, true/false 지정 시 강제로 열기/닫기
function toggleSidebar(open) {
  const container = document.querySelector(".app-container");
  if (!container) return;
  const willOpen =
    open === undefined ? !container.classList.contains("sidebar-open") : open;
  container.classList.toggle("sidebar-open", willOpen);
  const toggle = document.getElementById("sidebar-toggle");
  if (toggle) toggle.setAttribute("aria-expanded", String(willOpen));
}

// ===== 라이트/다크 테마 =====
function applyTheme(theme) {
  const isDark = theme === "dark";
  document.documentElement.classList.toggle("dark", isDark);
  const btn = document.getElementById("theme-toggle");
  if (btn) {
    btn.textContent = isDark ? "☀️" : "🌙";
    btn.setAttribute("aria-pressed", String(isDark));
  }
}

function toggleTheme() {
  const next = document.documentElement.classList.contains("dark")
    ? "light"
    : "dark";
  try {
    localStorage.setItem("theme", next);
  } catch (e) {
    /* localStorage 사용 불가 시 무시 (이번 세션만 적용) */
  }
  applyTheme(next);
}

// 모바일 주소창 접힘/펼침에 입력창이 화면 밖으로 밀리지 않도록
// 실제 보이는 높이(innerHeight)를 --app-height 로 반영.
function setAppHeight() {
  document.documentElement.style.setProperty(
    "--app-height",
    window.innerHeight + "px",
  );
}

setAppHeight();
window.addEventListener("resize", setAppHeight);
window.addEventListener("orientationchange", setAppHeight);
if (window.visualViewport) {
  window.visualViewport.addEventListener("resize", setAppHeight);
}

// ===== 건의사항 모달 =====
function openSuggestionModal() {
  toggleSidebar(false); // 모바일에서 채팅목록 드롭다운이 열려 있으면 닫기
  const status = document.getElementById("suggestion-status");
  if (status) {
    status.className = "modal-status";
    status.textContent = "";
  }
  const modal = document.getElementById("suggestion-modal");
  if (modal) modal.classList.remove("hidden");
}

function closeSuggestionModal() {
  const modal = document.getElementById("suggestion-modal");
  if (modal) modal.classList.add("hidden");
}

// 사용자 가이드 모달: 로그인 직후 챗봇 화면 위에 자동 노출 + 📖 버튼으로 다시 열기
function openGuideModal() {
  toggleSidebar(false); // 모바일에서 채팅목록 드롭다운이 열려 있으면 닫기
  const modal = document.getElementById("guide-modal");
  if (modal) modal.classList.remove("hidden");
}

function closeGuideModal() {
  const modal = document.getElementById("guide-modal");
  if (modal) modal.classList.add("hidden");
}

async function handleSuggestionSubmit(e) {
  e.preventDefault();

  const status = document.getElementById("suggestion-status");
  const submitBtn = e.target.querySelector(".modal-submit");
  const formData = new FormData(e.target);

  const content = (formData.get("content") || "").trim();
  if (!content) {
    status.className = "modal-status error";
    status.textContent = "내용을 입력해주세요.";
    return;
  }

  const contact = (formData.get("contact") || "").trim();
  const payload = {
    category: formData.get("category") || "ETC",
    content,
    contact: contact || null,
  };

  status.className = "modal-status loading";
  status.textContent = "보내는 중...";
  if (submitBtn) submitBtn.disabled = true;

  try {
    const response = await fetch("/api/suggestions", {
      method: "POST",
      headers: authHeaders({ "Content-Type": "application/json" }),
      body: JSON.stringify(payload),
    });

    if (response.status === 401) {
      closeSuggestionModal();
      requireLogin();
      return;
    }

    if (response.ok) {
      status.className = "modal-status success";
      status.textContent = "소중한 의견 감사합니다!";
      e.target.reset();
      setTimeout(closeSuggestionModal, 1200);
    } else {
      let message = "건의사항을 보내지 못했습니다.";
      try {
        const data = await response.json();
        if (data && data.message) message = data.message;
      } catch (err) {
        /* plain text response */
      }
      status.className = "modal-status error";
      status.textContent = message;
    }
  } catch (error) {
    status.className = "modal-status error";
    status.textContent = "서버에 연결할 수 없습니다.";
  } finally {
    if (submitBtn) submitBtn.disabled = false;
  }
}

document.addEventListener("DOMContentLoaded", function () {
  document
    .getElementById("user-input")
    .addEventListener("keypress", function (event) {
      if (event.key === "Enter") sendMessage();
    });

  const newChatBtn = document.getElementById("new-chat-btn");
  if (newChatBtn) newChatBtn.addEventListener("click", createNewChat);
  const newChatWideBtn = document.getElementById("new-chat-wide-btn");
  if (newChatWideBtn) newChatWideBtn.addEventListener("click", createNewChat);

  // 모바일: 채팅목록 패널(사이드바) 드롭다운 토글
  const sidebarToggle = document.getElementById("sidebar-toggle");
  if (sidebarToggle)
    sidebarToggle.addEventListener("click", () => toggleSidebar());
  const sidebarBackdrop = document.getElementById("sidebar-backdrop");
  if (sidebarBackdrop)
    sidebarBackdrop.addEventListener("click", () => toggleSidebar(false));

  // 건의사항 모달
  const suggestionBtn = document.getElementById("suggestion-btn");
  if (suggestionBtn)
    suggestionBtn.addEventListener("click", openSuggestionModal);
  const suggestionClose = document.getElementById("suggestion-close");
  if (suggestionClose)
    suggestionClose.addEventListener("click", closeSuggestionModal);
  const suggestionModal = document.getElementById("suggestion-modal");
  if (suggestionModal)
    suggestionModal.addEventListener("click", (event) => {
      // 카드 바깥(오버레이) 클릭 시 닫기
      if (event.target === suggestionModal) closeSuggestionModal();
    });
  const suggestionForm = document.getElementById("suggestion-form");
  if (suggestionForm)
    suggestionForm.addEventListener("submit", handleSuggestionSubmit);

  // 사용자 가이드 모달
  const guideBtn = document.getElementById("guide-btn");
  if (guideBtn) guideBtn.addEventListener("click", openGuideModal);
  const guideClose = document.getElementById("guide-close");
  if (guideClose) guideClose.addEventListener("click", closeGuideModal);
  const guideStartBtn = document.getElementById("guide-start-btn");
  if (guideStartBtn) guideStartBtn.addEventListener("click", closeGuideModal);
  const guideModal = document.getElementById("guide-modal");
  if (guideModal)
    guideModal.addEventListener("click", (event) => {
      // 카드 바깥(오버레이) 클릭 시 닫기
      if (event.target === guideModal) closeGuideModal();
    });

  // 라이트/다크 토글 (현재 테마는 <head> 인라인 스크립트가 이미 적용했고, 버튼 아이콘만 맞춤)
  const themeToggle = document.getElementById("theme-toggle");
  if (themeToggle) themeToggle.addEventListener("click", toggleTheme);
  applyTheme(
    document.documentElement.classList.contains("dark") ? "dark" : "light",
  );

  document.getElementById("login-form").addEventListener("submit", handleLogin);
  document
    .getElementById("signup-form")
    .addEventListener("submit", handleSignup);

  document
    .getElementById("tab-login")
    .addEventListener("click", () => showAuthTab("login"));
  document
    .getElementById("tab-signup")
    .addEventListener("click", () => showAuthTab("signup"));
  document
    .getElementById("kakao-login-btn")
    .addEventListener("click", handleKakaoLogin);

  updateAuthUI();

  if (localStorage.getItem("accessToken")) {
    // 카카오 로그인 콜백에서 돌아온 직후라면 사용자 가이드를 한 번 띄운다
    if (sessionStorage.getItem("showGuideAfterLogin") === "1") {
      sessionStorage.removeItem("showGuideAfterLogin");
      openGuideModal();
    }
    loadSessions();
  }
});

// 로그인 여부에 따라 첫 화면(게이트)과 챗봇 화면을 전환
function updateAuthUI() {
  const loggedIn = !!localStorage.getItem("accessToken");
  document.getElementById("auth-gate").classList.toggle("hidden", loggedIn);
  document
    .querySelector(".app-stage")
    .classList.toggle("hidden", !loggedIn);
}

async function handleLogout() {
  const refreshToken = localStorage.getItem("refreshToken");
  try {
    if (refreshToken) {
      await fetch("/api/auth/logout", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ refreshToken }),
      });
    }
  } catch (e) {
    /* 서버 호출이 실패해도 로컬 로그아웃은 진행 */
  }

  localStorage.removeItem("accessToken");
  localStorage.removeItem("refreshToken");
  activeSessionId = null;
  setFeedbackPending(false);

  document.getElementById("current-session-title").innerText = "새 채팅";

  // 로그인 화면에 남아있는 환영 문구·이전 입력값 정리
  const loginStatus = document.getElementById("login-status");
  const signupStatus = document.getElementById("signup-status");
  if (loginStatus) {
    loginStatus.className = "";
    loginStatus.innerText = "";
  }
  if (signupStatus) {
    signupStatus.className = "";
    signupStatus.innerText = "";
  }
  document.getElementById("login-form").reset();
  document.getElementById("signup-form").reset();

  showAuthTab("login");
  updateAuthUI();
  renderSessionEmpty("로그인하면 채팅 목록이 표시됩니다.");
  resetChatWindow("로그아웃되었습니다. 다시 로그인 후 이용해주세요.");
}

// 로그아웃/탈퇴 후 공통으로 쓰는 로컬 상태·화면 정리
function clearLocalSession() {
  localStorage.removeItem("accessToken");
  localStorage.removeItem("refreshToken");
  activeSessionId = null;
  setFeedbackPending(false);
  document.getElementById("current-session-title").innerText = "새 채팅";
  document.getElementById("login-form").reset();
  document.getElementById("signup-form").reset();
  showAuthTab("login");
  updateAuthUI();
  renderSessionEmpty("로그인하면 채팅 목록이 표시됩니다.");
}

async function handleWithdraw() {
  const confirmed = window.confirm(
    "정말 회원탈퇴 하시겠어요?\n\n" +
      "계정이 비활성화되어 더 이상 로그인할 수 없습니다.\n" +
      "이 작업은 되돌릴 수 없습니다."
  );
  if (!confirmed) return;

  try {
    const response = await fetch("/api/auth/me", {
      method: "DELETE",
      headers: authHeaders(),
    });
    if (!response.ok) {
      alert("회원탈퇴에 실패했습니다. 잠시 후 다시 시도해주세요.");
      return;
    }
  } catch (e) {
    alert("서버에 연결할 수 없습니다.");
    return;
  }

  clearLocalSession();
  resetChatWindow("회원탈퇴가 완료되었습니다. 그동안 이용해 주셔서 감사합니다.");
}

async function handleLogin(e) {
  e.preventDefault();

  const status = document.getElementById("login-status");
  const formData = new FormData(e.target);
  const payload = {
    email: formData.get("email"),
    password: formData.get("password"),
  };

  status.className = "loading";
  status.innerText = "로그인 중...";

  try {
    const response = await fetch("/api/auth/login", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload),
    });
    const data = await response.json();

    if (response.ok) {
      localStorage.setItem("accessToken", data.accessToken);
      if (data.refreshToken)
        localStorage.setItem("refreshToken", data.refreshToken);
      status.className = "success";
      status.innerText = `${data.nickname}님, 환영합니다.`;
      e.target.reset();
      updateAuthUI();
      openGuideModal();
      await loadSessions();
    } else {
      status.className = "error";
      status.innerText = formatLoginError(data);
    }
  } catch (error) {
    status.className = "error";
    status.innerText = "서버에 연결할 수 없습니다.";
  }
}

async function handleSignup(e) {
  e.preventDefault();

  const status = document.getElementById("signup-status");

  if (!document.getElementById("agree-privacy").checked) {
    status.className = "error";
    status.innerText = "개인정보처리방침에 동의해야 가입할 수 있습니다.";
    return;
  }

  const formData = new FormData(e.target);
  const payload = {
    email: formData.get("email"),
    nickname: formData.get("nickname"),
    password: formData.get("password"),
  };

  status.className = "loading";
  status.innerText = "처리 중...";

  try {
    const response = await fetch("/api/auth/signup", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload),
    });
    const data = await response.json();

    if (response.ok) {
      localStorage.setItem("accessToken", data.accessToken);
      if (data.refreshToken)
        localStorage.setItem("refreshToken", data.refreshToken);
      status.className = "success";
      status.innerText = `${data.nickname}님, 가입을 환영합니다.`;
      e.target.reset();
      updateAuthUI();
      openGuideModal();
      await loadSessions();
    } else {
      status.className = "error";
      status.innerText = formatSignupError(data);
    }
  } catch (error) {
    status.className = "error";
    status.innerText = "서버에 연결할 수 없습니다.";
  }
}

function formatSignupError(data) {
  if (data && Array.isArray(data.fields) && data.fields.length > 0) {
    return data.fields.map((f) => `${f.field}: ${f.message}`).join("\n");
  }
  return (data && data.message) || "회원가입에 실패했습니다.";
}

function formatLoginError(data) {
  if (data && Array.isArray(data.fields) && data.fields.length > 0) {
    return data.fields.map((f) => `${f.field}: ${f.message}`).join("\n");
  }
  return (data && data.message) || "로그인에 실패했습니다.";
}

// 카카오 로그인: 서버에서 인가 URL을 받아 카카오 로그인 페이지로 이동.
// 카카오가 등록된 redirect URI(kakao-callback.html)로 돌려보내면 그 페이지가
// 토큰을 저장한 뒤 다시 이 화면으로 돌아온다.
async function handleKakaoLogin() {
  const status = document.getElementById("login-status");
  try {
    const response = await fetch("/api/auth/kakao/authorize-url");
    const data = await response.json();
    if (response.ok && data.authorizationUrl) {
      window.location.href = data.authorizationUrl;
    } else {
      status.className = "error";
      status.innerText =
        (data && data.message) || "카카오 로그인을 시작할 수 없습니다.";
    }
  } catch (error) {
    status.className = "error";
    status.innerText = "서버에 연결할 수 없습니다.";
  }
}

async function loadSessions(selectFirst = true) {
  const list = document.getElementById("session-list");
  if (!localStorage.getItem("accessToken")) {
    renderSessionEmpty("로그인하면 채팅 목록이 표시됩니다.");
    return;
  }

  list.innerHTML = `<div class="session-empty">채팅 목록을 불러오는 중...</div>`;

  try {
    const response = await fetch("/api/chat/sessions", {
      headers: authHeaders(),
    });

    if (response.status === 401) {
      requireLogin();
      return;
    }

    if (!response.ok) {
      renderSessionEmpty("채팅 목록을 불러오지 못했습니다.");
      return;
    }

    const sessions = await response.json();
    renderSessions(sessions);

    const hasActive = sessions.some(
      (session) => session.sessionId === activeSessionId,
    );
    if (selectFirst && sessions.length > 0 && !hasActive) {
      await loadChatSession(sessions[0].sessionId);
    } else if (sessions.length === 0) {
      activeSessionId = null;
      resetChatWindow("새 채팅을 시작해보세요.");
    }
  } catch (error) {
    renderSessionEmpty("서버에 연결할 수 없습니다.");
  }
}

function renderSessions(sessions) {
  const list = document.getElementById("session-list");
  list.innerHTML = "";

  if (sessions.length === 0) {
    renderSessionEmpty("아직 저장된 채팅이 없습니다.");
    return;
  }

  sessions.forEach((session) => {
    const item = document.createElement("div");
    item.className =
      "session-item" + (session.sessionId === activeSessionId ? " active" : "");
    item.dataset.sessionId = session.sessionId;

    const main = document.createElement("button");
    main.type = "button";
    main.className = "session-item-main";
    main.innerHTML = `
            <span class="session-item-title">${formatSessionTitle(session)}</span>
            <span class="session-item-time">${formatDate(session.updatedAt || session.createdAt)}</span>
        `;
    main.addEventListener("click", () => loadChatSession(session.sessionId));

    const deleteBtn = document.createElement("button");
    deleteBtn.type = "button";
    deleteBtn.className = "session-item-delete";
    deleteBtn.title = "채팅방 삭제";
    deleteBtn.setAttribute("aria-label", "채팅방 삭제");
    deleteBtn.innerHTML = "&times;";
    deleteBtn.addEventListener("click", (e) => {
      e.stopPropagation();
      deleteSession(session.sessionId);
    });

    item.appendChild(main);
    item.appendChild(deleteBtn);
    list.appendChild(item);
  });
}

async function deleteSession(sessionId) {
  if (!localStorage.getItem("accessToken")) {
    requireLogin();
    return;
  }
  if (!window.confirm("이 채팅방을 삭제할까요?\n\n삭제하면 목록에서 사라집니다.")) {
    return;
  }

  try {
    const response = await fetch(`/api/chat/sessions/${sessionId}`, {
      method: "DELETE",
      headers: authHeaders(),
    });

    if (response.status === 401) {
      requireLogin();
      return;
    }

    if (!response.ok) {
      alert("채팅방을 삭제하지 못했습니다.");
      return;
    }

    // 현재 보고 있던 채팅방을 삭제했다면 화면을 새 채팅 상태로 정리한다.
    if (Number(sessionId) === Number(activeSessionId)) {
      activeSessionId = null;
      resetChatWindow("새 채팅을 시작해보세요.");
      setCurrentSessionTitle("새 채팅");
    }
    await loadSessions(false);
  } catch (error) {
    alert("서버에 연결할 수 없습니다.");
  }
}

function renderSessionEmpty(message) {
  document.getElementById("session-list").innerHTML =
    `<div class="session-empty">${message}</div>`;
}

async function createNewChat() {
  if (!localStorage.getItem("accessToken")) {
    requireLogin();
    return;
  }

  try {
    const response = await fetch("/api/chat/sessions", {
      method: "POST",
      headers: authHeaders(),
    });

    if (response.status === 401) {
      requireLogin();
      return;
    }

    if (!response.ok) {
      addMessage("bot", "새 채팅을 만들지 못했습니다.");
      return;
    }

    const session = await response.json();
    activeSessionId = session.sessionId;
    resetChatWindow("새 채팅입니다. 궁금한 점을 물어보세요.");
    setCurrentSessionTitle("새 채팅");
    toggleSidebar(false);
    await loadSessions(false);
  } catch (error) {
    addMessage("bot", "서버에 연결할 수 없습니다.");
  }
}

async function loadChatSession(sessionId) {
  if (!localStorage.getItem("accessToken")) {
    requireLogin();
    return;
  }

  try {
    const response = await fetch(`/api/chat/sessions/${sessionId}/messages`, {
      headers: authHeaders(),
    });

    if (response.status === 401) {
      requireLogin();
      return;
    }

    if (!response.ok) {
      addMessage("bot", "채팅방을 불러오지 못했습니다.");
      return;
    }

    const messages = await response.json();
    activeSessionId = sessionId;
    renderMessages(messages);
    const firstUserMessage = messages.find((m) => m.role === "user");
    setCurrentSessionTitle(
      firstUserMessage ? firstUserMessage.content : "새 채팅",
    );
    markActiveSession(sessionId);
    toggleSidebar(false);
  } catch (error) {
    addMessage("bot", "서버에 연결할 수 없습니다.");
  }
}

async function sendMessage() {
  if (feedbackPending) {
    flashFeedbackHint();
    return;
  }

  const inputElement = document.getElementById("user-input");
  const userMessage = inputElement.value.trim();

  if (userMessage === "") return;

  addMessage("user", userMessage);
  inputElement.value = "";
  const loadingMessage = addLoadingMessage();

  try {
    const url = `/ask?question=${encodeURIComponent(userMessage)}`;
    const response = await fetch(url, {
      method: "GET",
      headers: authHeaders(),
    });
    const text = await response.text();

    if (response.ok) {
      loadingMessage.classList.remove("loading");

      let answer = text;
      let messageId = null;
      let source = null;
      try {
        const parsed = JSON.parse(text);
        answer = parsed.answer != null ? parsed.answer : text;
        messageId = parsed.messageId != null ? parsed.messageId : null;
        source = parsed.source || null;
      } catch (e) {
        /* 구버전 평문 응답 호환 */
      }

      loadingMessage.innerHTML = renderMarkdown(answer);

      if (source) appendSourceLine(source);

      const titleEl = document.getElementById("current-session-title");
      if (!titleEl.innerText.trim() || titleEl.innerText === "새 채팅") {
        setCurrentSessionTitle(userMessage);
      }

      if (messageId != null) {
        appendFeedbackWidget(messageId, null, null);
        setFeedbackPending(true);
      }

      await loadSessions(false);
      return;
    }

    let data = null;
    try {
      data = JSON.parse(text);
    } catch (e) {
      /* plain text response */
    }
    if (response.status === 401) {
      loadingMessage.remove();
      requireLogin();
      return;
    }
    loadingMessage.classList.remove("loading");
    loadingMessage.innerText =
      (data && data.message) ||
      `요청에 실패했습니다 (HTTP ${response.status}).`;
  } catch (error) {
    loadingMessage.classList.remove("loading");
    loadingMessage.innerText = "서버 연결에 실패했습니다.";
  }
}

function renderMessages(messages) {
  const chatWindow = document.getElementById("chat-window");
  chatWindow.innerHTML = "";
  setFeedbackPending(false);

  if (messages.length === 0) {
    addMessage("bot", "새 채팅입니다. 궁금한 점을 물어보세요.");
    return;
  }

  let lastBotIndex = -1;
  messages.forEach((m, i) => {
    if (m.role !== "user") lastBotIndex = i;
  });

  messages.forEach((message, i) => {
    const type = message.role === "user" ? "user" : "bot";
    addMessage(type, message.content);

    if (type === "bot" && message.messageId != null) {
      if (message.rating) {
        appendFeedbackWidget(message.messageId, message.rating, message.reason);
      } else {
        appendFeedbackWidget(message.messageId, null, null);
        if (i === lastBotIndex) setFeedbackPending(true);
      }
    }
  });
}

function resetChatWindow(message) {
  const chatWindow = document.getElementById("chat-window");
  chatWindow.innerHTML = "";
  setFeedbackPending(false);
  addMessage("bot", message);
}

// 봇 답변용 경량 마크다운 렌더러.
// HTML을 먼저 이스케이프한 뒤 마크다운만 변환하므로 XSS에 안전합니다.
function escapeHtml(str) {
  return String(str)
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

function renderMarkdown(text) {
  const escaped = escapeHtml(text);
  const lines = escaped.split(/\r?\n/);
  const html = [];
  let listType = null; // "ul" | "ol" | null

  const closeList = () => {
    if (listType) {
      html.push(`</${listType}>`);
      listType = null;
    }
  };

  const inline = (s) =>
    s
      // 코드: `code`
      .replace(/`([^`]+)`/g, "<code>$1</code>")
      // 굵게: **text**
      .replace(/\*\*([^*]+)\*\*/g, "<strong>$1</strong>")
      // 기울임: *text* (굵게 처리 후 남은 단일 별표)
      .replace(/(^|[^*])\*([^*\n]+)\*(?!\*)/g, "$1<em>$2</em>")
      // 링크: [text](url)
      .replace(
        /\[([^\]]+)\]\((https?:\/\/[^\s)]+)\)/g,
        (_m, label, url) =>
          `<a href="${url}" target="_blank" rel="noopener noreferrer">${label}</a>`
      );

  for (const raw of lines) {
    const line = raw.trim();
    if (line === "") {
      closeList();
      continue;
    }

    // 헤더: #, ##, ###
    const header = line.match(/^(#{1,3})\s+(.*)$/);
    if (header) {
      closeList();
      const level = header[1].length;
      html.push(`<h${level}>${inline(header[2])}</h${level}>`);
      continue;
    }

    // 순서 없는 목록: -, *, •
    const ul = line.match(/^[-*•]\s+(.*)$/);
    if (ul) {
      if (listType !== "ul") {
        closeList();
        html.push("<ul>");
        listType = "ul";
      }
      html.push(`<li>${inline(ul[1])}</li>`);
      continue;
    }

    // 순서 있는 목록: 1. 2. 3.
    const ol = line.match(/^\d+\.\s+(.*)$/);
    if (ol) {
      if (listType !== "ol") {
        closeList();
        html.push("<ol>");
        listType = "ol";
      }
      html.push(`<li>${inline(ol[1])}</li>`);
      continue;
    }

    closeList();
    html.push(`<p>${inline(line)}</p>`);
  }

  closeList();
  return html.join("");
}

function addMessage(type, text) {
  const chatWindow = document.getElementById("chat-window");
  const messageDiv = document.createElement("div");
  messageDiv.className = "message " + type;
  if (type === "bot") {
    messageDiv.innerHTML = renderMarkdown(text);
  } else {
    messageDiv.innerText = text;
  }

  chatWindow.appendChild(messageDiv);
  chatWindow.scrollTop = chatWindow.scrollHeight;

  return messageDiv;
}

function addLoadingMessage() {
  const chatWindow = document.getElementById("chat-window");
  const messageDiv = document.createElement("div");
  messageDiv.className = "message bot loading";
  messageDiv.innerHTML =
    '<span class="dot"></span><span class="dot"></span><span class="dot"></span>';

  chatWindow.appendChild(messageDiv);
  chatWindow.scrollTop = chatWindow.scrollHeight;

  return messageDiv;
}

// ===== 피드백 (필수) =====

function setFeedbackPending(pending) {
  feedbackPending = pending;
  const hint = document.getElementById("feedback-hint");
  const sendBtn = document.getElementById("send-btn");
  const input = document.getElementById("user-input");
  if (hint) hint.classList.toggle("hidden", !pending);
  if (sendBtn) sendBtn.disabled = pending;
  if (input) {
    input.disabled = pending;
    input.placeholder = pending
      ? "답변에 대한 피드백을 먼저 남겨주세요."
      : "질문을 입력하세요...";
  }
}

function flashFeedbackHint() {
  const hint = document.getElementById("feedback-hint");
  if (!hint) return;
  hint.classList.remove("hidden");
  hint.classList.remove("shake");
  // 리플로우 후 애니메이션 재적용
  void hint.offsetWidth;
  hint.classList.add("shake");
}

function appendSourceLine(source) {
  const chatWindow = document.getElementById("chat-window");
  const el = document.createElement("div");
  el.className = "source-line";
  el.textContent = "출처: " + source;
  chatWindow.appendChild(el);
  chatWindow.scrollTop = chatWindow.scrollHeight;
}

function appendFeedbackWidget(messageId, rating, reason) {
  const chatWindow = document.getElementById("chat-window");
  chatWindow.appendChild(createFeedbackWidget(messageId, rating, reason));
  chatWindow.scrollTop = chatWindow.scrollHeight;
}

function createFeedbackWidget(messageId, existingRating, existingReason) {
  const wrap = document.createElement("div");
  wrap.className = "feedback";
  wrap.dataset.messageId = messageId;

  if (existingRating) {
    lockFeedbackWidget(wrap, existingRating, existingReason);
    return wrap;
  }

  const row = document.createElement("div");
  row.className = "fb-row";

  const q = document.createElement("span");
  q.className = "fb-q";
  q.textContent = "이 답변이 도움이 되었나요?";

  const up = document.createElement("button");
  up.type = "button";
  up.className = "fb-btn fb-up";
  up.textContent = "👍";

  const down = document.createElement("button");
  down.type = "button";
  down.className = "fb-btn fb-down";
  down.textContent = "👎";

  row.append(q, up, down);

  const reasons = document.createElement("div");
  reasons.className = "fb-reasons hidden";
  FEEDBACK_REASONS.forEach(([value, label]) => {
    const chip = document.createElement("button");
    chip.type = "button";
    chip.className = "fb-chip";
    chip.dataset.reason = value;
    chip.textContent = label;
    chip.addEventListener("click", async () => {
      const ok = await submitFeedback(messageId, "DISLIKE", value, null);
      if (ok) {
        lockFeedbackWidget(wrap, "DISLIKE", value);
        setFeedbackPending(false);
      }
    });
    reasons.appendChild(chip);
  });

  up.addEventListener("click", async () => {
    const ok = await submitFeedback(messageId, "LIKE", null, null);
    if (ok) {
      lockFeedbackWidget(wrap, "LIKE", null);
      setFeedbackPending(false);
    }
  });

  down.addEventListener("click", () => {
    down.classList.add("active");
    reasons.classList.remove("hidden");
  });

  wrap.append(row, reasons);
  return wrap;
}

function lockFeedbackWidget(wrap, rating, reason) {
  const messageId = wrap.dataset.messageId;
  wrap.innerHTML = "";

  const summary = document.createElement("div");
  summary.className = "fb-summary";
  if (rating === "LIKE") {
    summary.textContent = "👍 도움이 됐어요";
  } else {
    const label = FEEDBACK_REASON_LABEL[reason];
    summary.textContent = "👎 별로예요" + (label ? ` · ${label}` : "");
  }

  // 코멘트는 항상 선택적으로 추가 가능
  const commentWrap = document.createElement("div");
  commentWrap.className = "fb-comment-wrap";

  const ta = document.createElement("textarea");
  ta.className = "fb-comment";
  ta.rows = 2;
  ta.placeholder = "(선택) 의견을 더 남겨주세요";

  const submit = document.createElement("button");
  submit.type = "button";
  submit.className = "fb-comment-submit";
  submit.textContent = "의견 보내기";

  const done = document.createElement("span");
  done.className = "fb-done hidden";
  done.textContent = "감사합니다!";

  submit.addEventListener("click", async () => {
    const comment = ta.value.trim();
    if (!comment) return;
    const ok = await submitFeedback(messageId, rating, reason, comment);
    if (ok) {
      // 의견을 보내면 입력창(textarea + 버튼)을 없애고 감사 인사만 남긴다.
      commentWrap.remove();
      done.classList.remove("hidden");
    }
  });

  commentWrap.append(ta, submit);
  wrap.append(summary, commentWrap, done);
}

async function submitFeedback(messageId, rating, reason, comment) {
  try {
    const response = await fetch("/api/feedback", {
      method: "POST",
      headers: authHeaders({ "Content-Type": "application/json" }),
      body: JSON.stringify({ messageId, rating, reason, comment }),
    });
    if (response.status === 401) {
      requireLogin();
      return false;
    }
    return response.ok;
  } catch (e) {
    return false;
  }
}

function requireLogin() {
  activeSessionId = null;
  setFeedbackPending(false);
  // 토큰이 만료/무효라 401 이 온 경우이므로 정리하고 게스트 상태로 전환
  localStorage.removeItem("accessToken");
  localStorage.removeItem("refreshToken");
  showAuthTab("login");
  updateAuthUI();
  renderSessionEmpty("로그인이 필요합니다.");
}

function markActiveSession(sessionId) {
  document.querySelectorAll(".session-item").forEach((item) => {
    item.classList.toggle(
      "active",
      Number(item.dataset.sessionId) === Number(sessionId),
    );
  });
}

function setCurrentSessionTitle(title) {
  const text = title && title.trim() ? title.trim() : "새 채팅";
  document.getElementById("current-session-title").innerText = text;
}

function formatSessionTitle(session) {
  return session.title && session.title.trim()
    ? session.title.trim()
    : "새 채팅";
}

function formatDate(value) {
  if (!value) return "";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return "";
  return new Intl.DateTimeFormat("ko-KR", {
    timeZone: "Asia/Seoul",
    month: "2-digit",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
  }).format(date);
}
