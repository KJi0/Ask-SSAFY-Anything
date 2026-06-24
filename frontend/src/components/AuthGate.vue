<script setup>
import { ref, reactive } from "vue";
import { useAuthStore } from "../stores/auth";
import { useChatStore } from "../stores/chat";
import { useUiStore } from "../stores/ui";

const auth = useAuthStore();
const chat = useChatStore();
const ui = useUiStore();

const activeTab = ref("login"); // 'login' | 'signup'

const login = reactive({ email: "", password: "" });
const signup = reactive({ email: "", nickname: "", password: "", agreePrivacy: false });

// 상태 문구: { cls: '' | 'loading' | 'success' | 'error', text }
const loginStatus = reactive({ cls: "", text: "" });
const signupStatus = reactive({ cls: "", text: "" });

function showTab(tab) {
  activeTab.value = tab;
}

async function onLogin() {
  loginStatus.cls = "loading";
  loginStatus.text = "로그인 중...";
  const result = await auth.login(login.email, login.password);
  if (result.ok) {
    loginStatus.cls = "success";
    loginStatus.text = `${result.nickname}님, 환영합니다.`;
    login.email = "";
    login.password = "";
    ui.openGuide();
    await chat.loadSessions();
  } else {
    loginStatus.cls = "error";
    loginStatus.text = result.message;
  }
}

async function onSignup() {
  if (!signup.agreePrivacy) {
    signupStatus.cls = "error";
    signupStatus.text = "개인정보처리방침에 동의해야 가입할 수 있습니다.";
    return;
  }
  signupStatus.cls = "loading";
  signupStatus.text = "처리 중...";
  const result = await auth.signup(signup.email, signup.nickname, signup.password);
  if (result.ok) {
    signupStatus.cls = "success";
    signupStatus.text = `${result.nickname}님, 가입을 환영합니다.`;
    signup.email = "";
    signup.nickname = "";
    signup.password = "";
    signup.agreePrivacy = false;
    ui.openGuide();
    await chat.loadSessions();
  } else {
    signupStatus.cls = "error";
    signupStatus.text = result.message;
  }
}

async function onKakao() {
  const result = await auth.kakaoAuthorizeUrl();
  if (result.ok) {
    window.location.href = result.url;
  } else {
    loginStatus.cls = "error";
    loginStatus.text = result.message;
  }
}
</script>

<template>
  <div id="auth-gate" class="auth-gate">
    <div class="auth-card">
      <div class="auth-brand">
        <p class="eyebrow">SSAFY AI 챗봇</p>
        <h1>Ask SSAFY Anything!</h1>
        <p class="auth-sub">로그인하고 챗봇을 이용해보세요.</p>
      </div>

      <div class="auth-tabs">
        <button
          id="tab-login"
          class="auth-tab"
          :class="{ active: activeTab === 'login' }"
          type="button"
          @click="showTab('login')"
        >
          로그인
        </button>
        <button
          id="tab-signup"
          class="auth-tab"
          :class="{ active: activeTab === 'signup' }"
          type="button"
          @click="showTab('signup')"
        >
          회원가입
        </button>
      </div>

      <form
        v-show="activeTab === 'login'"
        id="login-form"
        class="auth-form"
        novalidate
        @submit.prevent="onLogin"
      >
        <input v-model="login.email" type="email" name="email" placeholder="이메일" required maxlength="255" />
        <input v-model="login.password" type="password" name="password" placeholder="비밀번호" required />
        <button type="submit">로그인</button>
        <p id="login-status" :class="loginStatus.cls">{{ loginStatus.text }}</p>
      </form>

      <form
        v-show="activeTab === 'signup'"
        id="signup-form"
        class="auth-form"
        novalidate
        @submit.prevent="onSignup"
      >
        <input v-model="signup.email" type="email" name="email" placeholder="이메일" required maxlength="255" />
        <input
          v-model="signup.nickname"
          type="text"
          name="nickname"
          placeholder="닉네임 (2~40자)"
          required
          minlength="2"
          maxlength="40"
        />
        <input
          v-model="signup.password"
          type="password"
          name="password"
          placeholder="비밀번호 (영문+숫자 8~20자)"
          required
          minlength="8"
          maxlength="20"
        />
        <label class="agree-row">
          <input v-model="signup.agreePrivacy" type="checkbox" name="agreePrivacy" id="agree-privacy" required />
          <span
            ><a href="/privacy.html" target="_blank" rel="noopener">개인정보처리방침</a>에 동의합니다.</span
          >
        </label>
        <button type="submit">가입하기</button>
        <p id="signup-status" :class="signupStatus.cls">{{ signupStatus.text }}</p>
      </form>

      <div class="auth-divider"><span>또는</span></div>

      <button id="kakao-login-btn" class="kakao-btn" type="button" @click="onKakao">
        <span class="kakao-icon" aria-hidden="true">
          <svg viewBox="0 0 18 18" width="18" height="18">
            <path
              fill="#000000"
              d="M9 1.5C4.86 1.5 1.5 4.13 1.5 7.37c0 2.06 1.37 3.87 3.43 4.92-.15.53-.55 1.98-.63 2.29-.1.39.14.38.3.28.13-.08 2.03-1.38 2.85-1.94.34.05.69.07 1.05.07 4.14 0 7.5-2.63 7.5-5.87S13.14 1.5 9 1.5Z"
            />
          </svg>
        </span>
        카카오로 로그인
      </button>

      <p class="kakao-consent">
        카카오로 로그인하면
        <a href="/privacy.html" target="_blank" rel="noopener">개인정보처리방침</a>에 동의한 것으로 간주합니다.
      </p>
    </div>
  </div>
</template>
