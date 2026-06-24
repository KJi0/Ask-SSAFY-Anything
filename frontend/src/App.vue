<script setup>
import { onMounted, onBeforeUnmount, watch } from "vue";
import { useAuthStore } from "./stores/auth";
import { useChatStore } from "./stores/chat";
import { useUiStore } from "./stores/ui";
import AuthGate from "./components/AuthGate.vue";
import ChatStage from "./components/ChatStage.vue";
import SuggestionModal from "./components/SuggestionModal.vue";
import GuideModal from "./components/GuideModal.vue";

const auth = useAuthStore();
const chat = useChatStore();
const ui = useUiStore();

const GUIDE_DO_NOT_SHOW_KEY = "ssafyGuideDoNotShow";

// 모바일 주소창 접힘/펼침에 입력창이 화면 밖으로 밀리지 않도록
// 실제 보이는 높이(innerHeight)를 --app-height 로 반영.
function setAppHeight() {
  document.documentElement.style.setProperty("--app-height", window.innerHeight + "px");
}

function canAutoOpenGuide() {
  try {
    return localStorage.getItem(GUIDE_DO_NOT_SHOW_KEY) !== "1";
  } catch (e) {
    return true;
  }
}

function openGuideAfterLogin() {
  if (!canAutoOpenGuide()) return;
  ui.openGuide();
}

onMounted(() => {
  setAppHeight();
  window.addEventListener("resize", setAppHeight);
  window.addEventListener("orientationchange", setAppHeight);
  if (window.visualViewport) {
    window.visualViewport.addEventListener("resize", setAppHeight);
  }

  if (auth.isLoggedIn) {
    // 사용자가 "다시 보지 않기"를 선택하지 않았다면 로그인/재접속 시 가이드를 띄운다
    if (sessionStorage.getItem("showGuideAfterLogin") === "1") {
      sessionStorage.removeItem("showGuideAfterLogin");
      openGuideAfterLogin();
    } else {
      openGuideAfterLogin();
    }
    chat.loadSessions();
  }
});

watch(
  () => auth.isLoggedIn,
  (isLoggedIn, wasLoggedIn) => {
    if (!isLoggedIn || wasLoggedIn) return;
    openGuideAfterLogin();
    chat.loadSessions();
  }
);

onBeforeUnmount(() => {
  window.removeEventListener("resize", setAppHeight);
  window.removeEventListener("orientationchange", setAppHeight);
  if (window.visualViewport) {
    window.visualViewport.removeEventListener("resize", setAppHeight);
  }
});
</script>

<template>
  <!-- 라이트/다크 토글: app-container 밖, 화면 우측 상단 고정 -->
  <button
    id="theme-toggle"
    class="theme-toggle"
    type="button"
    title="라이트/다크 모드"
    aria-label="라이트/다크 모드 전환"
    :aria-pressed="String(ui.isDark)"
    @click="ui.toggleTheme()"
  >
    {{ ui.isDark ? "☀️" : "🌙" }}
  </button>

  <!-- 광고 영역: app-container 바깥 상단 배너. -->
  <div class="ad-banner" id="top-ad-banner">
    <div class="ad-slot" id="top-ad-slot">
      사용자 증가로 비용이 급증하게 되면, 이곳에 광고가 표시될 수 있습니다.
    </div>
  </div>

  <!-- 로그인 전 첫 화면 / 로그인 후 챗봇 화면 -->
  <AuthGate v-if="!auth.isLoggedIn" />
  <ChatStage v-else />

  <!-- 모달 -->
  <SuggestionModal />
  <GuideModal />
</template>
