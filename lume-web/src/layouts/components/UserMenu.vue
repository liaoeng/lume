<script setup lang="ts">
import { useQueryClient } from "@tanstack/vue-query";
import { LogOut, UserCircle } from "lucide-vue-next";
import {
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuPortal,
  DropdownMenuRoot,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "reka-ui";
import { computed } from "vue";
import { useRouter } from "vue-router";
import { useAuthStore } from "@/features/auth/auth.store";
import { resolveAssetUrl } from "@/shared/api/client";

const auth = useAuthStore();
const router = useRouter();
const queryClient = useQueryClient();

const initials = computed(() => {
  const name = auth.user?.nickname || auth.user?.username || "L";
  return name.slice(0, 1).toUpperCase();
});

async function handleLogout() {
  await auth.logout();
  queryClient.clear();
  await router.replace("/login");
}
</script>

<template>
  <DropdownMenuRoot>
    <DropdownMenuTrigger
      title="账号菜单"
      class="lume-glass-pill inline-flex h-9 w-9 cursor-pointer items-center justify-center overflow-hidden rounded-full text-xs font-semibold text-[var(--lume-text)] transition-transform hover:scale-105"
    >
      <img
        v-if="auth.user?.avatar"
        :src="resolveAssetUrl(auth.user.avatar)"
        :alt="auth.user.nickname"
        class="h-full w-full object-cover"
      />
      <span
        v-else
        class="flex h-full w-full items-center justify-center bg-[var(--lume-accent-soft)] text-[var(--lume-accent-strong)] dark:text-[var(--lume-accent)]"
      >
        {{ initials }}
      </span>
    </DropdownMenuTrigger>
    <DropdownMenuPortal>
      <DropdownMenuContent
        align="end"
        :side-offset="10"
        class="lume-glass-strong z-50 w-52 rounded-2xl p-1.5 focus:outline-none"
      >
        <div class="px-3 py-2">
          <div class="truncate text-sm font-semibold text-[var(--lume-text)]">
            {{ auth.user?.nickname || auth.user?.username }}
          </div>
          <div class="truncate text-xs text-[var(--lume-text-muted)]">
            {{ auth.user?.email || (auth.user?.username ? `@${auth.user.username}` : "") }}
          </div>
        </div>
        <DropdownMenuSeparator class="my-1 h-px bg-[var(--lume-border)]" />
        <DropdownMenuItem
          class="flex cursor-pointer items-center gap-2 rounded-xl px-3 py-2 text-sm text-[var(--lume-text)] outline-none hover:bg-[var(--lume-surface-subtle)]"
          @select="router.push('/profile')"
        >
          <UserCircle class="h-4 w-4 text-[var(--lume-text-muted)]" />
          个人资料与改密
        </DropdownMenuItem>
        <DropdownMenuItem
          class="flex cursor-pointer items-center gap-2 rounded-xl px-3 py-2 text-sm text-rose-600 outline-none hover:bg-rose-500/10 dark:text-rose-400"
          @select="handleLogout"
        >
          <LogOut class="h-4 w-4" />
          退出登录
        </DropdownMenuItem>
      </DropdownMenuContent>
    </DropdownMenuPortal>
  </DropdownMenuRoot>
</template>
