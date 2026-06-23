import { defineStore } from "pinia";

// 테마(라이트/다크), 모달(건의/가이드), 모바일 사이드바, 피드백 힌트 흔들림 등
// 화면 상태를 관리한다.
export const useUiStore = defineStore("ui", {
  state: () => ({
    // <head> 인라인 스크립트가 이미 .dark 를 반영했으므로 그 값을 초기 상태로 읽는다.
    theme: document.documentElement.classList.contains("dark") ? "dark" : "light",
    suggestionOpen: false,
    guideOpen: false,
    sidebarOpen: false,
    // 값이 바뀔 때마다 피드백 힌트에 shake 애니메이션을 재적용하기 위한 카운터
    feedbackHintShake: 0,
  }),
  getters: {
    isDark: (s) => s.theme === "dark",
  },
  actions: {
    applyTheme(theme) {
      this.theme = theme;
      document.documentElement.classList.toggle("dark", theme === "dark");
    },
    toggleTheme() {
      const next = this.theme === "dark" ? "light" : "dark";
      try {
        localStorage.setItem("theme", next);
      } catch (e) {
        /* localStorage 사용 불가 시 무시 (이번 세션만 적용) */
      }
      this.applyTheme(next);
    },
    // open 생략 시 토글, true/false 지정 시 강제
    toggleSidebar(open) {
      this.sidebarOpen = open === undefined ? !this.sidebarOpen : open;
    },
    openSuggestion() {
      this.toggleSidebar(false);
      this.suggestionOpen = true;
    },
    closeSuggestion() {
      this.suggestionOpen = false;
    },
    openGuide() {
      this.toggleSidebar(false);
      this.guideOpen = true;
    },
    closeGuide() {
      this.guideOpen = false;
    },
    flashFeedbackHint() {
      this.feedbackHintShake++;
    },
  },
});
