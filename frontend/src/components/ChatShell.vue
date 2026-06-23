<script setup>
import { ref, watch, nextTick } from "vue";
import { useAuthStore } from "../stores/auth";
import { useChatStore } from "../stores/chat";
import { useUiStore } from "../stores/ui";
import ChatMessage from "./ChatMessage.vue";

const auth = useAuthStore();
const chat = useChatStore();
const ui = useUiStore();

const input = ref("");
const chatWindow = ref(null);
const shaking = ref(false);

function scrollToBottom() {
  const el = chatWindow.value;
  if (el) el.scrollTop = el.scrollHeight;
}

// 메시지가 추가/변경될 때마다 맨 아래로 스크롤
watch(() => chat.messages, () => nextTick(scrollToBottom), { deep: true, flush: "post" });

// 피드백 미완료 상태에서 전송을 시도하면 힌트를 흔들어 강조
watch(
  () => ui.feedbackHintShake,
  () => {
    shaking.value = false;
    requestAnimationFrame(() => {
      shaking.value = true;
    });
  },
);

function onSend() {
  const text = input.value;
  if (chat.feedbackPending) {
    ui.flashFeedbackHint();
    return;
  }
  if (text.trim() === "") return;
  input.value = "";
  chat.sendMessage(text);
}

async function onLogout() {
  await auth.logout();
  chat.clearLocalSession();
}

async function onWithdraw() {
  const confirmed = window.confirm(
    "정말 회원탈퇴 하시겠어요?\n\n" +
      "계정이 비활성화되어 더 이상 로그인할 수 없습니다.\n" +
      "이 작업은 되돌릴 수 없습니다.",
  );
  if (!confirmed) return;
  const result = await auth.withdraw();
  if (!result.ok) {
    alert(result.message);
    return;
  }
  chat.clearLocalSession();
}
</script>

<template>
  <main class="chat-shell">
    <header class="header">
      <button
        id="sidebar-toggle"
        class="sidebar-toggle"
        type="button"
        title="채팅 목록"
        aria-label="채팅 목록 열기"
        :aria-expanded="String(ui.sidebarOpen)"
        @click="ui.toggleSidebar()"
      >
        ☰
      </button>
      <span id="current-session-title">{{ chat.currentSessionTitle }}</span>
      <div class="auth-actions">
        <button id="logout-btn" class="signup-btn" @click="onLogout">로그아웃</button>
        <button id="withdraw-btn" class="withdraw-btn" @click="onWithdraw">회원탈퇴</button>
      </div>
    </header>

    <div id="chat-window" class="chat-window" ref="chatWindow">
      <ChatMessage v-for="msg in chat.messages" :key="msg.key" :message="msg" />
    </div>

    <div
      id="feedback-hint"
      class="feedback-hint"
      :class="{ hidden: !chat.feedbackPending, shake: shaking }"
    >
      답변에 대한 피드백을 남겨야 다음 질문을 보낼 수 있어요.
    </div>

    <div class="input-area">
      <input
        type="text"
        id="user-input"
        v-model="input"
        :disabled="chat.feedbackPending"
        :placeholder="chat.feedbackPending ? '답변에 대한 피드백을 먼저 남겨주세요.' : '질문을 입력하세요...'"
        @keypress.enter="onSend"
      />
      <button id="send-btn" type="button" :disabled="chat.feedbackPending" @click="onSend">전송</button>
    </div>
  </main>
</template>
