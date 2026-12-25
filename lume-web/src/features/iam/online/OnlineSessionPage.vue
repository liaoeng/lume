<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from "@tanstack/vue-query";
import type { ColumnDef } from "@tanstack/vue-table";
import { LogOut, RefreshCw, Search } from "lucide-vue-next";
import { computed, h, ref } from "vue";
import type { OnlineSessionItem } from "@/shared/api/types";
import { useDebouncedRef } from "@/shared/composables/useDebouncedRef";
import { usePermission } from "@/shared/composables/usePermission";
import { useToast } from "@/shared/composables/useToast";
import ConfirmDialog from "@/shared/ui/ConfirmDialog.vue";
import DataTable from "@/shared/ui/DataTable.vue";
import LumeButton from "@/shared/ui/LumeButton.vue";
import PageHeader from "@/shared/ui/PageHeader.vue";
import StatusBadge from "@/shared/ui/StatusBadge.vue";
import { formatDateTime } from "@/shared/utils/format";
import { iamApi } from "../iam.api";

const { can } = usePermission();
const toast = useToast();
const queryClient = useQueryClient();

const keyword = ref("");
const debouncedKeyword = useDebouncedRef(keyword);
const kicking = ref<OnlineSessionItem | null>(null);

const {
  data: sessions,
  isLoading,
  refetch,
  isFetching,
} = useQuery({
  queryKey: ["iam", "online-sessions", debouncedKeyword],
  queryFn: () => iamApi.listOnlineSessions(debouncedKeyword.value || undefined),
});

const kickMutation = useMutation({
  mutationFn: (sessionId: string) => iamApi.kickoutOnlineSession(sessionId),
  onSuccess: () => {
    toast.success("已强制终止该会话");
    kicking.value = null;
    void queryClient.invalidateQueries({ queryKey: ["iam", "online-sessions"] });
  },
  onError: (err: Error) => toast.error("强退失败", err.message),
});

const columns = computed<ColumnDef<OnlineSessionItem>[]>(() => [
  {
    accessorKey: "username",
    header: "在线成员",
    cell: ({ row }) =>
      h("div", { class: "flex items-center gap-2" }, [
        h("div", [
          h("div", { class: "font-medium text-[var(--lume-text)]" }, row.original.nickname),
          h("div", { class: "text-xs text-[var(--lume-text-muted)]" }, `@${row.original.username}`),
        ]),
        row.original.current && h(StatusBadge, { tone: "primary", dot: false }, () => "当前"),
      ]),
  },
  {
    accessorKey: "clientIp",
    header: "来源 IP",
    cell: ({ row }) =>
      h("code", { class: "text-xs text-[var(--lume-text-muted)]" }, row.original.clientIp || "—"),
  },
  {
    accessorKey: "userAgent",
    header: "客户端终端",
    cell: ({ row }) =>
      h(
        "span",
        {
          class: "block max-w-sm truncate text-xs text-[var(--lume-text-muted)]",
          title: row.original.userAgent ?? "",
        },
        row.original.userAgent || "—",
      ),
  },
  {
    accessorKey: "loginAt",
    header: "登录时间",
    cell: ({ row }) =>
      h(
        "span",
        { class: "text-xs text-[var(--lume-text-muted)]" },
        formatDateTime(row.original.loginAt),
      ),
  },
  {
    id: "actions",
    header: "操作",
    cell: ({ row }) =>
      can("iam:online:kick") && !row.original.current
        ? h(
            LumeButton,
            { variant: "danger", size: "sm", onClick: () => (kicking.value = row.original) },
            () => [h(LogOut, { class: "h-3.5 w-3.5" }), "强退"],
          )
        : h("span", { class: "text-xs text-[var(--lume-text-subtle)]" }, "—"),
  },
]);
</script>

<template>
  <div>
    <PageHeader title="在线会话" description="实时监控全站活跃登录会话，支持管理员一键强制踢下线">
      <template #actions>
        <LumeButton variant="secondary" :loading="isFetching" @click="refetch()">
          <RefreshCw class="h-4 w-4" />
          刷新
        </LumeButton>
      </template>
    </PageHeader>

    <DataTable
      :data="sessions ?? []"
      :columns="columns"
      :loading="isLoading"
      empty-text="当前无活跃会话"
    >
      <template #filters>
        <div class="relative w-64">
          <Search
            class="pointer-events-none absolute top-1/2 left-3 h-3.5 w-3.5 -translate-y-1/2 text-[var(--lume-text-subtle)]"
          />
          <input
            v-model="keyword"
            type="text"
            placeholder="按账号、昵称或 IP 过滤"
            class="lume-input py-1.5 pl-8 text-xs"
          />
        </div>
      </template>
    </DataTable>

    <ConfirmDialog
      :open="Boolean(kicking)"
      title="确认强制踢下线该会话？"
      :description="
        kicking
          ? `成员「${kicking.nickname}」(${kicking.clientIp || '未知IP'}) 将立即失去登录状态。`
          : ''
      "
      confirm-text="确认强退"
      :loading="kickMutation.isPending.value"
      @update:open="!$event && (kicking = null)"
      @confirm="kicking && kickMutation.mutate(kicking.sessionId)"
    />
  </div>
</template>
