import { defineStore } from "pinia";
import { apiFetch } from "../api/client";

// 인증 상태(토큰)와 로그인/회원가입/로그아웃/탈퇴/카카오 로그인 시작을 담당한다.
// 토큰은 기존 구현과 동일하게 localStorage 에 보관한다.
export const useAuthStore = defineStore("auth", {
  state: () => ({
    accessToken: localStorage.getItem("accessToken") || null,
  }),
  getters: {
    isLoggedIn: (s) => !!s.accessToken,
  },
  actions: {
    setTokens(accessToken, refreshToken) {
      this.accessToken = accessToken;
      localStorage.setItem("accessToken", accessToken);
      if (refreshToken) localStorage.setItem("refreshToken", refreshToken);
    },
    clearTokens() {
      this.accessToken = null;
      localStorage.removeItem("accessToken");
      localStorage.removeItem("refreshToken");
    },

    // 토큰이 만료/무효라 401 이 온 경우 정리하고 게스트 상태로 전환
    requireLogin() {
      this.clearTokens();
    },

    async login(email, password) {
      try {
        const res = await apiFetch("/api/auth/login", {
          method: "POST",
          json: true,
          body: { email, password },
        });
        const data = await res.json();
        if (res.ok) {
          this.setTokens(data.accessToken, data.refreshToken);
          return { ok: true, nickname: data.nickname };
        }
        return { ok: false, message: formatError(data, "로그인에 실패했습니다.") };
      } catch (e) {
        return { ok: false, message: "서버에 연결할 수 없습니다." };
      }
    },

    async signup(email, nickname, password) {
      try {
        const res = await apiFetch("/api/auth/signup", {
          method: "POST",
          json: true,
          body: { email, nickname, password },
        });
        const data = await res.json();
        if (res.ok) {
          this.setTokens(data.accessToken, data.refreshToken);
          return { ok: true, nickname: data.nickname };
        }
        return { ok: false, message: formatError(data, "회원가입에 실패했습니다.") };
      } catch (e) {
        return { ok: false, message: "서버에 연결할 수 없습니다." };
      }
    },

    async logout() {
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
      this.clearTokens();
    },

    // 성공 시 true. 실패 메시지는 호출부에서 alert 처리.
    async withdraw() {
      try {
        const res = await apiFetch("/api/auth/me", { method: "DELETE" });
        if (!res.ok) return { ok: false, message: "회원탈퇴에 실패했습니다. 잠시 후 다시 시도해주세요." };
      } catch (e) {
        return { ok: false, message: "서버에 연결할 수 없습니다." };
      }
      this.clearTokens();
      return { ok: true };
    },

    // 카카오 인가 URL 을 받아온다. 성공 시 { ok, url }.
    async kakaoAuthorizeUrl() {
      try {
        const res = await fetch("/api/auth/kakao/authorize-url");
        const data = await res.json();
        if (res.ok && data.authorizationUrl) {
          return { ok: true, url: data.authorizationUrl };
        }
        return { ok: false, message: (data && data.message) || "카카오 로그인을 시작할 수 없습니다." };
      } catch (e) {
        return { ok: false, message: "서버에 연결할 수 없습니다." };
      }
    },
  },
});

function formatError(data, fallback) {
  if (data && Array.isArray(data.fields) && data.fields.length > 0) {
    return data.fields.map((f) => `${f.field}: ${f.message}`).join("\n");
  }
  return (data && data.message) || fallback;
}
