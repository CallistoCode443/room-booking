<script setup lang="ts">
import { ref } from "vue";
import { useRouter } from "vue-router";
import Button from "primevue/button";
import InputText from "primevue/inputtext";
import { useSession } from "../auth/store";
import { describeError } from "../../shared/api/errors";

const session = useSession();
const router = useRouter();
const firstName = ref(session.profile?.firstName ?? "");
const lastName = ref(session.profile?.lastName ?? "");
const current = ref("");
const password = ref("");
const confirmation = ref("");
const pending = ref<"name" | "password" | null>(null);
const nameError = ref("");
const saved = ref(false);
const passwordError = ref("");

function message(e: unknown) {
  const problem = describeError(e);
  return (
    problem.message ||
    Object.values(problem.fields)[0] ||
    "Проверьте заполнение полей."
  );
}
async function rename() {
  if (pending.value) return;
  nameError.value = "";
  saved.value = false;
  pending.value = "name";
  try {
    await session.rename(firstName.value.trim(), lastName.value.trim());
    firstName.value = firstName.value.trim();
    lastName.value = lastName.value.trim();
    saved.value = true;
  } catch (e) {
    nameError.value = message(e);
  } finally {
    pending.value = null;
  }
}
async function change() {
  if (pending.value) return;
  if (password.value !== confirmation.value) {
    passwordError.value = "Пароли не совпадают.";
    return;
  }
  if (new globalThis.TextEncoder().encode(password.value).length > 72) {
    passwordError.value = "Пароль должен занимать не более 72 байт в UTF-8.";
    return;
  }
  passwordError.value = "";
  pending.value = "password";
  try {
    await session.changePassword(current.value, password.value);
    await router.replace({ path: "/login", query: { passwordChanged: "1" } });
  } catch (e) {
    passwordError.value = message(e);
  } finally {
    pending.value = null;
  }
}
</script>
<template>
  <p>{{ session.profile?.email }}</p>
  <form
    @submit.prevent="rename"
    @input="
      saved = false;
      nameError = '';
    "
  >
    <label
      >Имя<InputText
        autocomplete="given-name"
        v-model="firstName"
        required
        maxlength="100"
        :disabled="!!pending"
    /></label>
    <label
      >Фамилия<InputText
        autocomplete="family-name"
        v-model="lastName"
        required
        maxlength="100"
        :disabled="!!pending"
    /></label>
    <p v-if="nameError" role="alert" class="error">{{ nameError }}</p>
    <p v-if="saved" role="status" class="notice">Профиль сохранён.</p>
    <Button
      type="submit"
      label="Сохранить профиль"
      :disabled="!!pending || !firstName.trim() || !lastName.trim()"
      :loading="pending === 'name'"
    />
  </form>
  <form @submit.prevent="change" @input="passwordError = ''">
    <h2>Смена пароля</h2>
    <p>
      После смены пароля войдите заново. На других устройствах доступ сохранится
      до 15 минут.
    </p>
    <label
      >Текущий пароль<InputText
        type="password"
        autocomplete="current-password"
        v-model="current"
        required
        :disabled="!!pending"
    /></label>
    <label
      >Новый пароль<InputText
        type="password"
        autocomplete="new-password"
        v-model="password"
        required
        :disabled="!!pending"
    /></label>
    <label
      >Повторите пароль<InputText
        type="password"
        autocomplete="new-password"
        v-model="confirmation"
        required
        :disabled="!!pending"
    /></label>
    <p v-if="passwordError" role="alert" class="error">{{ passwordError }}</p>
    <Button
      type="submit"
      label="Изменить пароль"
      :disabled="!!pending || !password.trim() || !current.trim()"
      :loading="pending === 'password'"
    />
  </form>
</template>
<style scoped>
form {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 16px;
  max-width: 440px;
  margin-top: 24px;
}
form + form {
  border-top: 1px solid #dfe8e4;
  padding-top: 24px;
  margin-top: 32px;
}
input {
  display: block;
  width: 100%;
  margin-top: 5px;
}
.notice {
  margin: 0;
}
</style>
