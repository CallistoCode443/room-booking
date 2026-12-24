<script setup lang="ts">
import { ref, watch, onMounted } from "vue";
import Button from "primevue/button";
import Tag from "primevue/tag";
import { api } from "../../shared/api/client";
import { describeError } from "../../shared/api/errors";
import { type Booking, states, local } from "./booking";

import { allUsers, type ManagedUser } from "../administration/users";
import type { Room } from "../rooms/catalog";
const { administration = false } = defineProps<{ administration?: boolean }>();
const rooms = ref<Room[]>([]);
const users = ref<ManagedUser[]>([]);
const roomId = ref<number | "">("");
const organizerId = ref<number | "">("");
const filterError = ref("");
onMounted(async () => {
  if (!administration) return;
  try {
    const [catalog, directory] = await Promise.all([
      api.get<Room[]>("/rooms?includeInactive=true"),
      allUsers(),
    ]);
    rooms.value = catalog.data;
    users.value = directory;
  } catch (e) {
    filterError.value =
      describeError(e).message || "Не удалось загрузить фильтры.";
  }
});
type State = keyof typeof states;
type Results = {
  content: (Booking & { state: State })[];
  totalPages: number;
  totalElements: number;
};
const severity = {
  SCHEDULED: "info",
  IN_PROGRESS: "success",
  FINISHED_EARLY: "warn",
  COMPLETED: "secondary",
  CANCELLED: "danger",
} as const;
const state = ref<State | "">("");
const page = ref(0);
const reload = ref(0);
const result = ref<Results>();
const error = ref("");
watch(
  [state, roomId, organizerId, page, reload],
  async (_, __, onCleanup) => {
    const controller = new globalThis.AbortController();
    onCleanup(() => controller.abort());
    result.value = undefined;
    error.value = "";
    try {
      const { data } = await api.get<Results>(
        administration ? "/bookings" : "/bookings/me",
        {
          params: {
            state: state.value || undefined,
            roomId: roomId.value || undefined,
            organizerId: organizerId.value || undefined,
            page: page.value,
            size: 10,
          },
          signal: controller.signal,
        },
      );
      if (controller.signal.aborted) return;
      if (page.value > 0 && page.value >= data.totalPages) {
        page.value = Math.max(0, data.totalPages - 1);
        return;
      }
      result.value = data;
    } catch (e) {
      if (!controller.signal.aborted)
        error.value =
          describeError(e).message || "Не удалось получить бронирования.";
    }
  },
  { immediate: true },
);
</script>
<template>
  <div class="tools">
    <label
      >Состояние
      <select v-model="state" @change="page = 0">
        <option value="">Все встречи</option>
        <option v-for="(label, key) in states" :key="key" :value="key">
          {{ label }}
        </option>
      </select>
    </label>
    <template v-if="administration">
      <label
        >Организатор<select v-model="organizerId" @change="page = 0">
          <option value="">Все организаторы</option>
          <option v-for="user in users" :key="user.id" :value="user.id">
            {{ user.firstName }} {{ user.lastName }} · {{ user.email }}
          </option>
        </select></label
      >
      <label
        >Комната<select v-model="roomId" @change="page = 0">
          <option value="">Все комнаты</option>
          <option v-for="room in rooms" :key="room.id" :value="room.id">
            {{ room.name }}
          </option>
        </select></label
      >
    </template>
    <Button text label="Обновить" @click="reload++" />
  </div>
  <p v-if="filterError" class="error" role="alert">{{ filterError }}</p>
  <p v-if="error" class="error" role="alert">{{ error }}</p>
  <p v-else-if="!result" role="status">Загружаем бронирования…</p>
  <template v-else-if="!result.content.length">
    <p role="status">
      {{
        administration
          ? "Бронирований по заданным условиям нет."
          : state
            ? "Встреч с таким состоянием нет."
            : "У вас пока нет бронирований."
      }}
    </p>
    <RouterLink v-if="!administration" to="/search"
      >Найти свободную комнату</RouterLink
    >
  </template>
  <template v-else>
    <p>Всего встреч — {{ result.totalElements }} · Время московское</p>
    <RouterLink
      v-for="event in result.content"
      :key="event.id"
      class="entry"
      :to="'/bookings/' + event.id"
    >
      <div>
        <strong>{{ event.title }}</strong>
        <p v-if="administration">Организатор — {{ event.organizerName }}</p>
        <p>
          {{ event.roomName }} ·
          {{ local(event.startAt).date.split("-").reverse().join(".") }}
        </p>
        <p>
          {{ local(event.startAt).time }}–{{
            local(event.finishedAt ?? event.endAt).time
          }}
        </p>
      </div>
      <Tag :severity="severity[event.state]" :value="states[event.state]" />
    </RouterLink>
    <div class="pages" v-if="result.totalPages > 1">
      <Button outlined label="Назад" :disabled="page === 0" @click="page--" />
      <span>{{ page + 1 }} из {{ result.totalPages }}</span>
      <Button
        outlined
        label="Далее"
        :disabled="page + 1 >= result.totalPages"
        @click="page++"
      />
    </div>
  </template>
</template>
<style scoped>
.tools,
.entry,
.pages {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: center;
  justify-content: space-between;
}
.tools {
  margin: 20px 0;
  align-items: end;
  justify-content: start;
}
label {
  min-width: 0;
  max-width: min(100%, 290px);
}
select {
  display: block;
  padding: 9px 12px;
  border: 1px solid #cbdad7;
  background: white;
  color: inherit;
  font: inherit;
  border-radius: 8px;
  margin-top: 4px;
  max-width: 100%;
}
.entry {
  border-top: 1px solid #dfe8e4;
  margin-top: 12px;
  padding: 14px 0 2px;
}
.entry strong {
  font-size: 18px;
}
.entry p {
  font-size: 14px;
  font-weight: 400;
}
.entry:hover {
  text-decoration: none;
}
.entry:hover strong {
  text-decoration: underline;
}
.pages {
  margin-top: 24px;
}
</style>
