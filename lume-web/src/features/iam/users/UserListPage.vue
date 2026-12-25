<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from "@tanstack/vue-query";
import type { ColumnDef } from "@tanstack/vue-table";
import { Download, KeyRound, Pencil, Plus, Search, Trash2, Unlock, Upload } from "lucide-vue-next";
import { computed, h, ref } from "vue";
import type { CsvImportResult, UserItem } from "@/shared/api/types";
import { useDebouncedRef } from "@/shared/composables/useDebouncedRef";
import { usePermission } from "@/shared/composables/usePermission";
import { useToast } from "@/shared/composables/useToast";
import ConfirmDialog from "@/shared/ui/ConfirmDialog.vue";
import DataTable from "@/shared/ui/DataTable.vue";
import FormSheet from "@/shared/ui/FormSheet.vue";
import LumeButton from "@/shared/ui/LumeButton.vue";
import PageHeader from "@/shared/ui/PageHeader.vue";
import StatusBadge from "@/shared/ui/StatusBadge.vue";
import { formatDateTime } from "@/shared/utils/format";
import { flattenDepts, iamApi } from "../iam.api";
import UserFormSheet from "./UserFormSheet.vue";

const { can } = usePermission();
const toast = useToast();
const queryClient = useQueryClient();

const page = ref(1);
const keyword = ref("");
const debouncedKeyword = useDebouncedRef(keyword, 250, () => {
  page.value = 1;
});
const status = ref("");
const deptId = ref("");

const sheetOpen = ref(false);
const editing = ref<UserItem | null>(null);
const deleting = ref<UserItem | null>(null);
const resetTarget = ref<UserItem | null>(null);
const newPassword = ref("");

const importOpen = ref(false);
const updateExisting = ref(false);
const importResult = ref<CsvImportResult | null>(null);
const csvInput = ref<HTMLInputElement | null>(null);

const { data: usersPage, isLoading } = useQuery({
  queryKey: ["iam", "users", page, debouncedKeyword, status, deptId],
  queryFn: () =>
    iamApi.listUsers({
      page: page.value,
      pageSize: 15,
      keyword: debouncedKeyword.value || undefined,
      status: status.value || undefined,
      deptId: deptId.value || undefined,
    }),
});

const { data: depts } = useQuery({ queryKey: ["iam", "depts"], queryFn: iamApi.listDeptTree });
const { data: roles } = useQuery({
  queryKey: ["iam", "roles", "all"],
  queryFn: iamApi.listAllRoles,
});

const deleteMutation = useMutation({
  mutationFn: (id: UserItem["id"]) => iamApi.deleteUser(id),
  onSuccess: () => {
    toast.success("成员已删除");
    deleting.value = null;
    void queryClient.invalidateQueries({ queryKey: ["iam", "users"] });
    void queryClient.invalidateQueries({ queryKey: ["iam", "role-users"] });
  },
  onError: (err: Error) => toast.error("删除失败", err.message),
});

const resetPwdMutation = useMutation({
  mutationFn: () => iamApi.resetPassword(resetTarget.value!.id, newPassword.value),
  onSuccess: () => {
    toast.success("密码已重置");
    resetTarget.value = null;
    newPassword.value = "";
  },
  onError: (err: Error) => toast.error("重置失败", err.message),
});

const unlockMutation = useMutation({
  mutationFn: (id: UserItem["id"]) => iamApi.unlockUser(id),
  onSuccess: () => toast.success("账号登录锁定已解除"),
  onError: (err: Error) => toast.error("解锁失败", err.message),
});

const importMutation = useMutation({
  mutationFn: (file: File) =>
    iamApi.importUsersCsv(file, updateExisting.value && can("iam:user:update")),
  onSuccess: (res) => {
    importResult.value = res;
    toast.success("CSV 导入完成", `新增 ${res.created} 条，更新 ${res.updated} 条`);
    void queryClient.invalidateQueries({ queryKey: ["iam", "users"] });
  },
  onError: (err: Error) => toast.error("导入失败", err.message),
});

function onCsvSelected(event: Event) {
  const input = event.target as HTMLInputElement;
  const file = input.files?.[0];
  if (file) {
    importMutation.mutate(file);
  }
  input.value = "";
}

async function handleDownloadTemplate() {
  try {
    await iamApi.downloadImportTemplate();
  } catch (err) {
    toast.error("模板下载失败", err instanceof Error ? err.message : undefined);
  }
}

async function handleExport() {
  try {
    await iamApi.exportUsersCsv({
      keyword: keyword.value || undefined,
      status: status.value || undefined,
      deptId: deptId.value || undefined,
    });
  } catch (err) {
    toast.error("导出失败", err instanceof Error ? err.message : undefined);
  }
}

const columns = computed<ColumnDef<UserItem>[]>(() => [
  {
    accessorKey: "username",
    header: "成员",
    cell: ({ row }) =>
      h("div", [
        h("div", { class: "font-medium text-[var(--lume-text)]" }, row.original.nickname),
        h("div", { class: "text-xs text-[var(--lume-text-muted)]" }, `@${row.original.username}`),
      ]),
  },
  { accessorKey: "deptName", header: "部门", cell: ({ row }) => row.original.deptName || "—" },
  {
    accessorKey: "email",
    header: "联系方式",
    cell: ({ row }) => row.original.email || row.original.phone || "—",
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
    accessorKey: "lastLoginAt",
    header: "最近登录",
    cell: ({ row }) =>
      h(
        "span",
        { class: "text-xs text-[var(--lume-text-muted)]" },
        formatDateTime(row.original.lastLoginAt),
      ),
  },
  {
    id: "actions",
    header: "操作",
    cell: ({ row }) =>
      h("div", { class: "flex items-center gap-1" }, [
        can("iam:user:update") &&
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
        can("iam:user:update") &&
          h(
            LumeButton,
            {
              variant: "ghost",
              size: "sm",
              onClick: () => {
                resetTarget.value = row.original;
                newPassword.value = "";
              },
            },
            () => [h(KeyRound, { class: "h-3.5 w-3.5" }), "改密"],
          ),
        can("iam:user:update") &&
          h(
            LumeButton,
            { variant: "ghost", size: "sm", onClick: () => unlockMutation.mutate(row.original.id) },
            () => [h(Unlock, { class: "h-3.5 w-3.5" }), "解锁"],
          ),
        can("iam:user:delete") &&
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
      title="成员管理"
      description="管理组织成员账号、部门归属、角色授权、CSV 批量导入导出与密码安全"
    >
      <template #actions>
        <LumeButton variant="secondary" size="sm" @click="handleExport">
          <Download class="h-3.5 w-3.5" />
          导出 CSV
        </LumeButton>
        <LumeButton
          v-if="can('iam:user:create')"
          variant="secondary"
          size="sm"
          @click="
            importResult = null;
            updateExisting = false;
            importOpen = true;
          "
        >
          <Upload class="h-3.5 w-3.5" />
          导入 CSV
        </LumeButton>
        <LumeButton
          v-if="can('iam:user:create')"
          variant="primary"
          @click="
            editing = null;
            sheetOpen = true;
          "
        >
          <Plus class="h-4 w-4" />
          新增成员
        </LumeButton>
      </template>
    </PageHeader>

    <DataTable
      :data="usersPage?.items ?? []"
      :columns="columns"
      :loading="isLoading"
      :total="usersPage?.total ?? 0"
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
            placeholder="搜索用户名 / 昵称 / 邮箱"
            class="lume-input py-1.5 pl-8 text-xs"
          />
        </div>
        <select v-model="deptId" class="lume-input w-40 py-1.5 text-xs" @change="page = 1">
          <option value="">全部部门</option>
          <option
            v-for="dept in flattenDepts(depts ?? [])"
            :key="String(dept.id)"
            :value="String(dept.id)"
          >
            {{ dept.label }}
          </option>
        </select>
        <select v-model="status" class="lume-input w-28 py-1.5 text-xs" @change="page = 1">
          <option value="">全部状态</option>
          <option value="ACTIVE">正常</option>
          <option value="DISABLED">停用</option>
        </select>
      </template>
    </DataTable>

    <UserFormSheet
      v-model:open="sheetOpen"
      :editing="editing"
      :depts="depts ?? []"
      :roles="roles ?? []"
    />

    <FormSheet
      v-model:open="importOpen"
      title="批量导入成员（CSV）"
      description="支持 UTF-8 CSV（可直接用 Excel 编辑保存）"
    >
      <div class="space-y-4">
        <div
          class="rounded-xl border border-[var(--lume-border)] bg-[var(--lume-surface-subtle)] p-3.5 text-xs text-[var(--lume-text-muted)]"
        >
          列顺序：<code class="text-[var(--lume-text)]"
            >username, nickname, email, phone, password, status</code
          >
          <div class="mt-2">
            <button
              type="button"
              class="cursor-pointer font-medium text-[var(--lume-accent)] hover:underline"
              @click="handleDownloadTemplate"
            >
              下载标准 CSV 导入模板
            </button>
          </div>
        </div>

        <label
          v-if="can('iam:user:update')"
          class="flex cursor-pointer items-center gap-2 text-xs text-[var(--lume-text)]"
        >
          <input v-model="updateExisting" type="checkbox" class="accent-[var(--lume-accent)]" />
          覆盖更新已存在的同用户名成员
        </label>

        <input
          ref="csvInput"
          type="file"
          accept=".csv,text/csv"
          class="hidden"
          @change="onCsvSelected"
        />
        <LumeButton
          variant="primary"
          :loading="importMutation.isPending.value"
          class="w-full justify-center"
          @click="csvInput?.click()"
        >
          <Upload class="h-4 w-4" />
          选择 CSV 文件并导入
        </LumeButton>

        <div
          v-if="importResult"
          class="space-y-2 rounded-xl border border-[var(--lume-border)] p-3.5 text-xs"
        >
          <div class="font-medium text-[var(--lume-text)]">
            共 {{ importResult.total }} 行：新增 {{ importResult.created }} · 更新
            {{ importResult.updated }} · 跳过
            {{ importResult.skipped }}
          </div>
          <ul
            v-if="importResult.errors.length"
            class="max-h-40 space-y-1 overflow-y-auto text-rose-600 dark:text-rose-400"
          >
            <li v-for="(err, idx) in importResult.errors" :key="idx">{{ err }}</li>
          </ul>
        </div>
      </div>
    </FormSheet>

    <FormSheet
      :open="Boolean(resetTarget)"
      title="重置成员密码"
      :description="
        resetTarget ? `为 ${resetTarget.nickname} (@${resetTarget.username}) 设置新密码` : ''
      "
      @update:open="!$event && (resetTarget = null)"
    >
      <form id="reset-pwd-form" class="space-y-4" @submit.prevent="resetPwdMutation.mutate()">
        <div>
          <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]"
            >新密码（至少 8 位）</label
          >
          <input v-model="newPassword" type="password" required minlength="8" class="lume-input" />
        </div>
      </form>
      <template #footer>
        <LumeButton variant="secondary" size="sm" @click="resetTarget = null">取消</LumeButton>
        <LumeButton
          type="submit"
          form="reset-pwd-form"
          variant="primary"
          size="sm"
          :loading="resetPwdMutation.isPending.value"
        >
          确认重置
        </LumeButton>
      </template>
    </FormSheet>

    <ConfirmDialog
      :open="Boolean(deleting)"
      title="确认删除该成员？"
      :description="deleting ? `即将移除成员「${deleting.nickname}」，该操作不可恢复。` : ''"
      :loading="deleteMutation.isPending.value"
      @update:open="!$event && (deleting = null)"
      @confirm="deleting && deleteMutation.mutate(deleting.id)"
    />
  </div>
</template>
