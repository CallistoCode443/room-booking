<script setup lang="ts">
import { computed, onMounted, ref } from "vue";
import { useRoute, useRouter } from "vue-router";
import Button from "primevue/button";
import InputText from "primevue/inputtext";
import Textarea from "primevue/textarea";
import { api } from "../../shared/api/client";
import { describeError } from "../../shared/api/errors";
import type { Room } from "../rooms/catalog";
import PeriodFields from "./PeriodFields.vue";
import { defaults, instant, local, slots, type Booking } from "./booking";

const { booking } = defineProps<{ booking?: Booking }>();
const emit = defineEmits<{ saved: [value: Booking]; close: [] }>();
const router = useRouter();
const route = useRoute();
const now = Date.now();
const { date, start, end } = route.query;
const initial =
  typeof date === "string" &&
  /^[0-9]{4}-[0-9]{2}-[0-9]{2}$/.test(date) &&
  typeof start === "string" &&
  typeof end === "string" &&
  slots.includes(start) &&
  slots.includes(end) &&
  end > start &&
  slots.indexOf(end) - slots.indexOf(start) <= 32
    ? { date, start, end }
    : defaults(now);
const form = ref({
  roomId: booking?.roomId ?? (Number(route.query.roomId) || null),
  title: booking?.title ?? "",
  description: booking?.description ?? "",
  count: booking?.participantsCount ?? "",
  date: booking ? local(booking.startAt).date : initial.date,
  start: booking ? local(booking.startAt).time : initial.start,
  end: booking ? local(booking.endAt).time : initial.end,
});
const rooms = ref<Room[]>([]);
const busy = ref(true),
  error = ref("");
const room = computed(() =>
  rooms.value.find((r) => r.id === form.value.roomId),
);
const overflow = computed(
  () => room.value && Number(form.value.count) > room.value.capacity,
);
const roomField = ref<globalThis.HTMLSelectElement>();
function another() {
  form.value.roomId = null;
  roomField.value?.focus();
}
onMounted(async () => {
  try {
    rooms.value = (await api.get<Room[]>("/rooms")).data;
  } catch (e) {
    error.value = describeError(e).message;
  } finally {
    busy.value = false;
  }
});
async function save() {
  if (busy.value || !room.value) return;
  const f = form.value;
  const startAt = instant(f.date, f.start);
  if (Date.parse(startAt) < Date.now()) {
    error.value = "Начало встречи уже прошло. Выберите другое время.";
    return;
  }
  busy.value = true;
  error.value = "";
  try {
    const data = {
      roomId: f.roomId,
      title: f.title.trim(),
      description: f.description.trim() || null,
      participantsCount: f.count === "" ? null : Number(f.count),
      startAt,
      endAt: instant(f.date, f.end),
      version: booking?.version,
    };
    if (booking)
      emit(
        "saved",
        (await api.put<Booking>("/bookings/" + booking.id, data)).data,
      );
    else {
      const response = await api.post<Booking>("/bookings", data);
      await router.replace("/bookings/" + response.data.id);
    }
  } catch (e) {
    error.value = describeError(e).message || "Проверьте поля встречи.";
  } finally {
    busy.value = false;
  }
}
</script>
<template>
  <p v-if="busy" role="status">Обрабатываем запрос…</p>
  <p v-else-if="!rooms.length && !error">Нет активных переговорных.</p>
  <form v-if="rooms.length" @submit.prevent="save">
    <fieldset class="booking-fields form-grid" :disabled="busy">
      <label class="wide"
        >Комната<select required ref="roomField" v-model="form.roomId">
          <option disabled :value="null">Выберите комнату</option>
          <option v-for="r in rooms" :key="r.id" :value="r.id">
            {{ r.name }} · {{ r.capacity }} чел.
          </option>
        </select></label
      >
      <label class="wide"
        >Название встречи<InputText required v-model="form.title"
      /></label>
      <PeriodFields
        v-model:date="form.date"
        v-model:start="form.start"
        v-model:end="form.end"
      />
      <label class="wide"
        >Описание (необязательно)<Textarea rows="2" v-model="form.description"
      /></label>
      <label class="wide"
        >Количество участников (необязательно)<input
          type="number"
          min="1"
          step="1"
          v-model="form.count"
      /></label>
      <div v-if="overflow" role="alert" class="wide warning">
        В комнате всего {{ room?.capacity }} мест. Для
        {{ form.count }} участников мест может не хватить.
        <Button label="Выбрать другую комнату" text @click="another" />
      </div>
      <div class="wide actions">
        <Button
          type="submit"
          :disabled="!room || !form.title.trim()"
          :label="
            overflow
              ? 'Всё равно сохранить'
              : booking
                ? 'Сохранить'
                : 'Забронировать'
          "
        />
        <Button v-if="booking" label="Назад" outlined @click="emit('close')" />
      </div>
    </fieldset>
  </form>
  <p v-if="error" class="error" role="alert">{{ error }}</p>
</template>
<style scoped>
.warning {
  padding: 14px;
  border-radius: 10px;
  background: #fff2d6;
  color: #754407;
}
.actions {
  display: flex;
  gap: 12px;
  flex-wrap: wrap;
}
</style>
