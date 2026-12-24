<script setup lang="ts">
import { computed, ref, watch, onUnmounted } from "vue";
import { useRoute, useRouter } from "vue-router";
import Button from "primevue/button";
import { api } from "../../shared/api/client";
import { describeError } from "../../shared/api/errors";
import { useSession } from "../auth/store";
import { instant, local, slots, type Booking } from "../bookings/booking";
import type { Room } from "../rooms/catalog";
import { changeDay, timeline } from "./schedule";

type Day = { date: string; rooms: Room[]; bookings: Booking[] };
const route = useRoute(),
  router = useRouter(),
  session = useSession();
const now = ref(Date.now());
const today = computed(() => local(now.value).date);
const date = computed(() => String(route.query.date || today.value));
const selected = ref(Number(route.query.roomId));
const day = ref<Day>();
const error = ref("");
const reload = ref(0);
const timer = globalThis.setInterval(() => {
  now.value = Date.now();
}, 15000);
onUnmounted(() => globalThis.clearInterval(timer));
watch(
  [date, reload],
  async ([value], _, onCleanup) => {
    const controller = new globalThis.AbortController();
    onCleanup(() => controller.abort());
    day.value = undefined;
    error.value = "";
    try {
      const { data } = await api.get<Day>("/calendar", {
        params: { date: value },
        signal: controller.signal,
      });
      if (controller.signal.aborted) return;
      if (!data.rooms.some((r) => r.id === selected.value))
        selected.value = data.rooms[0]?.id;
      day.value = data;
    } catch (e) {
      if (!controller.signal.aborted)
        error.value = describeError(e).message || "Проверьте выбранную дату.";
    }
  },
  { immediate: true },
);
function choose(value: string) {
  if (value) router.replace({ path: "/calendar", query: { date: value } });
}
const columns = computed(() => {
  const current = day.value;
  if (!current) return [];
  const groups = new Map<number, Booking[]>();
  for (const event of current.bookings) {
    const group = groups.get(event.roomId) ?? [];
    group.push(event);
    groups.set(event.roomId, group);
  }
  return current.rooms.map((room) => ({
    room,
    ...timeline(current.date, groups.get(room.id) ?? []),
  }));
});
const rows = computed(() =>
  slots.slice(0, -1).map((start, index) => ({
    start,
    end: slots[index + 1],
    index,
    enabled:
      date.value <= changeDay(today.value, 30) &&
      Date.parse(instant(date.value, start)) >= now.value,
  })),
);
</script>
<template>
  <div class="tools">
    <Button
      label="‹"
      outlined
      aria-label="Предыдущий день"
      :disabled="!day"
      @click="choose(changeDay(date, -1))"
    />
    <input
      type="date"
      aria-label="Дата расписания"
      :value="date"
      @change="choose(($event.target as globalThis.HTMLInputElement).value)"
    />
    <Button
      label="›"
      outlined
      aria-label="Следующий день"
      :disabled="!day"
      @click="choose(changeDay(date, 1))"
    />
    <Button label="Сегодня" outlined @click="choose(today)" />
    <Button label="Обновить" text @click="reload++" />
  </div>
  <p v-if="error" role="alert" class="error">{{ error }}</p>
  <p v-else-if="!day" role="status">Загружаем расписание…</p>
  <p v-else-if="!columns.length">В каталоге пока нет активных переговорных.</p>
  <template v-else>
    <div class="legend">
      <span>Москва · шаг 15 мин</span><span class="mine">Мои встречи</span
      ><span class="other">Другие встречи</span>
    </div>
    <label class="picker"
      >Переговорная<select v-model="selected">
        <option v-for="room in day.rooms" :key="room.id" :value="room.id">
          {{ room.name }} · {{ room.capacity }} чел.
        </option>
      </select></label
    >
    <div class="schedule" :style="{ '--rooms': columns.length }">
      <div class="time-axis">
        <div class="heading">МСК</div>
        <div class="track">
          <span v-for="time in slots.slice(0, -1)" :key="time">{{ time }}</span>
        </div>
        <div class="closing">22:00</div>
      </div>
      <div
        class="column"
        v-for="{ room, blocks, occupied } in columns"
        :key="room.id"
        :class="{ selected: room.id === selected }"
      >
        <div class="heading">
          <RouterLink :to="'/rooms/' + room.id">{{
            room.name
          }}</RouterLink><small
            >Этаж {{ room.floor }} · {{ room.capacity }} чел.</small
          >
        </div>
        <div class="track">
          <div
            class="slot"
            v-for="row in rows"
            :key="row.index"
            :class="{ past: !row.enabled }"
          >
            <RouterLink
              v-if="row.enabled && !occupied.has(row.index)"
              :aria-label="room.name + ' ' + row.start + '–' + row.end"
              :to="{
                path: '/bookings/new',
                query: {
                  roomId: room.id,
                  date,
                  start: row.start,
                  end: row.end,
                },
              }"
              ><span>+ {{ row.start }}</span></RouterLink
            >
          </div>
          <RouterLink
            v-for="{ event, from, to, range } in blocks"
            :key="event.id"
            class="meeting"
            :class="
              event.organizerId === session.profile?.id ? 'mine' : 'other'
            "
            :style="{
              top: `calc(var(--step) * ${from})`,
              height: `calc(var(--step) * ${to - from})`,
            }"
            :to="'/bookings/' + event.id"
            :title="range + ' · ' + event.title + ' · ' + event.organizerName"
          >
            <strong>{{ event.title }}</strong><small
              >{{ range }} · {{ event.organizerName }}</small
            >
          </RouterLink>
        </div>
      </div>
    </div>
  </template>
</template>
<style scoped>
.tools,
.legend {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  margin-bottom: 16px;
}
.tools input,
.picker select {
  background: white;
  border: 1px solid #cbdad7;
  border-radius: 8px;
  padding: 8px;
  font: inherit;
  color: inherit;
  min-width: 0;
  max-width: 100%;
}
.legend {
  color: #576c69;
  font-size: 14px;
}
.legend span {
  padding: 4px 8px;
  border-radius: 6px;
}
.mine {
  color: #065847;
  background: #c6f4e3;
  --accent: #00846c;
}
.other {
  color: #27446c;
  background: #e1ebff;
  --accent: #668bc1;
}
.picker {
  display: none;
}
.schedule {
  display: grid;
  grid-template-columns: 66px repeat(var(--rooms), minmax(190px, 1fr));
  border: 1px solid #dfe8e4;
  border-radius: 12px;
  max-height: 65vh;
  overflow: auto;
  --step: 42px;
}
.heading {
  position: sticky;
  top: 0;
  background: #f4f8f6;
  z-index: 2;
  height: 66px;
  display: grid;
  align-content: center;
  padding: 0 12px;
  border-bottom: 1px solid #dfe8e4;
}
.heading a,
.meeting strong,
.meeting small {
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  display: block;
}
.heading small {
  color: #576c69;
}
.column {
  border-left: 1px solid #dfe8e4;
  min-width: 0;
}
.time-axis {
  position: sticky;
  left: 0;
  z-index: 3;
  font-size: 13px;
  font-variant-numeric: tabular-nums;
  background: #f4f8f6;
  text-align: center;
}
.track {
  display: grid;
  grid-template-rows: repeat(56, var(--step));
  position: relative;
}
.track > span,
.closing {
  padding-top: 4px;
  color: #57716c;
}
.closing {
  height: 30px;
}
.track > span:nth-child(4n + 1) {
  font-weight: 700;
  color: #173936;
}
.slot {
  border-bottom: 1px dashed #e2ebe7;
}
.slot:nth-child(4n) {
  border-bottom: 1px solid #ccddd6;
}
.past {
  background: #f8faf9;
}
.slot a {
  display: grid;
  place-items: center;
  height: 100%;
  font-size: 14px;
}
.slot a span {
  opacity: 0;
}
.slot a:is(:hover, :focus-visible) {
  background: #e4f7f0;
  text-decoration: none;
}
.slot a:is(:hover, :focus-visible) span {
  opacity: 1;
}
.meeting {
  position: absolute;
  inset-inline: 3px;
  overflow: hidden;
  padding: 0 7px;
  border-radius: 6px;
  border-left: 4px solid var(--accent);
  box-shadow: inset 0 -1px white;
  font-size: 14px;
  line-height: 20px;
}
.meeting small {
  font-weight: 500;
}
@media (max-width: 800px) {
  .picker {
    display: grid;
    gap: 6px;
    margin-bottom: 12px;
  }
  .column:not(.selected) {
    display: none;
  }
  .schedule {
    grid-template-columns: 56px minmax(0, 1fr);
  }
  .slot a span {
    opacity: 1;
    font-weight: 400;
  }
  .tools input {
    font-size: 14px;
  }
}
</style>
