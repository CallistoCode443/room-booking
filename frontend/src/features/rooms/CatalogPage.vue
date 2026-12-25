<script setup lang="ts">
import { computed, ref, onMounted } from "vue";
import { useRoute } from "vue-router";
import { api } from "../../shared/api/client";
import { type Room, photo, useRequest } from "./catalog";
const id = useRoute().params.id;
const rooms = ref<Room[]>([]);
const showPhotos = computed(() => rooms.value.some((room) => room.hasImage));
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
  <div v-else :class="id ? 'room-detail' : 'room-grid room-catalog'">
    <article v-for="room in rooms" :key="room.id" class="room-card">
      <img
        v-if="room.hasImage"
        :src="photo(room)"
        :alt="room.name"
        loading="lazy"
      />
      <div
        v-else-if="showPhotos"
        class="room-photo-placeholder"
        aria-hidden="true"
      >
        <svg
          width="48"
          height="48"
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          stroke-width="1.5"
          stroke-linecap="round"
          stroke-linejoin="round"
        >
          <path d="M3 21h18M5 21V4h14v17M5 4l10-2v19M12 12v1" />
        </svg>
      </div>
      <div class="room-info">
        <h2>
          <RouterLink v-if="!id" :to="'/rooms/' + room.id">{{
            room.name
          }}</RouterLink><template v-else>{{ room.name }}</template>
        </h2>
        <p>Этаж {{ room.floor }} · {{ room.location }}</p>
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
          class="room-book"
          :to="{ path: '/bookings/new', query: { roomId: room.id } }"
          >Забронировать</RouterLink
        >
      </div>
    </article>
  </div>
</template>
