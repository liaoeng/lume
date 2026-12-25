<script setup lang="ts">
import { useMutation, useQueryClient } from "@tanstack/vue-query";
import { reactive, watch } from "vue";
import { useAuthStore } from "@/features/auth/auth.store";
import type { DeptNode, EntityId, MenuNode, RoleItem } from "@/shared/api/types";
import { useToast } from "@/shared/composables/useToast";
import FormSheet from "@/shared/ui/FormSheet.vue";
import LumeButton from "@/shared/ui/LumeButton.vue";
import { toEntityIds } from "@/shared/utils/id";
import { flattenDepts, flattenMenus, iamApi } from "../iam.api";

const props = defineProps<{
  open: boolean;
  editing: RoleItem | null;
  menus: MenuNode[];
  depts: DeptNode[];
}>();

const emit = defineEmits<{ "update:open": [value: boolean] }>();
const queryClient = useQueryClient();
const auth = useAuthStore();
const toast = useToast();

const form = reactive({
  code: "",
  name: "",
  dataScope: "SELF",
  sortOrder: 0,
  status: "ACTIVE",
  description: "",
  menuIds: [] as string[],
  deptIds: [] as string[],
});

watch(
  () => [props.open, props.editing] as const,
  ([isOpen, item]) => {
    if (!isOpen) return;
    form.code = item?.code ?? "";
    form.name = item?.name ?? "";
    form.dataScope = item?.dataScope ?? "SELF";
    form.sortOrder = item?.sortOrder ?? 0;
    form.status = item?.status ?? "ACTIVE";
    form.description = item?.description ?? "";
    form.menuIds = (item?.menuIds ?? []).map(String);
    form.deptIds = (item?.deptIds ?? []).map(String);
  },
);

function canGrantMenu(menu: MenuNode): boolean {
  if (auth.isSuperAdmin || !menu.permission) {
    return true;
  }
  return auth.hasPermission(menu.permission);
}

function collectDescendantIds(node: MenuNode): string[] {
  const ids: string[] = [];
  for (const child of node.children ?? []) {
    ids.push(String(child.id), ...collectDescendantIds(child));
  }
  return ids;
}

function collectAncestorIds(targetId: string, nodes: MenuNode[], trail: string[] = []): string[] {
  for (const node of nodes) {
    const id = String(node.id);
    if (id === targetId) {
      return trail;
    }
    if (node.children?.length) {
      const found = collectAncestorIds(targetId, node.children, [...trail, id]);
      if (found.length > 0 || node.children.some((c) => String(c.id) === targetId)) {
        return found;
      }
    }
  }
  return [];
}

function findMenuNode(targetId: string, nodes: MenuNode[]): MenuNode | null {
  for (const node of nodes) {
    if (String(node.id) === targetId) return node;
    if (node.children?.length) {
      const found = findMenuNode(targetId, node.children);
      if (found) return found;
    }
  }
  return null;
}

function toggleMenu(id: EntityId) {
  const key = String(id);
  const targetNode = findMenuNode(key, props.menus);
  if (targetNode && !canGrantMenu(targetNode)) {
    return;
  }
  const current = new Set(form.menuIds);
  if (current.has(key)) {
    current.delete(key);
    if (targetNode) {
      for (const childId of collectDescendantIds(targetNode)) {
        current.delete(childId);
      }
    }
  } else {
    current.add(key);
    for (const ancestorId of collectAncestorIds(key, props.menus)) {
      const ancestorNode = findMenuNode(ancestorId, props.menus);
      if (!ancestorNode || canGrantMenu(ancestorNode)) {
        current.add(ancestorId);
      }
    }
  }
  form.menuIds = Array.from(current);
}

function toggleDept(id: EntityId) {
  const key = String(id);
  form.deptIds = form.deptIds.includes(key)
    ? form.deptIds.filter((item) => item !== key)
    : [...form.deptIds, key];
}

const saveMutation = useMutation({
  mutationFn: async () => {
    const payload = {
      code: form.code.trim().toUpperCase(),
      name: form.name.trim(),
      dataScope: form.dataScope,
      sortOrder: Number(form.sortOrder) || 0,
      status: form.status,
      description: form.description || undefined,
      menuIds: toEntityIds(form.menuIds),
      deptIds: form.dataScope === "CUSTOM" ? toEntityIds(form.deptIds) : [],
    };
    if (props.editing) {
      await iamApi.updateRole(props.editing.id, payload);
    } else {
      await iamApi.createRole(payload);
    }
  },
  onSuccess: () => {
    toast.success(props.editing ? "角色已更新" : "角色已创建");
    void queryClient.invalidateQueries({ queryKey: ["iam", "roles"] });
    void queryClient.invalidateQueries({ queryKey: ["iam", "users"] });
    void auth.fetchProfile().catch(() => undefined);
    emit("update:open", false);
  },
  onError: (err: Error) => toast.error("保存失败", err.message),
});
</script>

<template>
  <FormSheet
    :open="open"
    :title="editing ? '编辑角色' : '新增角色'"
    description="定义角色编码、数据范围以及可访问的菜单与权限"
    width-class="max-w-lg"
    @update:open="emit('update:open', $event)"
  >
    <form id="role-form" class="space-y-4" @submit.prevent="saveMutation.mutate()">
      <div class="grid grid-cols-2 gap-3">
        <div>
          <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]"
            >角色编码 *</label
          >
          <input
            v-model="form.code"
            :disabled="Boolean(editing)"
            required
            class="lume-input uppercase"
            placeholder="如 OPS_ADMIN"
          />
        </div>
        <div>
          <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]"
            >角色名称 *</label
          >
          <input v-model="form.name" required class="lume-input" placeholder="如 运维管理员" />
        </div>
      </div>

      <div class="grid grid-cols-3 gap-3">
        <div>
          <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]"
            >数据范围</label
          >
          <select v-model="form.dataScope" class="lume-input">
            <option value="ALL">全部数据</option>
            <option value="CUSTOM">自定义部门</option>
            <option value="DEPT_AND_CHILD">本部门及以下</option>
            <option value="DEPT">仅本部门</option>
            <option value="SELF">仅本人</option>
          </select>
        </div>
        <div>
          <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]">排序</label>
          <input v-model.number="form.sortOrder" type="number" class="lume-input" />
        </div>
        <div>
          <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]">状态</label>
          <select
            v-model="form.status"
            :disabled="editing?.code === 'SUPER_ADMIN'"
            class="lume-input"
          >
            <option value="ACTIVE">正常</option>
            <option value="DISABLED">停用</option>
          </select>
        </div>
      </div>

      <div v-if="form.dataScope === 'CUSTOM'">
        <label class="mb-1.5 block text-xs font-medium text-[var(--lume-text-muted)]"
          >自定义数据权限部门</label
        >
        <div
          class="max-h-40 space-y-1 overflow-y-auto rounded-xl border border-[var(--lume-border)] p-2.5"
        >
          <label
            v-for="dept in flattenDepts(depts)"
            :key="String(dept.id)"
            class="flex cursor-pointer items-center gap-2 rounded-lg px-2 py-1 text-xs hover:bg-[var(--lume-surface-subtle)]"
          >
            <input
              type="checkbox"
              :checked="form.deptIds.includes(String(dept.id))"
              class="accent-[var(--lume-accent)]"
              @change="toggleDept(dept.id)"
            />
            <span class="text-[var(--lume-text)]">{{ dept.label }}</span>
          </label>
        </div>
      </div>

      <div>
        <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]">描述</label>
        <input v-model="form.description" class="lume-input" placeholder="角色职责说明" />
      </div>

      <div>
        <label class="mb-1.5 block text-xs font-medium text-[var(--lume-text-muted)]"
          >菜单与功能权限</label
        >
        <div
          class="max-h-60 space-y-1 overflow-y-auto rounded-xl border border-[var(--lume-border)] p-2.5"
        >
          <label
            v-for="menu in flattenMenus(menus)"
            :key="String(menu.id)"
            :class="[
              'flex items-center gap-2 rounded-lg px-2 py-1.5 text-xs',
              canGrantMenu(menu)
                ? 'cursor-pointer hover:bg-[var(--lume-surface-subtle)]'
                : 'cursor-not-allowed opacity-50',
            ]"
            :style="{ paddingLeft: `${menu.depth * 18 + 8}px` }"
          >
            <input
              type="checkbox"
              :checked="form.menuIds.includes(String(menu.id))"
              :disabled="!canGrantMenu(menu)"
              class="accent-[var(--lume-accent)]"
              @change="toggleMenu(menu.id)"
            />
            <span class="font-medium text-[var(--lume-text)]">{{ menu.title }}</span>
            <span v-if="menu.permission" class="text-[11px] text-[var(--lume-text-subtle)]">
              {{ menu.permission }}
            </span>
          </label>
        </div>
      </div>
    </form>

    <template #footer>
      <LumeButton variant="secondary" size="sm" @click="emit('update:open', false)"
        >取消</LumeButton
      >
      <LumeButton
        type="submit"
        form="role-form"
        variant="primary"
        size="sm"
        :loading="saveMutation.isPending.value"
      >
        保存
      </LumeButton>
    </template>
  </FormSheet>
</template>
