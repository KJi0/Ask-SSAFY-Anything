<script setup>
import { computed } from "vue";
import { renderMarkdown } from "../utils/markdown";
import FeedbackWidget from "./FeedbackWidget.vue";

const props = defineProps({
  message: { type: Object, required: true },
});

const html = computed(() => renderMarkdown(props.message.content || ""));
</script>

<template>
  <!-- 사용자 메시지: 평문 -->
  <div v-if="message.role === 'user'" class="message user">{{ message.content }}</div>

  <!-- 봇 로딩 -->
  <div v-else-if="message.pending" class="message bot loading">
    <span class="dot"></span><span class="dot"></span><span class="dot"></span>
  </div>

  <!-- 봇 메시지: 마크다운 (이스케이프 후 변환되어 XSS 안전) -->
  <div v-else class="message bot" v-html="html"></div>

  <!-- 출처 -->
  <div v-if="!message.pending && message.source" class="source-line">출처: {{ message.source }}</div>

  <!-- 피드백 위젯: 봇 메시지에 messageId 가 있을 때 -->
  <FeedbackWidget v-if="!message.pending && message.messageId != null" :message="message" />
</template>
