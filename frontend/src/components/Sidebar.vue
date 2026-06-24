<script setup>
import { useChatStore } from "../stores/chat";
import { useUiStore } from "../stores/ui";
import { formatDate } from "../utils/markdown";

const chat = useChatStore();
const ui = useUiStore();

function sessionTitle(session) {
  return session.title && session.title.trim() ? session.title.trim() : "새 채팅";
}
</script>

<template>
  <aside class="sidebar">
    <div class="sidebar-header">
      <div>
        <p class="eyebrow">SSAFY</p>
        <h1>Ask SSAFY Anything!</h1>
      </div>
      <div class="sidebar-actions">
        <button
          id="suggestion-btn"
          class="icon-btn ghost"
          type="button"
          title="건의사항"
          aria-label="건의사항 보내기"
          @click="ui.openSuggestion()"
        >
          📝
        </button>
      </div>
    </div>

    <button id="new-chat-wide-btn" class="new-chat-btn" type="button" @click="chat.createNewChat()">
      새 채팅
    </button>

    <div class="session-panel">
      <div class="session-title">채팅 목록</div>
      <div id="session-list" class="session-list">
        <div v-if="chat.sessions.length === 0" class="session-empty">
          {{ chat.sessionEmptyMessage }}
        </div>
        <div
          v-for="session in chat.sessions"
          :key="session.sessionId"
          class="session-item"
          :class="{ active: session.sessionId === chat.activeSessionId }"
          :data-session-id="session.sessionId"
        >
          <button type="button" class="session-item-main" @click="chat.loadChatSession(session.sessionId)">
            <span class="session-item-title">{{ sessionTitle(session) }}</span>
            <span class="session-item-time">{{ formatDate(session.updatedAt || session.createdAt) }}</span>
          </button>
          <button
            type="button"
            class="session-item-delete"
            title="채팅방 삭제"
            aria-label="채팅방 삭제"
            @click.stop="chat.deleteSession(session.sessionId)"
          >
            &times;
          </button>
        </div>
      </div>
    </div>

    <!-- 사이드바 왼쪽 하단: 사용자 가이드 다시 보기 -->
    <button
      id="guide-btn"
      class="guide-btn"
      type="button"
      title="사용자 가이드"
      aria-label="사용자 가이드 열기"
      @click="ui.openGuide()"
    >
      📖 사용자 가이드
    </button>
  </aside>
</template>
