import { apiClient, downloadBlob, unwrapResponse, uploadMultipart } from "@/shared/api/client";
import type {
  CsvImportResult,
  DeptNode,
  EntityId,
  MenuNode,
  OnlineSessionItem,
  RoleItem,
} from "@/shared/api/types";

function buildQueryString(params: Record<string, string | number | boolean | undefined>) {
  const sp = new URLSearchParams();
  for (const [k, v] of Object.entries(params)) {
    if (v !== undefined && v !== "") {
      sp.set(k, String(v));
    }
  }
  const qs = sp.toString();
  return qs ? `?${qs}` : "";
}

export const iamApi = {
  // Users
  async listUsers(query: {
    page?: number;
    pageSize?: number;
    keyword?: string;
    status?: string;
    deptId?: EntityId;
  }) {
    return unwrapResponse(await apiClient.GET("/api/v1/iam/users", { params: { query } }));
  },
  async exportUsersCsv(query: { keyword?: string; status?: string; deptId?: EntityId }) {
    const qs = buildQueryString({
      keyword: query.keyword,
      status: query.status,
      deptId: query.deptId,
    });
    await downloadBlob(`/api/v1/iam/users/export${qs}`, "lume-users.csv");
  },
  async downloadImportTemplate() {
    await downloadBlob("/api/v1/iam/users/import-template", "lume-users-template.csv");
  },
  async importUsersCsv(file: File, updateExisting: boolean): Promise<CsvImportResult> {
    const formData = new FormData();
    formData.append("file", file);
    return uploadMultipart<CsvImportResult>(
      `/api/v1/iam/users/import?updateExisting=${updateExisting}`,
      formData,
    );
  },
  async createUser(body: {
    deptId?: EntityId | null;
    username: string;
    password: string;
    nickname: string;
    email?: string;
    phone?: string;
    status?: string;
    roleIds?: EntityId[];
  }) {
    return unwrapResponse(await apiClient.POST("/api/v1/iam/users", { body }));
  },
  async updateUser(
    id: EntityId,
    body: {
      deptId?: EntityId | null;
      nickname: string;
      email?: string;
      phone?: string;
      status?: string;
      roleIds?: EntityId[];
    },
  ) {
    unwrapResponse(
      await apiClient.PUT("/api/v1/iam/users/{id}", { params: { path: { id } }, body }),
    );
  },
  async resetPassword(id: EntityId, newPassword: string) {
    unwrapResponse(
      await apiClient.PUT("/api/v1/iam/users/{id}/password", {
        params: { path: { id } },
        body: { newPassword },
      }),
    );
  },
  async unlockUser(id: EntityId) {
    unwrapResponse(
      await apiClient.PUT("/api/v1/iam/users/{id}/unlock", { params: { path: { id } } }),
    );
  },
  async deleteUser(id: EntityId) {
    unwrapResponse(await apiClient.DELETE("/api/v1/iam/users/{id}", { params: { path: { id } } }));
  },

  // Roles & bidirectional member assignment
  async listRoles(query: { page?: number; pageSize?: number; keyword?: string; status?: string }) {
    return unwrapResponse(await apiClient.GET("/api/v1/iam/roles", { params: { query } }));
  },
  async listAllRoles(): Promise<RoleItem[]> {
    return unwrapResponse(await apiClient.GET("/api/v1/iam/roles/all"));
  },
  async createRole(body: {
    code: string;
    name: string;
    dataScope?: string;
    sortOrder?: number;
    status?: string;
    description?: string;
    menuIds?: EntityId[];
    deptIds?: EntityId[];
  }) {
    return unwrapResponse(await apiClient.POST("/api/v1/iam/roles", { body }));
  },
  async updateRole(
    id: EntityId,
    body: {
      code: string;
      name: string;
      dataScope?: string;
      sortOrder?: number;
      status?: string;
      description?: string;
      menuIds?: EntityId[];
      deptIds?: EntityId[];
    },
  ) {
    unwrapResponse(
      await apiClient.PUT("/api/v1/iam/roles/{id}", { params: { path: { id } }, body }),
    );
  },
  async deleteRole(id: EntityId) {
    unwrapResponse(await apiClient.DELETE("/api/v1/iam/roles/{id}", { params: { path: { id } } }));
  },
  async listRoleUsers(id: EntityId, query: { page?: number; pageSize?: number; keyword?: string }) {
    return unwrapResponse(
      await apiClient.GET("/api/v1/iam/roles/{id}/users", { params: { path: { id }, query } }),
    );
  },
  async listRoleUnassignedUsers(
    id: EntityId,
    query: { page?: number; pageSize?: number; keyword?: string },
  ) {
    return unwrapResponse(
      await apiClient.GET("/api/v1/iam/roles/{id}/unassigned-users", {
        params: { path: { id }, query },
      }),
    );
  },
  async assignRoleUsers(id: EntityId, userIds: EntityId[]) {
    unwrapResponse(
      await apiClient.POST("/api/v1/iam/roles/{id}/users", {
        params: { path: { id } },
        body: { userIds },
      }),
    );
  },
  async unassignRoleUsers(id: EntityId, userIds: EntityId[]) {
    unwrapResponse(
      await apiClient.DELETE("/api/v1/iam/roles/{id}/users", {
        params: { path: { id } },
        body: { userIds },
      }),
    );
  },

  // Menus
  async listMenuTree(): Promise<MenuNode[]> {
    return unwrapResponse(await apiClient.GET("/api/v1/iam/menus/tree"));
  },
  async createMenu(body: {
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
  }) {
    return unwrapResponse(await apiClient.POST("/api/v1/iam/menus", { body }));
  },
  async updateMenu(
    id: EntityId,
    body: {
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
    },
  ) {
    unwrapResponse(
      await apiClient.PUT("/api/v1/iam/menus/{id}", { params: { path: { id } }, body }),
    );
  },
  async deleteMenu(id: EntityId) {
    unwrapResponse(await apiClient.DELETE("/api/v1/iam/menus/{id}", { params: { path: { id } } }));
  },

  // Depts
  async listDeptTree(): Promise<DeptNode[]> {
    return unwrapResponse(await apiClient.GET("/api/v1/iam/depts/tree"));
  },
  async createDept(body: {
    parentId?: EntityId;
    name: string;
    sortOrder?: number;
    leader?: string;
    status?: string;
  }) {
    return unwrapResponse(await apiClient.POST("/api/v1/iam/depts", { body }));
  },
  async updateDept(
    id: EntityId,
    body: {
      parentId?: EntityId;
      name: string;
      sortOrder?: number;
      leader?: string;
      status?: string;
    },
  ) {
    unwrapResponse(
      await apiClient.PUT("/api/v1/iam/depts/{id}", { params: { path: { id } }, body }),
    );
  },
  async deleteDept(id: EntityId) {
    unwrapResponse(await apiClient.DELETE("/api/v1/iam/depts/{id}", { params: { path: { id } } }));
  },

  // Login logs
  async listLoginLogs(query: {
    page?: number;
    pageSize?: number;
    username?: string;
    success?: boolean;
  }) {
    return unwrapResponse(await apiClient.GET("/api/v1/iam/login-logs", { params: { query } }));
  },
  async exportLoginLogsCsv(query: { username?: string; success?: boolean }) {
    const qs = buildQueryString(query);
    await downloadBlob(`/api/v1/iam/login-logs/export${qs}`, "lume-login-logs.csv");
  },

  // Online sessions
  async listOnlineSessions(keyword?: string): Promise<OnlineSessionItem[]> {
    return unwrapResponse(
      await apiClient.GET("/api/v1/iam/online-sessions", { params: { query: { keyword } } }),
    );
  },
  async kickoutOnlineSession(sessionId: string): Promise<void> {
    unwrapResponse(
      await apiClient.DELETE("/api/v1/iam/online-sessions/{sessionId}", {
        params: { path: { sessionId } },
      }),
    );
  },
};

export function flattenDepts(nodes: DeptNode[], depth = 0): Array<{ id: EntityId; label: string }> {
  const result: Array<{ id: EntityId; label: string }> = [];
  for (const node of nodes) {
    result.push({
      id: node.id,
      label: `${"　".repeat(depth)}${depth > 0 ? "└ " : ""}${node.name}`,
    });
    if (node.children?.length) {
      result.push(...flattenDepts(node.children, depth + 1));
    }
  }
  return result;
}

export function flattenMenus(nodes: MenuNode[], depth = 0): Array<MenuNode & { depth: number }> {
  const result: Array<MenuNode & { depth: number }> = [];
  for (const node of nodes) {
    result.push({ ...node, depth });
    if (node.children?.length) {
      result.push(...flattenMenus(node.children, depth + 1));
    }
  }
  return result;
}
