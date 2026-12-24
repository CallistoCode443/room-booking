import { expect } from "@playwright/test";
import { env } from "node:process";
import { createHash } from "node:crypto";

export const email = "staff@example.test";
export const button = (page, name) =>
  page.getByRole("button", { name, exact: true });
export const link = (page, name) =>
  page.getByRole("link", { name, exact: true });
export const text = (page, name) => page.getByText(name, { exact: true });

export async function login(page, admin = false) {
  await page.goto("/login");
  await page.locator("#email").fill(admin ? env.ADMIN_EMAIL : email);
  await page
    .locator("#password")
    .fill(admin ? env.ADMIN_PASSWORD : env.E2E_PASSWORD);
  await page.locator("button[type=submit]").click();
  await expect(page).toHaveURL(/\/calendar$/);
}

export async function snapshot(page) {
  const read = async (path) => {
    const response = await page.request.get("/api/v1/" + path);
    expect(response.ok()).toBeTruthy();
    return response;
  };
  const profile = await (await read("users/me")).json();
  const meetings = await (await read("bookings/me")).json();
  expect(profile.firstName).toBe("Пётр");
  expect(meetings.content).toHaveLength(2);
  for (const entry of meetings.content) expect(entry.state).toBe("CANCELLED");
  const photo = await read("rooms/" + meetings.content[0].roomId + "/image");
  expect(photo.headers()["content-type"]).toMatch(/^image\//);
  const bytes = await photo.body();
  expect(bytes.length).toBeGreaterThan(0);
  return {
    profile,
    meetings,
    image: createHash("sha256").update(bytes).digest("hex"),
  };
}
