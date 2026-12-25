<script setup lang="ts">
import {
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogOverlay,
  AlertDialogPortal,
  AlertDialogRoot,
  AlertDialogTitle,
} from "reka-ui";
import LumeButton from "./LumeButton.vue";

const props = withDefaults(
  defineProps<{
    open: boolean;
    title: string;
    description?: string;
    confirmText?: string;
    loading?: boolean;
  }>(),
  {
    description: "此操作不可撤销，请确认是否继续。",
    confirmText: "确认删除",
    loading: false,
  },
);

const emit = defineEmits<{
  "update:open": [value: boolean];
  confirm: [];
}>();

function handleOpenChange(nextOpen: boolean) {
  if (!nextOpen && props.loading) {
    return;
  }
  emit("update:open", nextOpen);
}
</script>

<template>
  <AlertDialogRoot :open="open" @update:open="handleOpenChange">
    <AlertDialogPortal>
      <AlertDialogOverlay class="fixed inset-0 z-50 bg-black/30 backdrop-blur-[2px]" />
      <AlertDialogContent
        class="lume-glass-strong fixed top-1/2 left-1/2 z-50 w-[92vw] max-w-sm -translate-x-1/2 -translate-y-1/2 rounded-2xl p-5 focus:outline-none"
      >
        <AlertDialogTitle class="text-base font-semibold text-[var(--lume-text)]">
          {{ title }}
        </AlertDialogTitle>
        <AlertDialogDescription class="mt-1.5 text-sm text-[var(--lume-text-muted)]">
          {{ description }}
        </AlertDialogDescription>
        <div class="mt-5 flex justify-end gap-2">
          <AlertDialogCancel as-child>
            <LumeButton variant="secondary" size="sm" :disabled="loading">取消</LumeButton>
          </AlertDialogCancel>
          <LumeButton variant="danger" size="sm" :loading="loading" @click="emit('confirm')">
            {{ confirmText }}
          </LumeButton>
        </div>
      </AlertDialogContent>
    </AlertDialogPortal>
  </AlertDialogRoot>
</template>
