<script setup lang="ts">
import { cn } from "@/shared/utils/cn";

defineProps<{
  padded?: boolean;
  strong?: boolean;
  class?: string;
}>();
</script>

<template>
  <div
    :class="
      cn(
        'rounded-2xl transition-shadow duration-200',
        strong ? 'lume-glass-strong' : 'lume-glass',
        padded !== false && 'p-5',
        $props.class,
      )
    "
  >
    <slot />
  </div>
</template>
