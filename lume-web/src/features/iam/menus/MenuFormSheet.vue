<script setup lang="ts">
import { useMutation, useQueryClient } from "@tanstack/vue-query";
import { computed, reactive, watch } from "vue";
import { useAuthStore } from "@/features/auth/auth.store";
import type { EntityId, MenuNode } from "@/shared/api/types";
import { useToast } from "@/shared/composables/useToast";
import FormSheet from "@/shared/ui/FormSheet.vue";
import LumeButton from "@/shared/ui/LumeButton.vue";
import { toEntityIdOrRoot } from "@/shared/utils/id";
import { flattenMenus, iamApi } from "../iam.api";

const props = defineProps<{
  open: boolean;
  editing: MenuNode | null;
  defaultParentId?: EntityId;
  menus: MenuNode[];
}>();

const emit = defineEmits<{ "update:open": [value: boolean] }>();
const auth = useAuthStore();
const queryClient = useQueryClient();
const toast = useToast();

const form = reactive({
  parentId: "0",
  type: "MENU",
  title: "",
  path: "",
  component: "",
  permission: "",
  icon: "",
  sortOrder: 0,
  visible: true,
  status: "ACTIVE",
});

watch(
  () => [props.open, props.editing, props.defaultParentId] as const,
  ([isOpen, item, parentId]) => {
    if (!isOpen) return;
    form.parentId = item ? String(item.parentId) : String(parentId ?? 0);
    form.type = item?.type ?? "MENU";
    form.title = item?.title ?? "";
    form.path = item?.path ?? "";
    form.component = item?.component ?? "";
    form.permission = item?.permission ?? "";
    form.icon = item?.icon ?? "";
    form.sortOrder = item?.sortOrder ?? 0;
    form.visible = item?.visible ?? true;
    form.status = item?.status ?? "ACTIVE";
  },
);

function collectSubtreeIds(node: MenuNode): Set<string> {
  const ids = new Set<string>([String(node.id)]);
  for (const child of node.children ?? []) {
    for (const id of collectSubtreeIds(child)) {
      ids.add(id);
    }
  }
  return ids;
}

const parentOptions = computed(() => {
  const blocked = props.editing ? collectSubtreeIds(props.editing) : new Set<string>();
  return flattenMenus(props.menus).filter((m) => m.type !== "BUTTON" && !blocked.has(String(m.id)));
});

const saveMutation = useMutation({
  mutationFn: async () => {
    const isButton = form.type === "BUTTON";
    const payload = {
      parentId: toEntityIdOrRoot(form.parentId),
      type: form.type,
      title: form.title.trim(),
      path: isButton ? undefined : form.path.trim() || undefined,
      component: isButton ? undefined : form.component.trim() || undefined,
      permission: form.permission.trim() || undefined,
      icon: form.icon.trim() || undefined,
      sortOrder: Number(form.sortOrder) || 0,
      visible: form.visible,
      status: form.status,
    };
    if (props.editing) {
      await iamApi.updateMenu(props.editing.id, payload);
    } else {
      await iamApi.createMenu(payload);
    }
  },
  onSuccess: async () => {
    toast.success(props.editing ? "菜单已更新" : "菜单已创建");
    void queryClient.invalidateQueries({ queryKey: ["iam", "menus"] });
    await auth.fetchProfile().catch(() => undefined);
    emit("update:open", false);
  },
  onError: (err: Error) => toast.error("保存失败", err.message),
});
</script>

<template>
  <FormSheet
    :open="open"
    :title="editing ? '编辑菜单' : '新增菜单'"
    description="维护目录、页面路由以及细粒度按钮权限标识"
    @update:open="emit('update:open', $event)"
  >
    <form id="menu-form" class="space-y-3.5" @submit.prevent="saveMutation.mutate()">
      <div class="grid grid-cols-2 gap-3">
        <div>
          <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]"
            >上级节点</label
          >
          <select v-model="form.parentId" class="lume-input">
            <option value="0">根节点（顶级）</option>
            <option v-for="item in parentOptions" :key="String(item.id)" :value="String(item.id)">
              {{ "　".repeat(item.depth) }}{{ item.title }}
            </option>
          </select>
        </div>
        <div>
          <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]"
            >节点类型</label
          >
          <select v-model="form.type" class="lume-input">
            <option value="DIRECTORY">目录 (DIRECTORY)</option>
            <option value="MENU">页面 (MENU)</option>
            <option value="BUTTON">按钮 (BUTTON)</option>
          </select>
        </div>
      </div>

      <div class="grid grid-cols-2 gap-3">
        <div>
          <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]">名称 *</label>
          <input v-model="form.title" required class="lume-input" placeholder="如 成员管理" />
        </div>
        <div>
          <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]"
            >图标（Lucide）</label
          >
          <input v-model="form.icon" class="lume-input" placeholder="如 Users" />
        </div>
      </div>

      <div v-if="form.type !== 'BUTTON'" class="grid grid-cols-2 gap-3">
        <div>
          <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]"
            >路由路径</label
          >
          <input v-model="form.path" class="lume-input" placeholder="/iam/users" />
        </div>
        <div>
          <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]"
            >组件标识</label
          >
          <input v-model="form.component" class="lume-input" placeholder="iam/users/UserListPage" />
        </div>
      </div>

      <div>
        <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]">权限标识</label>
        <input v-model="form.permission" class="lume-input" placeholder="iam:user:list" />
      </div>

      <div class="grid grid-cols-3 gap-3">
        <div>
          <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]">排序</label>
          <input v-model.number="form.sortOrder" type="number" class="lume-input" />
        </div>
        <div>
          <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]">状态</label>
          <select v-model="form.status" class="lume-input">
            <option value="ACTIVE">正常</option>
            <option value="DISABLED">停用</option>
          </select>
        </div>
        <div class="flex items-end pb-2">
          <label class="flex cursor-pointer items-center gap-2 text-xs text-[var(--lume-text)]">
            <input v-model="form.visible" type="checkbox" class="accent-[var(--lume-accent)]" />
            导航可见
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
        form="menu-form"
        variant="primary"
        size="sm"
        :loading="saveMutation.isPending.value"
      >
        保存
      </LumeButton>
    </template>
  </FormSheet>
</template>
