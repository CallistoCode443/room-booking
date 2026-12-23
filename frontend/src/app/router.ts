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
      path: "/calendar",
      component: WorkspaceLayout,
      meta: { title: "Расписание" },
    },
    {
      path: "/profile",
      component: WorkspaceLayout,
      meta: { title: "Мой профиль" },
    },
    { path: "/admin", redirect: "/admin/users" },
    {
      path: "/admin/users",
      component: WorkspaceLayout,
      meta: { admin: true, title: "Пользователи" },
    },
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
