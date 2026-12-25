import { apiClient, unwrapResponse } from "@/shared/api/client";
import type {
  AuthConfig,
  CaptchaData,
  LoginPayload,
  LoginResult,
  OnlineSessionItem,
  RegisterPayload,
  UserProfile,
} from "@/shared/api/types";

export const authApi = {
  async config(): Promise<AuthConfig> {
    return unwrapResponse(await apiClient.GET("/api/v1/auth/config"));
  },
  async captcha(): Promise<CaptchaData> {
    return unwrapResponse(await apiClient.GET("/api/v1/auth/captcha"));
  },
  async login(payload: LoginPayload): Promise<LoginResult> {
    return unwrapResponse(await apiClient.POST("/api/v1/auth/login", { body: payload }));
  },
  async register(payload: RegisterPayload) {
    return unwrapResponse(await apiClient.POST("/api/v1/auth/register", { body: payload }));
  },
  async logout(): Promise<void> {
    unwrapResponse(await apiClient.POST("/api/v1/auth/logout"));
  },
  async me(): Promise<UserProfile> {
    return unwrapResponse(await apiClient.GET("/api/v1/auth/me"));
  },
  async updateProfile(body: {
    nickname: string;
    email?: string;
    phone?: string;
    avatar?: string;
  }): Promise<void> {
    unwrapResponse(await apiClient.PUT("/api/v1/auth/profile", { body }));
  },
  async changePassword(body: { oldPassword: string; newPassword: string }): Promise<void> {
    unwrapResponse(await apiClient.PUT("/api/v1/auth/password", { body }));
  },
  async mySessions(): Promise<OnlineSessionItem[]> {
    return unwrapResponse(await apiClient.GET("/api/v1/auth/sessions"));
  },
  async kickoutMySession(sessionId: string): Promise<void> {
    unwrapResponse(
      await apiClient.DELETE("/api/v1/auth/sessions/{sessionId}", {
        params: { path: { sessionId } },
      }),
    );
  },
};
