import createClient, { type Middleware } from "openapi-fetch";
import type { paths } from "./schema";
import type { ApiEnvelope } from "./types";

export const TOKEN_STORAGE_KEY = "lume_access_token";

const rawBaseUrl = import.meta.env.VITE_API_BASE_URL ?? "";
const normalizedBaseUrl = rawBaseUrl.replace(/\/+$/, "");

const SAFE_DATA_IMAGE_REGEX = /^data:image\/(?:png|jpe?g|gif|webp|avif);base64,[A-Za-z0-9+/=]+$/i;

export function buildApiUrl(path: string): string {
  const normalizedPath = path.startsWith("/") ? path : `/${path}`;
  return normalizedBaseUrl ? `${normalizedBaseUrl}${normalizedPath}` : normalizedPath;
}

export interface LooseApiEnvelope<T = unknown> {
  code?: string;
  message?: string;
  data?: T;
  traceId?: string;
  details?: unknown;
}

let unauthorizedHandler: (() => void) | null = null;
let sessionCleanupHandler: (() => void) | null = null;

export function registerUnauthorizedHandler(handler: () => void) {
  unauthorizedHandler = handler;
}

export function notifyUnauthorized() {
  unauthorizedHandler?.();
}

export function registerSessionCleanupHandler(handler: () => void) {
  sessionCleanupHandler = handler;
}

export function notifySessionCleanup() {
  sessionCleanupHandler?.();
}

export function getStoredToken(): string | null {
  return localStorage.getItem(TOKEN_STORAGE_KEY);
}

export function setStoredToken(token: string | null) {
  if (token) {
    localStorage.setItem(TOKEN_STORAGE_KEY, token);
  } else {
    localStorage.removeItem(TOKEN_STORAGE_KEY);
  }
}

export function resolveAssetUrl(url?: string | null): string {
  if (!url) {
    return "";
  }
  const trimmed = url.trim();
  if (!trimmed) {
    return "";
  }
  if (SAFE_DATA_IMAGE_REGEX.test(trimmed)) {
    return trimmed;
  }
  if (/^(?:https?:|blob:)/i.test(trimmed)) {
    return trimmed;
  }
  if (/^\/(?!\/)/.test(trimmed)) {
    return normalizedBaseUrl ? `${normalizedBaseUrl}${trimmed}` : trimmed;
  }
  return "";
}

export class ApiError extends Error {
  readonly code: string;
  readonly status: number;
  readonly details?: unknown;

  constructor(message: string, code = "API_ERROR", status = 500, details?: unknown) {
    super(message);
    this.name = "ApiError";
    this.code = code;
    this.status = status;
    this.details = details;
  }
}

const requestTokenMap = new WeakMap<Request, string | null>();

function notifyUnauthorizedIfTokenCurrent(requestToken: string | null) {
  if (requestToken && getStoredToken() === requestToken && unauthorizedHandler) {
    unauthorizedHandler();
  }
}

const authMiddleware: Middleware = {
  onRequest({ request }) {
    const token = getStoredToken();
    requestTokenMap.set(request, token);
    if (token) {
      request.headers.set("Authorization", `Bearer ${token}`);
    }
    return request;
  },
  onResponse({ request, response }) {
    const reqToken = requestTokenMap.get(request) ?? null;
    if (
      response.status === 401 &&
      !request.url.includes("/api/v1/auth/login") &&
      !request.url.includes("/api/v1/auth/logout") &&
      !request.url.includes("/api/v1/auth/me")
    ) {
      notifyUnauthorizedIfTokenCurrent(reqToken);
    }
    return response;
  },
};

export const apiClient = createClient<paths>({ baseUrl: normalizedBaseUrl });
apiClient.use(authMiddleware);

export function unwrapResponse<T>(result: {
  data?: LooseApiEnvelope<T>;
  error?: unknown;
  response: Response;
}): T {
  if (result.error !== undefined || !result.response.ok) {
    const errBody = result.error as Partial<ApiEnvelope<unknown>> | undefined;
    throw new ApiError(
      errBody?.message || `请求失败 (${result.response.status})`,
      errBody?.code || "HTTP_ERROR",
      result.response.status,
      errBody?.details,
    );
  }
  const envelope = result.data;
  if (!envelope || envelope.code !== "OK") {
    throw new ApiError(
      envelope?.message || "响应异常",
      envelope?.code || "BIZ_ERROR",
      result.response.status,
      envelope?.details,
    );
  }
  return envelope.data as T;
}

export async function uploadMultipart<T>(path: string, formData: FormData): Promise<T> {
  const token = getStoredToken();
  const headers = new Headers();
  if (token) {
    headers.set("Authorization", `Bearer ${token}`);
  }
  const response = await fetch(buildApiUrl(path), {
    method: "POST",
    headers,
    body: formData,
  });
  const payload = (await response.json().catch(() => null)) as LooseApiEnvelope<T> | null;
  if (!response.ok || !payload || payload.code !== "OK") {
    if (response.status === 401) {
      notifyUnauthorizedIfTokenCurrent(token);
    }
    throw new ApiError(
      payload?.message || `上传失败 (${response.status})`,
      payload?.code || "UPLOAD_ERROR",
      response.status,
    );
  }
  return payload.data as T;
}

export async function downloadBlob(path: string, fallbackName: string) {
  const token = getStoredToken();
  const headers = new Headers();
  if (token) {
    headers.set("Authorization", `Bearer ${token}`);
  }
  const response = await fetch(buildApiUrl(path), { headers });
  if (!response.ok) {
    if (response.status === 401) {
      notifyUnauthorizedIfTokenCurrent(token);
    }
    const errBody = (await response.json().catch(() => null)) as Partial<
      ApiEnvelope<unknown>
    > | null;
    throw new ApiError(
      errBody?.message || `下载失败 (${response.status})`,
      errBody?.code || "DOWNLOAD_ERROR",
      response.status,
      errBody?.details,
    );
  }
  const blob = await response.blob();
  const url = URL.createObjectURL(blob);
  const anchor = document.createElement("a");
  anchor.href = url;
  anchor.download = fallbackName;
  document.body.appendChild(anchor);
  anchor.click();
  anchor.remove();
  window.setTimeout(() => URL.revokeObjectURL(url), 1000);
}
