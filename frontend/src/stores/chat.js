import { defineStore } from "pinia";
import { apiFetch } from "../api/client";
import { useAuthStore } from "./auth";
import { useUiStore } from "./ui";

let keySeq = 0;
const nextKey = () => ++keySeq;

// 채팅 세션 목록 / 메시지 / 피드백 상태와 관련 동작을 담당한다.
// 메시지 객체: { key, role: 'user'|'bot', content, pending?, messageId?, rating?, reason?, source? }
export const useChatStore = defineStore("chat", {
  state: () => ({
    sessions: [],
    activeSessionId: null,
    currentSessionTitle: "새 채팅",
    messages: [],
    // 봇 답변에 대한 피드백이 아직 안 남겨졌으면 true → 다음 질문 전송 차단.
    feedbackPending: false,
    // 세션 목록이 비었을 때 표시할 안내 문구
    sessionEmptyMessage: "로그인하면 채팅 목록이 표시됩니다.",
  }),
  actions: {
    // ── 메시지 화면 헬퍼 ────────────────────────────────────────────────
    addMessage(role, content) {
      const msg = { key: nextKey(), role, content, pending: false, messageId: null, rating: null, reason: null, source: null };
      this.messages.push(msg);
      return this.messages[this.messages.length - 1];
    },
    addLoadingMessage() {
      const msg = { key: nextKey(), role: "bot", content: "", pending: true, messageId: null, rating: null, reason: null, source: null };
      this.messages.push(msg);
      return this.messages[this.messages.length - 1];
    },
    resetChatWindow(message) {
      this.messages = [];
      this.feedbackPending = false;
      this.addMessage("bot", message);
    },
    setCurrentSessionTitle(title) {
      this.currentSessionTitle = title && title.trim() ? title.trim() : "새 채팅";
    },
    renderSessionEmpty(message) {
      this.sessions = [];
      this.sessionEmptyMessage = message;
    },

    // 토큰 만료/무효(401) 처리: 게스트 상태로 전환
    requireLogin() {
      const auth = useAuthStore();
      this.activeSessionId = null;
      this.feedbackPending = false;
      auth.requireLogin();
      this.renderSessionEmpty("로그인이 필요합니다.");
    },

    // 로그아웃/탈퇴 후 공통 로컬 상태 정리
    clearLocalSession() {
      this.activeSessionId = null;
      this.feedbackPending = false;
      this.currentSessionTitle = "새 채팅";
      this.renderSessionEmpty("로그인하면 채팅 목록이 표시됩니다.");
    },

    // ── 세션 목록 ───────────────────────────────────────────────────────
    async loadSessions(selectFirst = true) {
      const auth = useAuthStore();
      if (!auth.isLoggedIn) {
        this.renderSessionEmpty("로그인하면 채팅 목록이 표시됩니다.");
        return;
      }

      try {
        const res = await apiFetch("/api/chat/sessions");
        if (res.status === 401) {
          this.requireLogin();
          return;
        }
        if (!res.ok) {
          this.renderSessionEmpty("채팅 목록을 불러오지 못했습니다.");
          return;
        }

        const sessions = await res.json();
        this.sessions = sessions;
        if (sessions.length === 0) {
          this.sessionEmptyMessage = "아직 저장된 채팅이 없습니다.";
        }

        const hasActive = sessions.some((s) => s.sessionId === this.activeSessionId);
        if (selectFirst && sessions.length > 0 && !hasActive) {
          await this.loadChatSession(sessions[0].sessionId);
        } else if (selectFirst && sessions.length === 0) {
          this.activeSessionId = null;
          this.resetChatWindow("새 채팅을 시작해보세요.");
        }
      } catch (e) {
        this.renderSessionEmpty("서버에 연결할 수 없습니다.");
      }
    },

    async createNewChat() {
      const auth = useAuthStore();
      const ui = useUiStore();
      if (!auth.isLoggedIn) {
        this.requireLogin();
        return;
      }

      try {
        const res = await apiFetch("/api/chat/sessions", { method: "POST" });
        if (res.status === 401) {
          this.requireLogin();
          return;
        }
        if (!res.ok) {
          this.addMessage("bot", "새 채팅을 만들지 못했습니다.");
          return;
        }
        const session = await res.json();
        this.activeSessionId = session.sessionId;
        this.resetChatWindow("새 채팅입니다. 궁금한 점을 물어보세요.");
        this.setCurrentSessionTitle("새 채팅");
        ui.toggleSidebar(false);
        await this.loadSessions(false);
      } catch (e) {
        this.addMessage("bot", "서버에 연결할 수 없습니다.");
      }
    },

    async loadChatSession(sessionId) {
      const auth = useAuthStore();
      const ui = useUiStore();
      if (!auth.isLoggedIn) {
        this.requireLogin();
        return;
      }

      try {
        const res = await apiFetch(`/api/chat/sessions/${sessionId}/messages`);
        if (res.status === 401) {
          this.requireLogin();
          return;
        }
        if (!res.ok) {
          this.addMessage("bot", "채팅방을 불러오지 못했습니다.");
          return;
        }
        const messages = await res.json();
        this.activeSessionId = sessionId;
        this.renderMessages(messages);
        const firstUser = messages.find((m) => m.role === "user");
        this.setCurrentSessionTitle(firstUser ? firstUser.content : "새 채팅");
        ui.toggleSidebar(false);
      } catch (e) {
        this.addMessage("bot", "서버에 연결할 수 없습니다.");
      }
    },

    async deleteSession(sessionId) {
      const auth = useAuthStore();
      if (!auth.isLoggedIn) {
        this.requireLogin();
        return;
      }
      if (!window.confirm("이 채팅방을 삭제할까요?\n\n삭제하면 목록에서 사라집니다.")) {
        return;
      }
      try {
        const res = await apiFetch(`/api/chat/sessions/${sessionId}`, { method: "DELETE" });
        if (res.status === 401) {
          this.requireLogin();
          return;
        }
        if (!res.ok) {
          alert("채팅방을 삭제하지 못했습니다.");
          return;
        }
        // 현재 보고 있던 채팅방을 삭제했다면 화면을 새 채팅 상태로 정리한다.
        if (Number(sessionId) === Number(this.activeSessionId)) {
          this.activeSessionId = null;
          this.resetChatWindow("새 채팅을 시작해보세요.");
          this.setCurrentSessionTitle("새 채팅");
        }
        await this.loadSessions(false);
      } catch (e) {
        alert("서버에 연결할 수 없습니다.");
      }
    },

    // 서버에서 받은 메시지 배열을 화면 메시지로 변환
    renderMessages(messages) {
      this.feedbackPending = false;
      if (messages.length === 0) {
        this.messages = [];
        this.addMessage("bot", "새 채팅입니다. 궁금한 점을 물어보세요.");
        return;
      }

      let lastBotIndex = -1;
      messages.forEach((m, i) => {
        if (m.role !== "user") lastBotIndex = i;
      });

      this.messages = [];
      messages.forEach((message, i) => {
        const role = message.role === "user" ? "user" : "bot";
        const msg = this.addMessage(role, message.content);
        if (role === "bot" && message.messageId != null) {
          msg.messageId = message.messageId;
          if (message.rating) {
            msg.rating = message.rating;
            msg.reason = message.reason;
          } else if (i === lastBotIndex) {
            this.feedbackPending = true;
          }
        }
      });
    },

    // ── 메시지 전송 ─────────────────────────────────────────────────────
    async sendMessage(text) {
      const ui = useUiStore();
      if (this.feedbackPending) {
        ui.flashFeedbackHint();
        return;
      }
      const userMessage = (text || "").trim();
      if (userMessage === "") return;

      this.addMessage("user", userMessage);
      const loading = this.addLoadingMessage();

      try {
        const url = `/ask?question=${encodeURIComponent(userMessage)}`;
        const res = await apiFetch(url);
        const body = await res.text();

        if (res.ok) {
          let answer = body;
          let messageId = null;
          let source = null;
          try {
            const parsed = JSON.parse(body);
            answer = parsed.answer != null ? parsed.answer : body;
            messageId = parsed.messageId != null ? parsed.messageId : null;
            source = parsed.source || null;
          } catch (e) {
            /* 구버전 평문 응답 호환 */
          }

          loading.pending = false;
          loading.content = answer;
          loading.source = source;

          if (!this.currentSessionTitle.trim() || this.currentSessionTitle === "새 채팅") {
            this.setCurrentSessionTitle(userMessage);
          }
          if (messageId != null) {
            loading.messageId = messageId;
            this.feedbackPending = true;
          }
          await this.loadSessions(false);
          return;
        }

        if (res.status === 401) {
          // 로딩 메시지 제거 후 게스트 전환
          this.messages = this.messages.filter((m) => m.key !== loading.key);
          this.requireLogin();
          return;
        }

        let data = null;
        try {
          data = JSON.parse(body);
        } catch (e) {
          /* plain text response */
        }
        loading.pending = false;
        loading.content = (data && data.message) || `요청에 실패했습니다 (HTTP ${res.status}).`;
      } catch (e) {
        loading.pending = false;
        loading.content = "서버 연결에 실패했습니다.";
      }
    },

    // ── 피드백 ──────────────────────────────────────────────────────────
    async submitFeedback(messageId, rating, reason, comment) {
      try {
        const res = await apiFetch("/api/feedback", {
          method: "POST",
          json: true,
          body: { messageId, rating, reason, comment },
        });
        if (res.status === 401) {
          this.requireLogin();
          return false;
        }
        return res.ok;
      } catch (e) {
        return false;
      }
    },

    // 위젯에서 평가가 확정되면 메시지 상태를 갱신하고 피드백 잠금을 해제
    markMessageRated(messageId, rating, reason) {
      const msg = this.messages.find((m) => m.messageId === messageId);
      if (msg) {
        msg.rating = rating;
        msg.reason = reason;
      }
      this.feedbackPending = false;
    },
  },
});
