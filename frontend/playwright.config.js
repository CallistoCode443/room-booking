import { defineConfig } from "@playwright/test";
import { env } from "node:process";

export default defineConfig({
  testDir: "./tests/e2e",
  testMatch: "*.e2e.js",
  timeout: 90000,
  workers: 1,
  reporter: "list",
  use: {
    baseURL: env.E2E_URL,
    actionTimeout: 10000,
    timezoneId: "Europe/Moscow",
    locale: "ru-RU",
  },
});
