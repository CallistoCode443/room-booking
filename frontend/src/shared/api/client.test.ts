import { AxiosError, type InternalAxiosRequestConfig } from "axios";
import { describe, expect, it } from "vitest";
import { createClient } from "./client";

function unauthorized(config: InternalAxiosRequestConfig): never {
  throw new AxiosError("Unauthorized", "ERR_BAD_REQUEST", config, undefined, {
    data: { code: "AUTHENTICATION_REQUIRED" },
    status: 401,
    headers: {},
    statusText: "Unauthorized",
    config,
  });
}

function fixture(mode: "ok" | "denied" | "expired" = "ok") {
  const api = createClient();
  const calls: string[] = [];
  let refreshed = false;
  api.defaults.adapter = async (config) => {
    const url = config.url!;
    calls.push(url);
    expect(config.withCredentials).toBe(true);
    const response = {
      data: {},
      status: 200,
      headers: {},
      statusText: "OK",
      config,
    };
    if (url === "/auth/csrf")
      return {
        ...response,
        data: { headerName: "X-XSRF-TOKEN", token: "test-only" },
      };
    if (config.method === "post")
      expect(config.headers.get("X-XSRF-TOKEN")).toBe("test-only");
    if (url === "/auth/refresh") {
      if (mode === "denied") unauthorized(config);
      refreshed = true;
      return { ...response, status: 204 };
    }
    if (!refreshed || mode === "expired") unauthorized(config);
    return response;
  };
  return { api, calls };
}

describe("Обновление сессии", () => {
  it("разделяет одно обновление между параллельными запросами", async () => {
    const { api, calls } = fixture();
    await Promise.all([api.get("/users/me"), api.get("/other")]);
    expect(calls.filter((x) => x === "/auth/refresh")).toHaveLength(1);
    expect(calls.filter((x) => x === "/users/me")).toHaveLength(2);
    expect(calls.filter((x) => x === "/other")).toHaveLength(2);
  });
  it("не зацикливается при отказе refresh", async () => {
    const { api, calls } = fixture("denied");
    await expect(api.get("/users/me")).rejects.toBeInstanceOf(AxiosError);
    expect(calls).toEqual(["/users/me", "/auth/csrf", "/auth/refresh"]);
  });
  it("повторяет исходный запрос только один раз", async () => {
    const { api, calls } = fixture("expired");
    await expect(api.get("/users/me")).rejects.toBeInstanceOf(AxiosError);
    expect(calls).toEqual([
      "/users/me",
      "/auth/csrf",
      "/auth/refresh",
      "/users/me",
    ]);
  });
  it("не обновляет сессию при неверном пароле", async () => {
    const { api, calls } = fixture();
    await expect(api.post("/auth/login")).rejects.toBeInstanceOf(AxiosError);
    expect(calls).toEqual(["/auth/csrf", "/auth/login"]);
  });
});
