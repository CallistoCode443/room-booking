<script setup lang="ts">
import { ref, onMounted } from "vue";
import { useRouter } from "vue-router";
import Button from "primevue/button";
import Tag from "primevue/tag";
import { api } from "../../shared/api/client";
import { describeError } from "../../shared/api/errors";
import { useSession } from "../auth/store";
import { listUsers, type ManagedUser } from "./users";

const session = useSession();
const router = useRouter();
const result = ref<Awaited<ReturnType<typeof listUsers>>>();
const busy = ref(false);
const error = ref("");
const notice = ref("");

async function run(action: () => Promise<void>) {
  if (busy.value) return;
  busy.value = true;
  error.value = "";
  notice.value = "";
  try {
    await action();
  } catch (e) {
    error.value = describeError(e).message || "Не удалось выполнить действие.";
  } finally {
    busy.value = false;
  }
}
function load(page = 0) {
  run(async () => {
    result.value = await listUsers(page);
  });
}
onMounted(() => load());

function change(user: ManagedUser, field: "role" | "status") {
  const self = user.id === session.profile?.id;
  const name = user.firstName + " " + user.lastName + " (" + user.email + ")";
  const promote = user.role !== "ADMIN";
  const question =
    field === "role"
      ? (promote
          ? "Назначить администратором"
          : "Снять права администратора у") +
        " " +
        name +
        "?"
      : user.active
        ? "Заблокировать " +
          name +
          "? Все сеансы будут отозваны, а будущие встречи отменены. Разблокировка их не восстановит."
        : "Разблокировать " + name + "?";
  if (!globalThis.confirm(question)) return;
  run(async () => {
    const data =
      field === "role"
        ? { role: promote ? "ADMIN" : "EMPLOYEE" }
        : { active: !user.active, confirmed: true };
    const updated = (
      await api.patch<ManagedUser>(
        "/admin/users/" + user.id + "/" + field,
        data,
      )
    ).data;
    if (self) {
      await router.replace(updated.active ? "/calendar" : "/profile");
      return;
    }
    Object.assign(user, updated);
    notice.value =
      field === "role"
        ? "Роль изменена."
        : updated.active
          ? "Пользователь разблокирован."
          : "Пользователь заблокирован. Будущие встречи отменены.";
  });
}
</script>
<template>
  <div class="toolbar">
    <p v-if="result">Всего пользователей — {{ result.totalElements }}</p>
    <Button
      text
      label="Обновить"
      :disabled="busy"
      @click="load(result?.page)"
    />
  </div>
  <p v-if="error" class="error" role="alert">{{ error }}</p>
  <p v-if="notice" class="notice" role="status">{{ notice }}</p>
  <p v-if="busy" role="status">Обновляем список…</p>
  <p v-else-if="result && !result.content.length">Пользователи не найдены.</p>
  <template v-if="result">
    <article v-for="user in result.content" :key="user.id">
      <div>
        <strong
          >{{ user.firstName }} {{ user.lastName
          }}{{ user.id === session.profile?.id ? " (вы)" : "" }}</strong
        >
        <p>{{ user.email }}</p>
      </div>
      <div class="tags">
        <Tag
          :value="user.role === 'ADMIN' ? 'Администратор' : 'Сотрудник'"
          :severity="user.role === 'ADMIN' ? 'info' : 'secondary'"
        />
        <Tag
          :value="user.active ? 'Активен' : 'Заблокирован'"
          :severity="user.active ? 'success' : 'danger'"
        />
      </div>
      <div class="actions">
        <Button
          size="small"
          outlined
          :disabled="busy"
          :label="
            user.role === 'ADMIN'
              ? 'Снять права администратора'
              : 'Назначить администратором'
          "
          @click="change(user, 'role')"
        />
        <Button
          size="small"
          text
          :disabled="busy"
          :severity="user.active ? 'danger' : 'success'"
          :label="user.active ? 'Заблокировать' : 'Разблокировать'"
          @click="change(user, 'status')"
        />
      </div>
    </article>
    <div class="toolbar" v-if="result.totalPages > 1">
      <Button
        outlined
        label="Назад"
        :disabled="busy || !result.page"
        @click="load(result.page - 1)"
      />
      <span>{{ result.page + 1 }} из {{ result.totalPages }}</span>
      <Button
        outlined
        label="Далее"
        :disabled="busy || result.page + 1 >= result.totalPages"
        @click="load(result.page + 1)"
      />
    </div>
  </template>
</template>
<style scoped>
article,
.toolbar,
.tags,
.actions {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
}
article,
.toolbar {
  justify-content: space-between;
}
article {
  border-top: 1px solid #dfe8e4;
  padding: 20px 0;
}
.actions {
  width: 100%;
}
.toolbar {
  margin: 12px 0;
}
strong {
  font-size: 18px;
}
</style>
