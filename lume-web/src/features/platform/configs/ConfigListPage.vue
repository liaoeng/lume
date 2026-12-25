<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from "@tanstack/vue-query";
import type { ColumnDef } from "@tanstack/vue-table";
import { Pencil, Plus, Search, Trash2 } from "lucide-vue-next";
import { computed, h, ref } from "vue";
import type { ConfigItem } from "@/shared/api/types";
import { useDebouncedRef } from "@/shared/composables/useDebouncedRef";
import { usePermission } from "@/shared/composables/usePermission";
import { useToast } from "@/shared/composables/useToast";
import ConfirmDialog from "@/shared/ui/ConfirmDialog.vue";
import DataTable from "@/shared/ui/DataTable.vue";
import LumeButton from "@/shared/ui/LumeButton.vue";
import PageHeader from "@/shared/ui/PageHeader.vue";
import StatusBadge from "@/shared/ui/StatusBadge.vue";
import { formatDateTime } from "@/shared/utils/format";
import { platformApi } from "../platform.api";
import ConfigFormSheet from "./ConfigFormSheet.vue";

const { can } = usePermission();
const toast = useToast();
const queryClient = useQueryClient();

const page = ref(1);
const keyword = ref("");
const debouncedKeyword = useDebouncedRef(keyword, 250, () => {
  page.value = 1;
});
const sheetOpen = ref(false);
const editing = ref<ConfigItem | null>(null);
const deleting = ref<ConfigItem | null>(null);

const { data: configsPage, isLoading } = useQuery({
  queryKey: ["platform", "configs", page, debouncedKeyword],
  queryFn: () =>
    platformApi.listConfigs({
      page: page.value,
      pageSize: 15,
      keyword: debouncedKeyword.value || undefined,
    }),
});

const deleteMutation = useMutation({
  mutationFn: (id: ConfigItem["id"]) => platformApi.deleteConfig(id),
  onSuccess: () => {
    toast.success("参数已删除");
    deleting.value = null;
    void queryClient.invalidateQueries({ queryKey: ["platform", "configs"] });
  },
  onError: (err: Error) => toast.error("删除失败", err.message),
});

const columns = computed<ColumnDef<ConfigItem>[]>(() => [
  {
    accessorKey: "name",
    header: "参数名称",
    cell: ({ row }) =>
      h("div", [
        h("div", { class: "font-medium text-[var(--lume-text)]" }, row.original.name),
        h("code", { class: "text-xs text-[var(--lume-text-muted)]" }, row.original.configKey),
      ]),
  },
  {
    accessorKey: "configValue",
    header: "当前值",
    cell: ({ row }) =>
      h(
        "code",
        { class: "rounded-md bg-[var(--lume-surface-subtle)] px-2 py-0.5 text-xs" },
        row.original.configValue,
      ),
  },
  {
    accessorKey: "builtIn",
    header: "类型",
    cell: ({ row }) =>
      h(StatusBadge, { tone: row.original.builtIn ? "primary" : "muted", dot: false }, () =>
        row.original.builtIn ? "系统内置" : "自定义",
      ),
  },
  {
    accessorKey: "description",
    header: "说明",
    cell: ({ row }) => row.original.description || "—",
  },
  {
    accessorKey: "updatedAt",
    header: "更新时间",
    cell: ({ row }) =>
      h(
        "span",
        { class: "text-xs text-[var(--lume-text-muted)]" },
        formatDateTime(row.original.updatedAt),
      ),
  },
  {
    id: "actions",
    header: "操作",
    cell: ({ row }) =>
      h("div", { class: "flex items-center gap-1" }, [
        can("platform:config:update") &&
          h(
            LumeButton,
            {
              variant: "ghost",
              size: "sm",
              onClick: () => {
                editing.value = row.original;
                sheetOpen.value = true;
              },
            },
            () => [h(Pencil, { class: "h-3.5 w-3.5" }), "编辑"],
          ),
        can("platform:config:delete") &&
          !row.original.builtIn &&
          h(
            LumeButton,
            { variant: "ghost", size: "sm", onClick: () => (deleting.value = row.original) },
            () => [h(Trash2, { class: "h-3.5 w-3.5 text-rose-500" })],
          ),
      ]),
  },
]);
</script>

<template>
  <div>
    <PageHeader title="参数配置" description="集中管理站点开关与动态运行参数">
      <template #actions>
        <LumeButton
          v-if="can('platform:config:create')"
          variant="primary"
          @click="
            editing = null;
            sheetOpen = true;
          "
        >
          <Plus class="h-4 w-4" />
          新增参数
        </LumeButton>
      </template>
    </PageHeader>

    <DataTable
      :data="configsPage?.items ?? []"
      :columns="columns"
      :loading="isLoading"
      :total="configsPage?.total ?? 0"
      :page="page"
      :page-size="15"
      @update:page="page = $event"
    >
      <template #filters>
        <div class="relative w-64">
          <Search
            class="pointer-events-none absolute top-1/2 left-3 h-3.5 w-3.5 -translate-y-1/2 text-[var(--lume-text-subtle)]"
          />
          <input
            v-model="keyword"
            type="text"
            placeholder="搜索参数键名或名称"
            class="lume-input py-1.5 pl-8 text-xs"
          />
        </div>
      </template>
    </DataTable>

    <ConfigFormSheet v-model:open="sheetOpen" :editing="editing" />

    <ConfirmDialog
      :open="Boolean(deleting)"
      title="确认删除该参数？"
      :description="deleting ? `即将删除参数「${deleting.configKey}」。` : ''"
      :loading="deleteMutation.isPending.value"
      @update:open="!$event && (deleting = null)"
      @confirm="deleting && deleteMutation.mutate(deleting.id)"
    />
  </div>
</template>
