<script setup lang="ts">
import { CornerDownLeft, Search, Sparkles } from "lucide-vue-next";
import { DialogContent, DialogOverlay, DialogPortal, DialogRoot, DialogTitle } from "reka-ui";
import { computed, onBeforeUnmount, onMounted, ref, watch } from "vue";
import { useRouter } from "vue-router";
import { useAuthStore } from "@/features/auth/auth.store";
import type { MenuNode } from "@/shared/api/types";
import { resolveIcon } from "@/shared/utils/icons";

const props = defineProps<{ open: boolean }>();
const emit = defineEmits<{ "update:open": [value: boolean] }>();

const router = useRouter();
const auth = useAuthStore();
const query = ref("");

interface CommandEntry {
  title: string;
  group: string;
  path: string;
  icon?: string | null;
}

const entries = computed<CommandEntry[]>(() => {
  const list: CommandEntry[] = [];
  const walk = (nodes: MenuNode[], group: string) => {
    for (const node of nodes) {
      if (node.type === "MENU" && node.path) {
        list.push({ title: node.title, group, path: node.path, icon: node.icon });
      }
      if (node.children?.length) {
        walk(node.children, node.title);
      }
    }
  };
  walk(auth.navigation, "主导航");
  list.push({ title: "个人资料与安全", group: "账号中心", path: "/profile", icon: "UserCog" });
  return list;
});

const filtered = computed(() => {
  const keyword = query.value.trim().toLowerCase();
  if (!keyword) {
    return entries.value;
  }
  return entries.value.filter(
    (item) =>
      item.title.toLowerCase().includes(keyword) ||
      item.group.toLowerCase().includes(keyword) ||
      item.path.toLowerCase().includes(keyword),
  );
});

watch(
  () => props.open,
  (isOpen) => {
    if (isOpen) {
      query.value = "";
    }
  },
);

function selectEntry(path: string) {
  emit("update:open", false);
  void router.push(path);
}

function onKeydown(event: KeyboardEvent) {
  if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === "k") {
    event.preventDefault();
    emit("update:open", !props.open);
  }
}

onMounted(() => window.addEventListener("keydown", onKeydown));
onBeforeUnmount(() => window.removeEventListener("keydown", onKeydown));
</script>

<template>
  <DialogRoot :open="open" @update:open="emit('update:open', $event)">
    <DialogPortal>
      <DialogOverlay class="fixed inset-0 z-50 bg-black/25 backdrop-blur-[2px]" />
      <DialogContent
        class="lume-glass-strong fixed top-[18%] left-1/2 z-50 w-[92vw] max-w-lg -translate-x-1/2 overflow-hidden rounded-2xl focus:outline-none"
      >
        <DialogTitle class="sr-only">全局快捷跳转</DialogTitle>
        <div class="flex items-center gap-2.5 border-b border-[var(--lume-border)] px-4 py-3">
          <Search class="h-4 w-4 text-[var(--lume-text-muted)]" />
          <input
            v-model="query"
            autofocus
            type="text"
            placeholder="搜索页面、功能或路由路径..."
            class="w-full bg-transparent text-sm text-[var(--lume-text)] placeholder:text-[var(--lume-text-subtle)] focus:outline-none"
            @keydown.enter.prevent="filtered[0] && selectEntry(filtered[0].path)"
          />
          <kbd
            class="rounded-md border border-[var(--lume-border)] px-1.5 py-0.5 text-[10px] text-[var(--lume-text-muted)]"
          >
            ESC
          </kbd>
        </div>

        <div class="max-h-72 overflow-y-auto p-2">
          <div
            v-if="filtered.length === 0"
            class="flex flex-col items-center gap-1.5 py-10 text-xs text-[var(--lume-text-muted)]"
          >
            <Sparkles class="h-5 w-5 opacity-40" />
            未找到匹配页面
          </div>
          <button
            v-for="item in filtered"
            :key="item.path"
            type="button"
            class="flex w-full cursor-pointer items-center justify-between rounded-xl px-3 py-2.5 text-left text-sm transition-colors hover:bg-[var(--lume-accent-soft)]"
            @click="selectEntry(item.path)"
          >
            <div class="flex items-center gap-2.5">
              <component :is="resolveIcon(item.icon)" class="h-4 w-4 text-[var(--lume-accent)]" />
              <span class="font-medium text-[var(--lume-text)]">{{ item.title }}</span>
              <span class="text-xs text-[var(--lume-text-muted)]">{{ item.group }}</span>
            </div>
            <CornerDownLeft class="h-3.5 w-3.5 text-[var(--lume-text-subtle)]" />
          </button>
        </div>
      </DialogContent>
    </DialogPortal>
  </DialogRoot>
</template>
