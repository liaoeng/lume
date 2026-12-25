<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from "@tanstack/vue-query";
import { KeyRound, LogOut, MonitorSmartphone, Save, Upload } from "lucide-vue-next";
import { reactive, ref, watchEffect } from "vue";
import { z } from "zod";
import { authApi } from "@/features/auth/auth.api";
import { useAuthStore } from "@/features/auth/auth.store";
import { resolveAssetUrl, uploadMultipart } from "@/shared/api/client";
import type { FileRecordItem } from "@/shared/api/types";
import { useToast } from "@/shared/composables/useToast";
import GlassCard from "@/shared/ui/GlassCard.vue";
import LumeButton from "@/shared/ui/LumeButton.vue";
import PageHeader from "@/shared/ui/PageHeader.vue";
import StatusBadge from "@/shared/ui/StatusBadge.vue";
import { formatDateTime } from "@/shared/utils/format";

const auth = useAuthStore();
const toast = useToast();
const queryClient = useQueryClient();

const profileForm = reactive({ nickname: "", email: "", phone: "", avatar: "" });
const pwdForm = reactive({ oldPassword: "", newPassword: "", confirmPassword: "" });
const uploadingAvatar = ref(false);

watchEffect(() => {
  if (auth.user) {
    profileForm.nickname = auth.user.nickname ?? "";
    profileForm.email = auth.user.email ?? "";
    profileForm.phone = auth.user.phone ?? "";
    profileForm.avatar = auth.user.avatar ?? "";
  }
});

const { data: mySessions, isLoading: loadingSessions } = useQuery({
  queryKey: ["auth", "sessions"],
  queryFn: authApi.mySessions,
});

const profileSchema = z.object({
  nickname: z.string().trim().min(1, "昵称不能为空").max(64),
  email: z.string().trim().email("邮箱格式不正确").or(z.literal("")),
  phone: z.string().trim().max(32),
  avatar: z.string().trim().max(512),
});

const pwdSchema = z
  .object({
    oldPassword: z.string().min(1, "请输入原密码"),
    newPassword: z.string().min(8, "新密码至少 8 位").max(64),
    confirmPassword: z.string().min(1, "请再次输入新密码"),
  })
  .refine((v) => v.newPassword === v.confirmPassword, { message: "两次输入的新密码不一致" });

const updateProfileMutation = useMutation({
  mutationFn: (data: z.infer<typeof profileSchema>) =>
    authApi.updateProfile({
      nickname: data.nickname,
      email: data.email || undefined,
      phone: data.phone || undefined,
      avatar: data.avatar || undefined,
    }),
  onSuccess: async () => {
    await auth.fetchProfile();
    toast.success("个人资料已更新");
  },
  onError: (err: Error) => toast.error("保存失败", err.message),
});

const changePwdMutation = useMutation({
  mutationFn: () =>
    authApi.changePassword({
      oldPassword: pwdForm.oldPassword,
      newPassword: pwdForm.newPassword,
    }),
  onSuccess: () => {
    pwdForm.oldPassword = "";
    pwdForm.newPassword = "";
    pwdForm.confirmPassword = "";
    toast.success("密码修改成功");
    void queryClient.invalidateQueries({ queryKey: ["auth", "sessions"] });
    void queryClient.invalidateQueries({ queryKey: ["iam", "online-sessions"] });
  },
  onError: (err: Error) => toast.error("密码修改失败", err.message),
});

const kickSessionMutation = useMutation({
  mutationFn: (sessionId: string) => authApi.kickoutMySession(sessionId),
  onSuccess: () => {
    toast.success("已将该设备踢下线");
    void queryClient.invalidateQueries({ queryKey: ["auth", "sessions"] });
  },
  onError: (err: Error) => toast.error("操作失败", err.message),
});

function submitProfile() {
  const parsed = profileSchema.safeParse(profileForm);
  if (!parsed.success) {
    toast.error(parsed.error.issues[0]?.message ?? "请检查资料格式");
    return;
  }
  updateProfileMutation.mutate(parsed.data);
}

function submitPassword() {
  const parsed = pwdSchema.safeParse(pwdForm);
  if (!parsed.success) {
    toast.error(parsed.error.issues[0]?.message ?? "请检查密码输入");
    return;
  }
  changePwdMutation.mutate();
}

async function onAvatarSelect(event: Event) {
  const input = event.target as HTMLInputElement;
  const file = input.files?.[0];
  if (!file) return;
  uploadingAvatar.value = true;
  try {
    const data = new FormData();
    data.append("file", file);
    const uploaded = await uploadMultipart<FileRecordItem>("/api/v1/platform/files/avatar", data);
    profileForm.avatar = uploaded.url;
    toast.success("头像上传成功，请点击保存资料");
  } catch (err) {
    toast.error("头像上传失败", err instanceof Error ? err.message : undefined);
  } finally {
    uploadingAvatar.value = false;
    input.value = "";
  }
}
</script>

<template>
  <div class="mx-auto max-w-4xl space-y-5">
    <PageHeader title="个人资料与安全" description="维护账号基本信息、登录密码以及活跃在线设备" />

    <div class="grid gap-5 md:grid-cols-2">
      <GlassCard>
        <div class="mb-5 flex items-center gap-4">
          <div
            class="flex h-16 w-16 shrink-0 items-center justify-center overflow-hidden rounded-2xl bg-[var(--lume-accent-soft)] text-xl font-semibold text-[var(--lume-accent)]"
          >
            <img
              v-if="profileForm.avatar"
              :src="resolveAssetUrl(profileForm.avatar)"
              alt="avatar"
              class="h-full w-full object-cover"
            />
            <span v-else>{{ (auth.user?.nickname || "L").slice(0, 1).toUpperCase() }}</span>
          </div>
          <div class="min-w-0 flex-1">
            <div class="truncate text-base font-semibold text-[var(--lume-text)]">
              {{ auth.user?.nickname }}
            </div>
            <div class="mt-0.5 text-xs text-[var(--lume-text-muted)]">
              @{{ auth.user?.username }} · 上次登录 {{ formatDateTime(auth.user?.lastLoginAt) }}
            </div>
            <div class="mt-2 flex flex-wrap items-center gap-1.5">
              <StatusBadge
                v-for="role in auth.user?.roles ?? []"
                :key="role"
                tone="primary"
                :dot="false"
              >
                {{ role }}
              </StatusBadge>
              <label
                class="inline-flex cursor-pointer items-center gap-1 rounded-full border border-[var(--lume-border-strong)] px-2.5 py-0.5 text-xs text-[var(--lume-text-muted)] hover:text-[var(--lume-text)]"
              >
                <Upload class="h-3 w-3" />
                {{ uploadingAvatar ? "上传中..." : "更换头像" }}
                <input
                  type="file"
                  accept="image/jpeg,image/png,image/webp,image/gif,image/avif"
                  class="hidden"
                  :disabled="uploadingAvatar"
                  @change="onAvatarSelect"
                />
              </label>
            </div>
          </div>
        </div>

        <form class="space-y-3.5" @submit.prevent="submitProfile">
          <div>
            <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]">昵称</label>
            <input v-model="profileForm.nickname" type="text" class="lume-input" />
          </div>
          <div>
            <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]">邮箱</label>
            <input
              v-model="profileForm.email"
              type="email"
              placeholder="name@company.com"
              class="lume-input"
            />
          </div>
          <div>
            <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]"
              >手机号</label
            >
            <input v-model="profileForm.phone" type="text" placeholder="选填" class="lume-input" />
          </div>
          <LumeButton
            type="submit"
            variant="primary"
            :loading="updateProfileMutation.isPending.value"
          >
            <Save class="h-4 w-4" />
            保存资料
          </LumeButton>
        </form>
      </GlassCard>

      <GlassCard>
        <div class="mb-4 flex items-center gap-2">
          <KeyRound class="h-4 w-4 text-[var(--lume-accent)]" />
          <h2 class="text-base font-semibold text-[var(--lume-text)]">修改登录密码</h2>
        </div>

        <form class="space-y-3.5" @submit.prevent="submitPassword">
          <div>
            <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]"
              >原密码</label
            >
            <input
              v-model="pwdForm.oldPassword"
              type="password"
              autocomplete="current-password"
              class="lume-input"
            />
          </div>
          <div>
            <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]"
              >新密码（8~64 位）</label
            >
            <input
              v-model="pwdForm.newPassword"
              type="password"
              autocomplete="new-password"
              class="lume-input"
            />
          </div>
          <div>
            <label class="mb-1 block text-xs font-medium text-[var(--lume-text-muted)]"
              >确认新密码</label
            >
            <input
              v-model="pwdForm.confirmPassword"
              type="password"
              autocomplete="new-password"
              class="lume-input"
            />
          </div>
          <LumeButton type="submit" variant="primary" :loading="changePwdMutation.isPending.value">
            更新密码
          </LumeButton>
        </form>
      </GlassCard>
    </div>

    <!-- Self-service active devices -->
    <GlassCard>
      <div class="mb-4 flex items-center gap-2">
        <MonitorSmartphone class="h-4 w-4 text-[var(--lume-accent)]" />
        <h2 class="text-base font-semibold text-[var(--lume-text)]">我的在线设备</h2>
      </div>
      <div v-if="loadingSessions" class="py-6 text-center text-xs text-[var(--lume-text-muted)]">
        加载中...
      </div>
      <div
        v-else-if="!mySessions?.length"
        class="py-6 text-center text-xs text-[var(--lume-text-muted)]"
      >
        暂无活跃会话
      </div>
      <div v-else class="divide-y divide-[var(--lume-border)]">
        <div
          v-for="session in mySessions"
          :key="session.sessionId"
          class="flex flex-wrap items-center justify-between gap-3 py-3 first:pt-0 last:pb-0"
        >
          <div class="min-w-0 flex-1">
            <div class="flex items-center gap-2 text-sm">
              <code class="text-xs font-medium text-[var(--lume-text)]">{{
                session.clientIp || "未知 IP"
              }}</code>
              <StatusBadge v-if="session.current" tone="primary" :dot="false">当前设备</StatusBadge>
              <span class="text-xs text-[var(--lume-text-subtle)]"
                >登录于 {{ formatDateTime(session.loginAt) }}</span
              >
            </div>
            <p class="mt-0.5 truncate text-xs text-[var(--lume-text-muted)]">
              {{ session.userAgent || "—" }}
            </p>
          </div>
          <LumeButton
            v-if="!session.current"
            variant="danger"
            size="sm"
            :loading="
              kickSessionMutation.isPending.value &&
              kickSessionMutation.variables.value === session.sessionId
            "
            @click="kickSessionMutation.mutate(session.sessionId)"
          >
            <LogOut class="h-3.5 w-3.5" />
            下线
          </LumeButton>
        </div>
      </div>
    </GlassCard>
  </div>
</template>
