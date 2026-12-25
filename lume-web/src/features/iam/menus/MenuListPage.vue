<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from "@tanstack/vue-query";
import type { ColumnDef } from "@tanstack/vue-table";
import { Pencil, Plus, Trash2 } from "lucide-vue-next";
import { computed, h, ref } from "vue";
import { useAuthStore } from "@/features/auth/auth.store";
import type { EntityId, MenuNode } from "@/shared/api/types";
import { usePermission } from "@/shared/composables/usePermission";
import { useToast } from "@/shared/composables/useToast";
import ConfirmDialog from "@/shared/ui/ConfirmDialog.vue";
import DataTable from "@/shared/ui/DataTable.vue";
import LumeButton from "@/shared/ui/LumeButton.vue";
import PageHeader from "@/shared/ui/PageHeader.vue";
import StatusBadge from "@/shared/ui/StatusBadge.vue";
import { resolveIcon } from "@/shared/utils/icons";
import { flattenMenus, iamApi } from "../iam.api";
import MenuFormSheet from "./MenuFormSheet.vue";

type FlatMenu = MenuNode & { depth: number };

const { can } = usePermission();
const auth = useAuthStore();
const toast = useToast();
const queryClient = useQueryClient();

const sheetOpen = ref(false);
const editing = ref<MenuNode | null>(null);
const defaultParentId = ref<EntityId>(0);
const deleting = ref<MenuNode | null>(null);

const { data: menuTree, isLoading } = useQuery({
  queryKey: ["iam", "menus"],
  queryFn: iamApi.listMenuTree,
});

const flatRows = computed<FlatMenu[]>(() => flattenMenus(menuTree.value ?? []));

const deleteMutation = useMutation({
  mutationFn: (id: EntityId) => iamApi.deleteMenu(id),
  onSuccess: async () => {
    toast.success("菜单节点已删除");
    deleting.value = null;
    void queryClient.invalidateQueries({ queryKey: ["iam", "menus"] });
    await auth.fetchProfile().catch(() => undefined);
  },
  onError: (err: Error) => toast.error("删除失败", err.message),
});

const typeMap: Record<string, { label: string; tone: string }> = {
  DIRECTORY: { label: "目录", tone: "primary" },
  MENU: { label: "页面", tone: "success" },
  BUTTON: { label: "按钮", tone: "muted" },
};

const columns = computed<ColumnDef<FlatMenu>[]>(() => [
  {
    accessorKey: "title",
    header: "菜单名称",
    cell: ({ row }) =>
      h(
        "div",
        {
          class: "flex items-center gap-2 font-medium text-[var(--lume-text)]",
          style: { paddingLeft: `${row.original.depth * 20}px` },
        },
        [
          h(resolveIcon(row.original.icon), {
            class: "h-4 w-4 shrink-0 text-[var(--lume-accent)]",
          }),
          h("span", row.original.title),
        ],
      ),
  },
  {
    accessorKey: "type",
    header: "类型",
    cell: ({ row }) => {
      const meta = typeMap[row.original.type] ?? { label: row.original.type, tone: "muted" };
      return h(StatusBadge, { tone: meta.tone, dot: false }, () => meta.label);
    },
  },
  {
    accessorKey: "path",
    header: "路由路径",
    cell: ({ row }) =>
      h("code", { class: "text-xs text-[var(--lume-text-muted)]" }, row.original.path || "—"),
  },
  {
    accessorKey: "permission",
    header: "权限标识",
    cell: ({ row }) =>
      h("code", { class: "text-xs text-[var(--lume-text-muted)]" }, row.original.permission || "—"),
  },
  { accessorKey: "sortOrder", header: "排序" },
  {
    accessorKey: "status",
    header: "状态",
    cell: ({ row }) =>
      h(StatusBadge, { tone: row.original.status === "ACTIVE" ? "success" : "muted" }, () =>
        row.original.status === "ACTIVE" ? "正常" : "停用",
      ),
  },
  {
    id: "actions",
    header: "操作",
    cell: ({ row }) =>
      h("div", { class: "flex items-center gap-1" }, [
        can("iam:menu:create") &&
          row.original.type !== "BUTTON" &&
          h(
            LumeButton,
            {
              variant: "ghost",
              size: "sm",
              onClick: () => {
                editing.value = null;
                defaultParentId.value = row.original.id;
                sheetOpen.value = true;
              },
            },
            () => [h(Plus, { class: "h-3.5 w-3.5" }), "子项"],
          ),
        can("iam:menu:update") &&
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
        can("iam:menu:delete") &&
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
    <PageHeader title="菜单管理" description="配置顶部导航域、侧栏页面路由以及按钮权限标识">
      <template #actions>
        <LumeButton
          v-if="can('iam:menu:create')"
          variant="primary"
          @click="
            editing = null;
            defaultParentId = 0;
            sheetOpen = true;
          "
        >
          <Plus class="h-4 w-4" />
          新增菜单
        </LumeButton>
      </template>
    </PageHeader>

    <DataTable :data="flatRows" :columns="columns" :loading="isLoading" />

    <MenuFormSheet
      v-model:open="sheetOpen"
      :editing="editing"
      :default-parent-id="defaultParentId"
      :menus="menuTree ?? []"
    />

    <ConfirmDialog
      :open="Boolean(deleting)"
      title="确认删除该菜单节点？"
      :description="deleting ? `即将删除「${deleting.title}」，若存在子菜单需先删除子项。` : ''"
      :loading="deleteMutation.isPending.value"
      @update:open="!$event && (deleting = null)"
      @confirm="deleting && deleteMutation.mutate(deleting.id)"
    />
  </div>
</template>
