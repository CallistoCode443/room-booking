<script setup lang="ts">
import { ref, onMounted, watch } from "vue";
import Button from "primevue/button";
import PeriodFields from "../bookings/PeriodFields.vue";
import { defaults, instant } from "../bookings/booking";
import {
  type Equipment,
  type Room,
  listEquipment,
  useRequest,
} from "../rooms/catalog";
import { api } from "../../shared/api/client";

const period = ref(defaults(Date.now()));
const capacity = ref<number | "">("");
const equipment = ref<Equipment[]>([]);
const selected = ref<number[]>([]);
const results = ref<Room[]>();
const { busy, error, run } = useRequest();
onMounted(() =>
  run(async () => {
    equipment.value = await listEquipment();
  }),
);
watch(
  [period, capacity, selected],
  () => {
    results.value = undefined;
    error.value = "";
  },
  { deep: true },
);
function search() {
  run(async () => {
    results.value = undefined;
    const { date, start, end } = period.value;
    const params = {
      startAt: instant(date, start),
      endAt: instant(date, end),
      minCapacity: capacity.value || undefined,
      equipmentIds: selected.value.join(",") || undefined,
    };
    results.value = (
      await api.get<Room[]>("/rooms/available", { params })
    ).data;
  });
}
</script>
<template>
  <form @submit.prevent="search">
    <fieldset :disabled="busy" class="booking-fields form-grid">
      <PeriodFields
        v-model:date="period.date"
        v-model:start="period.start"
        v-model:end="period.end"
      />
      <label class="wide"
        >Минимум мест<input
          type="number"
          placeholder="Любая вместимость"
          min="1"
          step="1"
          v-model="capacity"
      /></label>
      <div v-if="equipment.length" class="wide">
        <p>Необходимое оборудование</p>
        <div class="room-actions">
          <label v-for="item in equipment" :key="item.id"
            ><input type="checkbox" v-model="selected" :value="item.id" />
            {{ item.name }}</label
          >
        </div>
      </div>
      <Button
        type="submit"
        class="wide"
        label="Найти свободные комнаты"
        :loading="busy"
      />
    </fieldset>
  </form>
  <p v-if="error" role="alert" class="error">{{ error }}</p>
  <section v-if="results">
    <p role="status" v-if="!results.length">
      Подходящих комнат нет. Попробуйте другое время или измените фильтры.
    </p>
    <template v-else>
      <h2 role="status">Свободные комнаты · {{ results.length }}</h2>
      <div class="room-grid">
        <article
          class="room-card room-info"
          v-for="room in results"
          :key="room.id"
        >
          <h3>{{ room.name }}</h3>
          <p>
            Этаж {{ room.floor }} · {{ room.location }} ·
            {{ room.capacity }} чел.
          </p>
          <div class="room-actions" v-if="room.equipment.length">
            <span
              v-for="item in room.equipment"
              :key="item.id"
              class="room-tag"
              >{{ item.name }}</span
            >
          </div>
          <RouterLink
            :to="{
              path: '/bookings/new',
              query: { roomId: room.id, ...period },
            }"
            >Забронировать {{ period.start }}–{{ period.end }}</RouterLink
          >
        </article>
      </div>
    </template>
  </section>
</template>
<style scoped>
section {
  margin-top: 28px;
}
h2 {
  margin-bottom: 14px;
}
h3 {
  margin: 0;
  font-size: 21px;
}
.room-actions {
  margin-top: 6px;
}
</style>
