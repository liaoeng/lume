<script setup lang="ts">
import { useMutation, useQueryClient } from "@tanstack/vue-query";
import { computed, reactive, watch } from "vue";
import { useAuthStore } from "@/features/auth/auth.store";
import type { DeptNode, EntityId, RoleItem, UserItem } from "@/shared/api/types";
import { useToast } from "@/shared/composables/useToast";
import FormSheet from "@/shared/ui/FormSheet.vue";
import LumeButton from "@/shared/ui/LumeButton.vue";
import { toEntityId, toEntityIds } from "@/shared/utils/id";
import { flattenDepts, iamApi } from "../iam.api";

const props = defineProps<{
  open: boolean;
  editing: UserItem | null;
  depts: DeptNode[];
  roles: RoleItem[];
}>();

const emit = defineEmits<{ "update:open": [value: boolean] }>();
const queryClient = useQueryClient();
const auth = useAuthStore();
const toast = useToast();

const form = reactive({
  username: "",
  password: "",
  nickname: "",
  deptId: "" as string,
  email: "",
  phone: "",
  status: "ACTIVE",
  roleIds: [] as string[],
});

const isEditingSelf = computed(
  () => Boolean(props.editing) && String(props.editing?.id) === String(auth.user?.id),
);
const canEditRoles = computed(() => auth.isSuperAdmin || !isEditingSelf.value);
const visibleRoles = computed(() =>
  auth.isSuperAdmin ? props.roles : props.roles.filter((role) => role.code !== "SUPER_ADMIN"),
);

watch(
  () => [props.open, props.editing] as const,
  ([isOpen, item]) => {
    if (!isOpen) return;
    form.username = item?.username ?? "";
    form.password = "";
    form.nickname = item?.nickname ?? "";
    form.deptId =
      item != null
        ? item.deptId != null
          ? String(item.deptId)
          : ""
        : !auth.isSuperAdmin && auth.user?.deptId != null
          ? String(auth.user.deptId)
          : "";
    form.email = item?.email ?? "";
    form.phone = item?.phone ?? "";
    form.status = item?.status ?? "ACTIVE";
    form.roleIds = (item?.roleIds ?? []).map(String);
  },
);

function toggleRole(id: EntityId) {
  if (!canEditRoles.value) {
    return;
  }
  const key = String(id);
  form.roleIds = form.roleIds.includes(key)
    ? form.roleIds.filter((r) => r !== key)
    : [...form.roleIds, key];
}

const saveMutation = useMutation({
  mutationFn: async () => {
    const deptId = toEntityId(form.deptId);
    const roleIds = toEntityIds(form.roleIds);
    if (props.editing) {
      await iamApi.updateUser(props.editing.id, {
        deptId,
        nickname: form.nickname.trim(),
        email: form.email || undefined,
        phone: form.phone || undefined,
        status: form.status,
        roleIds,
      });
    } else {
      await iamApi.createUser({
        deptId,
        username: form.username.trim(),
        password: form.password,
        nickname: form.nickname.trim(),
        email: form.email || undefined,
        phone: form.phone || undefined,
        status: form.status,
        roleIds,
      });
    }
  },
  onSuccess: () => {
    toast.success(props.editing ? "成员信息已更新" : "成员创建成功");
    void queryClient.invalidateQueries({ queryKey: ["iam", "users"] });
    void queryClient.invalidateQueries({ queryKey: ["iam", "role-users"] });
    if (props.editing && String(props.editing.id) === String(auth.user?.id)) {
      void auth.fetchProfile().catch(() => undefined);
    }
    emit("update:open", false);
  },
  onError: (err: Error) => toast.error("保存失败", err.message),
});
</script>

<template>
  <FormSheet
    :open="open"
    :title="editing ? '编辑成员' : '新增成员'"
    description="配置成员基础信息、所属部门与角色授权"
    @update:open="emit('update:open', $event)"
  >
    <form id="user-form" class="space-y-4" @submit.prevent="saveMutation.mutate()">
      <div v-if="!editing">
        <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]">用户名 *</label>
        <input
          v-model="form.username"
          required
          minlength="3"
          maxlength="64"
          class="lume-input"
          placeholder="如 alice"
        />
      </div>
      <div v-if="!editing">
        <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]"
          >初始密码 *</label
        >
        <input
          v-model="form.password"
          type="password"
          required
          minlength="8"
          class="lume-input"
          placeholder="至少 8 位"
        />
      </div>
      <div>
        <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]">昵称 *</label>
        <input
          v-model="form.nickname"
          required
          maxlength="64"
          class="lume-input"
          placeholder="显示名称"
        />
      </div>
      <div class="grid grid-cols-2 gap-3">
        <div>
          <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]"
            >所属部门</label
          >
          <select v-model="form.deptId" class="lume-input">
            <option value="">未分配</option>
            <option
              v-for="dept in flattenDepts(depts)"
              :key="String(dept.id)"
              :value="String(dept.id)"
            >
              {{ dept.label }}
            </option>
          </select>
        </div>
        <div>
          <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]">状态</label>
          <select v-model="form.status" class="lume-input">
            <option value="ACTIVE">正常</option>
            <option value="DISABLED">停用</option>
          </select>
        </div>
      </div>
      <div class="grid grid-cols-2 gap-3">
        <div>
          <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]">邮箱</label>
          <input v-model="form.email" type="email" class="lume-input" />
        </div>
        <div>
          <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]">手机号</label>
          <input v-model="form.phone" type="text" class="lume-input" />
        </div>
      </div>
      <div>
        <label class="mb-1.5 block text-xs font-medium text-[var(--lume-text-muted)]"
          >分配角色</label
        >
        <div class="flex flex-wrap gap-2">
          <button
            v-for="role in visibleRoles"
            :key="String(role.id)"
            type="button"
            :disabled="!canEditRoles"
            :class="[
              'rounded-full border px-3 py-1 text-xs font-medium transition-colors',
              canEditRoles ? 'cursor-pointer' : 'cursor-not-allowed opacity-60',
              form.roleIds.includes(String(role.id))
                ? 'border-[var(--lume-accent)] bg-[var(--lume-accent-soft)] text-[var(--lume-accent-strong)] dark:text-[var(--lume-accent)]'
                : 'border-[var(--lume-border-strong)] text-[var(--lume-text-muted)]',
            ]"
            @click="toggleRole(role.id)"
          >
            {{ role.name }}
          </button>
        </div>
      </div>
    </form>

    <template #footer>
      <LumeButton variant="secondary" size="sm" @click="emit('update:open', false)"
        >取消</LumeButton
      >
      <LumeButton
        type="submit"
        form="user-form"
        variant="primary"
        size="sm"
        :loading="saveMutation.isPending.value"
      >
        保存
      </LumeButton>
    </template>
  </FormSheet>
</template>
