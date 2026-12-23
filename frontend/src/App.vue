<script setup lang="ts">
import Button from "primevue/button";
import { useSession } from "./features/auth/store";
const session = useSession();
function reload() {
  globalThis.location.reload();
}
</script>
<template>
  <main v-if="session.unavailable && !$route.meta.public" class="outage">
    <h1>Не удалось загрузить профиль</h1>
    <p role="alert">Проверьте соединение и повторите попытку.</p>
    <Button label="Повторить" @click="reload" />
  </main>
  <RouterView v-else :key="$route.path" />
</template>
