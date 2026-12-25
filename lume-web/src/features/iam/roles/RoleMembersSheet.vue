<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from "@tanstack/vue-query";
import { ChevronLeft, ChevronRight, Search, UserMinus, UserPlus } from "lucide-vue-next";
import { computed, ref, watch } from "vue";
import type { EntityId, RoleItem } from "@/shared/api/types";
import { useDebouncedRef } from "@/shared/composables/useDebouncedRef";
import { usePermission } from "@/shared/composables/usePermission";
import { useToast } from "@/shared/composables/useToast";
import FormSheet from "@/shared/ui/FormSheet.vue";
import LumeButton from "@/shared/ui/LumeButton.vue";
import StatusBadge from "@/shared/ui/StatusBadge.vue";
import { toEntityIds } from "@/shared/utils/id";
import { iamApi } from "../iam.api";

const props = defineProps<{ open: boolean; role: RoleItem | null }>();
const emit = defineEmits<{ "update:open": [value: boolean] }>();

const { can } = usePermission();
const toast = useToast();
const queryClient = useQueryClient();

const tab = ref<"assigned" | "unassigned">("assigned");
const page = ref(1);
const keyword = ref("");
const debouncedKeyword = useDebouncedRef(keyword, 250, () => {
  page.value = 1;
});
const selectedIds = ref<string[]>([]);

watch(
  () => [props.open, props.role?.id] as const,
  ([isOpen]) => {
    if (isOpen) {
      tab.value = "assigned";
      page.value = 1;
      keyword.value = "";
      debouncedKeyword.value = "";
      selectedIds.value = [];
    }
  },
);

const roleId = computed(() => props.role?.id ?? "");

const { data: assignedPage, isLoading: loadingAssigned } = useQuery({
  queryKey: ["iam", "role-users", roleId, "assigned", page, debouncedKeyword],
  queryFn: () =>
    iamApi.listRoleUsers(roleId.value, {
      page: page.value,
      pageSize: 20,
      keyword: debouncedKeyword.value || undefined,
    }),
  enabled: computed(() => props.open && Boolean(props.role) && tab.value === "assigned"),
});

const { data: unassignedPage, isLoading: loadingUnassigned } = useQuery({
  queryKey: ["iam", "role-users", roleId, "unassigned", page, debouncedKeyword],
  queryFn: () =>
    iamApi.listRoleUnassignedUsers(roleId.value, {
      page: page.value,
      pageSize: 20,
      keyword: debouncedKeyword.value || undefined,
    }),
  enabled: computed(() => props.open && Boolean(props.role) && tab.value === "unassigned"),
});

const activeTotal = computed(() =>
  tab.value === "assigned" ? (assignedPage.value?.total ?? 0) : (unassignedPage.value?.total ?? 0),
);
const totalPages = computed(() => Math.max(1, Math.ceil(activeTotal.value / 20)));

watch(
  [
    page,
    totalPages,
    () => (tab.value === "assigned" ? loadingAssigned.value : loadingUnassigned.value),
  ],
  ([currentPage, maxPage, loading]) => {
    if (!loading && activeTotal.value > 0 && currentPage > maxPage) {
      page.value = maxPage;
    }
  },
);

function toggleSelect(id: EntityId) {
  const key = String(id);
  selectedIds.value = selectedIds.value.includes(key)
    ? selectedIds.value.filter((item) => item !== key)
    : [...selectedIds.value, key];
}

const assignMutation = useMutation({
  mutationFn: (ids: EntityId[]) => iamApi.assignRoleUsers(props.role!.id, ids),
  onSuccess: () => {
    toast.success("已为角色分配所选成员");
    selectedIds.value = [];
    void queryClient.invalidateQueries({ queryKey: ["iam", "role-users"] });
    void queryClient.invalidateQueries({ queryKey: ["iam", "users"] });
  },
  onError: (err: Error) => toast.error("分配失败", err.message),
});

const unassignMutation = useMutation({
  mutationFn: (ids: EntityId[]) => iamApi.unassignRoleUsers(props.role!.id, ids),
  onSuccess: () => {
    toast.success("已取消该成员的角色授权");
    void queryClient.invalidateQueries({ queryKey: ["iam", "role-users"] });
    void queryClient.invalidateQueries({ queryKey: ["iam", "users"] });
  },
  onError: (err: Error) => toast.error("取消授权失败", err.message),
});
</script>

<template>
  <FormSheet
    :open="open"
    :title="role ? `成员授权 · ${role.name}` : '角色成员'"
    description="查看角色已分配成员或批量添加新成员"
    width-class="max-w-lg"
    @update:open="emit('update:open', $event)"
  >
    <div class="space-y-4">
      <div
        class="grid grid-cols-2 gap-1 rounded-xl border border-[var(--lume-border)] bg-[var(--lume-surface-subtle)] p-1"
      >
        <button
          type="button"
          :class="[
            'cursor-pointer rounded-lg py-1.5 text-xs font-medium transition-all',
            tab === 'assigned'
              ? 'bg-[var(--lume-accent)] text-[var(--lume-accent-fg)]'
              : 'text-[var(--lume-text-muted)]',
          ]"
          @click="
            tab = 'assigned';
            page = 1;
            selectedIds = [];
          "
        >
          已分配成员
        </button>
        <button
          v-if="can('iam:role:update')"
          type="button"
          :class="[
            'cursor-pointer rounded-lg py-1.5 text-xs font-medium transition-all',
            tab === 'unassigned'
              ? 'bg-[var(--lume-accent)] text-[var(--lume-accent-fg)]'
              : 'text-[var(--lume-text-muted)]',
          ]"
          @click="
            tab = 'unassigned';
            page = 1;
            selectedIds = [];
          "
        >
          添加成员
        </button>
      </div>

      <div class="relative">
        <Search
          class="pointer-events-none absolute top-1/2 left-3 h-3.5 w-3.5 -translate-y-1/2 text-[var(--lume-text-subtle)]"
        />
        <input
          v-model="keyword"
          type="text"
          placeholder="按用户名或昵称筛选"
          class="lume-input py-1.5 pl-8 text-xs"
        />
      </div>

      <!-- Assigned list -->
      <div
        v-if="tab === 'assigned'"
        class="divide-y divide-[var(--lume-border)] rounded-xl border border-[var(--lume-border)]"
      >
        <div v-if="loadingAssigned" class="p-6 text-center text-xs text-[var(--lume-text-muted)]">
          加载中...
        </div>
        <div
          v-else-if="!assignedPage?.items?.length"
          class="p-8 text-center text-xs text-[var(--lume-text-muted)]"
        >
          该角色暂未分配成员
        </div>
        <div
          v-for="member in assignedPage?.items ?? []"
          :key="String(member.id)"
          class="flex items-center justify-between gap-2 px-3.5 py-2.5"
        >
          <div>
            <div class="text-sm font-medium text-[var(--lume-text)]">{{ member.nickname }}</div>
            <div class="text-xs text-[var(--lume-text-muted)]">@{{ member.username }}</div>
          </div>
          <div class="flex items-center gap-2">
            <StatusBadge :tone="member.status === 'ACTIVE' ? 'success' : 'muted'">
              {{ member.status === "ACTIVE" ? "正常" : "停用" }}
            </StatusBadge>
            <LumeButton
              v-if="can('iam:role:update')"
              variant="ghost"
              size="sm"
              :loading="
                unassignMutation.isPending.value &&
                unassignMutation.variables.value?.[0] === member.id
              "
              @click="unassignMutation.mutate([member.id])"
            >
              <UserMinus class="h-3.5 w-3.5 text-rose-500" />
              移除
            </LumeButton>
          </div>
        </div>
      </div>

      <!-- Unassigned picker -->
      <div
        v-else
        class="divide-y divide-[var(--lume-border)] rounded-xl border border-[var(--lume-border)]"
      >
        <div v-if="loadingUnassigned" class="p-6 text-center text-xs text-[var(--lume-text-muted)]">
          加载中...
        </div>
        <div
          v-else-if="!unassignedPage?.items?.length"
          class="p-8 text-center text-xs text-[var(--lume-text-muted)]"
        >
          暂无可添加的未分配成员
        </div>
        <label
          v-for="member in unassignedPage?.items ?? []"
          :key="String(member.id)"
          class="flex cursor-pointer items-center justify-between gap-3 px-3.5 py-2.5 hover:bg-[var(--lume-surface-subtle)]"
        >
          <div class="flex items-center gap-2.5">
            <input
              type="checkbox"
              :checked="selectedIds.includes(String(member.id))"
              class="accent-[var(--lume-accent)]"
              @change="toggleSelect(member.id)"
            />
            <div>
              <div class="text-sm font-medium text-[var(--lume-text)]">{{ member.nickname }}</div>
              <div class="text-xs text-[var(--lume-text-muted)]">@{{ member.username }}</div>
            </div>
          </div>
          <StatusBadge :tone="member.status === 'ACTIVE' ? 'success' : 'muted'" :dot="false">
            {{ member.status === "ACTIVE" ? "正常" : "停用" }}
          </StatusBadge>
        </label>
      </div>

      <div
        v-if="totalPages > 1"
        class="flex items-center justify-between text-xs text-[var(--lume-text-muted)]"
      >
        <span>共 {{ activeTotal }} 人 · 第 {{ page }} / {{ totalPages }} 页</span>
        <div class="flex items-center gap-1">
          <LumeButton size="sm" :disabled="page <= 1" @click="page -= 1">
            <ChevronLeft class="h-3.5 w-3.5" />
          </LumeButton>
          <LumeButton size="sm" :disabled="page >= totalPages" @click="page += 1">
            <ChevronRight class="h-3.5 w-3.5" />
          </LumeButton>
        </div>
      </div>
    </div>

    <template v-if="tab === 'unassigned'" #footer>
      <LumeButton variant="secondary" size="sm" @click="emit('update:open', false)"
        >关闭</LumeButton
      >
      <LumeButton
        variant="primary"
        size="sm"
        :disabled="selectedIds.length === 0"
        :loading="assignMutation.isPending.value"
        @click="assignMutation.mutate(toEntityIds(selectedIds))"
      >
        <UserPlus class="h-3.5 w-3.5" />
        批量授权 ({{ selectedIds.length }})
      </LumeButton>
    </template>
  </FormSheet>
</template>
