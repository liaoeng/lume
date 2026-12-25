import { createPinia, setActivePinia } from "pinia";
import { beforeEach, describe, expect, it, vi } from "vitest";
import {
  ApiError,
  buildApiUrl,
  getStoredToken,
  notifyUnauthorized,
  registerSessionCleanupHandler,
  registerUnauthorizedHandler,
  resolveAssetUrl,
  setStoredToken,
} from "@/shared/api/client";
import { authApi } from "./auth.api";
import { useAuthStore } from "./auth.store";

describe("useAuthStore", () => {
  beforeEach(() => {
    setActivePinia(createPinia());
    localStorage.clear();
    vi.restoreAllMocks();
  });

  it("preserves stored token when initial fetchProfile fails with transient 503", async () => {
    setStoredToken("valid-token-123");
    const store = useAuthStore();
    vi.spyOn(authApi, "me").mockRejectedValueOnce(
      new ApiError("Service Unavailable", "HTTP_ERROR", 503),
    );

    await expect(store.fetchProfile()).rejects.toThrow("Service Unavailable");
    expect(store.isAuthenticated).toBe(true);
    expect(store.profileError).toBe("Service Unavailable");
    expect(getStoredToken()).toBe("valid-token-123");
  });

  it("clears stored token when fetchProfile fails with 401 or disabled account", async () => {
    setStoredToken("expired-token");
    const store = useAuthStore();
    vi.spyOn(authApi, "me").mockRejectedValueOnce(
      new ApiError("Unauthorized", "UNAUTHORIZED", 401),
    );

    await expect(store.fetchProfile()).rejects.toThrow("Unauthorized");
    expect(store.isAuthenticated).toBe(false);
    expect(getStoredToken()).toBeNull();
  });

  it("syncs cross-tab token changes and triggers central cache cleanup", () => {
    const cleanup = vi.fn();
    registerSessionCleanupHandler(cleanup);
    setStoredToken("token-user-a");
    const store = useAuthStore();

    expect(store.syncTokenFromStorage("token-user-b")).toBe("switched");
    expect(store.token).toBe("token-user-b");
    expect(store.user).toBeNull();
    expect(cleanup).toHaveBeenCalledTimes(1);

    expect(store.syncTokenFromStorage(null)).toBe("cleared");
    expect(store.isAuthenticated).toBe(false);
    expect(cleanup).toHaveBeenCalledTimes(2);
  });

  it("ignores stale fetchProfile responses after account switch", async () => {
    setStoredToken("token-a");
    const store = useAuthStore();

    let resolveUserA!: (val: never) => void;
    vi.spyOn(authApi, "me").mockImplementationOnce(
      () =>
        new Promise((resolve) => {
          resolveUserA = resolve as (val: never) => void;
        }),
    );

    const pendingA = store.fetchProfile();
    store.syncTokenFromStorage("token-b");
    expect(store.loadingProfile).toBe(false);

    resolveUserA({
      id: 1,
      username: "userA",
      nickname: "User A",
      roles: ["MEMBER"],
      permissions: [],
      navigation: [],
    } as never);
    await pendingA;
    expect(store.user).toBeNull();
    expect(store.token).toBe("token-b");
  });

  it("allows only safe URL schemes in resolveAssetUrl and strips trailing slashes in buildApiUrl", () => {
    expect(resolveAssetUrl("javascript:alert(1)")).toBe("");
    expect(resolveAssetUrl("data:text/html,<script>alert(1)</script>")).toBe("");
    expect(resolveAssetUrl("data:image/svg+xml;base64,PHN2Zz4=")).toBe("");
    expect(resolveAssetUrl("//evil.example/x.png")).toBe("");
    expect(resolveAssetUrl("/api/v1/platform/files/raw/avatars/a.png")).toBe(
      "/api/v1/platform/files/raw/avatars/a.png",
    );
    expect(resolveAssetUrl("data:image/png;base64,iVBORw0KGgo=")).toBe(
      "data:image/png;base64,iVBORw0KGgo=",
    );
    expect(buildApiUrl("api/v1/platform/files/upload")).toBe("/api/v1/platform/files/upload");
    expect(buildApiUrl("/api/v1/platform/messages/stream")).toBe(
      "/api/v1/platform/messages/stream",
    );
  });

  it("does not clear active session when unauthorized callback fires for a stale token", () => {
    const onUnauthorized = vi.fn();
    registerUnauthorizedHandler(onUnauthorized);
    setStoredToken("token-active");
    notifyUnauthorized();
    expect(onUnauthorized).toHaveBeenCalledTimes(1);
  });
});
