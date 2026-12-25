<script setup lang="ts">
import { useMutation, useQueryClient } from "@tanstack/vue-query";
import { reactive, watch } from "vue";
import type { NoticeItem } from "@/shared/api/types";
import { useToast } from "@/shared/composables/useToast";
import FormSheet from "@/shared/ui/FormSheet.vue";
import LumeButton from "@/shared/ui/LumeButton.vue";
import { platformApi } from "../platform.api";

const props = defineProps<{ open: boolean; editing: NoticeItem | null }>();
const emit = defineEmits<{ "update:open": [value: boolean] }>();
const queryClient = useQueryClient();
const toast = useToast();

const form = reactive({
  title: "",
  category: "ANNOUNCEMENT",
  status: "PUBLISHED",
  pinned: false,
  content: "",
});

watch(
  () => [props.open, props.editing] as const,
  ([isOpen, item]) => {
    if (!isOpen) return;
    form.title = item?.title ?? "";
    form.category = item?.category ?? "ANNOUNCEMENT";
    form.status = item?.status ?? "PUBLISHED";
    form.pinned = item?.pinned ?? false;
    form.content = item?.content ?? "";
  },
);

const saveMutation = useMutation({
  mutationFn: async () => {
    const payload = {
      title: form.title.trim(),
      category: form.category,
      status: form.status,
      pinned: form.pinned,
      content: form.content.trim(),
    };
    if (props.editing) {
      await platformApi.updateNotice(props.editing.id, payload);
    } else {
      await platformApi.createNotice(payload);
    }
  },
  onSuccess: () => {
    toast.success(props.editing ? "公告已更新" : "公告已保存");
    void queryClient.invalidateQueries({ queryKey: ["platform", "notices"] });
    void queryClient.invalidateQueries({ queryKey: ["dashboard"] });
    emit("update:open", false);
  },
  onError: (err: Error) => toast.error("保存失败", err.message),
});
</script>

<template>
  <FormSheet
    :open="open"
    :title="editing ? '编辑公告' : '发布公告'"
    description="发布后的公告将展示于工作台并通过 SSE 推送至在线成员"
    width-class="max-w-lg"
    @update:open="emit('update:open', $event)"
  >
    <form id="notice-form" class="space-y-4" @submit.prevent="saveMutation.mutate()">
      <div>
        <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]">标题 *</label>
        <input
          v-model="form.title"
          required
          maxlength="128"
          class="lume-input"
          placeholder="输入公告标题"
        />
      </div>
      <div class="grid grid-cols-3 gap-3">
        <div>
          <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]">分类</label>
          <select v-model="form.category" class="lume-input">
            <option value="ANNOUNCEMENT">平台公告</option>
            <option value="RELEASE">版本更新</option>
            <option value="MAINTENANCE">维护通知</option>
          </select>
        </div>
        <div>
          <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]">状态</label>
          <select v-model="form.status" class="lume-input">
            <option value="PUBLISHED">立即发布</option>
            <option value="DRAFT">保存草稿</option>
            <option value="ARCHIVED">已归档</option>
          </select>
        </div>
        <div class="flex items-end pb-2">
          <label class="flex cursor-pointer items-center gap-2 text-xs text-[var(--lume-text)]">
            <input v-model="form.pinned" type="checkbox" class="accent-[var(--lume-accent)]" />
            置顶展示
          </label>
        </div>
      </div>
      <div>
        <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]"
          >正文内容 *</label
        >
        <textarea
          v-model="form.content"
          required
          rows="7"
          class="lume-input resize-y"
          placeholder="支持多行文本内容"
        />
      </div>
    </form>

    <template #footer>
      <LumeButton variant="secondary" size="sm" @click="emit('update:open', false)"
        >取消</LumeButton
      >
      <LumeButton
        type="submit"
        form="notice-form"
        variant="primary"
        size="sm"
        :loading="saveMutation.isPending.value"
      >
        保存
      </LumeButton>
    </template>
  </FormSheet>
</template>
