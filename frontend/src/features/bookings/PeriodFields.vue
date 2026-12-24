<script setup lang="ts">
import { computed, watch } from "vue";
import { slots, local } from "./booking";
const date = defineModel<string>("date", { required: true });
const start = defineModel<string>("start", { required: true });
const end = defineModel<string>("end", { required: true });
const now = Date.now();
const today = local(now).date;
const limit = local(now + 30 * 86400000).date;
const endTimes = computed(() => {
  const index = slots.indexOf(start.value);
  return slots.slice(index + 1, index + 33);
});
watch(start, () => {
  if (!endTimes.value.includes(end.value))
    end.value = endTimes.value[Math.min(3, endTimes.value.length - 1)];
});
</script>
<template>
  <label class="wide"
    >Дата<input type="date" required :min="today" :max="limit" v-model="date"
  /></label>
  <label
    >Начало<select v-model="start">
      <option v-for="t in slots.slice(0, -1)" :key="t">{{ t }}</option>
    </select></label
  >
  <label
    >Окончание<select v-model="end" required>
      <option v-for="t in endTimes" :key="t">{{ t }}</option>
    </select></label
  >
  <p class="wide">Время московское · 08:00–22:00 · до 8 часов</p>
</template>
<style>
.booking-fields {
  max-width: 560px;
  margin: 0;
  padding: 0;
  border: 0;
  min-width: 0;
}
.booking-fields :is(input:not([type="checkbox"]), textarea, select) {
  display: block;
  font: inherit;
  width: 100%;
  min-width: 0;
  max-width: 100%;
  margin-top: 5px;
  border: 1px solid #cbd5e1;
  border-radius: 7px;
  padding: 8px;
  color: #173936;
  background: white;
}
</style>
