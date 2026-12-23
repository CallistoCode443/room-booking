import axios from "axios";

type Problem = {
  code?: string;
  detail?: string;
  errors?: { field: string; message: string }[];
};

export function describeError(error: unknown) {
  const fields: Record<string, string> = {};
  if (
    !axios.isAxiosError<Problem>(error) ||
    !error.response ||
    error.response.status >= 500
  ) {
    return {
      fields,
      message: "Сервис недоступен. Проверьте соединение и попробуйте ещё раз.",
    };
  }
  const problem = error.response.data;
  for (const item of problem.errors ?? []) fields[item.field] ??= item.message;
  if (problem.code === "EMAIL_ALREADY_EXISTS")
    fields.email = "Этот email уже зарегистрирован.";
  return {
    fields,
    message: Object.keys(fields).length
      ? ""
      : problem.detail || "Не удалось выполнить запрос. Попробуйте ещё раз.",
  };
}
