<script setup lang="ts">
import { ref, onMounted } from "vue";
import Button from "primevue/button";
import InputText from "primevue/inputtext";
import { api } from "../../shared/api/client";
import { type Equipment, listEquipment, useRequest } from "./catalog";
const items = ref<Equipment[]>([]);
const name = ref("");
const editing = ref<number>();
const { busy, error, run } = useRequest();
function edit(item?: Equipment) {
  editing.value = item?.id;
  name.value = item?.name ?? "";
  error.value = "";
}
async function load() {
  items.value = await listEquipment();
}
onMounted(() => run(load));
function save() {
  run(async () => {
    const data = { name: name.value.trim() };
    if (editing.value) await api.put("/equipment/" + editing.value, data);
    else await api.post("/equipment", data);
    edit();
    await load();
  });
}
function remove(item: Equipment) {
  if (!globalThis.confirm(`Удалить «${item.name}» из справочника?`)) return;
  run(async () => {
    await api.delete("/equipment/" + item.id);
    if (editing.value === item.id) edit();
    await load();
  });
}
</script>
<template>
  <form class="room-actions" @submit.prevent="save">
    <InputText
      aria-label="Название оборудования"
      placeholder="Название оборудования"
      required
      maxlength="120"
      v-model="name"
      :disabled="busy"
    />
    <Button
      type="submit"
      :disabled="busy || !name.trim()"
      :label="editing ? 'Сохранить' : 'Добавить'"
    />
    <Button
      v-if="editing"
      outlined
      label="Отмена"
      :disabled="busy"
      @click="edit()"
    />
  </form>
  <p v-if="error" class="error" role="alert">{{ error }}</p>
  <p v-if="busy" role="status">Обновляем справочник…</p>
  <p v-else-if="!items.length && !error">Справочник пока пуст.</p>
  <div class="room-row" v-for="item in items" :key="item.id">
    <strong>{{ item.name }}</strong>
    <div class="room-actions">
      <Button text label="Изменить" :disabled="busy" @click="edit(item)" />
      <Button
        text
        severity="danger"
        label="Удалить"
        :disabled="busy"
        @click="remove(item)"
      />
    </div>
  </div>
</template>
