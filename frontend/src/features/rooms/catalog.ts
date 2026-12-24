import { ref } from "vue";
import { api } from "../../shared/api/client";
import { describeError } from "../../shared/api/errors";
import "./rooms.css";

export type Equipment = { id: number; name: string };
export type Room = {
  id: number;
  name: string;
  capacity: number;
  floor: number;
  location: string;
  description: string | null;
  equipment: Equipment[];
  active: boolean;
  hasImage: boolean;
  version: number;
};
export function photo(room: Room) {
  return `/api/v1/rooms/${room.id}/image?v=${room.version}`;
}
export async function listEquipment() {
  return (await api.get<Equipment[]>("/equipment")).data;
}
export function useRequest() {
  const busy = ref(false),
    error = ref("");
  async function run(action: () => Promise<void>) {
    if (busy.value) return;
    busy.value = true;
    error.value = "";
    try {
      await action();
    } catch (e) {
      const problem = describeError(e);
      error.value = problem.message || "Проверьте заполнение полей.";
    } finally {
      busy.value = false;
    }
  }
  return { busy, error, run };
}
