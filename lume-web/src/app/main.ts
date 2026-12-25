import { QueryCache, QueryClient, VueQueryPlugin } from "@tanstack/vue-query";
import { createPinia } from "pinia";
import { createApp } from "vue";
import { START_LOCATION } from "vue-router";
import { useAuthStore } from "@/features/auth/auth.store";
import {
  ApiError,
  registerSessionCleanupHandler,
  registerUnauthorizedHandler,
  TOKEN_STORAGE_KEY,
} from "@/shared/api/client";
import { initTheme } from "@/shared/composables/useTheme";
import { useToast } from "@/shared/composables/useToast";
import "@/shared/styles/main.css";
import App from "./App.vue";
import { router } from "./router";

initTheme();

const toast = useToast();
let lastQueryErrorText = "";
let lastQueryErrorAt = 0;

const app = createApp(App);
const pinia = createPinia();
const queryClient = new QueryClient({
  queryCache: new QueryCache({
    onError: (error) => {
      if (error instanceof ApiError && error.status === 401) {
        return;
      }
      const message = error instanceof Error ? error.message : "请求失败，请稍后重试";
      const now = Date.now();
      if (message === lastQueryErrorText && now - lastQueryErrorAt < 3_000) {
        return;
      }
      lastQueryErrorText = message;
      lastQueryErrorAt = now;
      toast.error("数据加载失败", message);
    },
  }),
  defaultOptions: {
    queries: {
      staleTime: 30_000,
      retry: 1,
      refetchOnWindowFocus: false,
    },
  },
});

app.use(pinia);
app.use(router);
app.use(VueQueryPlugin, { queryClient });

registerSessionCleanupHandler(() => {
  void queryClient.cancelQueries();
  queryClient.clear();
});

registerUnauthorizedHandler(() => {
  const auth = useAuthStore(pinia);
  auth.clearSession();
  const current = router.currentRoute.value;
  if (current !== START_LOCATION && current.path !== "/login") {
    void router.replace({
      path: "/login",
      query: { redirect: current.fullPath },
    });
  }
});

window.addEventListener("storage", (event: StorageEvent) => {
  if (event.key !== TOKEN_STORAGE_KEY && event.key !== null) {
    return;
  }
  const auth = useAuthStore(pinia);
  const outcome = auth.syncTokenFromStorage(event.newValue);
  const current = router.currentRoute.value;
  if (outcome === "cleared") {
    if (current !== START_LOCATION && current.path !== "/login") {
      void router.replace({ path: "/login", query: { redirect: current.fullPath } });
    }
    return;
  }
  if (outcome === "switched") {
    void auth
      .fetchProfile()
      .then(() => {
        if (current === START_LOCATION) {
          return;
        }
        if (current.path === "/login") {
          void router.replace("/dashboard");
          return;
        }
        const requiredPerm = current.meta.permission as string | undefined;
        if (requiredPerm && !auth.hasPermission(requiredPerm)) {
          void router.replace("/dashboard");
        }
      })
      .catch(() => {
        if (!auth.isAuthenticated && current !== START_LOCATION && current.path !== "/login") {
          void router.replace({ path: "/login", query: { redirect: current.fullPath } });
        }
      });
  }
});

app.mount("#app");
