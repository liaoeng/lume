<script setup lang="ts">
import { useQuery } from "@tanstack/vue-query";
import type { ColumnDef } from "@tanstack/vue-table";
import { Download, Search } from "lucide-vue-next";
import { computed, h, ref } from "vue";
import type { LoginLogItem } from "@/shared/api/types";
import { useDebouncedRef } from "@/shared/composables/useDebouncedRef";
import { useToast } from "@/shared/composables/useToast";
import DataTable from "@/shared/ui/DataTable.vue";
import LumeButton from "@/shared/ui/LumeButton.vue";
import PageHeader from "@/shared/ui/PageHeader.vue";
import StatusBadge from "@/shared/ui/StatusBadge.vue";
import { formatDateTime } from "@/shared/utils/format";
import { iamApi } from "../iam.api";

const toast = useToast();
const page = ref(1);
const username = ref("");
const debouncedUsername = useDebouncedRef(username, 250, () => {
  page.value = 1;
});
const successFilter = ref("");

const { data: logsPage, isLoading } = useQuery({
  queryKey: ["iam", "login-logs", page, debouncedUsername, successFilter],
  queryFn: () =>
    iamApi.listLoginLogs({
      page: page.value,
      pageSize: 20,
      username: debouncedUsername.value || undefined,
      success: successFilter.value === "" ? undefined : successFilter.value === "true",
    }),
});

async function handleExport() {
  try {
    await iamApi.exportLoginLogsCsv({
      username: username.value || undefined,
      success: successFilter.value === "" ? undefined : successFilter.value === "true",
    });
  } catch (err) {
    toast.error("导出失败", err instanceof Error ? err.message : undefined);
  }
}

const columns = computed<ColumnDef<LoginLogItem>[]>(() => [
  {
    accessorKey: "username",
    header: "账号",
    cell: ({ row }) => h("span", { class: "font-medium" }, row.original.username),
  },
  {
    accessorKey: "success",
    header: "结果",
    cell: ({ row }) =>
      h(StatusBadge, { tone: row.original.success ? "success" : "danger" }, () =>
        row.original.success ? "成功" : "失败",
      ),
  },
  { accessorKey: "message", header: "说明", cell: ({ row }) => row.original.message || "—" },
  {
    accessorKey: "clientIp",
    header: "来源 IP",
    cell: ({ row }) =>
      h("code", { class: "text-xs text-[var(--lume-text-muted)]" }, row.original.clientIp || "—"),
  },
  {
    accessorKey: "userAgent",
    header: "终端信息",
    cell: ({ row }) =>
      h(
        "span",
        {
          class: "block max-w-xs truncate text-xs text-[var(--lume-text-muted)]",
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
]);
</script>

<template>
  <div>
    <PageHeader title="登录记录" description="追踪系统所有账号的登录行为、来源 IP 与安全拦截记录">
      <template #actions>
        <LumeButton variant="secondary" size="sm" @click="handleExport">
          <Download class="h-3.5 w-3.5" />
          导出 CSV
        </LumeButton>
      </template>
    </PageHeader>

    <DataTable
      :data="logsPage?.items ?? []"
      :columns="columns"
      :loading="isLoading"
      :total="logsPage?.total ?? 0"
      :page="page"
      :page-size="20"
      @update:page="page = $event"
    >
      <template #filters>
        <div class="relative w-52">
          <Search
            class="pointer-events-none absolute top-1/2 left-3 h-3.5 w-3.5 -translate-y-1/2 text-[var(--lume-text-subtle)]"
          />
          <input
            v-model="username"
            type="text"
            placeholder="按用户名检索"
            class="lume-input py-1.5 pl-8 text-xs"
          />
        </div>
        <select v-model="successFilter" class="lume-input w-28 py-1.5 text-xs" @change="page = 1">
          <option value="">全部结果</option>
          <option value="true">登录成功</option>
          <option value="false">登录失败</option>
        </select>
      </template>
    </DataTable>
  </div>
</template>
