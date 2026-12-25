import { defineStore } from "pinia";
import { computed, ref } from "vue";
import {
  ApiError,
  getStoredToken,
  notifySessionCleanup,
  notifyUnauthorized,
  setStoredToken,
} from "@/shared/api/client";
import type { LoginPayload, MenuNode, UserProfile } from "@/shared/api/types";
import { authApi } from "./auth.api";

export const useAuthStore = defineStore("auth", () => {
  const token = ref<string | null>(getStoredToken());
  const user = ref<UserProfile | null>(null);
  const loadingProfile = ref(false);
  const profileError = ref<string | null>(null);
  let profileRequestSeq = 0;

  const isAuthenticated = computed(() => Boolean(token.value));
  const navigation = computed<MenuNode[]>(() => user.value?.navigation ?? []);
  const permissions = computed<Set<string>>(() => new Set(user.value?.permissions ?? []));
  const isSuperAdmin = computed(
    () =>
      Boolean(user.value?.roles.includes("SUPER_ADMIN")) ||
      permissions.value.has("*:*:*") ||
      permissions.value.has("*"),
  );

  function hasPermission(permission?: string | null): boolean {
    if (!permission) {
      return true;
    }
    if (isSuperAdmin.value) {
      return true;
    }
    return permissions.value.has(permission);
  }

  async function login(payload: LoginPayload) {
    const result = await authApi.login(payload);
    profileRequestSeq += 1;
    notifySessionCleanup();
    user.value = null;
    profileError.value = null;
    token.value = result.accessToken;
    setStoredToken(result.accessToken);
    await fetchProfile();
  }

  async function fetchProfile(): Promise<UserProfile | null> {
    const requestToken = token.value;
    if (!requestToken) {
      return null;
    }
    const requestSeq = ++profileRequestSeq;
    const hadLoadedUser = Boolean(user.value);
    loadingProfile.value = true;
    profileError.value = null;
    try {
      const profile = await authApi.me();
      if (requestSeq !== profileRequestSeq || token.value !== requestToken) {
        return user.value;
      }
      user.value = profile;
      profileError.value = null;
      return profile;
    } catch (error) {
      if (requestSeq !== profileRequestSeq || token.value !== requestToken) {
        return null;
      }
      const isSessionInvalid =
        error instanceof ApiError &&
        (error.status === 401 ||
          error.code === "IAM_ACCOUNT_DISABLED" ||
          error.code === "IAM_USER_NOT_FOUND");
      if (isSessionInvalid) {
        if (hadLoadedUser) {
          notifyUnauthorized();
        } else {
          clearSession();
        }
      } else {
        profileError.value =
          error instanceof Error ? error.message : "加载用户信息失败，请稍后重试";
      }
      throw error;
    } finally {
      if (requestSeq === profileRequestSeq) {
        loadingProfile.value = false;
      }
    }
  }

  async function logout() {
    try {
      if (token.value) {
        await authApi.logout();
      }
    } catch {
      // Clear local session even if server token already expired
    } finally {
      clearSession();
    }
  }

  function clearSession() {
    profileRequestSeq += 1;
    token.value = null;
    user.value = null;
    loadingProfile.value = false;
    profileError.value = null;
    setStoredToken(null);
    notifySessionCleanup();
  }

  function syncTokenFromStorage(nextToken: string | null) {
    if (!nextToken) {
      clearSession();
      return "cleared" as const;
    }
    if (nextToken === token.value) {
      return "unchanged" as const;
    }
    profileRequestSeq += 1;
    token.value = nextToken;
    user.value = null;
    loadingProfile.value = false;
    profileError.value = null;
    notifySessionCleanup();
    return "switched" as const;
  }

  return {
    token,
    user,
    loadingProfile,
    profileError,
    isAuthenticated,
    navigation,
    permissions,
    isSuperAdmin,
    hasPermission,
    login,
    fetchProfile,
    logout,
    clearSession,
    syncTokenFromStorage,
  };
});
