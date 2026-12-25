<script setup lang="ts">
import { computed } from "vue";
import { cn } from "@/shared/utils/cn";

const props = withDefaults(
  defineProps<{
    tone?: "primary" | "success" | "warning" | "danger" | "muted" | string | null;
    dot?: boolean;
    class?: string;
  }>(),
  {
    tone: "muted",
    dot: true,
    class: "",
  },
);

const toneStyle = computed(() => {
  switch (props.tone) {
    case "primary":
      return {
        pill: "bg-[var(--lume-accent-soft)] text-[var(--lume-accent-strong)] dark:text-[var(--lume-accent)]",
        dot: "bg-[var(--lume-accent)]",
      };
    case "success":
      return {
        pill: "bg-emerald-500/12 text-emerald-700 dark:text-emerald-400",
        dot: "bg-emerald-500",
      };
    case "warning":
      return {
        pill: "bg-amber-500/14 text-amber-700 dark:text-amber-400",
        dot: "bg-amber-500",
      };
    case "danger":
      return {
        pill: "bg-rose-500/12 text-rose-700 dark:text-rose-400",
        dot: "bg-rose-500",
      };
    default:
      return {
        pill: "bg-zinc-500/12 text-zinc-600 dark:text-zinc-400",
        dot: "bg-zinc-400",
      };
  }
});
</script>

<template>
  <span
    :class="
      cn(
        'inline-flex items-center gap-1.5 rounded-full px-2.5 py-0.5 text-xs font-medium',
        toneStyle.pill,
        props.class,
      )
    "
  >
    <span v-if="dot" :class="cn('h-1.5 w-1.5 rounded-full', toneStyle.dot)" />
    <slot />
  </span>
</template>
