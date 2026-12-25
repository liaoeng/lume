<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from "@tanstack/vue-query";
import type { ColumnDef } from "@tanstack/vue-table";
import { Building2, Pencil, Plus, Trash2 } from "lucide-vue-next";
import { computed, h, ref } from "vue";
import type { DeptNode, EntityId } from "@/shared/api/types";
import { usePermission } from "@/shared/composables/usePermission";
import { useToast } from "@/shared/composables/useToast";
import ConfirmDialog from "@/shared/ui/ConfirmDialog.vue";
import DataTable from "@/shared/ui/DataTable.vue";
import LumeButton from "@/shared/ui/LumeButton.vue";
import PageHeader from "@/shared/ui/PageHeader.vue";
import StatusBadge from "@/shared/ui/StatusBadge.vue";
import { formatDateTime } from "@/shared/utils/format";
import { iamApi } from "../iam.api";
import DeptFormSheet from "./DeptFormSheet.vue";

type FlatDept = DeptNode & { depth: number };

const { can } = usePermission();
const toast = useToast();
const queryClient = useQueryClient();

const sheetOpen = ref(false);
const editing = ref<DeptNode | null>(null);
const defaultParentId = ref<EntityId>(0);
const deleting = ref<DeptNode | null>(null);

const { data: deptTree, isLoading } = useQuery({
  queryKey: ["iam", "depts"],
  queryFn: iamApi.listDeptTree,
});

function walk(nodes: DeptNode[], depth = 0): FlatDept[] {
  const rows: FlatDept[] = [];
  for (const node of nodes) {
    rows.push({ ...node, depth });
    if (node.children?.length) {
      rows.push(...walk(node.children, depth + 1));
    }
  }
  return rows;
}

const flatRows = computed<FlatDept[]>(() => walk(deptTree.value ?? []));

const deleteMutation = useMutation({
  mutationFn: (id: EntityId) => iamApi.deleteDept(id),
  onSuccess: () => {
    toast.success("部门已删除");
    deleting.value = null;
    void queryClient.invalidateQueries({ queryKey: ["iam", "depts"] });
  },
  onError: (err: Error) => toast.error("删除失败", err.message),
});

const columns = computed<ColumnDef<FlatDept>[]>(() => [
  {
    accessorKey: "name",
    header: "部门名称",
    cell: ({ row }) =>
      h(
        "div",
        {
          class: "flex items-center gap-2 font-medium text-[var(--lume-text)]",
          style: { paddingLeft: `${row.original.depth * 22}px` },
        },
        [
          h(Building2, { class: "h-4 w-4 shrink-0 text-[var(--lume-accent)]" }),
          h("span", row.original.name),
        ],
      ),
  },
  { accessorKey: "leader", header: "负责人", cell: ({ row }) => row.original.leader || "—" },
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
    accessorKey: "createdAt",
    header: "创建时间",
    cell: ({ row }) =>
      h(
        "span",
        { class: "text-xs text-[var(--lume-text-muted)]" },
        formatDateTime(row.original.createdAt),
      ),
  },
  {
    id: "actions",
    header: "操作",
    cell: ({ row }) =>
      h("div", { class: "flex items-center gap-1" }, [
        can("iam:dept:create") &&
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
            () => [h(Plus, { class: "h-3.5 w-3.5" }), "下级"],
          ),
        can("iam:dept:update") &&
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
        can("iam:dept:delete") &&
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
    <PageHeader title="部门架构" description="维护公司与团队的树形组织层级关系">
      <template #actions>
        <LumeButton
          v-if="can('iam:dept:create')"
          variant="primary"
          @click="
            editing = null;
            defaultParentId = 0;
            sheetOpen = true;
          "
        >
          <Plus class="h-4 w-4" />
          新增部门
        </LumeButton>
      </template>
    </PageHeader>

    <DataTable :data="flatRows" :columns="columns" :loading="isLoading" />

    <DeptFormSheet
      v-model:open="sheetOpen"
      :editing="editing"
      :default-parent-id="defaultParentId"
      :depts="deptTree ?? []"
    />

    <ConfirmDialog
      :open="Boolean(deleting)"
      title="确认删除该部门？"
      :description="deleting ? `即将删除「${deleting.name}」，请确保该部门下已无子部门。` : ''"
      :loading="deleteMutation.isPending.value"
      @update:open="!$event && (deleting = null)"
      @confirm="deleting && deleteMutation.mutate(deleting.id)"
    />
  </div>
</template>
