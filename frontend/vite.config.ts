import { fileURLToPath } from "node:url"

import tailwindcss from "@tailwindcss/vite"
import react from "@vitejs/plugin-react"
import { loadEnv } from "vite"
import { defineConfig } from "vitest/config"

import { parsePublicEnvironment } from "./src/shared/config/environmentSchema.ts"

export default defineConfig(({ mode }) => {
  const serverEnv = loadEnv(mode, ".", "")
  parsePublicEnvironment(serverEnv)
  const proxyTarget = serverEnv.API_PROXY_TARGET || "http://127.0.0.1:8080"
  const targetUrl = new URL(proxyTarget)

  if (targetUrl.protocol !== "http:" && targetUrl.protocol !== "https:") {
    throw new Error("API_PROXY_TARGET must use HTTP or HTTPS")
  }

  return {
    plugins: [react(), tailwindcss()],
    base: "/",
    resolve: {
      alias: {
        "@": fileURLToPath(new URL("./src", import.meta.url)),
      },
    },
    server: {
      proxy: {
        "/api": {
          target: targetUrl.origin,
          changeOrigin: false,
        },
      },
    },
    build: {
      // Production artifacts must not contain debuggable source maps. A
      // deployment may separately publish protected CI-generated maps.
      sourcemap: false,
      assetsDir: "assets",
    },
    test: {
      environment: "jsdom",
      include: ["src/**/*.{test,spec}.{ts,tsx}"],
      setupFiles: ["./src/test/setup.ts"],
      // The MSW server and app QueryClient are shared fixtures; parallel file
      // workers can reset their handlers/cache while another file is active.
      fileParallelism: false,
      clearMocks: true,
      restoreMocks: true,
    },
  }
})
