<script setup>
import { ref, watch } from "vue";
import { useUiStore } from "../stores/ui";

const ui = useUiStore();
const doNotShowAgain = ref(false);
const GUIDE_DO_NOT_SHOW_KEY = "ssafyGuideDoNotShow";

function getStoredDoNotShowAgain() {
  try {
    return localStorage.getItem(GUIDE_DO_NOT_SHOW_KEY) === "1";
  } catch (e) {
    return false;
  }
}

function saveDoNotShowAgain() {
  if (!doNotShowAgain.value) return;
  try {
    localStorage.setItem(GUIDE_DO_NOT_SHOW_KEY, "1");
  } catch (e) {
    /* localStorage 사용 불가 시 저장하지 않고 닫기만 수행 */
  }
}

function close() {
  saveDoNotShowAgain();
  ui.closeGuide();
}

function onOverlayClick(e) {
  if (e.target.classList.contains("modal-overlay")) close();
}

watch(
  () => ui.guideOpen,
  (isOpen) => {
    if (isOpen) doNotShowAgain.value = getStoredDoNotShowAgain();
  }
);
</script>

<template>
  <div v-if="ui.guideOpen" id="guide-modal" class="modal-overlay" @click="onOverlayClick">
    <div class="modal-card guide-card" role="dialog" aria-modal="true" aria-labelledby="guide-modal-title">
      <div class="modal-head">
        <h2 id="guide-modal-title">Ask SSAFY Anything! 사용 가이드</h2>
        <button id="guide-close" class="modal-close" type="button" aria-label="닫기" @click="close">×</button>
      </div>

      <p class="guide-intro"></p>
      <ol class="guide-list">
        <li>
          <span class="guide-step-title">누가 만들었나요?</span>
          SSAFY 15기 광주캠퍼스 교육생 3인이 만들었어요.
        </li>
        <li>
          <span class="guide-step-title">SSAFY 사무국과 관련 있나요?</span>
          SSAFY 사무국과는 전혀 무관한 개인 프로젝트입니다. 프로젝트의 검증을 위해 강사님의 검수와 도움을 받았으며,
          채팅을 통해 입력되는 정보는 사무국을 포함해 외부에 절대 공유되지 않습니다. 채팅 메시지에 대한 피드백을 통해 더
          정확한 답변을 제공하기 위한 용도로만 사용됩니다.
        </li>
        <li>
          <span class="guide-step-title">어떤 정보를 얻을 수 있고, 답변 로직이 어떻게 되나요?</span>
          싸피는 대외비에 민감하기 때문에, SSAFY 내부 자료는 일절 사용하지 않았어요. 오픈채팅방 내의 채팅데이터(2025년
          11월~5월 정보)를 활용했고, 공개된 SSAFY 관련 웹사이트와 블로그 글을 크롤링했습니다. 답변은 이 데이터셋과
          사용자가 입력한 질문을 바탕으로 모두 구글의 Gemini API를 통해 생성됩니다.
        </li>
        <li>
          <span class="guide-step-title">기능 설명</span>
          - chatGpt, claude와 유사합니다. 새 채팅을 눌러 채팅방을 생성하고, 채팅 메시지를 보낼 수 있습니다.
          <br />
          - 단일 메시지마다 객관식 피드백을 보내야 다음 질문이 가능하도록 했습니다. (답변 정확도 개선을 위함입니다 !) -
          오류나 건의사항, 질문 등이 있다면 사이드바의 📝 버튼으로 의견을 보내주세요! 보안취약점, 개선아이디어 등 어떤
          내용이든 가능합니다.
          <br />
          - 오른쪽 위 🌙 버튼으로 라이트/다크 모드를 바꿀 수 있어요.
        </li>
      </ol>

      <p class="guide-tip">
        이 가이드는 언제든 왼쪽 아래 <strong>📖 사용자 가이드</strong> 버튼으로 다시 볼 수 있습니다.
      </p>

      <label class="guide-skip-row">
        <input v-model="doNotShowAgain" type="checkbox" />
        <span>다시 보지 않기</span>
      </label>

      <button id="guide-start-btn" class="modal-submit" type="button" @click="close">챗봇 시작하기</button>
    </div>
  </div>
</template>
