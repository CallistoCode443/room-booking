import axios, { type InternalAxiosRequestConfig } from "axios";

type Request = InternalAxiosRequestConfig & {
  retried?: boolean;
  generation?: number;
};
type Csrf = { headerName: string; token: string };

export function createClient() {
  const api = axios.create({
    baseURL: "/api/v1",
    timeout: 10000,
    withCredentials: true,
    withXSRFToken: false,
  });
  let csrf: Promise<Csrf> | undefined;
  let refreshing: Promise<void> | undefined;
  let generation = 0;

  api.interceptors.request.use(async (config: Request) => {
    config.generation = generation;
    if (!["get", "head", "options"].includes(config.method ?? "get")) {
      csrf ??= api
        .get<Csrf>("/auth/csrf")
        .then((r) => r.data)
        .finally(() => {
          csrf = undefined;
        });
      const { headerName, token } = await csrf;
      config.headers.set(headerName, token);
    }
    return config;
  });

  api.interceptors.response.use(undefined, async (error: unknown) => {
    if (
      !axios.isAxiosError(error) ||
      error.response?.status !== 401 ||
      !error.config
    )
      throw error;
    const original: Request = error.config;
    if (original.retried || original.url?.startsWith("/auth/")) throw error;

    // Поздний ответ от старого access не должен повторно ротировать уже обновлённую сессию.
    if (original.generation === generation) {
      refreshing ??= api
        .post("/auth/refresh")
        .then(() => {
          generation++;
        })
        .finally(() => {
          refreshing = undefined;
        });
      await refreshing;
    }
    original.retried = true;
    return api.request(original);
  });
  return api;
}

export const api = createClient();
