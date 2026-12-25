import { test, expect } from "@playwright/test";
import { env } from "node:process";
import { writeFile } from "node:fs/promises";
import { email, login, button, link, text, snapshot } from "./support.js";

test("Комната, бронирования сотрудника, блокировка и отчёт", async ({
  page: admin,
  browser,
  baseURL,
}) => {
  const staff = await browser.newPage({
    baseURL,
    viewport: { width: 375, height: 800 },
  });
  const date = new Intl.DateTimeFormat("sv-SE", {
    timeZone: "Europe/Moscow",
  }).format(Date.now() + 2 * 86400000);
  await test.step("Администратор создаёт комнату и загружает фото", async () => {
    await login(admin, true);
    await link(admin, "Комнаты").click();
    await button(admin, "Добавить комнату").click();
    for (const [label, value] of Object.entries({
      Название: "Нева",
      Этаж: "2",
      Вместимость: "8",
      Расположение: "Запад",
    })) {
      await admin.getByLabel(label, { exact: true }).fill(value);
    }
    await button(admin, "Сохранить").click();
    await admin
      .locator(".room-row")
      .filter({ hasText: "Нева" })
      .getByText("Изменить")
      .click();
    const upload = admin.waitForResponse(
      (r) => r.request().method() === "PUT" && r.url().includes("/image"),
    );
    const buffer = await admin.locator("h1").screenshot();
    const chooser = admin.waitForEvent("filechooser");
    await button(admin, "Загрузить фото").click();
    await (
      await chooser
    ).setFiles({ name: "room.png", mimeType: "image/png", buffer });
    expect((await upload).status()).toBe(200);
    await expect(button(admin, "Заменить фото")).toBeEnabled();
    await expect(admin.locator(".room-photo img")).toBeVisible();
  });
  await test.step("Сотрудник регистрируется и меняет профиль", async () => {
    await staff.goto("/register");
    for (const [id, value] of Object.entries({
      email,
      firstName: "Иван",
      lastName: "Иванов",
      password: env.E2E_PASSWORD,
      confirmation: env.E2E_PASSWORD,
    })) {
      await staff.locator("#" + id).fill(value);
    }
    await staff.locator("button[type=submit]").click();
    await expect(staff).toHaveURL("/login?registered=1");
    await login(staff);
    await staff.goto("/admin/reports");
    await expect(staff).toHaveURL(/\/calendar$/);
    await link(staff, "Мой профиль").click();
    await staff.getByLabel("Имя", { exact: true }).fill("Пётр");
    await button(staff, "Сохранить профиль").click();
    await expect(staff.locator(".identity")).toContainText("Пётр");
  });

  async function book(title, overflow = false) {
    await link(staff, "Найти комнату").click();
    await staff.getByLabel("Дата", { exact: true }).fill(date);
    await staff.getByLabel("Начало").selectOption("14:00");
    await staff.getByLabel("Окончание").selectOption("15:00");
    await button(staff, "Найти свободные комнаты").click();
    await link(staff, "Забронировать 14:00–15:00").click();
    await staff.getByLabel("Название встречи").fill(title);
    if (overflow) await staff.getByLabel(/Количество участников/).fill("12");
    await button(
      staff,
      overflow ? "Всё равно сохранить" : "Забронировать",
    ).click();
    await expect(text(staff, "Запланирована")).toBeVisible();
  }

  await test.step("Поиск, превышение вместимости, изменение, отмена и повторная бронь", async () => {
    await book("План", true);
    await button(staff, "Изменить").click();
    await staff.getByLabel("Название встречи").fill("Новый план");
    await button(staff, "Всё равно сохранить").click();
    await expect(text(staff, "Новый план")).toBeVisible();
    staff.once("dialog", (dialog) => dialog.accept());
    await button(staff, "Отменить встречу").click();
    await expect(text(staff, "Отменена")).toBeVisible();
    await book("Обсуждение");
  });

  await test.step("Блокировка отзывает сессию и отменяет встречу", async () => {
    await link(admin, "Пользователи").click();
    const person = admin.locator("article").filter({ hasText: email });
    admin.once("dialog", (dialog) => dialog.accept());
    await button(person, "Заблокировать").click();
    await expect(text(person, "Заблокирован")).toBeVisible();
    await staff.reload();
    await expect(staff).toHaveURL(/\/login$/);
    admin.once("dialog", (dialog) => dialog.accept());
    await button(person, "Разблокировать").click();
    await expect(text(person, "Активен")).toBeVisible();
    await login(staff);
    await writeFile(env.E2E_SNAPSHOT, JSON.stringify(await snapshot(staff)));
  });

  await test.step("Отчёт показывает обе отмены и нулевую загрузку", async () => {
    await link(admin, "Отчёты").click();
    await admin.locator("input[type=date]").last().fill(date);
    await expect(admin.locator(".metrics strong")).toHaveText([
      "0",
      "0 мин",
      "2",
    ]);
    const rows = admin
      .getByRole("table", { name: "Бронирования" })
      .locator("tbody tr");
    await expect(rows).toHaveCount(2);
    await expect(rows.filter({ hasText: "Отменена" })).toHaveCount(2);
  });
  await staff.close();
});
