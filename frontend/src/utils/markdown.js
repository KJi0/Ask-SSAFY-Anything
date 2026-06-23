// 봇 답변용 경량 마크다운 렌더러.
// HTML을 먼저 이스케이프한 뒤 마크다운만 변환하므로 XSS에 안전합니다.
// (기존 script_v3.js 의 renderMarkdown 을 그대로 이식)

export function escapeHtml(str) {
  return String(str)
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

export function renderMarkdown(text) {
  const escaped = escapeHtml(text);
  const lines = escaped.split(/\r?\n/);
  const html = [];
  let listType = null; // "ul" | "ol" | null

  const closeList = () => {
    if (listType) {
      html.push(`</${listType}>`);
      listType = null;
    }
  };

  const inline = (s) =>
    s
      // 코드: `code`
      .replace(/`([^`]+)`/g, "<code>$1</code>")
      // 굵게: **text**
      .replace(/\*\*([^*]+)\*\*/g, "<strong>$1</strong>")
      // 기울임: *text* (굵게 처리 후 남은 단일 별표)
      .replace(/(^|[^*])\*([^*\n]+)\*(?!\*)/g, "$1<em>$2</em>")
      // 링크: [text](url)
      .replace(
        /\[([^\]]+)\]\((https?:\/\/[^\s)]+)\)/g,
        (_m, label, url) =>
          `<a href="${url}" target="_blank" rel="noopener noreferrer">${label}</a>`,
      );

  for (const raw of lines) {
    const line = raw.trim();
    if (line === "") {
      closeList();
      continue;
    }

    // 헤더: #, ##, ###
    const header = line.match(/^(#{1,3})\s+(.*)$/);
    if (header) {
      closeList();
      const level = header[1].length;
      html.push(`<h${level}>${inline(header[2])}</h${level}>`);
      continue;
    }

    // 순서 없는 목록: -, *, •
    const ul = line.match(/^[-*•]\s+(.*)$/);
    if (ul) {
      if (listType !== "ul") {
        closeList();
        html.push("<ul>");
        listType = "ul";
      }
      html.push(`<li>${inline(ul[1])}</li>`);
      continue;
    }

    // 순서 있는 목록: 1. 2. 3.
    const ol = line.match(/^\d+\.\s+(.*)$/);
    if (ol) {
      if (listType !== "ol") {
        closeList();
        html.push("<ol>");
        listType = "ol";
      }
      html.push(`<li>${inline(ol[1])}</li>`);
      continue;
    }

    closeList();
    html.push(`<p>${inline(line)}</p>`);
  }

  closeList();
  return html.join("");
}

export const FEEDBACK_REASONS = [
  ["NOT_FOUND", "원하는 정보 못찾음"],
  ["WRONG_ANSWER", "틀린 답변 신고"],
  ["UNCLEAR_SOURCE", "출처 불분명"],
  ["LOW_TRUST", "신뢰도 낮음"],
];

export const FEEDBACK_REASON_LABEL = {
  NOT_FOUND: "원하는 정보 못찾음",
  WRONG_ANSWER: "틀린 답변 신고",
  UNCLEAR_SOURCE: "출처 불분명",
  LOW_TRUST: "신뢰도 낮음",
};

export function formatDate(value) {
  if (!value) return "";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return "";
  return new Intl.DateTimeFormat("ko-KR", {
    timeZone: "Asia/Seoul",
    month: "2-digit",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
  }).format(date);
}
