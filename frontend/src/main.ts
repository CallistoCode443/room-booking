import { createPinia } from "pinia";
import { router } from "./app/router";
import { createApp } from "vue";
import PrimeVue from "primevue/config";
import Aura from "@primeuix/themes/aura";
import App from "./App.vue";
import "./layout.css";

createApp(App)
  .use(createPinia())
  .use(router)
  .use(PrimeVue, {
    theme: { preset: Aura, options: { darkModeSelector: false } },
  })
  .mount("#app");
