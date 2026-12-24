<script setup lang="ts">
import { computed, ref, watch } from "vue";
import Button from "primevue/button";
import { api } from "../../shared/api/client";
import { describeError } from "../../shared/api/errors";
import { local, states } from "../bookings/booking";

type Usage = {
  roomId: number;
  roomName: string;
  bookingCount: number;
  durationSeconds: number;
};
type Utilization = { roomId: number; percent: number };
type Activity = {
  organizerId: number;
  organizerName: string;
  bookingCount: number;
};
type Meeting = {
  id: number;
  title: string;
  roomName: string;
  organizerName: string;
  startAt: string;
  endAt: string;
  finishedAt?: string;
  state: keyof typeof states;
};
type Results = {
  content: Meeting[];
  totalElements: number;
  totalPages: number;
};
const today = local(Date.now()).date;
const from = ref(today);
const to = ref(today);
const page = ref(0);
const reload = ref(0);
const error = ref("");
const data = ref<{
  rooms: (Usage & { percent: number })[];
  users: Activity[];
  cancellations: number;
}>();
const list = ref<Results>();
const total = computed(
  () =>
    data.value?.rooms.reduce((sum, row) => sum + row.durationSeconds, 0) ?? 0,
);

function duration(seconds: number) {
  const hours = Math.floor(seconds / 3600);
  const minutes = Math.floor(seconds / 60) % 60;
  const rest = seconds % 60;
  return (
    [hours && hours + " ч", minutes && minutes + " мин", rest && rest + " с"]
      .filter(Boolean)
      .join(" ") || "0 мин"
  );
}

watch(
  [from, to, reload],
  () => {
    page.value = 0;
    data.value = undefined;
  },
  { flush: "sync" },
);

watch(
  [from, to, reload, page],
  async (_, __, onCleanup) => {
    const controller = new globalThis.AbortController();
    onCleanup(() => controller.abort());
    const signal = controller.signal;
    list.value = undefined;
    error.value = "";
    if (!from.value || !to.value || from.value > to.value) {
      error.value =
        "Выберите обе даты. Начало периода должно быть не позже окончания.";
      return;
    }
    const params = { from: from.value, to: to.value };
    function get<T>(name: string, extra = {}) {
      return api
        .get<T>("/reports/" + name, { params: { ...params, ...extra }, signal })
        .then((r) => r.data);
    }
    try {
      const [results, summary] = await Promise.all([
        get<Results>("bookings", { page: page.value, size: 10 }),
        data.value
          ? null
          : Promise.all([
              get<Usage[]>("rooms"),
              get<Utilization[]>("utilization"),
              get<Activity[]>("users"),
              get<{ count: number }>("cancellations"),
            ]),
      ]);
      if (signal.aborted) return;
      if (summary) {
        const [rooms, usage, users, cancellations] = summary;
        const percentages = new Map(usage.map((r) => [r.roomId, r.percent]));
        data.value = {
          rooms: rooms.map((row) => ({
            ...row,
            percent: percentages.get(row.roomId) ?? 0,
          })),
          users,
          cancellations: cancellations.count,
        };
      }
      list.value = results;
    } catch (e) {
      if (!signal.aborted)
        error.value =
          describeError(e).message || "Не удалось загрузить отчёты.";
    }
  },
  { immediate: true },
);
</script>

<template>
  <div class="filters">
    <label
      >С<input v-model="from" type="date" required max="9999-12-31"
    /></label>
    <label
      >По<input v-model="to" type="date" required max="9999-12-31"
    /></label>
    <Button label="Обновить" outlined @click="reload++" />
  </div>
  <p>Обе даты включены. Время московское.</p>
  <p v-if="error" class="error" role="alert">{{ error }}</p>
  <p v-else-if="!data" role="status">Загружаем отчёты…</p>
  <template v-else>
    <div class="metrics">
      <div>
        Встреч без отмен<strong>{{
          data.rooms.reduce((sum, row) => sum + row.bookingCount, 0)
        }}</strong>
      </div>
      <div>
        Занято за период<strong>{{ duration(total) }}</strong>
      </div>
      <div>
        По дате отмены<strong>{{ data.cancellations }}</strong>
      </div>
    </div>
    <h2>Загрузка комнат</h2>
    <p>
      Каждый день с 08:00 до 22:00. Досрочное завершение сокращает занятое
      время.
    </p>
    <p v-if="!data.rooms.length">Комнат пока нет.</p>
    <div v-else class="scroll">
      <table aria-label="Загрузка комнат">
        <thead>
          <tr>
            <th>Комната</th>
            <th>Встречи</th>
            <th>Занято</th>
            <th>Загрузка</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="room in data.rooms" :key="room.roomId">
            <th scope="row">{{ room.roomName }}</th>
            <td>{{ room.bookingCount }}</td>
            <td>{{ duration(room.durationSeconds) }}</td>
            <td>
              <span>{{ room.percent.toLocaleString("ru-RU") }} %</span
              ><meter
                :value="room.percent"
                max="100"
                :aria-label="room.roomName"
              />
            </td>
          </tr>
        </tbody>
      </table>
    </div>
    <h2>Активность организаторов</h2>
    <p>Встречи по дате начала без отменённых.</p>
    <p v-if="!data.users.length">За этот период нет активных организаторов.</p>
    <table v-else aria-label="Активность организаторов">
      <thead>
        <tr>
          <th>Организатор</th>
          <th>Встречи</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="user in data.users" :key="user.organizerId">
          <th scope="row">
            {{ user.organizerName }} <small>№ {{ user.organizerId }}</small>
          </th>
          <td>{{ user.bookingCount }}</td>
        </tr>
      </tbody>
    </table>
    <h2>Бронирования</h2>
    <p v-if="!list" role="status">Загружаем встречи…</p>
    <p v-else-if="!list.totalElements">За этот период встреч нет.</p>
    <template v-else>
      <p>По дате начала, включая отменённые · {{ list.totalElements }}</p>
      <div class="scroll">
        <table aria-label="Бронирования">
          <thead>
            <tr>
              <th>Встреча</th>
              <th>Дата и время</th>
              <th>Комната</th>
              <th>Состояние</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="meeting in list.content" :key="meeting.id">
              <th scope="row">
                <RouterLink :to="'/bookings/' + meeting.id">{{
                  meeting.title
                }}</RouterLink>
                <small>{{ meeting.organizerName }}</small>
              </th>
              <td>
                {{ local(meeting.startAt).date }}<br />{{
                  local(meeting.startAt).time
                }}–{{ local(meeting.finishedAt ?? meeting.endAt).time }}
              </td>
              <td>{{ meeting.roomName }}</td>
              <td>{{ states[meeting.state] }}</td>
            </tr>
          </tbody>
        </table>
      </div>
      <div v-if="list.totalPages > 1" class="filters">
        <Button label="Назад" outlined :disabled="page === 0" @click="page--" />
        <span>{{ page + 1 }} из {{ list.totalPages }}</span>
        <Button
          label="Далее"
          outlined
          :disabled="page + 1 >= list.totalPages"
          @click="page++"
        />
      </div>
    </template>
  </template>
</template>
<style scoped>
.filters,
.metrics {
  display: flex;
  flex-wrap: wrap;
  gap: 14px;
  align-items: center;
  margin: 20px 0 10px;
}
label {
  display: flex;
  align-items: center;
  gap: 8px;
}
input {
  font: inherit;
  color: inherit;
  background: white;
  padding: 8px;
  border: 1px solid #cbdad7;
  border-radius: 8px;
}
.metrics div {
  flex: 1 1 155px;
  background: #eff8f5;
  border-radius: 12px;
  padding: 16px;
  color: #32665b;
}
strong {
  display: block;
  font-size: 1.5rem;
  color: #153f36;
  margin-top: 6px;
}
h2 {
  font-size: 1.25rem;
  margin: 28px 0 6px;
}
p {
  margin: 8px 0;
}
.scroll {
  overflow-x: auto;
}
table {
  width: 100%;
  border-collapse: collapse;
  font-variant-numeric: tabular-nums;
}
th,
td {
  text-align: left;
  padding: 12px 8px;
  border-bottom: 1px solid #dfe8e4;
}
thead,
small {
  font-size: 0.875rem;
  color: #576c69;
}
small,
meter {
  display: block;
  margin-top: 4px;
  font-weight: 400;
}
meter {
  width: 100%;
  min-width: 72px;
}
td {
  white-space: nowrap;
}
.scroll th {
  min-width: 100px;
}
</style>
