const PANEL_TRANSITION_MS = 300;
let activeSessionId = null;

function authHeaders(extraHeaders = {}) {
    const token = localStorage.getItem("accessToken");
    return token ? { ...extraHeaders, Authorization: "Bearer " + token } : extraHeaders;
}

function showPanelExclusive(targetId, otherId) {
    const target = document.getElementById(targetId);
    const other = document.getElementById(otherId);

    if (!target.classList.contains("hidden")) {
        target.classList.add("hidden");
        return;
    }

    if (!other.classList.contains("hidden")) {
        other.classList.add("hidden");
        setTimeout(() => target.classList.remove("hidden"), PANEL_TRANSITION_MS);
    } else {
        target.classList.remove("hidden");
    }
}

function toggleSignup() {
    showPanelExclusive("signup-panel", "login-panel");
}

function toggleLogin() {
    showPanelExclusive("login-panel", "signup-panel");
}

document.addEventListener("DOMContentLoaded", function () {
    document.getElementById("user-input").addEventListener("keypress", function (event) {
        if (event.key === "Enter") sendMessage();
    });

    document.getElementById("new-chat-btn").addEventListener("click", createNewChat);
    document.getElementById("new-chat-wide-btn").addEventListener("click", createNewChat);

    document.getElementById("login-form").addEventListener("submit", handleLogin);
    document.getElementById("signup-form").addEventListener("submit", handleSignup);

    if (localStorage.getItem("accessToken")) {
        loadSessions();
    }
});

async function handleLogin(e) {
    e.preventDefault();

    const status = document.getElementById("login-status");
    const formData = new FormData(e.target);
    const payload = {
        email: formData.get("email"),
        password: formData.get("password")
    };

    status.className = "loading";
    status.innerText = "로그인 중...";

    try {
        const response = await fetch("/api/auth/login", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify(payload)
        });
        const data = await response.json();

        if (response.ok) {
            localStorage.setItem("accessToken", data.accessToken);
            if (data.refreshToken) localStorage.setItem("refreshToken", data.refreshToken);
            status.className = "success";
            status.innerText = `${data.nickname}님, 환영합니다.`;
            e.target.reset();
            document.getElementById("login-panel").classList.add("hidden");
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
    const formData = new FormData(e.target);
    const payload = {
        email: formData.get("email"),
        nickname: formData.get("nickname"),
        password: formData.get("password")
    };

    status.className = "loading";
    status.innerText = "처리 중...";

    try {
        const response = await fetch("/api/auth/signup", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify(payload)
        });
        const data = await response.json();

        if (response.ok) {
            localStorage.setItem("accessToken", data.accessToken);
            if (data.refreshToken) localStorage.setItem("refreshToken", data.refreshToken);
            status.className = "success";
            status.innerText = `${data.nickname}님, 가입을 환영합니다.`;
            e.target.reset();
            document.getElementById("signup-panel").classList.add("hidden");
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
        return data.fields.map(f => `${f.field}: ${f.message}`).join("\n");
    }
    return (data && data.message) || "회원가입에 실패했습니다.";
}

function formatLoginError(data) {
    if (data && Array.isArray(data.fields) && data.fields.length > 0) {
        return data.fields.map(f => `${f.field}: ${f.message}`).join("\n");
    }
    return (data && data.message) || "로그인에 실패했습니다.";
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
            headers: authHeaders()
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

        const hasActive = sessions.some(session => session.sessionId === activeSessionId);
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

    sessions.forEach(session => {
        const button = document.createElement("button");
        button.type = "button";
        button.className = "session-item" + (session.sessionId === activeSessionId ? " active" : "");
        button.dataset.sessionId = session.sessionId;
        button.innerHTML = `
            <span class="session-item-title">${formatSessionTitle(session)}</span>
            <span class="session-item-time">${formatDate(session.updatedAt || session.createdAt)}</span>
        `;
        button.addEventListener("click", () => loadChatSession(session.sessionId));
        list.appendChild(button);
    });
}

function renderSessionEmpty(message) {
    document.getElementById("session-list").innerHTML = `<div class="session-empty">${message}</div>`;
}

async function createNewChat() {
    if (!localStorage.getItem("accessToken")) {
        requireLogin();
        return;
    }

    try {
        const response = await fetch("/api/chat/sessions", {
            method: "POST",
            headers: authHeaders()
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
        setCurrentSessionTitle(session);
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
            headers: authHeaders()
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
        setCurrentSessionTitle({ sessionId });
        markActiveSession(sessionId);
    } catch (error) {
        addMessage("bot", "서버에 연결할 수 없습니다.");
    }
}

async function sendMessage() {
    const inputElement = document.getElementById("user-input");
    const userMessage = inputElement.value.trim();

    if (userMessage === "") return;

    addMessage("user", userMessage);
    inputElement.value = "";
    const loadingMessage = addLoadingMessage();

    try {
        const url = `/ask?question=${encodeURIComponent(userMessage)}`;
        const response = await fetch(url, { method: "GET", headers: authHeaders() });
        const text = await response.text();

        if (response.ok) {
            loadingMessage.classList.remove("loading");
            loadingMessage.innerText = text;
            await loadSessions(false);
            return;
        }

        let data = null;
        try { data = JSON.parse(text); } catch (e) { /* plain text response */ }
        if (response.status === 401) {
            loadingMessage.remove();
            requireLogin();
            return;
        }
        loadingMessage.classList.remove("loading");
        loadingMessage.innerText = (data && data.message) || `요청에 실패했습니다 (HTTP ${response.status}).`;
    } catch (error) {
        loadingMessage.classList.remove("loading");
        loadingMessage.innerText = "서버 연결에 실패했습니다.";
    }
}

function renderMessages(messages) {
    const chatWindow = document.getElementById("chat-window");
    chatWindow.innerHTML = "";

    if (messages.length === 0) {
        addMessage("bot", "새 채팅입니다. 궁금한 점을 물어보세요.");
        return;
    }

    messages.forEach(message => {
        addMessage(message.role === "user" ? "user" : "bot", message.content);
    });
}

function resetChatWindow(message) {
    const chatWindow = document.getElementById("chat-window");
    chatWindow.innerHTML = "";
    addMessage("bot", message);
}

function addMessage(type, text) {
    const chatWindow = document.getElementById("chat-window");
    const messageDiv = document.createElement("div");
    messageDiv.className = "message " + type;
    messageDiv.innerText = text;

    chatWindow.appendChild(messageDiv);
    chatWindow.scrollTop = chatWindow.scrollHeight;

    return messageDiv;
}

function addLoadingMessage() {
    const chatWindow = document.getElementById("chat-window");
    const messageDiv = document.createElement("div");
    messageDiv.className = "message bot loading";
    messageDiv.innerHTML = '<span class="dot"></span><span class="dot"></span><span class="dot"></span>';

    chatWindow.appendChild(messageDiv);
    chatWindow.scrollTop = chatWindow.scrollHeight;

    return messageDiv;
}

function requireLogin() {
    activeSessionId = null;
    renderSessionEmpty("로그인이 필요합니다.");
    document.getElementById("login-panel").classList.remove("hidden");
    addMessage("bot", "채팅을 사용하려면 로그인해주세요.");
}

function markActiveSession(sessionId) {
    document.querySelectorAll(".session-item").forEach(item => {
        item.classList.toggle("active", Number(item.dataset.sessionId) === Number(sessionId));
    });
}

function setCurrentSessionTitle(session) {
    document.getElementById("current-session-title").innerText = `채팅방 #${session.sessionId}`;
}

function formatSessionTitle(session) {
    return `채팅방 #${session.sessionId}`;
}

function formatDate(value) {
    if (!value) return "";
    const date = new Date(value);
    if (Number.isNaN(date.getTime())) return "";
    return new Intl.DateTimeFormat("ko-KR", {
        month: "2-digit",
        day: "2-digit",
        hour: "2-digit",
        minute: "2-digit"
    }).format(date);
}
