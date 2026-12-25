<script setup lang="ts">
import { CheckCircle2, Info, X, XCircle } from "lucide-vue-next";
import { useToast } from "@/shared/composables/useToast";

const { toasts, dismiss } = useToast();
</script>

<template>
  <div class="pointer-events-none fixed top-4 right-4 z-[70] flex w-80 flex-col gap-2">
    <TransitionGroup
      enter-active-class="transition duration-200 ease-out"
      enter-from-class="translate-x-4 opacity-0"
      leave-active-class="transition duration-150 ease-in"
      leave-to-class="translate-x-4 opacity-0"
    >
      <div
        v-for="item in toasts"
        :key="item.id"
        class="lume-glass-strong pointer-events-auto flex items-start gap-2.5 rounded-2xl px-3.5 py-3"
      >
        <CheckCircle2
          v-if="item.tone === 'success'"
          class="mt-0.5 h-4 w-4 shrink-0 text-emerald-500"
        />
        <XCircle v-else-if="item.tone === 'error'" class="mt-0.5 h-4 w-4 shrink-0 text-rose-500" />
        <Info v-else class="mt-0.5 h-4 w-4 shrink-0 text-[var(--lume-accent)]" />
        <div class="min-w-0 flex-1">
          <p class="text-sm font-medium text-[var(--lume-text)]">{{ item.title }}</p>
          <p
            v-if="item.description"
            class="mt-0.5 line-clamp-2 text-xs text-[var(--lume-text-muted)]"
          >
            {{ item.description }}
          </p>
        </div>
        <button
          type="button"
          class="cursor-pointer rounded-full p-0.5 text-[var(--lume-text-muted)] hover:text-[var(--lume-text)]"
          @click="dismiss(item.id)"
        >
          <X class="h-3.5 w-3.5" />
        </button>
      </div>
    </TransitionGroup>
  </div>
</template>
