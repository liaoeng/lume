<script setup lang="ts">
import { Loader2 } from "lucide-vue-next";
import { computed } from "vue";
import { cn } from "@/shared/utils/cn";

const props = withDefaults(
  defineProps<{
    variant?: "primary" | "secondary" | "ghost" | "danger";
    size?: "sm" | "md" | "icon";
    type?: "button" | "submit" | "reset";
    loading?: boolean;
    disabled?: boolean;
    class?: string;
  }>(),
  {
    variant: "secondary",
    size: "md",
    type: "button",
    loading: false,
    disabled: false,
    class: "",
  },
);

const variantClasses = computed(() => {
  switch (props.variant) {
    case "primary":
      return "bg-[var(--lume-accent)] text-[var(--lume-accent-fg)] shadow-sm hover:opacity-92";
    case "danger":
      return "bg-rose-500/12 text-rose-600 dark:text-rose-400 border border-rose-500/20 hover:bg-rose-500/20";
    case "ghost":
      return "text-[var(--lume-text-muted)] hover:bg-[var(--lume-surface-subtle)] hover:text-[var(--lume-text)]";
    default:
      return "lume-glass text-[var(--lume-text)] hover:border-[var(--lume-border-strong)]";
  }
});

const sizeClasses = computed(() => {
  switch (props.size) {
    case "sm":
      return "h-8 px-3 text-xs rounded-xl gap-1.5";
    case "icon":
      return "h-9 w-9 rounded-full justify-center";
    default:
      return "h-9 px-4 text-sm rounded-xl gap-2";
  }
});
</script>

<template>
  <button
    :type="type"
    :disabled="disabled || loading"
    :class="
      cn(
        'inline-flex cursor-pointer items-center font-medium transition-all duration-150 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[var(--lume-accent-ring)] disabled:cursor-not-allowed disabled:opacity-55',
        variantClasses,
        sizeClasses,
        props.class,
      )
    "
  >
    <Loader2 v-if="loading" class="h-3.5 w-3.5 animate-spin" />
    <slot />
  </button>
</template>
