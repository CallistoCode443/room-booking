import { createRouter, createWebHistory } from "vue-router";
import AuthPage from "../features/auth/AuthPage.vue";
import WorkspaceLayout from "./WorkspaceLayout.vue";
import { useSession } from "../features/auth/store";

export const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: "/", redirect: "/calendar" },
    {
      path: "/login",
      component: AuthPage,
      meta: { public: true, title: "Вход" },
    },
    {
      path: "/register",
      component: AuthPage,
      meta: { public: true, title: "Регистрация" },
    },
    {
      path: "/",
      component: WorkspaceLayout,
      children: [
        {
          path: "admin/users",
          component: () => import("../features/administration/UsersPage.vue"),
          meta: { admin: true, title: "Пользователи" },
        },
        {
          path: "admin/reports",
          component: () => import("../features/reports/ReportsPage.vue"),
          meta: { admin: true, title: "Отчёты" },
        },
        {
          path: "admin/bookings",
          component: () => import("../features/bookings/BookingListPage.vue"),
          props: { administration: true },
          meta: { admin: true, title: "Все бронирования" },
        },
        {
          path: "profile",
          component: () => import("../features/profile/ProfilePage.vue"),
          meta: { title: "Мой профиль" },
        },
        {
          path: "my-bookings",
          component: () => import("../features/bookings/BookingListPage.vue"),
          meta: { title: "Мои бронирования" },
        },
        {
          path: "calendar",
          component: () => import("../features/calendar/CalendarPage.vue"),
          meta: { title: "Расписание" },
        },
        {
          path: "search",
          component: () => import("../features/calendar/SearchPage.vue"),
          meta: { title: "Поиск переговорной" },
        },
        {
          path: "bookings/new",
          component: () => import("../features/bookings/BookingPage.vue"),
          meta: { title: "Новая встреча" },
        },
        {
          path: "bookings/:id",
          component: () => import("../features/bookings/BookingPage.vue"),
          meta: { title: "Встреча" },
        },
        {
          path: "rooms",
          component: () => import("../features/rooms/CatalogPage.vue"),
          meta: { title: "Переговорные" },
        },
        {
          path: "rooms/:id",
          component: () => import("../features/rooms/CatalogPage.vue"),
          meta: { title: "Карточка комнаты" },
        },
        {
          path: "admin/rooms",
          component: () => import("../features/rooms/ManageRooms.vue"),
          meta: { title: "Управление комнатами", admin: true },
        },
        {
          path: "admin/equipment",
          component: () => import("../features/rooms/ManageEquipment.vue"),
          meta: { title: "Оборудование", admin: true },
        },
      ],
    },
    { path: "/admin", redirect: "/admin/users" },
    { path: "/:pathMatch(.*)*", redirect: "/calendar" },
  ],
});

router.beforeEach(async (to) => {
  const session = useSession();
  if (to.meta.public) return session.profile ? "/calendar" : true;
  await session.restore();
  if (session.unavailable) return true;
  if (!session.profile) return "/login";
  if (to.meta.admin && session.profile.role !== "ADMIN") return "/calendar";
});

router.afterEach((to) => {
  document.title = to.meta.title + " · Room Booking";
});
