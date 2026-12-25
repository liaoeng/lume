<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from "@tanstack/vue-query";
import { Bell, CheckCheck, Radio } from "lucide-vue-next";
import { PopoverContent, PopoverPortal, PopoverRoot, PopoverTrigger } from "reka-ui";
import { computed, ref } from "vue";
import { apiClient, unwrapResponse } from "@/shared/api/client";
import type { EntityId } from "@/shared/api/types";
import { useSseMessages } from "@/shared/composables/useSseMessages";
import { useToast } from "@/shared/composables/useToast";
import { formatRelativeTime } from "@/shared/utils/format";

const open = ref(false);
const queryClient = useQueryClient();
const toast = useToast();
const { connected } = useSseMessages();

const { data: unreadData } = useQuery({
  queryKey: ["messages", "unread"],
  queryFn: async () =>
    unwrapResponse(await apiClient.GET("/api/v1/platform/messages/unread-count")),
  refetchInterval: 60_000,
});

const { data: listData, isLoading } = useQuery({
  queryKey: ["messages", "list"],
  queryFn: async () =>
    unwrapResponse(
      await apiClient.GET("/api/v1/platform/messages", {
        params: { query: { page: 1, pageSize: 12 } },
      }),
    ),
  enabled: computed(() => open.value),
});

const markReadMutation = useMutation({
  mutationFn: async (id: EntityId) =>
    unwrapResponse(
      await apiClient.PUT("/api/v1/platform/messages/{id}/read", { params: { path: { id } } }),
    ),
  onSuccess: () => {
    void queryClient.invalidateQueries({ queryKey: ["messages"] });
  },
  onError: (err: Error) => toast.error("标记已读失败", err.message),
});

const markAllMutation = useMutation({
  mutationFn: async () => unwrapResponse(await apiClient.PUT("/api/v1/platform/messages/read-all")),
  onSuccess: () => {
    toast.success("已将全部站内消息标记为已读");
    void queryClient.invalidateQueries({ queryKey: ["messages"] });
  },
  onError: (err: Error) => toast.error("操作失败", err.message),
});

const unreadCount = computed(() => unreadData.value?.count ?? 0);
const messages = computed(() => listData.value?.items ?? []);
</script>

<template>
  <PopoverRoot v-model:open="open">
    <PopoverTrigger
      title="站内消息"
      class="lume-glass-pill relative inline-flex h-9 w-9 cursor-pointer items-center justify-center rounded-full text-[var(--lume-text-muted)] transition-colors hover:text-[var(--lume-text)]"
    >
      <Bell class="h-4 w-4" />
      <span
        v-if="unreadCount > 0"
        class="absolute -top-0.5 -right-0.5 flex h-4 min-w-4 items-center justify-center rounded-full bg-rose-500 px-1 text-[10px] font-semibold text-white"
      >
        {{ unreadCount > 99 ? "99+" : unreadCount }}
      </span>
    </PopoverTrigger>
    <PopoverPortal>
      <PopoverContent
        align="end"
        :side-offset="10"
        class="lume-glass-strong z-50 w-84 overflow-hidden rounded-2xl focus:outline-none"
      >
        <div
          class="flex items-center justify-between border-b border-[var(--lume-border)] px-4 py-3"
        >
          <div class="flex items-center gap-2">
            <span class="text-sm font-semibold text-[var(--lume-text)]">消息盒子</span>
            <span
              class="inline-flex items-center gap-1 rounded-full bg-[var(--lume-surface-subtle)] px-2 py-0.5 text-[10px] text-[var(--lume-text-muted)]"
            >
              <Radio :class="['h-2.5 w-2.5', connected ? 'text-emerald-500' : 'text-zinc-400']" />
              {{ connected ? "实时连接" : "重连中" }}
            </span>
          </div>
          <button
            v-if="unreadCount > 0"
            type="button"
            :disabled="markAllMutation.isPending.value"
            class="inline-flex cursor-pointer items-center gap-1 text-xs font-medium text-[var(--lume-accent)] hover:underline disabled:cursor-not-allowed disabled:opacity-50"
            @click="markAllMutation.mutate()"
          >
            <CheckCheck class="h-3.5 w-3.5" />
            全部已读
          </button>
        </div>

        <div class="max-h-80 overflow-y-auto divide-y divide-[var(--lume-border)]">
          <div v-if="isLoading" class="p-4 text-center text-xs text-[var(--lume-text-muted)]">
            加载中...
          </div>
          <div
            v-else-if="messages.length === 0"
            class="p-8 text-center text-xs text-[var(--lume-text-muted)]"
          >
            暂无站内消息
          </div>
          <button
            v-for="msg in messages"
            :key="String(msg.id)"
            type="button"
            class="flex w-full cursor-pointer items-start gap-2.5 px-4 py-3 text-left transition-colors hover:bg-[var(--lume-surface-subtle)]"
            @click="!msg.read && markReadMutation.mutate(msg.id)"
          >
            <span
              :class="[
                'mt-1.5 h-2 w-2 shrink-0 rounded-full',
                msg.read ? 'bg-transparent' : 'bg-[var(--lume-accent)]',
              ]"
            />
            <div class="min-w-0 flex-1">
              <div class="flex items-center justify-between gap-2">
                <span class="truncate text-xs font-medium text-[var(--lume-text)]">{{
                  msg.title
                }}</span>
                <span class="shrink-0 text-[10px] text-[var(--lume-text-subtle)]">
                  {{ formatRelativeTime(msg.createdAt) }}
                </span>
              </div>
              <p class="mt-0.5 line-clamp-2 text-xs text-[var(--lume-text-muted)]">
                {{ msg.content }}
              </p>
            </div>
          </button>
        </div>
      </PopoverContent>
    </PopoverPortal>
  </PopoverRoot>
</template>
