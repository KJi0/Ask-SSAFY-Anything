// fetch 래퍼: 액세스 토큰을 Authorization 헤더로 자동 첨부한다.
// credentials 는 기본값(same-origin)을 유지해 /ask 의 HttpSession 쿠키(JSESSIONID)가
// 함께 전송되도록 한다. (개발 시 Vite 프록시도 같은 localhost 도메인이라 쿠키가 유지된다.)

export function getToken() {
  return localStorage.getItem("accessToken");
}

export function authHeaders(extra = {}) {
  const token = getToken();
  return token ? { ...extra, Authorization: "Bearer " + token } : extra;
}

// 공통 요청 헬퍼. json=true 면 Content-Type 헤더를 추가한다.
export function apiFetch(url, { method = "GET", json = false, body, headers = {} } = {}) {
  const finalHeaders = authHeaders({
    ...(json ? { "Content-Type": "application/json" } : {}),
    ...headers,
  });
  return fetch(url, {
    method,
    headers: finalHeaders,
    body: body != null ? (json ? JSON.stringify(body) : body) : undefined,
  });
}
