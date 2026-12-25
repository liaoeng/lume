<script setup lang="ts">
import { useQuery } from "@tanstack/vue-query";
import {
  Activity,
  AlertTriangle,
  ArrowUpRight,
  Megaphone,
  Pin,
  RefreshCw,
  ShieldCheck,
  Sparkles,
  Users,
} from "lucide-vue-next";
import { computed, ref } from "vue";
import { useRouter } from "vue-router";
import { useAuthStore } from "@/features/auth/auth.store";
import { apiClient, unwrapResponse } from "@/shared/api/client";
import type { NoticeItem } from "@/shared/api/types";
import { usePermission } from "@/shared/composables/usePermission";
import FormSheet from "@/shared/ui/FormSheet.vue";
import GlassCard from "@/shared/ui/GlassCard.vue";
import LumeButton from "@/shared/ui/LumeButton.vue";
import StatusBadge from "@/shared/ui/StatusBadge.vue";
import { formatDateTime, formatRelativeTime } from "@/shared/utils/format";

const auth = useAuthStore();
const { can } = usePermission();
const router = useRouter();
const selectedNotice = ref<NoticeItem | null>(null);

const canViewDashboard = computed(() => can("dashboard:view"));

const {
  data: overview,
  isLoading,
  isError,
  error: overviewError,
  refetch,
} = useQuery({
  queryKey: ["dashboard", "overview"],
  queryFn: async () => unwrapResponse(await apiClient.GET("/api/v1/platform/dashboard/overview")),
  enabled: canViewDashboard,
});

const greeting = computed(() => {
  const hour = new Date().getHours();
  if (hour < 12) return "早安";
  if (hour < 18) return "下午好";
  return "晚上好";
});

const metrics = computed(() => [
  {
    label: "活跃成员",
    value: overview.value?.activeUsers ?? 0,
    icon: Users,
    to: "/iam/users",
    permission: "iam:user:list",
  },
  {
    label: "生效角色",
    value: overview.value?.activeRoles ?? 0,
    icon: ShieldCheck,
    to: "/iam/roles",
    permission: "iam:role:list",
  },
  {
    label: "已发布公告",
    value: overview.value?.publishedNotices ?? 0,
    icon: Megaphone,
    to: "/platform/notices",
    permission: "platform:notice:list",
  },
  {
    label: "今日审计事件",
    value: overview.value?.todayAuditEvents ?? 0,
    icon: Activity,
    to: "/audit/operations",
    permission: "platform:audit:list",
  },
]);

function noticeCategoryLabel(category: string) {
  if (category === "RELEASE") return { text: "版本更新", tone: "success" };
  if (category === "MAINTENANCE") return { text: "维护通知", tone: "warning" };
  return { text: "平台公告", tone: "primary" };
}
</script>

<template>
  <div class="space-y-5">
    <!-- Top glass welcome card -->
    <GlassCard strong class="relative overflow-hidden p-6">
      <div class="flex flex-wrap items-center justify-between gap-4">
        <div>
          <div
            class="inline-flex items-center gap-1.5 rounded-full bg-[var(--lume-accent-soft)] px-3 py-1 text-xs font-medium text-[var(--lume-accent-strong)] dark:text-[var(--lume-accent)]"
          >
            <Sparkles class="h-3.5 w-3.5" />
            Lume 光屿工作台
          </div>
          <h1 class="mt-3 text-2xl font-semibold tracking-tight text-[var(--lume-text)]">
            {{ greeting }}，{{ auth.user?.nickname || auth.user?.username }}
          </h1>
          <div
            class="mt-1.5 flex flex-wrap items-center gap-2 text-xs text-[var(--lume-text-muted)]"
          >
            <span>当前角色：</span>
            <StatusBadge
              v-for="role in auth.user?.roles ?? []"
              :key="role"
              tone="primary"
              :dot="false"
            >
              {{ role }}
            </StatusBadge>
            <span class="opacity-50">·</span>
            <span>最近登录：{{ formatDateTime(auth.user?.lastLoginAt) }}</span>
          </div>
        </div>

        <div class="flex flex-wrap items-center gap-2">
          <LumeButton
            v-if="can('iam:user:list')"
            variant="primary"
            size="sm"
            @click="router.push('/iam/users')"
          >
            成员管理
            <ArrowUpRight class="h-3.5 w-3.5" />
          </LumeButton>
          <LumeButton
            v-if="can('platform:notice:list')"
            variant="secondary"
            size="sm"
            @click="router.push('/platform/notices')"
          >
            发布公告
          </LumeButton>
          <LumeButton
            v-if="can('platform:audit:list')"
            variant="secondary"
            size="sm"
            @click="router.push('/audit/operations')"
          >
            审计动态
          </LumeButton>
        </div>
      </div>
    </GlassCard>

    <!-- Overview error fallback -->
    <GlassCard v-if="canViewDashboard && isError" class="p-6">
      <div class="flex flex-wrap items-center justify-between gap-4">
        <div class="flex items-center gap-3">
          <div
            class="flex h-10 w-10 items-center justify-center rounded-2xl bg-amber-500/12 text-amber-600 dark:text-amber-400"
          >
            <AlertTriangle class="h-5 w-5" />
          </div>
          <div>
            <div class="text-sm font-semibold text-[var(--lume-text)]">工作台概览数据加载失败</div>
            <div class="text-xs text-[var(--lume-text-muted)]">
              {{ overviewError instanceof Error ? overviewError.message : "请稍后重试" }}
            </div>
          </div>
        </div>
        <LumeButton variant="secondary" size="sm" @click="refetch()">
          <RefreshCw class="h-3.5 w-3.5" />
          重试
        </LumeButton>
      </div>
    </GlassCard>

    <!-- Middle KPI metrics grid -->
    <template v-else-if="canViewDashboard">
      <div class="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <GlassCard
          v-for="item in metrics"
          :key="item.label"
          :class="
            can(item.permission)
              ? 'group cursor-pointer transition-transform duration-150 hover:-translate-y-0.5'
              : 'group transition-transform duration-150'
          "
          @click="can(item.permission) && router.push(item.to)"
        >
          <div class="flex items-start justify-between">
            <div>
              <div class="text-xs font-medium text-[var(--lume-text-muted)]">{{ item.label }}</div>
              <div class="mt-2 text-3xl font-semibold tracking-tight text-[var(--lume-text)]">
                <span
                  v-if="isLoading"
                  class="inline-block h-8 w-14 animate-pulse rounded-lg bg-[var(--lume-border)]"
                />
                <span v-else>{{ item.value }}</span>
              </div>
            </div>
            <div
              class="flex h-10 w-10 items-center justify-center rounded-2xl bg-[var(--lume-accent-soft)] text-[var(--lume-accent)] transition-transform group-hover:scale-105"
            >
              <component :is="item.icon" class="h-5 w-5" />
            </div>
          </div>
        </GlassCard>
      </div>

      <!-- Bottom two columns: Announcements + Recent Audit Stream -->
      <div class="grid gap-5 lg:grid-cols-2">
        <GlassCard>
          <div class="mb-4 flex items-center justify-between">
            <h2 class="text-base font-semibold text-[var(--lume-text)]">最新平台公告</h2>
            <RouterLink
              v-if="can('platform:notice:list')"
              to="/platform/notices"
              class="text-xs font-medium text-[var(--lume-accent)] hover:underline"
            >
              查看全部
            </RouterLink>
          </div>

          <div v-if="isLoading" class="space-y-3">
            <div
              v-for="i in 3"
              :key="i"
              class="h-14 animate-pulse rounded-xl bg-[var(--lume-border)]"
            />
          </div>
          <div
            v-else-if="!overview?.recentNotices?.length"
            class="py-10 text-center text-sm text-[var(--lume-text-muted)]"
          >
            暂无已发布公告
          </div>
          <div v-else class="space-y-2.5">
            <button
              v-for="notice in overview.recentNotices"
              :key="String(notice.id)"
              type="button"
              class="flex w-full cursor-pointer items-start justify-between gap-3 rounded-xl border border-transparent p-3 text-left transition-colors hover:border-[var(--lume-border)] hover:bg-[var(--lume-surface-subtle)]"
              @click="selectedNotice = notice"
            >
              <div class="min-w-0 flex-1">
                <div class="flex items-center gap-2">
                  <Pin
                    v-if="notice.pinned"
                    class="h-3.5 w-3.5 shrink-0 text-[var(--lume-accent)]"
                  />
                  <span class="truncate text-sm font-medium text-[var(--lume-text)]">{{
                    notice.title
                  }}</span>
                </div>
                <p class="mt-1 line-clamp-1 text-xs text-[var(--lume-text-muted)]">
                  {{ notice.content }}
                </p>
              </div>
              <div class="flex shrink-0 flex-col items-end gap-1">
                <StatusBadge :tone="noticeCategoryLabel(notice.category).tone" :dot="false">
                  {{ noticeCategoryLabel(notice.category).text }}
                </StatusBadge>
                <span class="text-[11px] text-[var(--lume-text-subtle)]">
                  {{ formatRelativeTime(notice.publishedAt || notice.createdAt) }}
                </span>
              </div>
            </button>
          </div>
        </GlassCard>

        <GlassCard>
          <div class="mb-4 flex items-center justify-between">
            <h2 class="text-base font-semibold text-[var(--lume-text)]">最近操作动态</h2>
            <RouterLink
              v-if="can('platform:audit:list')"
              to="/audit/operations"
              class="text-xs font-medium text-[var(--lume-accent)] hover:underline"
            >
              审计中心
            </RouterLink>
          </div>

          <div v-if="isLoading" class="space-y-3">
            <div
              v-for="i in 4"
              :key="i"
              class="h-11 animate-pulse rounded-xl bg-[var(--lume-border)]"
            />
          </div>
          <div
            v-else-if="!overview?.recentAudits?.length"
            class="py-10 text-center text-sm text-[var(--lume-text-muted)]"
          >
            暂无最近操作记录
          </div>
          <div v-else class="divide-y divide-[var(--lume-border)]">
            <div
              v-for="item in overview.recentAudits"
              :key="String(item.id)"
              class="flex items-center justify-between gap-3 py-2.5 first:pt-0 last:pb-0"
            >
              <div class="min-w-0 flex-1">
                <div class="flex items-center gap-2 text-sm">
                  <span class="font-medium text-[var(--lume-text)]">{{
                    item.operatorName || "system"
                  }}</span>
                  <span class="truncate text-xs text-[var(--lume-text-muted)]">
                    {{ item.module }} · {{ item.action }}
                  </span>
                </div>
                <div class="mt-0.5 truncate text-[11px] text-[var(--lume-text-subtle)]">
                  {{ item.httpMethod }} {{ item.requestUri }} · {{ item.durationMs }}ms
                </div>
              </div>
              <div class="flex shrink-0 items-center gap-2">
                <StatusBadge :tone="item.success ? 'success' : 'danger'">
                  {{ item.success ? "成功" : "失败" }}
                </StatusBadge>
                <span class="text-[11px] text-[var(--lume-text-subtle)]">
                  {{ formatRelativeTime(item.occurredAt) }}
                </span>
              </div>
            </div>
          </div>
        </GlassCard>
      </div>
    </template>

    <FormSheet
      :open="Boolean(selectedNotice)"
      :title="selectedNotice?.title ?? ''"
      :description="
        selectedNotice
          ? `发布时间：${formatDateTime(selectedNotice.publishedAt || selectedNotice.createdAt)}`
          : ''
      "
      width-class="max-w-lg"
      @update:open="!$event && (selectedNotice = null)"
    >
      <div v-if="selectedNotice" class="space-y-4">
        <div class="flex items-center gap-2">
          <StatusBadge :tone="noticeCategoryLabel(selectedNotice.category).tone">
            {{ noticeCategoryLabel(selectedNotice.category).text }}
          </StatusBadge>
          <StatusBadge v-if="selectedNotice.pinned" tone="warning" :dot="false">置顶</StatusBadge>
        </div>
        <div class="whitespace-pre-wrap text-sm leading-relaxed text-[var(--lume-text)]">
          {{ selectedNotice.content }}
        </div>
      </div>
    </FormSheet>
  </div>
</template>
