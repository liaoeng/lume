<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from "@tanstack/vue-query";
import { ChevronLeft, ChevronRight, Pencil, Plus, Search, Trash2 } from "lucide-vue-next";
import { computed, reactive, ref, watch } from "vue";
import type { DictItem, DictTypeItem } from "@/shared/api/types";
import { useDebouncedRef } from "@/shared/composables/useDebouncedRef";
import { usePermission } from "@/shared/composables/usePermission";
import { useToast } from "@/shared/composables/useToast";
import ConfirmDialog from "@/shared/ui/ConfirmDialog.vue";
import FormSheet from "@/shared/ui/FormSheet.vue";
import GlassCard from "@/shared/ui/GlassCard.vue";
import LumeButton from "@/shared/ui/LumeButton.vue";
import PageHeader from "@/shared/ui/PageHeader.vue";
import StatusBadge from "@/shared/ui/StatusBadge.vue";
import { platformApi } from "../platform.api";

const { can } = usePermission();
const toast = useToast();
const queryClient = useQueryClient();

const typePage = ref(1);
const keyword = ref("");
const debouncedKeyword = useDebouncedRef(keyword, 250, () => {
  typePage.value = 1;
});
const selectedCode = ref<string>("");

const typeSheetOpen = ref(false);
const editingType = ref<DictTypeItem | null>(null);
const deletingType = ref<DictTypeItem | null>(null);
const typeForm = reactive({ code: "", name: "", status: "ACTIVE", description: "" });

const itemSheetOpen = ref(false);
const editingItem = ref<DictItem | null>(null);
const deletingItem = ref<DictItem | null>(null);
const itemForm = reactive({
  label: "",
  value: "",
  tone: "primary",
  sortOrder: 0,
  status: "ACTIVE",
});

const { data: typesPage, isLoading: loadingTypes } = useQuery({
  queryKey: ["platform", "dict-types", typePage, debouncedKeyword],
  queryFn: () =>
    platformApi.listDictTypes({
      page: typePage.value,
      pageSize: 20,
      keyword: debouncedKeyword.value || undefined,
    }),
});

const dictTypes = computed(() => typesPage.value?.items ?? []);
const typeTotalPages = computed(() => Math.max(1, Math.ceil((typesPage.value?.total ?? 0) / 20)));

watch([typePage, typeTotalPages, loadingTypes], ([currentPage, maxPage, loading]) => {
  if (!loading && (typesPage.value?.total ?? 0) > 0 && currentPage > maxPage) {
    typePage.value = maxPage;
  }
});

watch(
  dictTypes,
  (list) => {
    if (!selectedCode.value && list.length > 0) {
      selectedCode.value = list[0].code;
    }
  },
  { immediate: true },
);

const { data: dictItems, isLoading: loadingItems } = useQuery({
  queryKey: ["platform", "dict-items", selectedCode],
  queryFn: () => platformApi.listDictItems(selectedCode.value),
  enabled: computed(() => Boolean(selectedCode.value)),
});

function openTypeSheet(item: DictTypeItem | null) {
  editingType.value = item;
  typeForm.code = item?.code ?? "";
  typeForm.name = item?.name ?? "";
  typeForm.status = item?.status ?? "ACTIVE";
  typeForm.description = item?.description ?? "";
  typeSheetOpen.value = true;
}

function openItemSheet(item: DictItem | null) {
  editingItem.value = item;
  itemForm.label = item?.label ?? "";
  itemForm.value = item?.value ?? "";
  itemForm.tone = item?.tone ?? "primary";
  itemForm.sortOrder = item?.sortOrder ?? 0;
  itemForm.status = item?.status ?? "ACTIVE";
  itemSheetOpen.value = true;
}

const saveTypeMutation = useMutation({
  mutationFn: async () => {
    const payload = {
      code: typeForm.code.trim(),
      name: typeForm.name.trim(),
      status: typeForm.status,
      description: typeForm.description || undefined,
    };
    if (editingType.value) {
      await platformApi.updateDictType(editingType.value.id, payload);
    } else {
      await platformApi.createDictType(payload);
    }
  },
  onSuccess: () => {
    toast.success(editingType.value ? "字典类型已更新" : "字典类型已创建");
    selectedCode.value = typeForm.code.trim();
    typeSheetOpen.value = false;
    void queryClient.invalidateQueries({ queryKey: ["platform", "dict-types"] });
    void queryClient.invalidateQueries({ queryKey: ["platform", "dict-items"] });
  },
  onError: (err: Error) => toast.error("保存失败", err.message),
});

const deleteTypeMutation = useMutation({
  mutationFn: (item: DictTypeItem) => platformApi.deleteDictType(item.id),
  onSuccess: (_data, deleted) => {
    toast.success("字典类型已删除");
    deletingType.value = null;
    if (selectedCode.value === deleted.code) {
      selectedCode.value = "";
    }
    void queryClient.invalidateQueries({ queryKey: ["platform", "dict-types"] });
    void queryClient.invalidateQueries({ queryKey: ["platform", "dict-items"] });
  },
  onError: (err: Error) => toast.error("删除失败", err.message),
});

const saveItemMutation = useMutation({
  mutationFn: async () => {
    const payload = {
      dictCode: selectedCode.value,
      label: itemForm.label.trim(),
      value: itemForm.value.trim(),
      tone: itemForm.tone || undefined,
      sortOrder: Number(itemForm.sortOrder) || 0,
      status: itemForm.status,
    };
    if (editingItem.value) {
      await platformApi.updateDictItem(editingItem.value.id, payload);
    } else {
      await platformApi.createDictItem(payload);
    }
  },
  onSuccess: () => {
    toast.success(editingItem.value ? "字典项已更新" : "字典项已创建");
    itemSheetOpen.value = false;
    void queryClient.invalidateQueries({
      queryKey: ["platform", "dict-items", selectedCode.value],
    });
  },
  onError: (err: Error) => toast.error("保存失败", err.message),
});

const deleteItemMutation = useMutation({
  mutationFn: (id: DictItem["id"]) => platformApi.deleteDictItem(id),
  onSuccess: () => {
    toast.success("字典项已删除");
    deletingItem.value = null;
    void queryClient.invalidateQueries({
      queryKey: ["platform", "dict-items", selectedCode.value],
    });
  },
  onError: (err: Error) => toast.error("删除失败", err.message),
});
</script>

<template>
  <div>
    <PageHeader title="数据字典" description="维护业务枚举分类与带语义色标的字典项">
      <template #actions>
        <LumeButton
          v-if="can('platform:dict:create')"
          variant="primary"
          @click="openTypeSheet(null)"
        >
          <Plus class="h-4 w-4" />
          新增分类
        </LumeButton>
      </template>
    </PageHeader>

    <div class="grid gap-5 lg:grid-cols-12">
      <!-- Left: Dict types -->
      <GlassCard :padded="false" class="overflow-hidden lg:col-span-4">
        <div class="border-b border-[var(--lume-border)] p-3">
          <div class="relative">
            <Search
              class="pointer-events-none absolute top-1/2 left-3 h-3.5 w-3.5 -translate-y-1/2 text-[var(--lume-text-subtle)]"
            />
            <input
              v-model="keyword"
              type="text"
              placeholder="搜索字典编码或名称"
              class="lume-input py-1.5 pl-8 text-xs"
            />
          </div>
        </div>
        <div v-if="loadingTypes" class="p-4 text-center text-xs text-[var(--lume-text-muted)]">
          加载中...
        </div>
        <div v-else class="divide-y divide-[var(--lume-border)]">
          <div
            v-for="type in dictTypes"
            :key="String(type.id)"
            :class="[
              'flex cursor-pointer items-center justify-between gap-2 px-4 py-3 transition-colors',
              selectedCode === type.code
                ? 'bg-[var(--lume-accent-soft)]'
                : 'hover:bg-[var(--lume-surface-subtle)]',
            ]"
            @click="selectedCode = type.code"
          >
            <div class="min-w-0">
              <div class="flex items-center gap-1.5">
                <span class="truncate text-sm font-medium text-[var(--lume-text)]">
                  {{ type.name }}
                </span>
                <StatusBadge v-if="type.status === 'DISABLED'" tone="muted" :dot="false">
                  停用
                </StatusBadge>
              </div>
              <code class="text-xs text-[var(--lume-text-muted)]">{{ type.code }}</code>
            </div>
            <div class="flex shrink-0 items-center gap-0.5" @click.stop>
              <LumeButton
                v-if="can('platform:dict:update')"
                variant="ghost"
                size="sm"
                @click="openTypeSheet(type)"
              >
                <Pencil class="h-3.5 w-3.5" />
              </LumeButton>
              <LumeButton
                v-if="can('platform:dict:delete')"
                variant="ghost"
                size="sm"
                @click="deletingType = type"
              >
                <Trash2 class="h-3.5 w-3.5 text-rose-500" />
              </LumeButton>
            </div>
          </div>
        </div>
        <div
          v-if="typeTotalPages > 1"
          class="flex items-center justify-between border-t border-[var(--lume-border)] px-3 py-2 text-xs text-[var(--lume-text-muted)]"
        >
          <span>{{ typePage }} / {{ typeTotalPages }}</span>
          <div class="flex items-center gap-1">
            <LumeButton size="sm" :disabled="typePage <= 1" @click="typePage -= 1">
              <ChevronLeft class="h-3.5 w-3.5" />
            </LumeButton>
            <LumeButton size="sm" :disabled="typePage >= typeTotalPages" @click="typePage += 1">
              <ChevronRight class="h-3.5 w-3.5" />
            </LumeButton>
          </div>
        </div>
      </GlassCard>

      <!-- Right: Dict items -->
      <GlassCard :padded="false" class="overflow-hidden lg:col-span-8">
        <div
          class="flex items-center justify-between border-b border-[var(--lume-border)] px-4 py-3"
        >
          <div>
            <span class="text-sm font-semibold text-[var(--lume-text)]">字典项列表</span>
            <code v-if="selectedCode" class="ml-2 text-xs text-[var(--lume-text-muted)]">{{
              selectedCode
            }}</code>
          </div>
          <LumeButton
            v-if="selectedCode && can('platform:dict:create')"
            variant="primary"
            size="sm"
            @click="openItemSheet(null)"
          >
            <Plus class="h-3.5 w-3.5" />
            新增字典项
          </LumeButton>
        </div>

        <div v-if="loadingItems" class="p-8 text-center text-xs text-[var(--lume-text-muted)]">
          加载中...
        </div>
        <div
          v-else-if="!dictItems?.length"
          class="p-10 text-center text-sm text-[var(--lume-text-muted)]"
        >
          当前分类暂无字典项
        </div>
        <table v-else class="w-full border-collapse text-left text-sm">
          <thead>
            <tr
              class="border-b border-[var(--lume-border)] bg-[var(--lume-surface-subtle)] text-xs text-[var(--lume-text-muted)]"
            >
              <th class="px-4 py-2.5 font-medium">展示标签</th>
              <th class="px-4 py-2.5 font-medium">键值</th>
              <th class="px-4 py-2.5 font-medium">排序</th>
              <th class="px-4 py-2.5 font-medium">状态</th>
              <th class="px-4 py-2.5 font-medium">操作</th>
            </tr>
          </thead>
          <tbody class="divide-y divide-[var(--lume-border)]">
            <tr
              v-for="item in dictItems"
              :key="String(item.id)"
              class="hover:bg-[var(--lume-surface-subtle)]"
            >
              <td class="px-4 py-3">
                <StatusBadge :tone="item.tone || 'muted'">{{ item.label }}</StatusBadge>
              </td>
              <td class="px-4 py-3">
                <code class="text-xs text-[var(--lume-text-muted)]">{{ item.value }}</code>
              </td>
              <td class="px-4 py-3 text-xs">{{ item.sortOrder }}</td>
              <td class="px-4 py-3">
                <StatusBadge :tone="item.status === 'ACTIVE' ? 'success' : 'muted'">
                  {{ item.status === "ACTIVE" ? "正常" : "停用" }}
                </StatusBadge>
              </td>
              <td class="px-4 py-3">
                <div class="flex items-center gap-1">
                  <LumeButton
                    v-if="can('platform:dict:update')"
                    variant="ghost"
                    size="sm"
                    @click="openItemSheet(item)"
                  >
                    <Pencil class="h-3.5 w-3.5" />
                  </LumeButton>
                  <LumeButton
                    v-if="can('platform:dict:delete')"
                    variant="ghost"
                    size="sm"
                    @click="deletingItem = item"
                  >
                    <Trash2 class="h-3.5 w-3.5 text-rose-500" />
                  </LumeButton>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </GlassCard>
    </div>

    <FormSheet v-model:open="typeSheetOpen" :title="editingType ? '编辑字典类型' : '新增字典类型'">
      <form id="dict-type-form" class="space-y-4" @submit.prevent="saveTypeMutation.mutate()">
        <div>
          <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]"
            >字典编码 *</label
          >
          <input
            v-model="typeForm.code"
            required
            class="lume-input font-mono"
            placeholder="common_status"
          />
        </div>
        <div>
          <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]"
            >字典名称 *</label
          >
          <input v-model="typeForm.name" required class="lume-input" placeholder="通用状态" />
        </div>
        <div>
          <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]">状态</label>
          <select v-model="typeForm.status" class="lume-input">
            <option value="ACTIVE">正常</option>
            <option value="DISABLED">停用</option>
          </select>
        </div>
        <div>
          <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]">说明</label>
          <input v-model="typeForm.description" class="lume-input" />
        </div>
      </form>
      <template #footer>
        <LumeButton variant="secondary" size="sm" @click="typeSheetOpen = false">取消</LumeButton>
        <LumeButton
          type="submit"
          form="dict-type-form"
          variant="primary"
          size="sm"
          :loading="saveTypeMutation.isPending.value"
        >
          保存
        </LumeButton>
      </template>
    </FormSheet>

    <FormSheet v-model:open="itemSheetOpen" :title="editingItem ? '编辑字典项' : '新增字典项'">
      <form id="dict-item-form" class="space-y-4" @submit.prevent="saveItemMutation.mutate()">
        <div>
          <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]"
            >展示标签 *</label
          >
          <input v-model="itemForm.label" required class="lume-input" />
        </div>
        <div>
          <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]"
            >字典键值 *</label
          >
          <input v-model="itemForm.value" required class="lume-input font-mono" />
        </div>
        <div class="grid grid-cols-3 gap-3">
          <div>
            <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]"
              >语义色标</label
            >
            <select v-model="itemForm.tone" class="lume-input">
              <option value="primary">主题色</option>
              <option value="success">成功绿</option>
              <option value="warning">警示琥珀</option>
              <option value="danger">危险红</option>
              <option value="muted">中性灰</option>
            </select>
          </div>
          <div>
            <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]">排序</label>
            <input v-model.number="itemForm.sortOrder" type="number" class="lume-input" />
          </div>
          <div>
            <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]">状态</label>
            <select v-model="itemForm.status" class="lume-input">
              <option value="ACTIVE">正常</option>
              <option value="DISABLED">停用</option>
            </select>
          </div>
        </div>
      </form>
      <template #footer>
        <LumeButton variant="secondary" size="sm" @click="itemSheetOpen = false">取消</LumeButton>
        <LumeButton
          type="submit"
          form="dict-item-form"
          variant="primary"
          size="sm"
          :loading="saveItemMutation.isPending.value"
        >
          保存
        </LumeButton>
      </template>
    </FormSheet>

    <ConfirmDialog
      :open="Boolean(deletingType)"
      title="确认删除该字典类型？"
      :description="deletingType ? `将同时删除「${deletingType.name}」下的全部字典项。` : ''"
      :loading="deleteTypeMutation.isPending.value"
      @update:open="!$event && (deletingType = null)"
      @confirm="deletingType && deleteTypeMutation.mutate(deletingType)"
    />

    <ConfirmDialog
      :open="Boolean(deletingItem)"
      title="确认删除该字典项？"
      :description="deletingItem ? `即将删除字典项「${deletingItem.label}」。` : ''"
      :loading="deleteItemMutation.isPending.value"
      @update:open="!$event && (deletingItem = null)"
      @confirm="deletingItem && deleteItemMutation.mutate(deletingItem.id)"
    />
  </div>
</template>
