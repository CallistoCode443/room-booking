<script setup lang="ts">
import { ref, onMounted } from "vue";
import Button from "primevue/button";
import InputText from "primevue/inputtext";
import Textarea from "primevue/textarea";
import { api } from "../../shared/api/client";
import {
  type Equipment,
  type Room,
  listEquipment,
  useRequest,
  photo,
} from "./catalog";

const rooms = ref<Room[]>([]);
const items = ref<Equipment[]>([]);
const { run, busy, error } = useRequest();
const editing = ref(false);
const selected = ref<Room>();
const photoInput = ref<globalThis.HTMLInputElement>();
const uploading = ref(false);
const form = ref(draft());
function draft(room?: Room) {
  return {
    name: room?.name ?? "",
    location: room?.location ?? "",
    floor: room?.floor ?? null,
    capacity: room?.capacity ?? null,
    description: room?.description ?? "",
    equipmentIds: room?.equipment.map((item) => item.id) ?? [],
  };
}
async function load() {
  rooms.value = (await api.get<Room[]>("/rooms?includeInactive=true")).data;
}
onMounted(() =>
  run(async () => {
    items.value = await listEquipment();
    await load();
  }),
);
function edit(room?: Room) {
  error.value = "";
  selected.value = room;
  form.value = draft(room);
  editing.value = true;
}
function save() {
  run(async () => {
    const room = selected.value;
    if (room)
      await api.put("/rooms/" + room.id, {
        ...form.value,
        version: room.version,
      });
    else await api.post("/rooms", form.value);
    editing.value = false;
    await load();
  });
}
function toggle(room: Room) {
  run(async () => {
    await api.patch(`/rooms/${room.id}/status`, {
      active: !room.active,
      version: room.version,
    });
    await load();
  });
}
async function changePhoto(room: Room, file?: globalThis.File) {
  if (file && file.size > 5 * 1024 * 1024) {
    error.value = "Размер фотографии превышает 5 МиБ.";
    return;
  }
  uploading.value = !!file;
  await run(async () => {
    const path = `/rooms/${room.id}/image?version=${room.version}`;
    if (file) {
      const data = new globalThis.FormData();
      data.append("file", file);
      selected.value = (await api.put<Room>(path, data)).data;
    } else selected.value = (await api.delete<Room>(path)).data;
    await load();
  });
  uploading.value = false;
}
function upload(room: Room, event: globalThis.Event) {
  const input = event.target as globalThis.HTMLInputElement;
  const file = input.files?.[0];
  if (file) changePhoto(room, file);
  input.value = "";
}
</script>
<template>
  <p v-if="error" role="alert" class="error">{{ error }}</p>
  <p v-if="busy" role="status">Обновляем каталог…</p>
  <template v-if="!editing">
    <Button label="Добавить комнату" :disabled="busy" @click="edit()" />
    <p v-if="!busy && !error && !rooms.length">Пока нет комнат.</p>
    <div v-for="room in rooms" :key="room.id" class="room-row">
      <div>
        <strong>{{ room.name }}</strong>
        <span v-if="!room.active" class="room-tag">Отключена</span>
        <p>Этаж {{ room.floor }} · {{ room.capacity }} чел.</p>
      </div>
      <div class="room-actions">
        <Button text label="Изменить" :disabled="busy" @click="edit(room)" />
        <Button
          outlined
          :label="room.active ? 'Отключить' : 'Включить'"
          :disabled="busy"
          @click="toggle(room)"
        />
      </div>
    </div>
  </template>
  <template v-else>
    <h2>{{ selected ? "Редактирование" : "Новая комната" }}</h2>
    <form @submit.prevent="save">
      <fieldset class="room-form form-grid" :disabled="busy">
        <label class="wide"
          >Название<InputText required maxlength="120" v-model="form.name"
        /></label>
        <label
          >Этаж<input
            class="p-inputtext"
            type="number"
            required
            v-model="form.floor"
        /></label>
        <label
          >Вместимость<input
            class="p-inputtext"
            type="number"
            required
            min="1"
            v-model="form.capacity"
        /></label>
        <label class="wide"
          >Расположение<InputText
            required
            maxlength="200"
            v-model="form.location"
        /></label>
        <label class="wide"
          >Описание<Textarea rows="3" v-model="form.description"
        /></label>
        <div class="wide">
          Оборудование
          <div class="room-actions">
            <label v-for="item in items" :key="item.id"
              ><input
                type="checkbox"
                v-model="form.equipmentIds"
                :value="item.id"
              />
              {{ item.name }}</label
            >
          </div>
          <p v-if="!items.length">
            Добавьте оборудование в справочник, чтобы назначить его комнате.
          </p>
        </div>
        <p v-if="!selected" class="wide">
          После создания откройте «Изменить», чтобы добавить фотографию.
        </p>
        <div class="wide room-actions">
          <Button
            type="submit"
            label="Сохранить"
            :disabled="!form.name.trim() || !form.location.trim()"
          />
          <Button
            outlined
            label="К списку"
            @click="
              editing = false;
              error = '';
            "
          />
        </div>
      </fieldset>
    </form>
    <section v-if="selected" class="room-photo">
      <h2>Фотография</h2>
      <p id="photo-hint">
        JPEG или PNG до 5 МиБ и 16 Мп. Изменения фото сохраняются сразу.
      </p>
      <img
        v-if="selected.hasImage"
        :src="photo(selected)"
        :alt="selected.name"
      />
      <div class="room-actions">
        <input
          ref="photoInput"
          hidden
          type="file"
          aria-label="Фотография"
          accept="image/jpeg,image/png"
          :disabled="busy"
          @change="upload(selected, $event)"
        />
        <Button
          type="button"
          outlined
          :label="
            uploading
              ? 'Загрузка…'
              : selected.hasImage
                ? 'Заменить фото'
                : 'Загрузить фото'
          "
          :loading="uploading"
          :disabled="busy"
          aria-describedby="photo-hint"
          @click="photoInput?.click()"
        >
          <template #icon>
            <svg
              aria-hidden="true"
              width="18"
              height="18"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              stroke-width="2"
              stroke-linecap="round"
              stroke-linejoin="round"
            >
              <path
                d="M12 16V3m-5 5 5-5 5 5M3 15v4a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2v-4"
              />
            </svg>
          </template>
        </Button>
        <Button
          v-if="selected.hasImage"
          text
          severity="danger"
          label="Удалить фото"
          :disabled="busy"
          @click="changePhoto(selected)"
        />
      </div>
    </section>
  </template>
</template>
