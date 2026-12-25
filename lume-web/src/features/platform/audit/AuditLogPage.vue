<script setup lang="ts">
import { useQuery } from "@tanstack/vue-query";
import type { ColumnDef } from "@tanstack/vue-table";
import { Download, Eye, Search } from "lucide-vue-next";
import { computed, h, ref } from "vue";
import type { AuditLogItem } from "@/shared/api/types";
import { useDebouncedRef } from "@/shared/composables/useDebouncedRef";
import { useToast } from "@/shared/composables/useToast";
import DataTable from "@/shared/ui/DataTable.vue";
import FormSheet from "@/shared/ui/FormSheet.vue";
import LumeButton from "@/shared/ui/LumeButton.vue";
import PageHeader from "@/shared/ui/PageHeader.vue";
import StatusBadge from "@/shared/ui/StatusBadge.vue";
import { formatDateTime } from "@/shared/utils/format";
import { platformApi } from "../platform.api";

const toast = useToast();
const page = ref(1);
const moduleFilter = ref("");
const operatorName = ref("");
const debouncedOperator = useDebouncedRef(operatorName, 250, () => {
  page.value = 1;
});
const successFilter = ref("");
const inspecting = ref<AuditLogItem | null>(null);

const { data: logsPage, isLoading } = useQuery({
  queryKey: ["platform", "audit-logs", page, moduleFilter, debouncedOperator, successFilter],
  queryFn: () =>
    platformApi.listAuditLogs({
      page: page.value,
      pageSize: 20,
      module: moduleFilter.value || undefined,
      operatorName: debouncedOperator.value || undefined,
      success: successFilter.value === "" ? undefined : successFilter.value === "true",
    }),
});

async function handleExport() {
  try {
    await platformApi.exportAuditLogsCsv({
      module: moduleFilter.value || undefined,
      operatorName: operatorName.value || undefined,
      success: successFilter.value === "" ? undefined : successFilter.value === "true",
    });
  } catch (err) {
    toast.error("导出失败", err instanceof Error ? err.message : undefined);
  }
}

const columns = computed<ColumnDef<AuditLogItem>[]>(() => [
  {
    accessorKey: "module",
    header: "模块 / 动作",
    cell: ({ row }) =>
      h("div", [
        h("div", { class: "font-medium text-[var(--lume-text)]" }, row.original.action),
        h("div", { class: "text-xs text-[var(--lume-text-muted)]" }, row.original.module),
      ]),
  },
  {
    accessorKey: "requestUri",
    header: "请求端点",
    cell: ({ row }) =>
      h(
        "code",
        { class: "text-xs text-[var(--lume-text-muted)]" },
        `${row.original.httpMethod || ""} ${row.original.requestUri || ""}`,
      ),
  },
  {
    accessorKey: "operatorName",
    header: "操作人",
    cell: ({ row }) => row.original.operatorName || "anonymous",
  },
  {
    accessorKey: "success",
    header: "结果",
    cell: ({ row }) =>
      h(StatusBadge, { tone: row.original.success ? "success" : "danger" }, () =>
        row.original.success ? "成功" : "失败",
      ),
  },
  { accessorKey: "durationMs", header: "耗时", cell: ({ row }) => `${row.original.durationMs} ms` },
  {
    accessorKey: "occurredAt",
    header: "时间",
    cell: ({ row }) =>
      h(
        "span",
        { class: "text-xs text-[var(--lume-text-muted)]" },
        formatDateTime(row.original.occurredAt),
      ),
  },
  {
    id: "actions",
    header: "详情",
    cell: ({ row }) =>
      h(
        LumeButton,
        { variant: "ghost", size: "sm", onClick: () => (inspecting.value = row.original) },
        () => [h(Eye, { class: "h-3.5 w-3.5" }), "查看"],
      ),
  },
]);
</script>

<template>
  <div>
    <PageHeader
      title="操作日志"
      description="通过 AOP 异步采集所有关键写接口的操作审计与 TraceId 链路追踪"
    >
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
            v-model="operatorName"
            type="text"
            placeholder="按操作人检索"
            class="lume-input py-1.5 pl-8 text-xs"
          />
        </div>
        <select v-model="moduleFilter" class="lume-input w-32 py-1.5 text-xs" @change="page = 1">
          <option value="">全部模块</option>
          <option value="iam">组织与权限</option>
          <option value="platform">平台配置</option>
        </select>
        <select v-model="successFilter" class="lume-input w-28 py-1.5 text-xs" @change="page = 1">
          <option value="">全部结果</option>
          <option value="true">成功</option>
          <option value="false">失败</option>
        </select>
      </template>
    </DataTable>

    <FormSheet
      :open="Boolean(inspecting)"
      title="审计事件详情"
      :description="inspecting ? `TraceId: ${inspecting.traceId || '—'}` : ''"
      @update:open="!$event && (inspecting = null)"
    >
      <dl v-if="inspecting" class="space-y-3 text-sm">
        <div class="flex justify-between gap-4 border-b border-[var(--lume-border)] pb-2">
          <dt class="text-[var(--lume-text-muted)]">模块 / 动作</dt>
          <dd class="font-medium">{{ inspecting.module }} / {{ inspecting.action }}</dd>
        </div>
        <div class="flex justify-between gap-4 border-b border-[var(--lume-border)] pb-2">
          <dt class="text-[var(--lume-text-muted)]">操作人 / IP</dt>
          <dd>{{ inspecting.operatorName || "anonymous" }} ({{ inspecting.clientIp || "—" }})</dd>
        </div>
        <div class="flex justify-between gap-4 border-b border-[var(--lume-border)] pb-2">
          <dt class="text-[var(--lume-text-muted)]">接口</dt>
          <dd class="font-mono text-xs">{{ inspecting.httpMethod }} {{ inspecting.requestUri }}</dd>
        </div>
        <div class="flex justify-between gap-4 border-b border-[var(--lume-border)] pb-2">
          <dt class="text-[var(--lume-text-muted)]">耗时 / 状态</dt>
          <dd>{{ inspecting.durationMs }} ms · {{ inspecting.success ? "成功" : "失败" }}</dd>
        </div>
        <div class="flex justify-between gap-4 border-b border-[var(--lume-border)] pb-2">
          <dt class="text-[var(--lume-text-muted)]">发生时间</dt>
          <dd>{{ formatDateTime(inspecting.occurredAt) }}</dd>
        </div>
        <div v-if="inspecting.errorMessage">
          <dt class="mb-1 text-[var(--lume-text-muted)]">异常摘要</dt>
          <dd
            class="rounded-xl bg-rose-500/10 p-3 font-mono text-xs text-rose-600 dark:text-rose-400"
          >
            {{ inspecting.errorMessage }}
          </dd>
        </div>
      </dl>
    </FormSheet>
  </div>
</template>
