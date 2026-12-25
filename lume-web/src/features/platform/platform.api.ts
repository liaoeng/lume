import { apiClient, downloadBlob, unwrapResponse, uploadMultipart } from "@/shared/api/client";
import type {
  EntityId,
  FileRecordItem,
  PresignedUrlResult,
  RuntimeOverview,
} from "@/shared/api/types";

export const platformApi = {
  // Notices
  async listNotices(query: {
    page?: number;
    pageSize?: number;
    keyword?: string;
    category?: string;
    status?: string;
  }) {
    return unwrapResponse(await apiClient.GET("/api/v1/platform/notices", { params: { query } }));
  },
  async createNotice(body: {
    title: string;
    category?: string;
    content: string;
    pinned?: boolean;
    status?: string;
  }) {
    return unwrapResponse(await apiClient.POST("/api/v1/platform/notices", { body }));
  },
  async updateNotice(
    id: EntityId,
    body: {
      title: string;
      category?: string;
      content: string;
      pinned?: boolean;
      status?: string;
    },
  ) {
    unwrapResponse(
      await apiClient.PUT("/api/v1/platform/notices/{id}", { params: { path: { id } }, body }),
    );
  },
  async deleteNotice(id: EntityId) {
    unwrapResponse(
      await apiClient.DELETE("/api/v1/platform/notices/{id}", { params: { path: { id } } }),
    );
  },

  // Configs
  async listConfigs(query: { page?: number; pageSize?: number; keyword?: string }) {
    return unwrapResponse(await apiClient.GET("/api/v1/platform/configs", { params: { query } }));
  },
  async createConfig(body: {
    configKey: string;
    configValue: string;
    name: string;
    builtIn?: boolean;
    description?: string;
  }) {
    return unwrapResponse(await apiClient.POST("/api/v1/platform/configs", { body }));
  },
  async updateConfig(
    id: EntityId,
    body: {
      configKey: string;
      configValue: string;
      name: string;
      description?: string;
    },
  ) {
    unwrapResponse(
      await apiClient.PUT("/api/v1/platform/configs/{id}", { params: { path: { id } }, body }),
    );
  },
  async deleteConfig(id: EntityId) {
    unwrapResponse(
      await apiClient.DELETE("/api/v1/platform/configs/{id}", { params: { path: { id } } }),
    );
  },

  // Dicts
  async listDictTypes(query: {
    page?: number;
    pageSize?: number;
    keyword?: string;
    status?: string;
  }) {
    return unwrapResponse(
      await apiClient.GET("/api/v1/platform/dicts/types", { params: { query } }),
    );
  },
  async createDictType(body: {
    code: string;
    name: string;
    status?: string;
    description?: string;
  }) {
    return unwrapResponse(await apiClient.POST("/api/v1/platform/dicts/types", { body }));
  },
  async updateDictType(
    id: EntityId,
    body: { code: string; name: string; status?: string; description?: string },
  ) {
    unwrapResponse(
      await apiClient.PUT("/api/v1/platform/dicts/types/{id}", { params: { path: { id } }, body }),
    );
  },
  async deleteDictType(id: EntityId) {
    unwrapResponse(
      await apiClient.DELETE("/api/v1/platform/dicts/types/{id}", { params: { path: { id } } }),
    );
  },
  async listDictItems(code: string) {
    return unwrapResponse(
      await apiClient.GET("/api/v1/platform/dicts/{code}/items", { params: { path: { code } } }),
    );
  },
  async createDictItem(body: {
    dictCode: string;
    label: string;
    value: string;
    tone?: string;
    sortOrder?: number;
    status?: string;
  }) {
    return unwrapResponse(await apiClient.POST("/api/v1/platform/dicts/items", { body }));
  },
  async updateDictItem(
    id: EntityId,
    body: {
      dictCode: string;
      label: string;
      value: string;
      tone?: string;
      sortOrder?: number;
      status?: string;
    },
  ) {
    unwrapResponse(
      await apiClient.PUT("/api/v1/platform/dicts/items/{id}", { params: { path: { id } }, body }),
    );
  },
  async deleteDictItem(id: EntityId) {
    unwrapResponse(
      await apiClient.DELETE("/api/v1/platform/dicts/items/{id}", { params: { path: { id } } }),
    );
  },

  // Files
  async listFiles(query: { page?: number; pageSize?: number; keyword?: string }) {
    return unwrapResponse(await apiClient.GET("/api/v1/platform/files", { params: { query } }));
  },
  async uploadFile(file: File): Promise<FileRecordItem> {
    const formData = new FormData();
    formData.append("file", file);
    return uploadMultipart<FileRecordItem>("/api/v1/platform/files/upload", formData);
  },
  async getFilePresignedUrl(id: EntityId): Promise<PresignedUrlResult> {
    return unwrapResponse(
      await apiClient.GET("/api/v1/platform/files/{id}/presigned-url", {
        params: { path: { id } },
      }),
    );
  },
  async downloadFile(id: EntityId, filename: string) {
    await downloadBlob(`/api/v1/platform/files/${id}/download`, filename);
  },
  async deleteFile(id: EntityId) {
    unwrapResponse(
      await apiClient.DELETE("/api/v1/platform/files/{id}", { params: { path: { id } } }),
    );
  },

  // Audit logs
  async listAuditLogs(query: {
    page?: number;
    pageSize?: number;
    module?: string;
    operatorName?: string;
    success?: boolean;
  }) {
    return unwrapResponse(
      await apiClient.GET("/api/v1/platform/audit-logs", { params: { query } }),
    );
  },
  async exportAuditLogsCsv(query: { module?: string; operatorName?: string; success?: boolean }) {
    const sp = new URLSearchParams();
    if (query.module) sp.set("module", query.module);
    if (query.operatorName) sp.set("operatorName", query.operatorName);
    if (query.success !== undefined) sp.set("success", String(query.success));
    const qs = sp.toString();
    await downloadBlob(
      `/api/v1/platform/audit-logs/export${qs ? `?${qs}` : ""}`,
      "lume-audit-logs.csv",
    );
  },

  // Runtime & cache monitor
  async runtimeOverview(): Promise<RuntimeOverview> {
    return unwrapResponse(await apiClient.GET("/api/v1/platform/monitor/overview"));
  },
};
