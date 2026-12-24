<script setup lang="ts">
import { ref, onMounted } from "vue";
import { useRoute } from "vue-router";
import { api } from "../../shared/api/client";
import { type Room, photo, useRequest } from "./catalog";
const id = useRoute().params.id;
const rooms = ref<Room[]>([]);
const { run, busy, error } = useRequest();
onMounted(() =>
  run(async () => {
    rooms.value = id
      ? [(await api.get<Room>("/rooms/" + id)).data]
      : (await api.get<Room[]>("/rooms")).data;
  }),
);
</script>
<template>
  <RouterLink v-if="id" to="/rooms">← Все переговорные</RouterLink>
  <p v-if="busy" role="status">Загружаем комнаты…</p>
  <p v-else-if="error" class="error" role="alert">{{ error }}</p>
  <p v-else-if="!rooms.length">Пока нет активных переговорных.</p>
  <div v-else :class="id ? 'room-detail' : 'room-grid'">
    <article v-for="room in rooms" :key="room.id" class="room-card">
      <img
        v-if="room.hasImage"
        :src="photo(room)"
        :alt="room.name"
        loading="lazy"
      />
      <div class="room-info">
        <p>Этаж {{ room.floor }} · {{ room.location }}</p>
        <h2>
          <RouterLink v-if="!id" :to="'/rooms/' + room.id">{{
            room.name
          }}</RouterLink><template v-else>{{ room.name }}</template>
        </h2>
        <strong>Вместимость · {{ room.capacity }} чел.</strong>
        <p v-if="id && room.description" class="description">
          {{ room.description }}
        </p>
        <div v-if="room.equipment.length" class="room-actions">
          <span
            class="room-tag"
            v-for="item in room.equipment"
            :key="item.id"
            >{{ item.name }}</span
          >
        </div>
        <p v-else>Без оборудования</p>
        <RouterLink
          v-if="room.active"
          :to="{ path: '/bookings/new', query: { roomId: room.id } }"
          >Забронировать</RouterLink
        >
      </div>
    </article>
  </div>
</template>
