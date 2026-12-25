<script setup lang="ts">
import { useMutation, useQueryClient } from "@tanstack/vue-query";
import { computed, reactive, watch } from "vue";
import { useAuthStore } from "@/features/auth/auth.store";
import type { DeptNode, EntityId } from "@/shared/api/types";
import { useToast } from "@/shared/composables/useToast";
import FormSheet from "@/shared/ui/FormSheet.vue";
import LumeButton from "@/shared/ui/LumeButton.vue";
import { toEntityIdOrRoot } from "@/shared/utils/id";
import { flattenDepts, iamApi } from "../iam.api";

const props = defineProps<{
  open: boolean;
  editing: DeptNode | null;
  defaultParentId?: EntityId;
  depts: DeptNode[];
}>();

const emit = defineEmits<{ "update:open": [value: boolean] }>();
const queryClient = useQueryClient();
const auth = useAuthStore();
const toast = useToast();

const form = reactive({
  parentId: "0",
  name: "",
  leader: "",
  sortOrder: 0,
  status: "ACTIVE",
});

watch(
  () => [props.open, props.editing, props.defaultParentId] as const,
  ([isOpen, item, parentId]) => {
    if (!isOpen) return;
    const fallbackParent =
      !auth.isSuperAdmin && auth.user?.deptId != null ? String(auth.user.deptId) : "0";
    const resolvedCreateParent =
      parentId != null && String(parentId) !== "0" ? String(parentId) : fallbackParent;
    form.parentId = item ? String(item.parentId) : resolvedCreateParent;
    form.name = item?.name ?? "";
    form.leader = item?.leader ?? "";
    form.sortOrder = item?.sortOrder ?? 0;
    form.status = item?.status ?? "ACTIVE";
  },
);

function collectSubtreeIds(node: DeptNode): Set<string> {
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
  return flattenDepts(props.depts).filter((d) => !blocked.has(String(d.id)));
});

const saveMutation = useMutation({
  mutationFn: async () => {
    const payload = {
      parentId: toEntityIdOrRoot(form.parentId),
      name: form.name.trim(),
      leader: form.leader || undefined,
      sortOrder: Number(form.sortOrder) || 0,
      status: form.status,
    };
    if (props.editing) {
      await iamApi.updateDept(props.editing.id, payload);
    } else {
      await iamApi.createDept(payload);
    }
  },
  onSuccess: () => {
    toast.success(props.editing ? "部门已更新" : "部门已创建");
    void queryClient.invalidateQueries({ queryKey: ["iam", "depts"] });
    emit("update:open", false);
  },
  onError: (err: Error) => toast.error("保存失败", err.message),
});
</script>

<template>
  <FormSheet
    :open="open"
    :title="editing ? '编辑部门' : '新增部门'"
    description="维护组织架构层级关系与负责人"
    @update:open="emit('update:open', $event)"
  >
    <form id="dept-form" class="space-y-4" @submit.prevent="saveMutation.mutate()">
      <div>
        <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]">上级部门</label>
        <select v-model="form.parentId" class="lume-input">
          <option value="0">顶层组织</option>
          <option v-for="item in parentOptions" :key="String(item.id)" :value="String(item.id)">
            {{ item.label }}
          </option>
        </select>
      </div>
      <div>
        <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]"
          >部门名称 *</label
        >
        <input
          v-model="form.name"
          required
          maxlength="64"
          class="lume-input"
          placeholder="如 平台架构组"
        />
      </div>
      <div>
        <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]">负责人</label>
        <input v-model="form.leader" maxlength="64" class="lume-input" placeholder="选填" />
      </div>
      <div class="grid grid-cols-2 gap-3">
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
      </div>
    </form>

    <template #footer>
      <LumeButton variant="secondary" size="sm" @click="emit('update:open', false)"
        >取消</LumeButton
      >
      <LumeButton
        type="submit"
        form="dept-form"
        variant="primary"
        size="sm"
        :loading="saveMutation.isPending.value"
      >
        保存
      </LumeButton>
    </template>
  </FormSheet>
</template>
