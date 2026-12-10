import { defineConfig, loadEnv } from "vite";
import react from "@vitejs/plugin-react";

export default defineConfig(({ mode }) => {
  const target =
    loadEnv(mode, process.cwd(), "GATEWAY_").GATEWAY_URL ||
    "http://127.0.0.1:8080";
  const proxy = { "/api": { target, changeOrigin: true } };
  return { plugins: [react()], server: { proxy }, preview: { proxy } };
});
