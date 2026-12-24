<script setup lang="ts">
import { computed, reactive, ref } from "vue";
import { useRoute, useRouter } from "vue-router";
import Button from "primevue/button";
import InputText from "primevue/inputtext";
import BrandMark from "../../app/BrandMark.vue";
import { describeError } from "../../shared/api/errors";
import { useSession } from "./store";

const session = useSession();
const route = useRoute();
const router = useRouter();
const registering = route.path === "/register";
const form = reactive({
  firstName: "",
  lastName: "",
  email: "",
  password: "",
  confirmation: "",
});
const pending = ref(false);
const errors = ref<Record<string, string>>({});
const message = ref("");
const visible = ref(false);
const names = [
  { name: "firstName", label: "Имя", autocomplete: "given-name" },
  { name: "lastName", label: "Фамилия", autocomplete: "family-name" },
] as const;
const fields = computed(
  () =>
    [
      ...(registering ? names : []),
      { name: "email", label: "Email", autocomplete: "username" },
      {
        name: "password",
        label: "Пароль",
        autocomplete: registering ? "new-password" : "current-password",
      },
      ...(registering
        ? [
            {
              name: "confirmation",
              label: "Повторите пароль",
              autocomplete: "new-password",
            } as const,
          ]
        : []),
    ] as const,
);

async function submit() {
  if (pending.value) return;
  message.value = "";
  errors.value = {};
  if (registering) {
    for (const { name, label } of names)
      if (!form[name].trim())
        errors.value[name] = "Заполните поле «" + label + "».";
    if (form.password !== form.confirmation)
      errors.value.confirmation = "Пароли не совпадают.";
    if (new globalThis.TextEncoder().encode(form.password).length > 72)
      errors.value.password = "Пароль должен занимать до 72 байт в UTF-8.";
  }
  if (!form.password.trim()) errors.value.password = "Укажите пароль.";
  if (Object.keys(errors.value).length) return;
  pending.value = true;
  const credentials = { email: form.email.trim(), password: form.password };
  try {
    if (registering) {
      await session.register({
        ...credentials,
        firstName: form.firstName.trim(),
        lastName: form.lastName.trim(),
      });
      await router.replace({ path: "/login", query: { registered: "1" } });
    } else {
      await session.login(credentials);
      await router.replace("/calendar");
    }
  } catch (error) {
    const failure = describeError(error);
    errors.value = failure.fields;
    message.value = failure.message;
  } finally {
    pending.value = false;
  }
}
</script>

<template>
  <main class="auth-page">
    <section class="auth-panel">
      <BrandMark />
      <div class="auth-content">
        <h1>{{ registering ? "Регистрация" : "Вход в аккаунт" }}</h1>
        <p class="intro">
          {{
            registering
              ? "Создайте аккаунт сотрудника."
              : "Введите email и пароль для входа."
          }}
        </p>
        <p
          v-if="!registering && route.query.registered === '1'"
          role="status"
          class="notice"
        >
          Аккаунт создан. Теперь можно войти.
        </p>
        <p
          v-if="!registering && route.query.passwordChanged === '1'"
          role="status"
          class="notice"
        >
          Пароль изменён. Войдите с новым паролем.
        </p>
        <form @submit.prevent="submit">
          <div class="form-grid">
            <div
              v-for="field in fields"
              :key="field.name"
              :class="[
                'field',
                { wide: !['firstName', 'lastName'].includes(field.name) },
              ]"
            >
              <label :for="field.name">{{ field.label }}</label>
              <div class="input-wrap">
                <InputText
                  :id="field.name"
                  v-model="form[field.name]"
                  :name="field.name"
                  :type="
                    field.name === 'email'
                      ? 'email'
                      : (field.name === 'password' && !visible) ||
                          field.name === 'confirmation'
                        ? 'password'
                        : 'text'
                  "
                  :autocomplete="field.autocomplete"
                  :invalid="!!errors[field.name]"
                  :aria-describedby="
                    errors[field.name] ? field.name + '-error' : undefined
                  "
                  :maxlength="
                    field.name === 'email'
                      ? 255
                      : field.autocomplete.endsWith('name')
                        ? 100
                        : undefined
                  "
                  :placeholder="
                    field.name === 'email' ? 'name@company.ru' : undefined
                  "
                  required
                  @input="
                    delete errors[field.name];
                    message = '';
                  "
                />
                <button
                  v-if="field.name === 'password'"
                  type="button"
                  class="eye"
                  :aria-label="visible ? 'Скрыть пароль' : 'Показать пароль'"
                  @click="visible = !visible"
                >
                  <svg
                    width="20"
                    height="20"
                    viewBox="0 0 24 24"
                    fill="none"
                    stroke="currentColor"
                    stroke-width="1.7"
                    aria-hidden="true"
                  >
                    <path d="M2 12Q12 -3 22 12Q12 27 2 12Z" />
                    <circle cx="12" cy="12" r="3" />
                    <path v-if="visible" d="M3 3L21 21" />
                  </svg>
                </button>
              </div>
              <span
                v-if="errors[field.name]"
                :id="field.name + '-error'"
                role="alert"
                class="error"
                >{{ errors[field.name] }}</span
              >
            </div>
          </div>
          <p v-if="message" role="alert" class="error">{{ message }}</p>
          <Button
            type="submit"
            class="submit"
            :loading="pending"
            :disabled="pending"
            :label="registering ? 'Создать аккаунт' : 'Войти'"
          />
        </form>
        <p class="switch">
          {{ registering ? "Уже есть аккаунт?" : "Нет аккаунта?" }}
          <RouterLink :to="registering ? '/login' : '/register'">{{
            registering ? "Войти" : "Зарегистрироваться"
          }}</RouterLink>
        </p>
      </div>
    </section>
  </main>
</template>
