export type EntityId = string | number;

export interface ApiEnvelope<T = unknown> {
  code: string;
  message: string;
  data: T;
  traceId?: string;
  details?: unknown;
}

export interface PageResult<T> {
  items: T[];
  total: number;
  page: number;
  pageSize: number;
}

export interface MenuNode {
  id: EntityId;
  parentId: EntityId;
  type: "DIRECTORY" | "MENU" | "BUTTON" | string;
  title: string;
  path?: string | null;
  component?: string | null;
  permission?: string | null;
  icon?: string | null;
  sortOrder: number;
  visible: boolean;
  status: "ACTIVE" | "DISABLED" | string;
  children: MenuNode[];
}

export interface LoginPayload {
  username: string;
  password: string;
  captchaCode?: string;
  captchaKey?: string;
}

export interface LoginResult {
  accessToken: string;
  tokenType: string;
  expiresInSeconds: number;
}

export interface AuthConfig {
  captchaEnabled: boolean;
  registerEnabled: boolean;
  siteName: string;
}

export interface CaptchaData {
  enabled: boolean;
  captchaKey?: string | null;
  imageDataUri?: string | null;
}

export interface RegisterPayload {
  username: string;
  password: string;
  nickname: string;
  email?: string;
  captchaCode?: string;
  captchaKey?: string;
}

export interface OnlineSessionItem {
  sessionId: string;
  userId?: EntityId | null;
  username: string;
  nickname: string;
  clientIp?: string | null;
  userAgent?: string | null;
  loginAt?: string | null;
  current: boolean;
}

export interface RoleMemberItem {
  id: EntityId;
  username: string;
  nickname: string;
  email?: string | null;
  status: string;
}

export interface CsvImportResult {
  total: number;
  created: number;
  updated: number;
  skipped: number;
  errors: string[];
}

export interface UserProfile {
  id: EntityId;
  username: string;
  nickname: string;
  email?: string | null;
  phone?: string | null;
  avatar?: string | null;
  deptId?: EntityId | null;
  roles: string[];
  permissions: string[];
  navigation: MenuNode[];
  lastLoginAt?: string | null;
}

export interface UserItem {
  id: EntityId;
  deptId?: EntityId | null;
  deptName?: string | null;
  username: string;
  nickname: string;
  email?: string | null;
  phone?: string | null;
  avatar?: string | null;
  status: "ACTIVE" | "DISABLED" | string;
  roleIds: EntityId[];
  lastLoginAt?: string | null;
  createdAt?: string | null;
}

export interface RoleItem {
  id: EntityId;
  code: string;
  name: string;
  dataScope: "ALL" | "CUSTOM" | "DEPT" | "DEPT_AND_CHILD" | "SELF" | string;
  sortOrder: number;
  status: "ACTIVE" | "DISABLED" | string;
  description?: string | null;
  menuIds: EntityId[];
  deptIds?: EntityId[];
  createdAt?: string | null;
}

export interface DeptNode {
  id: EntityId;
  parentId: EntityId;
  name: string;
  sortOrder: number;
  leader?: string | null;
  status: "ACTIVE" | "DISABLED" | string;
  createdAt?: string | null;
  children: DeptNode[];
}

export interface LoginLogItem {
  id: EntityId;
  username: string;
  clientIp?: string | null;
  userAgent?: string | null;
  success: boolean;
  message?: string | null;
  loginAt: string;
}

export interface ConfigItem {
  id: EntityId;
  configKey: string;
  configValue: string;
  name: string;
  builtIn: boolean;
  description?: string | null;
  updatedAt?: string | null;
}

export interface DictTypeItem {
  id: EntityId;
  code: string;
  name: string;
  status: "ACTIVE" | "DISABLED" | string;
  description?: string | null;
  createdAt?: string | null;
}

export interface DictItem {
  id: EntityId;
  dictCode: string;
  label: string;
  value: string;
  tone?: "primary" | "success" | "warning" | "danger" | "muted" | string | null;
  sortOrder: number;
  status: "ACTIVE" | "DISABLED" | string;
}

export interface NoticeItem {
  id: EntityId;
  title: string;
  category: "ANNOUNCEMENT" | "RELEASE" | "MAINTENANCE" | string;
  content: string;
  pinned: boolean;
  status: "DRAFT" | "PUBLISHED" | "ARCHIVED" | string;
  publishedAt?: string | null;
  createdAt?: string | null;
}

export interface MessageItem {
  id: EntityId;
  recipientId: EntityId;
  title: string;
  content: string;
  category: string;
  read: boolean;
  readAt?: string | null;
  createdAt: string;
}

export interface FileRecordItem {
  id: EntityId;
  storageKey: string;
  provider: string;
  originalName: string;
  contentType?: string | null;
  fileSize: number;
  url: string;
  createdAt?: string | null;
}

export interface PresignedUrlResult {
  url: string;
  expiresAt: string;
}

export interface AuditLogItem {
  id: EntityId;
  module: string;
  action: string;
  httpMethod?: string | null;
  requestUri?: string | null;
  clientIp?: string | null;
  operatorId?: EntityId | null;
  operatorName?: string | null;
  success: boolean;
  errorMessage?: string | null;
  durationMs: number;
  traceId?: string | null;
  occurredAt: string;
}

export interface DashboardOverview {
  activeUsers: number;
  activeRoles: number;
  publishedNotices: number;
  todayAuditEvents: number;
  recentNotices: NoticeItem[];
  recentAudits: AuditLogItem[];
}

export interface JvmMetrics {
  javaVersion: string;
  availableProcessors: number;
  uptimeSeconds: number;
  heapUsedMb: number;
  heapMaxMb: number;
  threadCount: number;
}

export interface RedisCommandStat {
  command: string;
  calls: number;
  usecPerCall: number;
}

export interface RedisMetrics {
  connected: boolean;
  version: string;
  mode: string;
  usedMemoryHuman: string;
  connectedClients: number;
  keyCount: number;
  uptimeSeconds: number;
  topCommands: RedisCommandStat[];
}

export interface RuntimeOverview {
  jvm: JvmMetrics;
  redis: RedisMetrics;
  activeSseConnections: number;
}
