<script setup>
import { reactive, ref } from "vue";
import { apiFetch } from "../api/client";
import { useChatStore } from "../stores/chat";
import { useUiStore } from "../stores/ui";

const ui = useUiStore();
const chat = useChatStore();

const form = reactive({ category: "ETC", content: "", contact: "" });
const status = reactive({ cls: "modal-status", text: "" });
const submitting = ref(false);

function resetStatus() {
  status.cls = "modal-status";
  status.text = "";
}

function close() {
  ui.closeSuggestion();
}

// 모달이 열릴 때마다 상태 문구 초기화 (열림 트랜지션 대용)
function onOverlayClick(e) {
  if (e.target.classList.contains("modal-overlay")) close();
}

async function onSubmit() {
  const content = form.content.trim();
  if (!content) {
    status.cls = "modal-status error";
    status.text = "내용을 입력해주세요.";
    return;
  }

  const contact = form.contact.trim();
  const payload = {
    category: form.category || "ETC",
    content,
    contact: contact || null,
  };

  status.cls = "modal-status loading";
  status.text = "보내는 중...";
  submitting.value = true;

  try {
    const res = await apiFetch("/api/suggestions", { method: "POST", json: true, body: payload });

    if (res.status === 401) {
      close();
      chat.requireLogin();
      return;
    }

    if (res.ok) {
      status.cls = "modal-status success";
      status.text = "소중한 의견 감사합니다!";
      form.category = "ETC";
      form.content = "";
      form.contact = "";
      setTimeout(close, 1200);
    } else {
      let message = "건의사항을 보내지 못했습니다.";
      try {
        const data = await res.json();
        if (data && data.message) message = data.message;
      } catch (e) {
        /* plain text response */
      }
      status.cls = "modal-status error";
      status.text = message;
    }
  } catch (e) {
    status.cls = "modal-status error";
    status.text = "서버에 연결할 수 없습니다.";
  } finally {
    submitting.value = false;
  }
}
</script>

<template>
  <div
    v-if="ui.suggestionOpen"
    id="suggestion-modal"
    class="modal-overlay"
    @click="onOverlayClick"
    @vue:mounted="resetStatus"
  >
    <div class="modal-card" role="dialog" aria-modal="true" aria-labelledby="suggestion-modal-title">
      <div class="modal-head">
        <h2 id="suggestion-modal-title">건의사항 보내기</h2>
        <button id="suggestion-close" class="modal-close" type="button" aria-label="닫기" @click="close">×</button>
      </div>
      <form id="suggestion-form" class="modal-form" novalidate @submit.prevent="onSubmit">
        <label class="modal-label">
          유형
          <select v-model="form.category" name="category" id="suggestion-category">
            <option value="FEATURE">기능 제안</option>
            <option value="BUG">오류 신고</option>
            <option value="CONTENT">내용 / 답변 품질</option>
            <option value="ETC">기타</option>
          </select>
        </label>
        <label class="modal-label">
          내용
          <textarea
            v-model="form.content"
            name="content"
            id="suggestion-content"
            rows="5"
            maxlength="2000"
            placeholder="오류, 불편한 점, 개선 아이디어, 답변에 대한 부가설명 요청 등 어떠한 내용도 환영합니다."
            required
          ></textarea>
        </label>
        <label class="modal-label">
          회신 이메일 (선택)
          <input
            v-model="form.contact"
            type="email"
            name="contact"
            id="suggestion-contact"
            maxlength="255"
            placeholder="답변을 받고 싶다면 이메일을 남겨주세요"
          />
        </label>
        <button type="submit" class="modal-submit" :disabled="submitting">보내기</button>
        <p id="suggestion-status" :class="status.cls">{{ status.text }}</p>
      </form>
    </div>
  </div>
</template>
