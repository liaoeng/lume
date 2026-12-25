<script setup lang="ts">
import { useQuery } from "@tanstack/vue-query";
import { Cpu, Database, HardDrive, Radio, RefreshCw } from "lucide-vue-next";
import { computed } from "vue";
import GlassCard from "@/shared/ui/GlassCard.vue";
import LumeButton from "@/shared/ui/LumeButton.vue";
import PageHeader from "@/shared/ui/PageHeader.vue";
import StatusBadge from "@/shared/ui/StatusBadge.vue";
import { platformApi } from "../platform.api";

const {
  data: overview,
  isLoading,
  isFetching,
  refetch,
} = useQuery({
  queryKey: ["platform", "monitor", "overview"],
  queryFn: platformApi.runtimeOverview,
  refetchInterval: 30_000,
});

function formatUptime(seconds?: number) {
  if (!seconds) return "0m";
  const d = Math.floor(seconds / 86400);
  const h = Math.floor((seconds % 86400) / 3600);
  const m = Math.floor((seconds % 3600) / 60);
  return d > 0 ? `${d}d ${h}h ${m}m` : `${h}h ${m}m`;
}

const heapPercent = computed(() => {
  const jvm = overview.value?.jvm;
  if (!jvm || !jvm.heapMaxMb) return 0;
  return Math.min(100, Math.round((jvm.heapUsedMb / jvm.heapMaxMb) * 100));
});
</script>

<template>
  <div class="space-y-5">
    <PageHeader
      title="运行概览"
      description="基于 JVM 指标、SSE 连接池与 Redis Info 的轻量运行态监控"
    >
      <template #actions>
        <LumeButton variant="secondary" :loading="isFetching" @click="refetch()">
          <RefreshCw class="h-4 w-4" />
          刷新指标
        </LumeButton>
      </template>
    </PageHeader>

    <div class="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
      <GlassCard>
        <div class="flex items-start justify-between">
          <div>
            <div class="text-xs text-[var(--lume-text-muted)]">JVM 堆内存</div>
            <div class="mt-2 text-2xl font-semibold text-[var(--lume-text)]">
              {{ isLoading ? "—" : `${overview?.jvm.heapUsedMb ?? 0} MB` }}
            </div>
            <div class="mt-1 text-xs text-[var(--lume-text-subtle)]">
              上限 {{ overview?.jvm.heapMaxMb ?? 0 }} MB ({{ heapPercent }}%)
            </div>
          </div>
          <div
            class="flex h-10 w-10 items-center justify-center rounded-2xl bg-[var(--lume-accent-soft)] text-[var(--lume-accent)]"
          >
            <HardDrive class="h-5 w-5" />
          </div>
        </div>
      </GlassCard>

      <GlassCard>
        <div class="flex items-start justify-between">
          <div>
            <div class="text-xs text-[var(--lume-text-muted)]">JVM 运行态</div>
            <div class="mt-2 text-2xl font-semibold text-[var(--lume-text)]">
              {{ isLoading ? "—" : `${overview?.jvm.threadCount ?? 0} 线程` }}
            </div>
            <div class="mt-1 text-xs text-[var(--lume-text-subtle)]">
              Java {{ overview?.jvm.javaVersion ?? "—" }} · 运行
              {{ formatUptime(overview?.jvm.uptimeSeconds) }}
            </div>
          </div>
          <div
            class="flex h-10 w-10 items-center justify-center rounded-2xl bg-[var(--lume-accent-soft)] text-[var(--lume-accent)]"
          >
            <Cpu class="h-5 w-5" />
          </div>
        </div>
      </GlassCard>

      <GlassCard>
        <div class="flex items-start justify-between">
          <div>
            <div class="text-xs text-[var(--lume-text-muted)]">Redis 缓存</div>
            <div class="mt-2 flex items-center gap-2">
              <span class="text-2xl font-semibold text-[var(--lume-text)]">
                {{ overview?.redis.connected ? overview.redis.usedMemoryHuman : "离线" }}
              </span>
              <StatusBadge :tone="overview?.redis.connected ? 'success' : 'muted'">
                {{ overview?.redis.connected ? "已连接" : "未连接" }}
              </StatusBadge>
            </div>
            <div class="mt-1 text-xs text-[var(--lume-text-subtle)]">
              {{ overview?.redis.keyCount ?? 0 }} Keys ·
              {{ overview?.redis.connectedClients ?? 0 }} 客户端
            </div>
          </div>
          <div
            class="flex h-10 w-10 items-center justify-center rounded-2xl bg-[var(--lume-accent-soft)] text-[var(--lume-accent)]"
          >
            <Database class="h-5 w-5" />
          </div>
        </div>
      </GlassCard>

      <GlassCard>
        <div class="flex items-start justify-between">
          <div>
            <div class="text-xs text-[var(--lume-text-muted)]">SSE 实时连接</div>
            <div class="mt-2 text-2xl font-semibold text-[var(--lume-text)]">
              {{ isLoading ? "—" : (overview?.activeSseConnections ?? 0) }}
            </div>
            <div class="mt-1 text-xs text-[var(--lume-text-subtle)]">
              CPU 核心数 {{ overview?.jvm.availableProcessors ?? 0 }}
            </div>
          </div>
          <div
            class="flex h-10 w-10 items-center justify-center rounded-2xl bg-[var(--lume-accent-soft)] text-[var(--lume-accent)]"
          >
            <Radio class="h-5 w-5" />
          </div>
        </div>
      </GlassCard>
    </div>

    <GlassCard :padded="false" class="overflow-hidden">
      <div
        class="flex items-center justify-between border-b border-[var(--lume-border)] px-5 py-3.5"
      >
        <div>
          <h2 class="text-sm font-semibold text-[var(--lume-text)]">Redis 高频命令统计</h2>
          <p class="text-xs text-[var(--lume-text-muted)]">
            版本 {{ overview?.redis.version ?? "—" }} · 模式 {{ overview?.redis.mode ?? "—" }} ·
            运行 {{ formatUptime(overview?.redis.uptimeSeconds) }}
          </p>
        </div>
      </div>

      <div
        v-if="!overview?.redis.topCommands?.length"
        class="p-10 text-center text-sm text-[var(--lume-text-muted)]"
      >
        暂无 Redis 命令统计数据（请确认 Redis 服务已启动）
      </div>
      <table v-else class="w-full border-collapse text-left text-sm">
        <thead>
          <tr
            class="border-b border-[var(--lume-border)] bg-[var(--lume-surface-subtle)] text-xs text-[var(--lume-text-muted)]"
          >
            <th class="px-5 py-2.5 font-medium">命令</th>
            <th class="px-5 py-2.5 font-medium">调用次数</th>
            <th class="px-5 py-2.5 font-medium">平均耗时 (μs)</th>
          </tr>
        </thead>
        <tbody class="divide-y divide-[var(--lume-border)]">
          <tr
            v-for="cmd in overview.redis.topCommands"
            :key="cmd.command"
            class="hover:bg-[var(--lume-surface-subtle)]"
          >
            <td class="px-5 py-2.5 font-mono text-xs font-medium text-[var(--lume-text)] uppercase">
              {{ cmd.command }}
            </td>
            <td class="px-5 py-2.5 text-xs">{{ cmd.calls.toLocaleString() }}</td>
            <td class="px-5 py-2.5 text-xs text-[var(--lume-text-muted)]">
              {{ cmd.usecPerCall.toFixed(2) }}
            </td>
          </tr>
        </tbody>
      </table>
    </GlassCard>
  </div>
</template>
