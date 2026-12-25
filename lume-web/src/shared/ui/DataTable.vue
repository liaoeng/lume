<script setup lang="ts" generic="TData">
import { FlexRender, getCoreRowModel, useVueTable, type ColumnDef } from "@tanstack/vue-table";
import { ChevronLeft, ChevronRight, Inbox } from "lucide-vue-next";
import { computed, watch } from "vue";
import GlassCard from "./GlassCard.vue";
import LumeButton from "./LumeButton.vue";

const props = withDefaults(
  defineProps<{
    data: TData[];
    columns: ColumnDef<TData, unknown>[];
    loading?: boolean;
    total?: number;
    page?: number;
    pageSize?: number;
    emptyText?: string;
  }>(),
  {
    loading: false,
    total: 0,
    page: 1,
    pageSize: 20,
    emptyText: "暂无相关数据",
  },
);

const emit = defineEmits<{
  "update:page": [page: number];
}>();

const table = useVueTable({
  get data() {
    return props.data;
  },
  get columns() {
    return props.columns;
  },
  getCoreRowModel: getCoreRowModel(),
});

const totalPages = computed(() => Math.max(1, Math.ceil(props.total / props.pageSize)));
const showPagination = computed(() => props.total > 0);

watch([() => props.page, totalPages, () => props.loading], ([currentPage, maxPage, loading]) => {
  if (!loading && props.total > 0 && currentPage > maxPage) {
    emit("update:page", maxPage);
  }
});
</script>

<template>
  <GlassCard :padded="false" class="overflow-hidden">
    <div
      v-if="$slots.filters"
      class="flex flex-wrap items-center gap-2.5 border-b border-[var(--lume-border)] px-4 py-3"
    >
      <slot name="filters" />
    </div>

    <div class="overflow-x-auto">
      <table class="w-full border-collapse text-left text-sm">
        <thead>
          <tr
            v-for="headerGroup in table.getHeaderGroups()"
            :key="headerGroup.id"
            class="border-b border-[var(--lume-border)] bg-[var(--lume-surface-subtle)]"
          >
            <th
              v-for="header in headerGroup.headers"
              :key="header.id"
              class="whitespace-nowrap px-4 py-3 text-xs font-medium tracking-wide text-[var(--lume-text-muted)]"
            >
              <FlexRender
                v-if="!header.isPlaceholder"
                :render="header.column.columnDef.header"
                :props="header.getContext()"
              />
            </th>
          </tr>
        </thead>

        <tbody v-if="loading">
          <tr
            v-for="row in 5"
            :key="row"
            class="border-b border-[var(--lume-border)] last:border-b-0"
          >
            <td v-for="col in columns.length" :key="col" class="px-4 py-3.5">
              <div class="h-4 w-3/4 animate-pulse rounded-md bg-[var(--lume-border)]" />
            </td>
          </tr>
        </tbody>

        <tbody v-else-if="table.getRowModel().rows.length === 0">
          <tr>
            <td :colspan="columns.length" class="px-4 py-14 text-center">
              <div class="flex flex-col items-center gap-2 text-[var(--lume-text-muted)]">
                <Inbox class="h-8 w-8 opacity-40" />
                <span class="text-sm">{{ emptyText }}</span>
              </div>
            </td>
          </tr>
        </tbody>

        <tbody v-else>
          <tr
            v-for="row in table.getRowModel().rows"
            :key="row.id"
            class="border-b border-[var(--lume-border)] transition-colors last:border-b-0 hover:bg-[var(--lume-surface-subtle)]"
          >
            <td
              v-for="cell in row.getVisibleCells()"
              :key="cell.id"
              class="px-4 py-3 text-[var(--lume-text)]"
            >
              <FlexRender :render="cell.column.columnDef.cell" :props="cell.getContext()" />
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <div
      v-if="showPagination"
      class="flex items-center justify-between border-t border-[var(--lume-border)] px-4 py-3 text-xs text-[var(--lume-text-muted)]"
    >
      <span>共 {{ total }} 条 · 第 {{ page }} / {{ totalPages }} 页</span>
      <div class="flex items-center gap-1.5">
        <LumeButton size="sm" :disabled="page <= 1" @click="emit('update:page', page - 1)">
          <ChevronLeft class="h-3.5 w-3.5" />
          上一页
        </LumeButton>
        <LumeButton size="sm" :disabled="page >= totalPages" @click="emit('update:page', page + 1)">
          下一页
          <ChevronRight class="h-3.5 w-3.5" />
        </LumeButton>
      </div>
    </div>
  </GlassCard>
</template>
