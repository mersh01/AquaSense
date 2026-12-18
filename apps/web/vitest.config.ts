import react from "@vitejs/plugin-react";
import path from "node:path";
import { defineConfig } from "vitest/config";

export default defineConfig({
  plugins: [react()],
  resolve: {
    alias: {
      "@": path.resolve(__dirname, "./src"),
      // React 19 + Vitest: production test-utils expects `React.act` on the development React build.
      "react-dom/test-utils": path.resolve(
        __dirname,
        "node_modules/react-dom/cjs/react-dom-test-utils.development.js",
      ),
    },
    dedupe: ["react", "react-dom"],
  },
  test: {
    environment: "jsdom",
    setupFiles: ["./src/test/setup.ts"],
    clearMocks: true,
    env: {
      NODE_ENV: "development",
    },
    server: {
      deps: {
        inline: ["react", "react-dom", "@testing-library/react"],
      },
    },
  },
});
