<script setup>
import { ref, computed } from "vue";
import { useChatStore } from "../stores/chat";
import { FEEDBACK_REASONS, FEEDBACK_REASON_LABEL } from "../utils/markdown";

const props = defineProps({
  message: { type: Object, required: true },
});

const chat = useChatStore();

const reasonsOpen = ref(false); // 👎 클릭 후 사유 칩 노출
const comment = ref("");
const commentDone = ref(false); // 추가 의견 전송 완료

const messageId = computed(() => props.message.messageId);
const isRated = computed(() => !!props.message.rating);

const summaryText = computed(() => {
  if (props.message.rating === "LIKE") return "👍 도움이 됐어요";
  const label = FEEDBACK_REASON_LABEL[props.message.reason];
  return "👎 별로예요" + (label ? ` · ${label}` : "");
});

async function rateLike() {
  const ok = await chat.submitFeedback(messageId.value, "LIKE", null, null);
  if (ok) chat.markMessageRated(messageId.value, "LIKE", null);
}

async function rateDislike(reason) {
  const ok = await chat.submitFeedback(messageId.value, "DISLIKE", reason, null);
  if (ok) chat.markMessageRated(messageId.value, "DISLIKE", reason);
}

async function submitComment() {
  const text = comment.value.trim();
  if (!text) return;
  const ok = await chat.submitFeedback(messageId.value, props.message.rating, props.message.reason, text);
  if (ok) commentDone.value = true;
}
</script>

<template>
  <div class="feedback" :data-message-id="messageId">
    <!-- 미평가 상태 -->
    <template v-if="!isRated">
      <div class="fb-row">
        <span class="fb-q">이 답변이 도움이 되었나요?</span>
        <button type="button" class="fb-btn fb-up" @click="rateLike">👍</button>
        <button
          type="button"
          class="fb-btn fb-down"
          :class="{ active: reasonsOpen }"
          @click="reasonsOpen = true"
        >
          👎
        </button>
      </div>
      <div class="fb-reasons" :class="{ hidden: !reasonsOpen }">
        <button
          v-for="[value, label] in FEEDBACK_REASONS"
          :key="value"
          type="button"
          class="fb-chip"
          :data-reason="value"
          @click="rateDislike(value)"
        >
          {{ label }}
        </button>
      </div>
    </template>

    <!-- 평가 완료(잠금) 상태 -->
    <template v-else>
      <div class="fb-summary">{{ summaryText }}</div>
      <div v-if="!commentDone" class="fb-comment-wrap">
        <textarea v-model="comment" class="fb-comment" rows="2" placeholder="(선택) 의견을 더 남겨주세요"></textarea>
        <button type="button" class="fb-comment-submit" @click="submitComment">의견 보내기</button>
      </div>
      <span class="fb-done" :class="{ hidden: !commentDone }">감사합니다!</span>
    </template>
  </div>
</template>
