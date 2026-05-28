// script_v3.js - [Step 4] RAG 통합 채팅
// 목표: /integrated-chat API를 사용해 검색 + 생성 답변을 채팅 UI에 표시하기

// ============================================
// 회원가입 패널 열기/닫기
// ============================================

function toggleSignup() {
    const panel = document.getElementById("signup-panel");
    panel.classList.toggle("hidden");
}

document.addEventListener("DOMContentLoaded", function () {
    document.getElementById("user-input").addEventListener("keypress", function (event) {
        if (event.key === "Enter") sendMessage();
    });

    document.getElementById("signup-form").addEventListener("submit", async function (e) {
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
            const response = await fetch("http://localhost:8080/api/auth/signup", {
                method: "POST",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify(payload)
            });
            const data = await response.json();

            if (response.ok) {
                localStorage.setItem("accessToken", data.accessToken);
                status.className = "success";
                status.innerText = `${data.nickname}님, 가입을 환영합니다!`;
                e.target.reset();
            } else {
                status.className = "error";
                status.innerText = formatSignupError(data);
            }
        } catch (error) {
            status.className = "error";
            status.innerText = "서버에 연결할 수 없습니다.";
        }
    });
});

function formatSignupError(data) {
    if (data && Array.isArray(data.fields) && data.fields.length > 0) {
        return data.fields.map(f => `${f.field}: ${f.message}`).join("\n");
    }
    return (data && data.message) || "회원가입에 실패했습니다.";
}

// ============================================
// RAG 통합 채팅 (Spring /ask 엔드포인트)
// ============================================

function sendMessage() {
    const inputElement = document.getElementById("user-input");
    const userMessage = inputElement.value;

    if (userMessage === "") return;

    addMessage("user", userMessage);
    inputElement.value = "";
    const loadingMessage = addLoadingMessage();

    const url = `http://localhost:8080/ask?question=${encodeURIComponent(userMessage)}`;
    fetch(url, { method: "GET" })
    .then(function(response) {
        return response.text();
    })
    .then(function(answer) {
        loadingMessage.classList.remove("loading");
        loadingMessage.innerText = answer;
    })
    .catch(function(error) {
        loadingMessage.remove();
        addMessage("bot", "서버 연결에 실패했습니다.");
    });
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
