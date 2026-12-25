/**
 * OpenAPI 3.1 typed contract for Lume Server (P0 + P1).
 * Run `pnpm api:gen` against a live lume-server instance to regenerate from /v3/api-docs.
 */
import type {
  ApiEnvelope,
  AuditLogItem,
  AuthConfig,
  CaptchaData,
  ConfigItem,
  CsvImportResult,
  DashboardOverview,
  DeptNode,
  DictItem,
  DictTypeItem,
  EntityId,
  FileRecordItem,
  LoginLogItem,
  LoginPayload,
  LoginResult,
  MenuNode,
  MessageItem,
  NoticeItem,
  OnlineSessionItem,
  PageResult,
  PresignedUrlResult,
  RegisterPayload,
  RoleItem,
  RoleMemberItem,
  RuntimeOverview,
  UserItem,
  UserProfile,
} from "./types";

export interface paths {
  "/api/v1/auth/config": {
    get: {
      responses: { 200: { content: { "application/json": ApiEnvelope<AuthConfig> } } };
    };
  };
  "/api/v1/auth/captcha": {
    get: {
      responses: { 200: { content: { "application/json": ApiEnvelope<CaptchaData> } } };
    };
  };
  "/api/v1/auth/login": {
    post: {
      requestBody: { content: { "application/json": LoginPayload } };
      responses: { 200: { content: { "application/json": ApiEnvelope<LoginResult> } } };
    };
  };
  "/api/v1/auth/register": {
    post: {
      requestBody: { content: { "application/json": RegisterPayload } };
      responses: { 201: { content: { "application/json": ApiEnvelope<EntityId> } } };
    };
  };
  "/api/v1/auth/logout": {
    post: {
      responses: { 200: { content: { "application/json": ApiEnvelope<null> } } };
    };
  };
  "/api/v1/auth/me": {
    get: {
      responses: { 200: { content: { "application/json": ApiEnvelope<UserProfile> } } };
    };
  };
  "/api/v1/auth/profile": {
    put: {
      requestBody: {
        content: {
          "application/json": { nickname: string; email?: string; phone?: string; avatar?: string };
        };
      };
      responses: { 200: { content: { "application/json": ApiEnvelope<null> } } };
    };
  };
  "/api/v1/auth/password": {
    put: {
      requestBody: {
        content: { "application/json": { oldPassword: string; newPassword: string } };
      };
      responses: { 200: { content: { "application/json": ApiEnvelope<null> } } };
    };
  };
  "/api/v1/auth/sessions": {
    get: {
      responses: { 200: { content: { "application/json": ApiEnvelope<OnlineSessionItem[]> } } };
    };
  };
  "/api/v1/auth/sessions/{sessionId}": {
    delete: {
      parameters: { path: { sessionId: string } };
      responses: { 200: { content: { "application/json": ApiEnvelope<null> } } };
    };
  };
  "/api/v1/iam/users": {
    get: {
      parameters: {
        query?: {
          page?: number;
          pageSize?: number;
          keyword?: string;
          status?: string;
          deptId?: EntityId;
        };
      };
      responses: { 200: { content: { "application/json": ApiEnvelope<PageResult<UserItem>> } } };
    };
    post: {
      requestBody: {
        content: {
          "application/json": {
            deptId?: EntityId | null;
            username: string;
            password: string;
            nickname: string;
            email?: string;
            phone?: string;
            status?: string;
            roleIds?: EntityId[];
          };
        };
      };
      responses: { 201: { content: { "application/json": ApiEnvelope<EntityId> } } };
    };
  };
  "/api/v1/iam/users/{id}": {
    put: {
      parameters: { path: { id: EntityId } };
      requestBody: {
        content: {
          "application/json": {
            deptId?: EntityId | null;
            nickname: string;
            email?: string;
            phone?: string;
            status?: string;
            roleIds?: EntityId[];
          };
        };
      };
      responses: { 200: { content: { "application/json": ApiEnvelope<null> } } };
    };
    delete: {
      parameters: { path: { id: EntityId } };
      responses: { 200: { content: { "application/json": ApiEnvelope<null> } } };
    };
  };
  "/api/v1/iam/users/{id}/password": {
    put: {
      parameters: { path: { id: EntityId } };
      requestBody: { content: { "application/json": { newPassword: string } } };
      responses: { 200: { content: { "application/json": ApiEnvelope<null> } } };
    };
  };
  "/api/v1/iam/users/{id}/unlock": {
    put: {
      parameters: { path: { id: EntityId } };
      responses: { 200: { content: { "application/json": ApiEnvelope<null> } } };
    };
  };
  "/api/v1/iam/roles": {
    get: {
      parameters: {
        query?: { page?: number; pageSize?: number; keyword?: string; status?: string };
      };
      responses: { 200: { content: { "application/json": ApiEnvelope<PageResult<RoleItem>> } } };
    };
    post: {
      requestBody: {
        content: {
          "application/json": {
            code: string;
            name: string;
            dataScope?: string;
            sortOrder?: number;
            status?: string;
            description?: string;
            menuIds?: EntityId[];
            deptIds?: EntityId[];
          };
        };
      };
      responses: { 201: { content: { "application/json": ApiEnvelope<EntityId> } } };
    };
  };
  "/api/v1/iam/roles/all": {
    get: {
      responses: { 200: { content: { "application/json": ApiEnvelope<RoleItem[]> } } };
    };
  };
  "/api/v1/iam/roles/{id}": {
    put: {
      parameters: { path: { id: EntityId } };
      requestBody: {
        content: {
          "application/json": {
            code: string;
            name: string;
            dataScope?: string;
            sortOrder?: number;
            status?: string;
            description?: string;
            menuIds?: EntityId[];
            deptIds?: EntityId[];
          };
        };
      };
      responses: { 200: { content: { "application/json": ApiEnvelope<null> } } };
    };
    delete: {
      parameters: { path: { id: EntityId } };
      responses: { 200: { content: { "application/json": ApiEnvelope<null> } } };
    };
  };
  "/api/v1/iam/roles/{id}/users": {
    get: {
      parameters: {
        path: { id: EntityId };
        query?: { page?: number; pageSize?: number; keyword?: string };
      };
      responses: {
        200: { content: { "application/json": ApiEnvelope<PageResult<RoleMemberItem>> } };
      };
    };
    post: {
      parameters: { path: { id: EntityId } };
      requestBody: { content: { "application/json": { userIds: EntityId[] } } };
      responses: { 200: { content: { "application/json": ApiEnvelope<null> } } };
    };
    delete: {
      parameters: { path: { id: EntityId } };
      requestBody: { content: { "application/json": { userIds: EntityId[] } } };
      responses: { 200: { content: { "application/json": ApiEnvelope<null> } } };
    };
  };
  "/api/v1/iam/roles/{id}/unassigned-users": {
    get: {
      parameters: {
        path: { id: EntityId };
        query?: { page?: number; pageSize?: number; keyword?: string };
      };
      responses: {
        200: { content: { "application/json": ApiEnvelope<PageResult<RoleMemberItem>> } };
      };
    };
  };
  "/api/v1/iam/menus/tree": {
    get: {
      responses: { 200: { content: { "application/json": ApiEnvelope<MenuNode[]> } } };
    };
  };
  "/api/v1/iam/menus": {
    post: {
      requestBody: {
        content: {
          "application/json": {
            parentId?: EntityId;
            type: string;
            title: string;
            path?: string;
            component?: string;
            permission?: string;
            icon?: string;
            sortOrder?: number;
            visible?: boolean;
            status?: string;
          };
        };
      };
      responses: { 201: { content: { "application/json": ApiEnvelope<EntityId> } } };
    };
  };
  "/api/v1/iam/menus/{id}": {
    put: {
      parameters: { path: { id: EntityId } };
      requestBody: {
        content: {
          "application/json": {
            parentId?: EntityId;
            type: string;
            title: string;
            path?: string;
            component?: string;
            permission?: string;
            icon?: string;
            sortOrder?: number;
            visible?: boolean;
            status?: string;
          };
        };
      };
      responses: { 200: { content: { "application/json": ApiEnvelope<null> } } };
    };
    delete: {
      parameters: { path: { id: EntityId } };
      responses: { 200: { content: { "application/json": ApiEnvelope<null> } } };
    };
  };
  "/api/v1/iam/depts/tree": {
    get: {
      responses: { 200: { content: { "application/json": ApiEnvelope<DeptNode[]> } } };
    };
  };
  "/api/v1/iam/depts": {
    post: {
      requestBody: {
        content: {
          "application/json": {
            parentId?: EntityId;
            name: string;
            sortOrder?: number;
            leader?: string;
            status?: string;
          };
        };
      };
      responses: { 201: { content: { "application/json": ApiEnvelope<EntityId> } } };
    };
  };
  "/api/v1/iam/depts/{id}": {
    put: {
      parameters: { path: { id: EntityId } };
      requestBody: {
        content: {
          "application/json": {
            parentId?: EntityId;
            name: string;
            sortOrder?: number;
            leader?: string;
            status?: string;
          };
        };
      };
      responses: { 200: { content: { "application/json": ApiEnvelope<null> } } };
    };
    delete: {
      parameters: { path: { id: EntityId } };
      responses: { 200: { content: { "application/json": ApiEnvelope<null> } } };
    };
  };
  "/api/v1/iam/login-logs": {
    get: {
      parameters: {
        query?: { page?: number; pageSize?: number; username?: string; success?: boolean };
      };
      responses: {
        200: { content: { "application/json": ApiEnvelope<PageResult<LoginLogItem>> } };
      };
    };
  };
  "/api/v1/iam/online-sessions": {
    get: {
      parameters: { query?: { keyword?: string } };
      responses: { 200: { content: { "application/json": ApiEnvelope<OnlineSessionItem[]> } } };
    };
  };
  "/api/v1/iam/online-sessions/{sessionId}": {
    delete: {
      parameters: { path: { sessionId: string } };
      responses: { 200: { content: { "application/json": ApiEnvelope<null> } } };
    };
  };
  "/api/v1/platform/configs": {
    get: {
      parameters: { query?: { page?: number; pageSize?: number; keyword?: string } };
      responses: { 200: { content: { "application/json": ApiEnvelope<PageResult<ConfigItem>> } } };
    };
    post: {
      requestBody: {
        content: {
          "application/json": {
            configKey: string;
            configValue: string;
            name: string;
            builtIn?: boolean;
            description?: string;
          };
        };
      };
      responses: { 201: { content: { "application/json": ApiEnvelope<EntityId> } } };
    };
  };
  "/api/v1/platform/configs/{id}": {
    put: {
      parameters: { path: { id: EntityId } };
      requestBody: {
        content: {
          "application/json": {
            configKey: string;
            configValue: string;
            name: string;
            description?: string;
          };
        };
      };
      responses: { 200: { content: { "application/json": ApiEnvelope<null> } } };
    };
    delete: {
      parameters: { path: { id: EntityId } };
      responses: { 200: { content: { "application/json": ApiEnvelope<null> } } };
    };
  };
  "/api/v1/platform/dicts/types": {
    get: {
      parameters: {
        query?: { page?: number; pageSize?: number; keyword?: string; status?: string };
      };
      responses: {
        200: { content: { "application/json": ApiEnvelope<PageResult<DictTypeItem>> } };
      };
    };
    post: {
      requestBody: {
        content: {
          "application/json": {
            code: string;
            name: string;
            status?: string;
            description?: string;
          };
        };
      };
      responses: { 201: { content: { "application/json": ApiEnvelope<EntityId> } } };
    };
  };
  "/api/v1/platform/dicts/types/{id}": {
    put: {
      parameters: { path: { id: EntityId } };
      requestBody: {
        content: {
          "application/json": {
            code: string;
            name: string;
            status?: string;
            description?: string;
          };
        };
      };
      responses: { 200: { content: { "application/json": ApiEnvelope<null> } } };
    };
    delete: {
      parameters: { path: { id: EntityId } };
      responses: { 200: { content: { "application/json": ApiEnvelope<null> } } };
    };
  };
  "/api/v1/platform/dicts/{code}/items": {
    get: {
      parameters: { path: { code: string } };
      responses: { 200: { content: { "application/json": ApiEnvelope<DictItem[]> } } };
    };
  };
  "/api/v1/platform/dicts/items": {
    post: {
      requestBody: {
        content: {
          "application/json": {
            dictCode: string;
            label: string;
            value: string;
            tone?: string;
            sortOrder?: number;
            status?: string;
          };
        };
      };
      responses: { 201: { content: { "application/json": ApiEnvelope<EntityId> } } };
    };
  };
  "/api/v1/platform/dicts/items/{id}": {
    put: {
      parameters: { path: { id: EntityId } };
      requestBody: {
        content: {
          "application/json": {
            dictCode: string;
            label: string;
            value: string;
            tone?: string;
            sortOrder?: number;
            status?: string;
          };
        };
      };
      responses: { 200: { content: { "application/json": ApiEnvelope<null> } } };
    };
    delete: {
      parameters: { path: { id: EntityId } };
      responses: { 200: { content: { "application/json": ApiEnvelope<null> } } };
    };
  };
  "/api/v1/platform/notices": {
    get: {
      parameters: {
        query?: {
          page?: number;
          pageSize?: number;
          keyword?: string;
          category?: string;
          status?: string;
        };
      };
      responses: { 200: { content: { "application/json": ApiEnvelope<PageResult<NoticeItem>> } } };
    };
    post: {
      requestBody: {
        content: {
          "application/json": {
            title: string;
            category?: string;
            content: string;
            pinned?: boolean;
            status?: string;
          };
        };
      };
      responses: { 201: { content: { "application/json": ApiEnvelope<EntityId> } } };
    };
  };
  "/api/v1/platform/notices/published": {
    get: {
      parameters: { query?: { page?: number; pageSize?: number } };
      responses: { 200: { content: { "application/json": ApiEnvelope<PageResult<NoticeItem>> } } };
    };
  };
  "/api/v1/platform/notices/{id}": {
    put: {
      parameters: { path: { id: EntityId } };
      requestBody: {
        content: {
          "application/json": {
            title: string;
            category?: string;
            content: string;
            pinned?: boolean;
            status?: string;
          };
        };
      };
      responses: { 200: { content: { "application/json": ApiEnvelope<null> } } };
    };
    delete: {
      parameters: { path: { id: EntityId } };
      responses: { 200: { content: { "application/json": ApiEnvelope<null> } } };
    };
  };
  "/api/v1/platform/messages": {
    get: {
      parameters: { query?: { page?: number; pageSize?: number; read?: boolean } };
      responses: {
        200: { content: { "application/json": ApiEnvelope<PageResult<MessageItem>> } };
      };
    };
  };
  "/api/v1/platform/messages/unread-count": {
    get: {
      responses: { 200: { content: { "application/json": ApiEnvelope<{ count: number }> } } };
    };
  };
  "/api/v1/platform/messages/{id}/read": {
    put: {
      parameters: { path: { id: EntityId } };
      responses: { 200: { content: { "application/json": ApiEnvelope<null> } } };
    };
  };
  "/api/v1/platform/messages/read-all": {
    put: {
      responses: { 200: { content: { "application/json": ApiEnvelope<null> } } };
    };
  };
  "/api/v1/platform/files": {
    get: {
      parameters: { query?: { page?: number; pageSize?: number; keyword?: string } };
      responses: {
        200: { content: { "application/json": ApiEnvelope<PageResult<FileRecordItem>> } };
      };
    };
  };
  "/api/v1/platform/files/upload": {
    post: {
      requestBody: { content: { "multipart/form-data": { file: string } } };
      responses: { 201: { content: { "application/json": ApiEnvelope<FileRecordItem> } } };
    };
  };
  "/api/v1/platform/files/avatar": {
    post: {
      requestBody: { content: { "multipart/form-data": { file: string } } };
      responses: { 201: { content: { "application/json": ApiEnvelope<FileRecordItem> } } };
    };
  };
  "/api/v1/platform/files/{id}/presigned-url": {
    get: {
      parameters: { path: { id: EntityId } };
      responses: { 200: { content: { "application/json": ApiEnvelope<PresignedUrlResult> } } };
    };
  };
  "/api/v1/platform/files/{id}/download": {
    get: {
      parameters: { path: { id: EntityId } };
      responses: { 200: { content: { "application/octet-stream": string } } };
    };
  };
  "/api/v1/platform/files/raw/{storageKey}": {
    get: {
      parameters: {
        path: { storageKey: string };
        query?: { expires?: number; sig?: string };
      };
      responses: { 200: { content: { "application/octet-stream": string } } };
    };
  };
  "/api/v1/platform/files/{id}": {
    delete: {
      parameters: { path: { id: EntityId } };
      responses: { 200: { content: { "application/json": ApiEnvelope<null> } } };
    };
  };
  "/api/v1/platform/configs/by-key/{key}": {
    get: {
      parameters: { path: { key: string } };
      responses: { 200: { content: { "application/json": ApiEnvelope<ConfigItem> } } };
    };
  };
  "/api/v1/platform/messages/stream": {
    get: {
      responses: { 200: { content: { "text/event-stream": string } } };
    };
  };
  "/api/v1/platform/audit-logs/export": {
    get: {
      parameters: {
        query?: { module?: string; operatorName?: string; success?: boolean };
      };
      responses: { 200: { content: { "text/csv": string } } };
    };
  };
  "/api/v1/iam/users/export": {
    get: {
      parameters: {
        query?: { keyword?: string; status?: string; deptId?: EntityId };
      };
      responses: { 200: { content: { "text/csv": string } } };
    };
  };
  "/api/v1/iam/users/import-template": {
    get: {
      responses: { 200: { content: { "text/csv": string } } };
    };
  };
  "/api/v1/iam/users/import": {
    post: {
      parameters: { query?: { updateExisting?: boolean } };
      requestBody: { content: { "multipart/form-data": { file: string } } };
      responses: { 200: { content: { "application/json": ApiEnvelope<CsvImportResult> } } };
    };
  };
  "/api/v1/iam/login-logs/export": {
    get: {
      parameters: { query?: { username?: string; success?: boolean } };
      responses: { 200: { content: { "text/csv": string } } };
    };
  };
  "/api/v1/platform/audit-logs": {
    get: {
      parameters: {
        query?: {
          page?: number;
          pageSize?: number;
          module?: string;
          operatorName?: string;
          success?: boolean;
        };
      };
      responses: {
        200: { content: { "application/json": ApiEnvelope<PageResult<AuditLogItem>> } };
      };
    };
  };
  "/api/v1/platform/dashboard/overview": {
    get: {
      responses: { 200: { content: { "application/json": ApiEnvelope<DashboardOverview> } } };
    };
  };
  "/api/v1/platform/monitor/overview": {
    get: {
      responses: { 200: { content: { "application/json": ApiEnvelope<RuntimeOverview> } } };
    };
  };
}
