<script setup lang="ts">
import { useMutation, useQueryClient } from "@tanstack/vue-query";
import { reactive, watch } from "vue";
import type { ConfigItem } from "@/shared/api/types";
import { useToast } from "@/shared/composables/useToast";
import FormSheet from "@/shared/ui/FormSheet.vue";
import LumeButton from "@/shared/ui/LumeButton.vue";
import { platformApi } from "../platform.api";

const props = defineProps<{ open: boolean; editing: ConfigItem | null }>();
const emit = defineEmits<{ "update:open": [value: boolean] }>();
const queryClient = useQueryClient();
const toast = useToast();

const form = reactive({
  name: "",
  configKey: "",
  configValue: "",
  description: "",
});

watch(
  () => [props.open, props.editing] as const,
  ([isOpen, item]) => {
    if (!isOpen) return;
    form.name = item?.name ?? "";
    form.configKey = item?.configKey ?? "";
    form.configValue = item?.configValue ?? "";
    form.description = item?.description ?? "";
  },
);

const saveMutation = useMutation({
  mutationFn: async () => {
    const payload = {
      name: form.name.trim(),
      configKey: form.configKey.trim(),
      configValue: form.configValue,
      description: form.description || undefined,
    };
    if (props.editing) {
      await platformApi.updateConfig(props.editing.id, payload);
    } else {
      await platformApi.createConfig(payload);
    }
  },
  onSuccess: () => {
    toast.success(props.editing ? "系统参数已更新" : "系统参数已创建");
    void queryClient.invalidateQueries({ queryKey: ["platform", "configs"] });
    emit("update:open", false);
  },
  onError: (err: Error) => toast.error("保存失败", err.message),
});
</script>

<template>
  <FormSheet
    :open="open"
    :title="editing ? '编辑参数' : '新增参数'"
    description="动态维护系统运行时键值配置"
    @update:open="emit('update:open', $event)"
  >
    <form id="config-form" class="space-y-4" @submit.prevent="saveMutation.mutate()">
      <div>
        <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]"
          >参数名称 *</label
        >
        <input
          v-model="form.name"
          required
          maxlength="128"
          class="lume-input"
          placeholder="如 站点名称"
        />
      </div>
      <div>
        <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]"
          >参数键名 *</label
        >
        <input
          v-model="form.configKey"
          :disabled="Boolean(editing?.builtIn)"
          required
          maxlength="128"
          class="lume-input font-mono"
          placeholder="site.name"
        />
      </div>
      <div>
        <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]">参数值 *</label>
        <textarea v-model="form.configValue" required rows="3" class="lume-input font-mono" />
      </div>
      <div>
        <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]">说明</label>
        <input v-model="form.description" maxlength="255" class="lume-input" />
      </div>
    </form>

    <template #footer>
      <LumeButton variant="secondary" size="sm" @click="emit('update:open', false)"
        >取消</LumeButton
      >
      <LumeButton
        type="submit"
        form="config-form"
        variant="primary"
        size="sm"
        :loading="saveMutation.isPending.value"
      >
        保存
      </LumeButton>
    </template>
  </FormSheet>
</template>
