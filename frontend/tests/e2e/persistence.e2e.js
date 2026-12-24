import { test, expect } from "@playwright/test";
import { env } from "node:process";
import { readFile } from "node:fs/promises";
import { login, link, snapshot, text } from "./support.js";

test("Профиль, встречи и фотография переживают пересоздание контейнеров", async ({
  page,
}) => {
  const before = JSON.parse(await readFile(env.E2E_SNAPSHOT, "utf8"));
  await login(page);
  expect(await snapshot(page)).toEqual(before);
  await link(page, "Мои бронирования").click();
  await expect(text(page, "Обсуждение")).toBeVisible();
  await link(page, "Переговорные").click();
  await expect(page.locator(".room-card img")).toBeVisible();
});
