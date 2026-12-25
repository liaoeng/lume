<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from "@tanstack/vue-query";
import type { ColumnDef } from "@tanstack/vue-table";
import { Pencil, Pin, Plus, Search, Trash2 } from "lucide-vue-next";
import { computed, h, ref } from "vue";
import type { NoticeItem } from "@/shared/api/types";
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
import NoticeFormSheet from "./NoticeFormSheet.vue";

const { can } = usePermission();
const toast = useToast();
const queryClient = useQueryClient();

const page = ref(1);
const keyword = ref("");
const debouncedKeyword = useDebouncedRef(keyword, 250, () => {
  page.value = 1;
});
const category = ref("");
const status = ref("");
const sheetOpen = ref(false);
const editing = ref<NoticeItem | null>(null);
const deleting = ref<NoticeItem | null>(null);

const { data: noticesPage, isLoading } = useQuery({
  queryKey: ["platform", "notices", page, debouncedKeyword, category, status],
  queryFn: () =>
    platformApi.listNotices({
      page: page.value,
      pageSize: 15,
      keyword: debouncedKeyword.value || undefined,
      category: category.value || undefined,
      status: status.value || undefined,
    }),
});

const deleteMutation = useMutation({
  mutationFn: (id: NoticeItem["id"]) => platformApi.deleteNotice(id),
  onSuccess: () => {
    toast.success("公告已删除");
    deleting.value = null;
    void queryClient.invalidateQueries({ queryKey: ["platform", "notices"] });
    void queryClient.invalidateQueries({ queryKey: ["dashboard"] });
  },
  onError: (err: Error) => toast.error("删除失败", err.message),
});

const catMap: Record<string, { label: string; tone: string }> = {
  ANNOUNCEMENT: { label: "平台公告", tone: "primary" },
  RELEASE: { label: "版本更新", tone: "success" },
  MAINTENANCE: { label: "维护通知", tone: "warning" },
};

const statusMap: Record<string, { label: string; tone: string }> = {
  PUBLISHED: { label: "已发布", tone: "success" },
  DRAFT: { label: "草稿", tone: "muted" },
  ARCHIVED: { label: "已归档", tone: "warning" },
};

const columns = computed<ColumnDef<NoticeItem>[]>(() => [
  {
    accessorKey: "title",
    header: "标题",
    cell: ({ row }) =>
      h("div", { class: "flex items-center gap-1.5 font-medium text-[var(--lume-text)]" }, [
        row.original.pinned && h(Pin, { class: "h-3.5 w-3.5 shrink-0 text-[var(--lume-accent)]" }),
        h("span", { class: "truncate max-w-md" }, row.original.title),
      ]),
  },
  {
    accessorKey: "category",
    header: "分类",
    cell: ({ row }) => {
      const m = catMap[row.original.category] ?? { label: row.original.category, tone: "muted" };
      return h(StatusBadge, { tone: m.tone, dot: false }, () => m.label);
    },
  },
  {
    accessorKey: "status",
    header: "状态",
    cell: ({ row }) => {
      const m = statusMap[row.original.status] ?? { label: row.original.status, tone: "muted" };
      return h(StatusBadge, { tone: m.tone }, () => m.label);
    },
  },
  {
    accessorKey: "publishedAt",
    header: "发布时间",
    cell: ({ row }) =>
      h(
        "span",
        { class: "text-xs text-[var(--lume-text-muted)]" },
        formatDateTime(row.original.publishedAt || row.original.createdAt),
      ),
  },
  {
    id: "actions",
    header: "操作",
    cell: ({ row }) =>
      h("div", { class: "flex items-center gap-1" }, [
        can("platform:notice:update") &&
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
        can("platform:notice:delete") &&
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
    <PageHeader
      title="公告管理"
      description="发布平台公告、版本动态与维护通知，自动触发站内消息推送"
    >
      <template #actions>
        <LumeButton
          v-if="can('platform:notice:create')"
          variant="primary"
          @click="
            editing = null;
            sheetOpen = true;
          "
        >
          <Plus class="h-4 w-4" />
          发布公告
        </LumeButton>
      </template>
    </PageHeader>

    <DataTable
      :data="noticesPage?.items ?? []"
      :columns="columns"
      :loading="isLoading"
      :total="noticesPage?.total ?? 0"
      :page="page"
      :page-size="15"
      @update:page="page = $event"
    >
      <template #filters>
        <div class="relative w-56">
          <Search
            class="pointer-events-none absolute top-1/2 left-3 h-3.5 w-3.5 -translate-y-1/2 text-[var(--lume-text-subtle)]"
          />
          <input
            v-model="keyword"
            type="text"
            placeholder="搜索公告标题"
            class="lume-input py-1.5 pl-8 text-xs"
          />
        </div>
        <select v-model="category" class="lume-input w-32 py-1.5 text-xs" @change="page = 1">
          <option value="">全部分类</option>
          <option value="ANNOUNCEMENT">平台公告</option>
          <option value="RELEASE">版本更新</option>
          <option value="MAINTENANCE">维护通知</option>
        </select>
        <select v-model="status" class="lume-input w-28 py-1.5 text-xs" @change="page = 1">
          <option value="">全部状态</option>
          <option value="PUBLISHED">已发布</option>
          <option value="DRAFT">草稿</option>
          <option value="ARCHIVED">已归档</option>
        </select>
      </template>
    </DataTable>

    <NoticeFormSheet v-model:open="sheetOpen" :editing="editing" />

    <ConfirmDialog
      :open="Boolean(deleting)"
      title="确认删除该公告？"
      :description="deleting ? `即将删除公告「${deleting.title}」。` : ''"
      :loading="deleteMutation.isPending.value"
      @update:open="!$event && (deleting = null)"
      @confirm="deleting && deleteMutation.mutate(deleting.id)"
    />
  </div>
</template>
