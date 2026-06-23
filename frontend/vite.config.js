import { defineConfig } from "vite";
import vue from "@vitejs/plugin-vue";

// 백엔드(Spring Boot)는 정적 파일과 API를 같은 오리진(8080)에서 서빙한다.
// 개발 중에는 Vite dev 서버(5173)에서 동작하므로, API 호출(/api, /ask, /clear)을
// 8080 으로 프록시한다. 프록시는 같은 도메인(localhost)이라 HttpSession 쿠키(JSESSIONID)도
// 그대로 전달되어 /ask 의 서버 세션 추적이 개발 환경에서도 정상 동작한다.
const BACKEND = process.env.VITE_BACKEND_ORIGIN || "http://localhost:8080";

export default defineConfig({
  plugins: [vue()],
  // 정적 자원을 동일 오리진의 루트(/)에서 서빙하므로 절대 경로 기준.
  base: "/",
  server: {
    port: 5173,
    proxy: {
      "/api": { target: BACKEND, changeOrigin: true },
      "/ask": { target: BACKEND, changeOrigin: true },
      "/clear": { target: BACKEND, changeOrigin: true },
    },
  },
  build: {
    // Vite 는 frontend/dist 로 빌드하고, Maven(maven-resources-plugin)이 이를
    // target/classes/static 으로 복사해 Spring Boot jar 에 포함시킨다.
    outDir: "dist",
    emptyOutDir: true,
  },
});
