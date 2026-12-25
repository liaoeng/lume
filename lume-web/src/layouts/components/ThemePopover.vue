<script setup lang="ts">
import { Check, Moon, Palette, Sun } from "lucide-vue-next";
import { PopoverContent, PopoverPortal, PopoverRoot, PopoverTrigger } from "reka-ui";
import { useTheme } from "@/shared/composables/useTheme";

const { theme, mode, presets, setTheme, setMode } = useTheme();
</script>

<template>
  <PopoverRoot>
    <PopoverTrigger
      title="外观与主题"
      class="lume-glass-pill inline-flex h-9 w-9 cursor-pointer items-center justify-center rounded-full text-[var(--lume-text-muted)] transition-colors hover:text-[var(--lume-text)]"
    >
      <Palette class="h-4 w-4" />
    </PopoverTrigger>
    <PopoverPortal>
      <PopoverContent
        align="end"
        :side-offset="10"
        class="lume-glass-strong z-50 w-64 rounded-2xl p-4 focus:outline-none"
      >
        <div class="text-xs font-medium text-[var(--lume-text-muted)]">显示模式</div>
        <div class="mt-2 grid grid-cols-2 gap-2">
          <button
            type="button"
            :class="[
              'flex cursor-pointer items-center justify-center gap-1.5 rounded-xl border px-3 py-2 text-xs font-medium transition-all',
              mode === 'light'
                ? 'border-[var(--lume-accent)] bg-[var(--lume-accent-soft)] text-[var(--lume-text)]'
                : 'border-[var(--lume-border)] text-[var(--lume-text-muted)] hover:text-[var(--lume-text)]',
            ]"
            @click="setMode('light')"
          >
            <Sun class="h-3.5 w-3.5" />
            暖光浅色
          </button>
          <button
            type="button"
            :class="[
              'flex cursor-pointer items-center justify-center gap-1.5 rounded-xl border px-3 py-2 text-xs font-medium transition-all',
              mode === 'dark'
                ? 'border-[var(--lume-accent)] bg-[var(--lume-accent-soft)] text-[var(--lume-text)]'
                : 'border-[var(--lume-border)] text-[var(--lume-text-muted)] hover:text-[var(--lume-text)]',
            ]"
            @click="setMode('dark')"
          >
            <Moon class="h-3.5 w-3.5" />
            深曜暗黑
          </button>
        </div>

        <div class="mt-4 text-xs font-medium text-[var(--lume-text-muted)]">光晕主题色</div>
        <div class="mt-2 flex flex-col gap-1.5">
          <button
            v-for="preset in presets"
            :key="preset.id"
            type="button"
            :class="[
              'flex cursor-pointer items-center justify-between rounded-xl border px-3 py-2 text-left transition-all',
              theme === preset.id
                ? 'border-[var(--lume-accent)] bg-[var(--lume-accent-soft)]'
                : 'border-transparent hover:bg-[var(--lume-surface-subtle)]',
            ]"
            @click="setTheme(preset.id)"
          >
            <div class="flex items-center gap-2.5">
              <span
                class="h-4 w-4 rounded-full ring-2 ring-white/50 dark:ring-black/40"
                :style="{ backgroundColor: preset.swatch }"
              />
              <div>
                <div class="text-xs font-medium text-[var(--lume-text)]">{{ preset.label }}</div>
                <div class="text-[11px] text-[var(--lume-text-muted)]">
                  {{ preset.description }}
                </div>
              </div>
            </div>
            <Check v-if="theme === preset.id" class="h-3.5 w-3.5 text-[var(--lume-accent)]" />
          </button>
        </div>
      </PopoverContent>
    </PopoverPortal>
  </PopoverRoot>
</template>
