<script setup lang="ts">
import { ref, onMounted, onUnmounted } from "vue";
import { useRoute } from "vue-router";
import Button from "primevue/button";
import Tag from "primevue/tag";
import BookingForm from "./BookingForm.vue";
import { type Booking, local, states } from "./booking";
import { api } from "../../shared/api/client";
import { describeError } from "../../shared/api/errors";

const id = useRoute().params.id;
const booking = ref<Booking>();
const editing = ref(false),
  busy = ref(false),
  error = ref("");
const path = "/bookings/" + id;
let timer: ReturnType<typeof globalThis.setTimeout>;
function display(value: Booking) {
  booking.value = value;
  editing.value = false;
  error.value = "";
  globalThis.clearTimeout(timer);
  const boundary =
    value.state === "SCHEDULED"
      ? value.startAt
      : value.state === "IN_PROGRESS"
        ? value.endAt
        : null;
  if (boundary) {
    const delay = Date.parse(boundary) - Date.now();
    timer = globalThis.setTimeout(
      () => {
        if (!editing.value && !busy.value) load();
      },
      Math.max(5000, Math.min(delay + 1000, 2147483647)),
    );
  }
}
async function load(action?: "cancel" | "finish") {
  if (busy.value) return;
  if (
    action === "cancel" &&
    !globalThis.confirm("Отменить встречу и освободить комнату?")
  )
    return;
  busy.value = true;
  try {
    const response = action
      ? await api.post<Booking>(path + "/" + action, {
          version: booking.value?.version,
        })
      : await api.get<Booking>(path);
    display(response.data);
  } catch (e) {
    error.value = describeError(e).message || "Не удалось загрузить встречу.";
  } finally {
    busy.value = false;
  }
}
onMounted(() => {
  if (id) load();
});
onUnmounted(() => globalThis.clearTimeout(timer));
</script>
<template>
  <BookingForm
    v-if="!id || editing"
    :booking="booking"
    @saved="display"
    @close="
      editing = false;
      load();
    "
  />
  <template v-else>
    <p v-if="busy" role="status">Обновляем встречу…</p>
    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <article v-if="booking">
      <h2>{{ booking.title }}</h2>
      <div><Tag v-if="booking.state" :value="states[booking.state]" /></div>
      <strong
        >{{ booking.roomName }} ·
        {{ local(booking.startAt).date.split("-").reverse().join(".") }}</strong
      >
      <p>
        {{ local(booking.startAt).time }}–{{ local(booking.endAt).time }} по
        Москве
      </p>
      <p v-if="booking.finishedAt">
        Фактическое окончание в {{ local(booking.finishedAt).time }}
      </p>
      <p>Организатор — {{ booking.organizerName }}</p>
      <p v-if="booking.participantsCount">
        Участников — {{ booking.participantsCount }}
      </p>
      <p v-if="booking.description" class="description">
        {{ booking.description }}
      </p>
      <div class="actions">
        <template v-if="booking.state === 'SCHEDULED'">
          <Button label="Изменить" :disabled="busy" @click="editing = true" />
          <Button
            label="Отменить встречу"
            severity="danger"
            outlined
            :disabled="busy"
            @click="load('cancel')"
          />
        </template>
        <Button
          v-if="booking.state === 'IN_PROGRESS'"
          label="Завершить досрочно"
          :disabled="busy"
          @click="load('finish')"
        />
      </div>
      <RouterLink
        :to="{
          path: '/calendar',
          query: { date: local(booking.startAt).date, roomId: booking.roomId },
        }"
        >К расписанию на этот день</RouterLink
      >
    </article>
    <Button v-if="error" label="Обновить" text @click="load()" />
  </template>
</template>
<style scoped>
article {
  display: grid;
  gap: 12px;
}
.actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}
.description {
  white-space: pre-line;
}
</style>
