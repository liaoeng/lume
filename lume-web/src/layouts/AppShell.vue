<script setup lang="ts">
import { AlertTriangle, RefreshCw, Search, Sparkles } from "lucide-vue-next";
import { computed, ref } from "vue";
import { useRoute, useRouter } from "vue-router";
import { useAuthStore } from "@/features/auth/auth.store";
import type { MenuNode } from "@/shared/api/types";
import GlassCard from "@/shared/ui/GlassCard.vue";
import LumeButton from "@/shared/ui/LumeButton.vue";
import { resolveIcon } from "@/shared/utils/icons";
import CommandPalette from "./components/CommandPalette.vue";
import MessageBell from "./components/MessageBell.vue";
import ThemePopover from "./components/ThemePopover.vue";
import UserMenu from "./components/UserMenu.vue";

const route = useRoute();
const router = useRouter();
const auth = useAuthStore();
const commandOpen = ref(false);

const topDomains = computed<MenuNode[]>(() => auth.navigation);

const activeDomain = computed<MenuNode | null>(() => {
  const path = route.path;
  for (const domain of topDomains.value) {
    if (domain.path && path === domain.path) {
      return domain;
    }
    if (domain.children?.some((child) => child.path && path.startsWith(child.path))) {
      return domain;
    }
    if (domain.path && domain.path !== "/" && path.startsWith(domain.path + "/")) {
      return domain;
    }
  }
  return null;
});

const secondaryItems = computed<MenuNode[]>(() => {
  if (!activeDomain.value || !activeDomain.value.children?.length) {
    return [];
  }
  return activeDomain.value.children;
});

function navigateDomain(domain: MenuNode) {
  if (domain.type === "MENU" && domain.path) {
    void router.push(domain.path);
    return;
  }
  const firstChild = domain.children?.find((child) => child.path);
  if (firstChild?.path) {
    void router.push(firstChild.path);
  }
}

function isDomainActive(domain: MenuNode): boolean {
  return activeDomain.value?.id === domain.id;
}

async function retryLoadProfile() {
  try {
    await auth.fetchProfile();
    const requiredPerm = route.meta.permission as string | undefined;
    if (requiredPerm && !auth.hasPermission(requiredPerm)) {
      await router.replace("/dashboard");
    }
  } catch {
    if (!auth.isAuthenticated) {
      await router.replace({ path: "/login", query: { redirect: route.fullPath } });
    }
  }
}

async function relogin() {
  auth.clearSession();
  await router.replace({ path: "/login", query: { redirect: route.fullPath } });
}
</script>

<template>
  <div class="lume-canvas-bg min-h-screen">
    <header class="sticky top-0 z-30 px-4 pt-3.5 pb-2 sm:px-6">
      <div class="mx-auto flex max-w-[1440px] items-center justify-between gap-3">
        <!-- Brand -->
        <RouterLink to="/dashboard" class="flex items-center gap-2.5">
          <div
            class="flex h-9 w-9 items-center justify-center rounded-2xl bg-[var(--lume-accent)] text-[var(--lume-accent-fg)] shadow-sm"
          >
            <Sparkles class="h-4 w-4" />
          </div>
          <div class="hidden sm:block">
            <div class="text-sm font-semibold tracking-tight text-[var(--lume-text)]">Lume</div>
            <div class="text-[10px] tracking-wider text-[var(--lume-text-muted)] uppercase">
              光屿平台
            </div>
          </div>
        </RouterLink>

        <!-- Center floating pill navigation -->
        <nav
          aria-label="主导航"
          class="lume-glass-pill flex items-center gap-1 overflow-x-auto rounded-full p-1"
        >
          <button
            v-for="domain in topDomains"
            :key="String(domain.id)"
            type="button"
            :class="[
              'inline-flex cursor-pointer items-center gap-1.5 rounded-full px-3.5 py-1.5 text-sm font-medium whitespace-nowrap transition-all duration-150',
              isDomainActive(domain)
                ? 'bg-[var(--lume-accent)] text-[var(--lume-accent-fg)] shadow-sm'
                : 'text-[var(--lume-text-muted)] hover:bg-[var(--lume-surface-subtle)] hover:text-[var(--lume-text)]',
            ]"
            @click="navigateDomain(domain)"
          >
            <component :is="resolveIcon(domain.icon)" class="h-3.5 w-3.5" />
            <span>{{ domain.title }}</span>
          </button>
        </nav>

        <!-- Right 4 circular glass utility buttons -->
        <div class="flex items-center gap-2">
          <button
            type="button"
            title="全局快捷跳转 (Cmd + K)"
            class="lume-glass-pill inline-flex h-9 w-9 cursor-pointer items-center justify-center rounded-full text-[var(--lume-text-muted)] transition-colors hover:text-[var(--lume-text)]"
            @click="commandOpen = true"
          >
            <Search class="h-4 w-4" />
          </button>
          <ThemePopover />
          <MessageBell v-if="auth.user" />
          <UserMenu />
        </div>
      </div>
    </header>

    <!-- Main workspace container -->
    <div class="mx-auto flex max-w-[1440px] gap-5 px-4 pt-3 pb-10 sm:px-6">
      <!-- On-demand slim translucent secondary sidebar -->
      <aside v-if="secondaryItems.length > 0" class="hidden w-52 shrink-0 md:block">
        <div class="lume-glass sticky top-20 rounded-2xl p-2.5">
          <div
            class="px-3 pt-1 pb-2 text-[11px] font-medium tracking-wider text-[var(--lume-text-subtle)] uppercase"
          >
            {{ activeDomain?.title }}
          </div>
          <nav class="flex flex-col gap-1">
            <RouterLink
              v-for="item in secondaryItems"
              :key="String(item.id)"
              :to="item.path || '/dashboard'"
              :class="[
                'flex items-center gap-2.5 rounded-xl px-3 py-2 text-sm font-medium transition-all',
                route.path === item.path
                  ? 'bg-[var(--lume-accent-soft)] text-[var(--lume-accent-strong)] dark:text-[var(--lume-accent)]'
                  : 'text-[var(--lume-text-muted)] hover:bg-[var(--lume-surface-subtle)] hover:text-[var(--lume-text)]',
              ]"
            >
              <component :is="resolveIcon(item.icon)" class="h-4 w-4" />
              <span>{{ item.title }}</span>
            </RouterLink>
          </nav>
        </div>
      </aside>

      <!-- Mobile secondary nav strip -->
      <div class="min-w-0 flex-1">
        <div v-if="secondaryItems.length > 0" class="mb-4 flex gap-1.5 overflow-x-auto md:hidden">
          <RouterLink
            v-for="item in secondaryItems"
            :key="String(item.id)"
            :to="item.path || '/dashboard'"
            :class="[
              'lume-glass-pill inline-flex shrink-0 items-center gap-1.5 rounded-full px-3 py-1.5 text-xs font-medium',
              route.path === item.path
                ? 'border-[var(--lume-accent)] text-[var(--lume-accent)]'
                : 'text-[var(--lume-text-muted)]',
            ]"
          >
            <component :is="resolveIcon(item.icon)" class="h-3.5 w-3.5" />
            {{ item.title }}
          </RouterLink>
        </div>

        <RouterView v-if="auth.user" />
        <GlassCard v-else-if="auth.loadingProfile" class="mx-auto mt-10 max-w-md p-8 text-center">
          <div class="mx-auto h-6 w-32 animate-pulse rounded-lg bg-[var(--lume-border)]" />
          <p class="mt-3 text-xs text-[var(--lume-text-muted)]">正在恢复工作台会话...</p>
        </GlassCard>
        <GlassCard v-else class="mx-auto mt-10 max-w-md p-8 text-center">
          <div
            class="mx-auto flex h-11 w-11 items-center justify-center rounded-2xl bg-amber-500/12 text-amber-600 dark:text-amber-400"
          >
            <AlertTriangle class="h-5 w-5" />
          </div>
          <h2 class="mt-4 text-base font-semibold text-[var(--lume-text)]">暂时无法加载用户信息</h2>
          <p class="mt-1.5 text-xs text-[var(--lume-text-muted)]">
            {{ auth.profileError || "服务暂时不可用，您的登录凭证已保留，可稍后重试。" }}
          </p>
          <div class="mt-5 flex items-center justify-center gap-2.5">
            <LumeButton
              variant="primary"
              size="sm"
              :loading="auth.loadingProfile"
              @click="retryLoadProfile"
            >
              <RefreshCw class="h-3.5 w-3.5" />
              重新加载
            </LumeButton>
            <LumeButton variant="secondary" size="sm" @click="relogin">重新登录</LumeButton>
          </div>
        </GlassCard>
      </div>
    </div>

    <CommandPalette v-model:open="commandOpen" />
  </div>
</template>
