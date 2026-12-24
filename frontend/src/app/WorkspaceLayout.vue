<script setup lang="ts">
import { ref } from "vue";
import { useRouter } from "vue-router";
import Button from "primevue/button";
import Tag from "primevue/tag";
import BrandMark from "./BrandMark.vue";
import { useSession } from "../features/auth/store";
import { describeError } from "../shared/api/errors";
const session = useSession();
const router = useRouter();
const pending = ref(false);
const error = ref("");
async function logout() {
  pending.value = true;
  try {
    await session.logout();
    await router.replace("/login");
  } catch (e) {
    error.value = describeError(e).message;
  } finally {
    pending.value = false;
  }
}
</script>
<template>
  <div v-if="session.profile" class="layout-wrapper layout-static">
    <header class="layout-topbar">
      <BrandMark />
      <Button
        label="Выйти"
        outlined
        :loading="pending"
        :disabled="pending"
        @click="logout"
      />
    </header>
    <nav class="layout-sidebar" aria-label="Навигация">
      <RouterLink to="/calendar">Расписание</RouterLink>
      <RouterLink to="/bookings/new">Забронировать</RouterLink>
      <RouterLink to="/rooms">Переговорные</RouterLink>
      <RouterLink to="/profile">Мой профиль</RouterLink>
      <template v-if="session.profile.role === 'ADMIN'">
        <small>Администрирование</small>
        <RouterLink to="/admin/rooms">Комнаты</RouterLink>
        <RouterLink to="/admin/equipment">Оборудование</RouterLink>
        <RouterLink to="/admin/users">Пользователи</RouterLink>
      </template>
    </nav>
    <main class="layout-main">
      <p v-if="error" class="error" role="alert">{{ error }}</p>
      <div class="identity">
        <span
          >{{ session.profile.firstName }} {{ session.profile.lastName }}</span
        >
        <Tag
          :value="
            session.profile.role === 'ADMIN' ? 'Администратор' : 'Сотрудник'
          "
        />
      </div>
      <h1>{{ $route.meta.title }}</h1>
      <p v-if="$route.path === '/profile'">{{ session.profile.email }}</p>
      <p v-else-if="$route.path === '/calendar'">
        Здесь появится расписание переговорных. Уже можно
        <RouterLink to="/bookings/new">создать встречу</RouterLink>.
      </p>
      <p v-else-if="$route.path === '/admin/users'">
        Здесь появится управление сотрудниками и их ролями.
      </p>
      <RouterView />
    </main>
  </div>
</template>
