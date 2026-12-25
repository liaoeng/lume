<script setup lang="ts">
import { X } from "lucide-vue-next";
import {
  DialogClose,
  DialogContent,
  DialogDescription,
  DialogOverlay,
  DialogPortal,
  DialogRoot,
  DialogTitle,
} from "reka-ui";

defineProps<{
  open: boolean;
  title: string;
  description?: string;
  widthClass?: string;
}>();

const emit = defineEmits<{
  "update:open": [value: boolean];
}>();
</script>

<template>
  <DialogRoot :open="open" @update:open="emit('update:open', $event)">
    <DialogPortal>
      <DialogOverlay
        class="fixed inset-0 z-50 bg-black/25 backdrop-blur-[2px] transition-opacity"
      />
      <DialogContent
        :class="[
          'lume-glass-strong fixed top-3 right-3 bottom-3 z-50 flex w-[calc(100vw-1.5rem)] flex-col rounded-2xl focus:outline-none',
          widthClass || 'max-w-md',
        ]"
      >
        <div
          class="flex items-start justify-between gap-3 border-b border-[var(--lume-border)] px-5 py-4"
        >
          <div>
            <DialogTitle class="text-base font-semibold text-[var(--lume-text)]">
              {{ title }}
            </DialogTitle>
            <DialogDescription
              v-if="description"
              class="mt-0.5 text-xs text-[var(--lume-text-muted)]"
            >
              {{ description }}
            </DialogDescription>
          </div>
          <DialogClose
            class="inline-flex h-8 w-8 cursor-pointer items-center justify-center rounded-full text-[var(--lume-text-muted)] transition-colors hover:bg-[var(--lume-surface-subtle)] hover:text-[var(--lume-text)]"
          >
            <X class="h-4 w-4" />
          </DialogClose>
        </div>

        <div class="flex-1 overflow-y-auto px-5 py-4">
          <slot />
        </div>

        <div
          v-if="$slots.footer"
          class="flex items-center justify-end gap-2 border-t border-[var(--lume-border)] px-5 py-3.5"
        >
          <slot name="footer" />
        </div>
      </DialogContent>
    </DialogPortal>
  </DialogRoot>
</template>
