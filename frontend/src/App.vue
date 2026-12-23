<script setup lang="ts">
import { ref } from "vue";
import Button from "primevue/button";
import Tag from "primevue/tag";

const mobileMenuActive = ref(false);
</script>

<template>
  <!-- Адаптация компоновки Sakai Vue, см. SAKAI-LICENSE.md -->
  <div
    class="layout-wrapper layout-static"
    :class="{ 'layout-mobile-active': mobileMenuActive }"
    @keydown.esc="mobileMenuActive = false"
  >
    <header class="layout-topbar">
      <Button
        class="menu"
        text
        aria-controls="sidebar"
        :aria-expanded="mobileMenuActive"
        aria-label="Меню"
        @click="mobileMenuActive = !mobileMenuActive"
        >☰</Button
      >
      <span class="logo" aria-hidden="true">R</span> Room Booking
    </header>
    <nav id="sidebar" class="layout-sidebar" aria-label="Навигация">
      <small>Рабочее пространство</small>
      <a href="/" aria-current="page">Обзор</a>
    </nav>
    <div class="layout-main-container">
      <main class="layout-main">
        <Tag value="В разработке" severity="secondary" />
        <h1>Переговорные комнаты</h1>
        <p>
          Здесь появится расписание офиса. Поиск свободных комнат и бронирование
          пока недоступны.
        </p>
      </main>
    </div>
    <div
      v-if="mobileMenuActive"
      class="layout-mask"
      @click="mobileMenuActive = false"
    ></div>
  </div>
</template>
