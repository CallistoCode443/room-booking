import axios from "axios";
import { defineStore } from "pinia";
import { ref } from "vue";
import { api } from "../../shared/api/client";

export type Credentials = { email: string; password: string };
export type Registration = Credentials & {
  firstName: string;
  lastName: string;
};
type Profile = Omit<Registration, "password"> & {
  id: number;
  role: "EMPLOYEE" | "ADMIN";
};

export const useSession = defineStore("session", () => {
  const profile = ref<Profile | null>(null);
  const unavailable = ref(false);

  async function restore() {
    unavailable.value = false;
    try {
      profile.value = (await api.get<Profile>("/users/me")).data;
    } catch (error) {
      profile.value = null;
      unavailable.value =
        !axios.isAxiosError(error) || error.response?.status !== 401;
    }
  }

  async function login(form: Credentials) {
    profile.value = (await api.post<Profile>("/auth/login", form)).data;
    unavailable.value = false;
  }

  async function register(form: Registration) {
    await api.post("/auth/register", form);
  }

  async function rename(firstName: string, lastName: string) {
    profile.value = (
      await api.patch<Profile>("/users/me", { firstName, lastName })
    ).data;
  }

  async function changePassword(currentPassword: string, newPassword: string) {
    await api.put("/users/me/password", { currentPassword, newPassword });
    profile.value = null;
  }

  async function logout() {
    await api.post("/auth/logout");
    profile.value = null;
  }

  return {
    profile,
    unavailable,
    restore,
    login,
    register,
    rename,
    changePassword,
    logout,
  };
});
