<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from "@tanstack/vue-query";
import type { ColumnDef } from "@tanstack/vue-table";
import { Pencil, Plus, Search, Trash2, Users } from "lucide-vue-next";
import { computed, h, ref } from "vue";
import { useAuthStore } from "@/features/auth/auth.store";
import type { RoleItem } from "@/shared/api/types";
import { useDebouncedRef } from "@/shared/composables/useDebouncedRef";
import { usePermission } from "@/shared/composables/usePermission";
import { useToast } from "@/shared/composables/useToast";
import ConfirmDialog from "@/shared/ui/ConfirmDialog.vue";
import DataTable from "@/shared/ui/DataTable.vue";
import LumeButton from "@/shared/ui/LumeButton.vue";
import PageHeader from "@/shared/ui/PageHeader.vue";
import StatusBadge from "@/shared/ui/StatusBadge.vue";
import { iamApi } from "../iam.api";
import RoleFormSheet from "./RoleFormSheet.vue";
import RoleMembersSheet from "./RoleMembersSheet.vue";

const { can } = usePermission();
const toast = useToast();
const queryClient = useQueryClient();
const auth = useAuthStore();

const page = ref(1);
const keyword = ref("");
const debouncedKeyword = useDebouncedRef(keyword, 250, () => {
  page.value = 1;
});
const status = ref("");
const sheetOpen = ref(false);
const editing = ref<RoleItem | null>(null);
const membersRole = ref<RoleItem | null>(null);
const deleting = ref<RoleItem | null>(null);

const { data: rolesPage, isLoading } = useQuery({
  queryKey: ["iam", "roles", page, debouncedKeyword, status],
  queryFn: () =>
    iamApi.listRoles({
      page: page.value,
      pageSize: 15,
      keyword: debouncedKeyword.value || undefined,
      status: status.value || undefined,
    }),
});

const canEditRoles = computed(() => can("iam:role:create") || can("iam:role:update"));
const { data: menuTree } = useQuery({
  queryKey: ["iam", "menus"],
  queryFn: iamApi.listMenuTree,
  enabled: canEditRoles,
});
const { data: deptTree } = useQuery({
  queryKey: ["iam", "depts"],
  queryFn: iamApi.listDeptTree,
  enabled: canEditRoles,
});

const deleteMutation = useMutation({
  mutationFn: (id: RoleItem["id"]) => iamApi.deleteRole(id),
  onSuccess: () => {
    toast.success("角色已删除");
    deleting.value = null;
    void queryClient.invalidateQueries({ queryKey: ["iam", "roles"] });
    void queryClient.invalidateQueries({ queryKey: ["iam", "users"] });
    void queryClient.invalidateQueries({ queryKey: ["iam", "role-users"] });
    void auth.fetchProfile().catch(() => undefined);
  },
  onError: (err: Error) => toast.error("删除失败", err.message),
});

const scopeLabels: Record<string, string> = {
  ALL: "全部数据",
  CUSTOM: "自定义部门",
  DEPT_AND_CHILD: "本部门及以下",
  DEPT: "仅本部门",
  SELF: "仅本人",
};

const columns = computed<ColumnDef<RoleItem>[]>(() => [
  {
    accessorKey: "name",
    header: "角色名称",
    cell: ({ row }) =>
      h("div", [
        h("div", { class: "font-medium text-[var(--lume-text)]" }, row.original.name),
        h("div", { class: "text-xs text-[var(--lume-text-muted)]" }, row.original.code),
      ]),
  },
  {
    accessorKey: "dataScope",
    header: "数据范围",
    cell: ({ row }) => scopeLabels[row.original.dataScope] ?? row.original.dataScope,
  },
  {
    accessorKey: "menuIds",
    header: "授权节点",
    cell: ({ row }) =>
      h(StatusBadge, { tone: "primary", dot: false }, () => `${row.original.menuIds.length} 项`),
  },
  {
    accessorKey: "status",
    header: "状态",
    cell: ({ row }) =>
      h(StatusBadge, { tone: row.original.status === "ACTIVE" ? "success" : "muted" }, () =>
        row.original.status === "ACTIVE" ? "正常" : "停用",
      ),
  },
  {
    accessorKey: "description",
    header: "说明",
    cell: ({ row }) => row.original.description || "—",
  },
  {
    id: "actions",
    header: "操作",
    cell: ({ row }) =>
      h("div", { class: "flex items-center gap-1" }, [
        h(
          LumeButton,
          { variant: "ghost", size: "sm", onClick: () => (membersRole.value = row.original) },
          () => [h(Users, { class: "h-3.5 w-3.5" }), "成员"],
        ),
        can("iam:role:update") &&
          (row.original.code !== "SUPER_ADMIN" || auth.isSuperAdmin) &&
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
        can("iam:role:delete") &&
          row.original.code !== "SUPER_ADMIN" &&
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
      title="角色权限"
      description="管理 RBAC 角色定义、数据范围、成员双向授权与菜单权限矩阵"
    >
      <template #actions>
        <LumeButton
          v-if="can('iam:role:create')"
          variant="primary"
          @click="
            editing = null;
            sheetOpen = true;
          "
        >
          <Plus class="h-4 w-4" />
          新增角色
        </LumeButton>
      </template>
    </PageHeader>

    <DataTable
      :data="rolesPage?.items ?? []"
      :columns="columns"
      :loading="isLoading"
      :total="rolesPage?.total ?? 0"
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
            placeholder="搜索角色名称或编码"
            class="lume-input py-1.5 pl-8 text-xs"
          />
        </div>
        <select v-model="status" class="lume-input w-28 py-1.5 text-xs" @change="page = 1">
          <option value="">全部状态</option>
          <option value="ACTIVE">正常</option>
          <option value="DISABLED">停用</option>
        </select>
      </template>
    </DataTable>

    <RoleFormSheet
      v-model:open="sheetOpen"
      :editing="editing"
      :menus="menuTree ?? []"
      :depts="deptTree ?? []"
    />

    <RoleMembersSheet
      :open="Boolean(membersRole)"
      :role="membersRole"
      @update:open="!$event && (membersRole = null)"
    />

    <ConfirmDialog
      :open="Boolean(deleting)"
      title="确认删除该角色？"
      :description="deleting ? `即将移除角色「${deleting.name}」并解除关联授权。` : ''"
      :loading="deleteMutation.isPending.value"
      @update:open="!$event && (deleting = null)"
      @confirm="deleting && deleteMutation.mutate(deleting.id)"
    />
  </div>
</template>
