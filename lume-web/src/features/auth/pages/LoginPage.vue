<script setup lang="ts">
import {
  ArrowRight,
  Lock,
  Mail,
  RefreshCw,
  ShieldCheck,
  Sparkles,
  User,
  UserPlus,
} from "lucide-vue-next";
import { onMounted, reactive, ref } from "vue";
import { useRoute, useRouter } from "vue-router";
import { z } from "zod";
import { authApi } from "@/features/auth/auth.api";
import { useAuthStore } from "@/features/auth/auth.store";
import AuthLayout from "@/layouts/AuthLayout.vue";
import ThemePopover from "@/layouts/components/ThemePopover.vue";
import { ApiError } from "@/shared/api/client";
import type { AuthConfig, CaptchaData } from "@/shared/api/types";
import { useToast } from "@/shared/composables/useToast";
import GlassCard from "@/shared/ui/GlassCard.vue";
import LumeButton from "@/shared/ui/LumeButton.vue";

const loginSchema = z.object({
  username: z.string().trim().min(1, "请输入用户名"),
  password: z.string().min(1, "请输入密码"),
});

const registerSchema = z.object({
  username: z.string().trim().min(3, "用户名至少 3 位").max(64),
  nickname: z.string().trim().min(1, "请输入昵称").max(64),
  email: z.string().trim().email("邮箱格式不正确").or(z.literal("")),
  password: z.string().min(8, "密码至少 8 位").max(64),
});

const isDev = import.meta.env.DEV;
const auth = useAuthStore();
const router = useRouter();
const route = useRoute();
const toast = useToast();

const activeTab = ref<"login" | "register">("login");
const authConfig = ref<AuthConfig>({
  captchaEnabled: false,
  registerEnabled: false,
  siteName: "Lume",
});
const captcha = ref<CaptchaData>({ enabled: false });

const form = reactive({
  username: "admin",
  password: "",
  nickname: "",
  email: "",
  captchaCode: "",
});
const errorMessage = ref("");
const submitting = ref(false);
const captchaLoadFailed = ref(false);
let configLoaded = false;

async function refreshCaptcha() {
  captchaLoadFailed.value = false;
  try {
    captcha.value = await authApi.captcha();
    form.captchaCode = "";
  } catch {
    captchaLoadFailed.value = true;
    captcha.value = { enabled: authConfig.value.captchaEnabled };
  }
}

async function ensureAuthConfigLoaded() {
  try {
    authConfig.value = await authApi.config();
    configLoaded = true;
    if (authConfig.value.captchaEnabled) {
      await refreshCaptcha();
    }
  } catch {
    // Retry automatically if user submits before config endpoint recovers
  }
}

onMounted(async () => {
  await ensureAuthConfigLoaded();
});

async function onSubmit() {
  errorMessage.value = "";
  if (!configLoaded) {
    await ensureAuthConfigLoaded();
  }
  if ((authConfig.value.captchaEnabled || captcha.value.enabled) && !form.captchaCode.trim()) {
    errorMessage.value = "请输入图形验证码";
    return;
  }

  submitting.value = true;
  try {
    if (activeTab.value === "login") {
      const parsed = loginSchema.safeParse(form);
      if (!parsed.success) {
        errorMessage.value = parsed.error.issues[0]?.message ?? "请检查登录信息";
        return;
      }
      await auth.login({
        ...parsed.data,
        captchaKey: captcha.value.captchaKey ?? undefined,
        captchaCode: form.captchaCode.trim() || undefined,
      });
      toast.success("欢迎回来", `已登录为 ${auth.user?.nickname ?? parsed.data.username}`);
      const rawRedirect = typeof route.query.redirect === "string" ? route.query.redirect : "";
      const redirect =
        rawRedirect.startsWith("/") &&
        !rawRedirect.startsWith("//") &&
        !rawRedirect.startsWith("/login")
          ? rawRedirect
          : "/dashboard";
      await router.replace(redirect);
    } else {
      const parsed = registerSchema.safeParse(form);
      if (!parsed.success) {
        errorMessage.value = parsed.error.issues[0]?.message ?? "请检查注册信息";
        return;
      }
      await authApi.register({
        username: parsed.data.username,
        nickname: parsed.data.nickname,
        email: parsed.data.email || undefined,
        password: parsed.data.password,
        captchaKey: captcha.value.captchaKey ?? undefined,
        captchaCode: form.captchaCode.trim() || undefined,
      });
      toast.success("注册成功", "请使用新账号登录工作台");
      activeTab.value = "login";
      form.password = "";
      if (authConfig.value.captchaEnabled) {
        await refreshCaptcha();
      }
    }
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : "操作失败，请重试";
    const isCaptchaError = error instanceof ApiError && error.code === "IAM_INVALID_CAPTCHA";
    if (isCaptchaError) {
      authConfig.value.captchaEnabled = true;
    }
    if (authConfig.value.captchaEnabled || isCaptchaError) {
      await refreshCaptcha();
    }
  } finally {
    submitting.value = false;
  }
}
</script>

<template>
  <AuthLayout>
    <div class="fixed top-5 right-5">
      <ThemePopover />
    </div>

    <GlassCard strong class="w-full max-w-md p-8">
      <div class="mb-6 text-center">
        <div
          class="mx-auto mb-3.5 flex h-12 w-12 items-center justify-center rounded-2xl bg-[var(--lume-accent)] text-[var(--lume-accent-fg)] shadow-md"
        >
          <Sparkles class="h-5 w-5" />
        </div>
        <h1 class="text-2xl font-semibold tracking-tight text-[var(--lume-text)]">
          {{
            activeTab === "login"
              ? `欢迎回到 ${authConfig.siteName}`
              : `注册 ${authConfig.siteName} 账号`
          }}
        </h1>
        <p class="mt-1 text-sm text-[var(--lume-text-muted)]">
          {{
            activeTab === "login"
              ? "登录光屿工作台，管理组织、配置与审计"
              : "创建标准成员账号并立即开始使用"
          }}
        </p>
      </div>

      <div
        v-if="authConfig.registerEnabled"
        class="mb-5 grid grid-cols-2 gap-1 rounded-xl border border-[var(--lume-border)] bg-[var(--lume-surface-subtle)] p-1"
      >
        <button
          type="button"
          :class="[
            'cursor-pointer rounded-lg py-1.5 text-xs font-medium transition-all',
            activeTab === 'login'
              ? 'bg-[var(--lume-accent)] text-[var(--lume-accent-fg)] shadow-xs'
              : 'text-[var(--lume-text-muted)]',
          ]"
          @click="
            activeTab = 'login';
            errorMessage = '';
          "
        >
          账号登录
        </button>
        <button
          type="button"
          :class="[
            'cursor-pointer rounded-lg py-1.5 text-xs font-medium transition-all',
            activeTab === 'register'
              ? 'bg-[var(--lume-accent)] text-[var(--lume-accent-fg)] shadow-xs'
              : 'text-[var(--lume-text-muted)]',
          ]"
          @click="
            activeTab = 'register';
            form.username = '';
            form.password = '';
            errorMessage = '';
          "
        >
          自助注册
        </button>
      </div>

      <form class="space-y-3.5" @submit.prevent="onSubmit">
        <div>
          <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]">用户名</label>
          <div class="relative">
            <User
              class="pointer-events-none absolute top-1/2 left-3 h-4 w-4 -translate-y-1/2 text-[var(--lume-text-subtle)]"
            />
            <input
              v-model="form.username"
              type="text"
              autocomplete="username"
              placeholder="请输入用户名"
              class="lume-input pl-9"
            />
          </div>
        </div>

        <template v-if="activeTab === 'register'">
          <div>
            <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]">昵称</label>
            <div class="relative">
              <UserPlus
                class="pointer-events-none absolute top-1/2 left-3 h-4 w-4 -translate-y-1/2 text-[var(--lume-text-subtle)]"
              />
              <input
                v-model="form.nickname"
                type="text"
                placeholder="显示名称"
                class="lume-input pl-9"
              />
            </div>
          </div>
          <div>
            <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]"
              >邮箱（选填）</label
            >
            <div class="relative">
              <Mail
                class="pointer-events-none absolute top-1/2 left-3 h-4 w-4 -translate-y-1/2 text-[var(--lume-text-subtle)]"
              />
              <input
                v-model="form.email"
                type="email"
                placeholder="name@company.com"
                class="lume-input pl-9"
              />
            </div>
          </div>
        </template>

        <div>
          <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]">密码</label>
          <div class="relative">
            <Lock
              class="pointer-events-none absolute top-1/2 left-3 h-4 w-4 -translate-y-1/2 text-[var(--lume-text-subtle)]"
            />
            <input
              v-model="form.password"
              type="password"
              :autocomplete="activeTab === 'login' ? 'current-password' : 'new-password'"
              :placeholder="activeTab === 'login' ? '请输入密码' : '至少 8 位密码'"
              class="lume-input pl-9"
            />
          </div>
        </div>

        <div v-if="authConfig.captchaEnabled || captcha.enabled">
          <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]"
            >图形验证码</label
          >
          <div class="flex items-center gap-2">
            <div class="relative flex-1">
              <ShieldCheck
                class="pointer-events-none absolute top-1/2 left-3 h-4 w-4 -translate-y-1/2 text-[var(--lume-text-subtle)]"
              />
              <input
                v-model="form.captchaCode"
                type="text"
                placeholder="输入计算结果"
                class="lume-input pl-9"
              />
            </div>
            <button
              type="button"
              title="点击刷新验证码"
              class="group relative flex h-10 w-32 shrink-0 cursor-pointer items-center justify-center overflow-hidden rounded-xl border border-[var(--lume-border)] bg-[var(--lume-surface-muted)]"
              @click="refreshCaptcha"
            >
              <img
                v-if="captcha.imageDataUri"
                :src="captcha.imageDataUri"
                alt="captcha"
                class="h-10 w-32 object-cover"
              />
              <span
                v-else
                class="flex items-center gap-1 px-2 text-xs text-[var(--lume-text-muted)]"
              >
                <RefreshCw class="h-3.5 w-3.5" />
                {{ captchaLoadFailed ? "重试加载" : "加载中" }}
              </span>
              <span
                v-if="captcha.imageDataUri"
                class="absolute inset-0 flex items-center justify-center bg-black/25 opacity-0 transition-opacity group-hover:opacity-100"
              >
                <RefreshCw class="h-4 w-4 text-white" />
              </span>
            </button>
          </div>
        </div>

        <div
          v-if="errorMessage"
          class="rounded-xl border border-rose-500/25 bg-rose-500/10 px-3.5 py-2.5 text-xs text-rose-600 dark:text-rose-400"
        >
          {{ errorMessage }}
        </div>

        <LumeButton
          type="submit"
          variant="primary"
          :loading="submitting"
          class="mt-2 h-10 w-full justify-center"
        >
          {{ activeTab === "login" ? "登录工作台" : "创建账号" }}
          <ArrowRight class="h-4 w-4" />
        </LumeButton>
      </form>

      <div
        v-if="isDev && activeTab === 'login'"
        class="mt-6 border-t border-[var(--lume-border)] pt-4 text-center text-xs text-[var(--lume-text-subtle)]"
      >
        默认管理员账号 <code class="font-medium text-[var(--lume-text-muted)]">admin</code> /
        <code class="font-medium text-[var(--lume-text-muted)]">Lume@2026</code>
      </div>
    </GlassCard>
  </AuthLayout>
</template>
