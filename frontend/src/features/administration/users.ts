import { api } from "../../shared/api/client";

export type ManagedUser = {
  id: number;
  firstName: string;
  lastName: string;
  email: string;
  role: "ADMIN" | "EMPLOYEE";
  active: boolean;
};
type Directory = {
  content: ManagedUser[];
  page: number;
  totalPages: number;
  totalElements: number;
};

export async function listUsers(page: number, size = 10) {
  return (await api.get<Directory>("/admin/users", { params: { page, size } }))
    .data;
}

export async function allUsers() {
  const first = await listUsers(0, 100);
  const users = first.content;
  for (let page = 1; page < first.totalPages; page++) {
    users.push(...(await listUsers(page, 100)).content);
  }
  return users;
}
