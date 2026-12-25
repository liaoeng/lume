import { useQueryClient } from "@tanstack/vue-query";
import { onBeforeUnmount, onMounted, ref } from "vue";
import { buildApiUrl, getStoredToken, notifyUnauthorized } from "@/shared/api/client";
import type { MessageItem } from "@/shared/api/types";
import { useToast } from "./useToast";

const BASE_RETRY_DELAY_MS = 3_000;
const MAX_RETRY_DELAY_MS = 60_000;
const HEARTBEAT_TIMEOUT_MS = 75_000;
const STABLE_CONNECTION_MS = 35_000;

export function computeReconnectDelayMs(attempt: number, randomValue = Math.random()): number {
  const clampedAttempt = Math.max(0, Math.min(attempt, 10));
  const exponential = Math.min(MAX_RETRY_DELAY_MS, BASE_RETRY_DELAY_MS * 2 ** clampedAttempt);
  const jitter = Math.floor(Math.max(0, Math.min(1, randomValue)) * 1_000);
  return exponential + jitter;
}

export function normalizeSseBuffer(rawBuffer: string): { events: string[]; remainder: string } {
  const normalized = rawBuffer.replace(/\r\n/g, "\n");
  const chunks = normalized.split("\n\n");
  const remainder = chunks.pop() ?? "";
  return { events: chunks, remainder };
}

export function useSseMessages() {
  const connected = ref(false);
  const queryClient = useQueryClient();
  const toast = useToast();
  let controller: AbortController | null = null;
  let retryTimer: number | null = null;
  let heartbeatTimer: number | null = null;
  let retryAttempt = 0;
  let connectedAt = 0;
  let disposed = false;

  function isHiddenTab() {
    return typeof document !== "undefined" && document.visibilityState === "hidden";
  }

  function clearRetryTimer() {
    if (retryTimer !== null) {
      window.clearTimeout(retryTimer);
      retryTimer = null;
    }
  }

  function clearHeartbeatWatchdog() {
    if (heartbeatTimer !== null) {
      window.clearTimeout(heartbeatTimer);
      heartbeatTimer = null;
    }
  }

  function armHeartbeatWatchdog(activeController: AbortController) {
    clearHeartbeatWatchdog();
    heartbeatTimer = window.setTimeout(() => {
      if (!disposed && controller === activeController) {
        activeController.abort();
      }
    }, HEARTBEAT_TIMEOUT_MS);
  }

  async function connect() {
    if (disposed) {
      return;
    }
    const token = getStoredToken();
    if (!token) {
      return;
    }
    if (typeof navigator !== "undefined" && navigator.onLine === false) {
      return;
    }

    clearRetryTimer();
    clearHeartbeatWatchdog();
    controller?.abort();
    const activeController = new AbortController();
    controller = activeController;
    connectedAt = 0;

    try {
      const response = await fetch(buildApiUrl("/api/v1/platform/messages/stream"), {
        headers: {
          Authorization: `Bearer ${token}`,
          Accept: "text/event-stream",
        },
        signal: activeController.signal,
      });
      if (disposed || controller !== activeController) {
        return;
      }
      if (response.status === 401) {
        if (getStoredToken() === token) {
          disposed = true;
          notifyUnauthorized();
        }
        return;
      }
      if (!response.ok || !response.body) {
        return;
      }

      clearRetryTimer();
      connected.value = true;
      connectedAt = Date.now();
      armHeartbeatWatchdog(activeController);

      const reader = response.body.getReader();
      const decoder = new TextDecoder();
      let buffer = "";

      while (!disposed && controller === activeController) {
        const { done, value } = await reader.read();
        if (done || disposed || controller !== activeController) {
          break;
        }
        armHeartbeatWatchdog(activeController);
        buffer += decoder.decode(value, { stream: true });
        const { events, remainder } = normalizeSseBuffer(buffer);
        buffer = remainder;
        for (const chunk of events) {
          handleEventChunk(chunk);
        }
      }
    } catch {
      // Aborted, heartbeat timed out, or transient network drop
    } finally {
      if (controller === activeController) {
        const livedMs = connectedAt > 0 ? Date.now() - connectedAt : 0;
        if (livedMs >= STABLE_CONNECTION_MS) {
          retryAttempt = 0;
        }
        connectedAt = 0;
        clearHeartbeatWatchdog();
        controller = null;
        connected.value = false;
        if (!disposed && !isHiddenTab()) {
          scheduleReconnect();
        }
      }
    }
  }

  function handleEventChunk(chunk: string) {
    let eventName = "message";
    const dataLines: string[] = [];
    for (const line of chunk.split("\n")) {
      if (line.startsWith("event:")) {
        eventName = line.slice(6).trim();
      } else if (line.startsWith("data:")) {
        dataLines.push(line.slice(5).trim());
      }
    }
    if (eventName === "ping") {
      retryAttempt = 0;
      return;
    }
    if (eventName !== "message" || dataLines.length === 0) {
      return;
    }
    retryAttempt = 0;
    try {
      const payload = JSON.parse(dataLines.join("\n")) as MessageItem;
      toast.info(payload.title || "收到一条新消息", payload.content?.slice(0, 60));
      void queryClient.invalidateQueries({ queryKey: ["messages"] });
      void queryClient.invalidateQueries({ queryKey: ["dashboard"] });
    } catch {
      // Ignore malformed SSE payload
    }
  }

  function scheduleReconnect() {
    if (disposed || retryTimer !== null || isHiddenTab()) {
      return;
    }
    if (typeof navigator !== "undefined" && navigator.onLine === false) {
      return;
    }
    const delay = computeReconnectDelayMs(retryAttempt);
    retryAttempt += 1;
    retryTimer = window.setTimeout(() => {
      retryTimer = null;
      void connect();
    }, delay);
  }

  function handleOnline() {
    if (disposed || connected.value || controller !== null || isHiddenTab()) {
      return;
    }
    clearRetryTimer();
    retryAttempt = 0;
    void connect();
  }

  function handleVisibilityChange() {
    if (disposed || isHiddenTab() || connected.value || controller !== null) {
      return;
    }
    clearRetryTimer();
    retryAttempt = 0;
    void connect();
  }

  onMounted(() => {
    window.addEventListener("online", handleOnline);
    document.addEventListener("visibilitychange", handleVisibilityChange);
    void connect();
  });

  onBeforeUnmount(() => {
    disposed = true;
    window.removeEventListener("online", handleOnline);
    document.removeEventListener("visibilitychange", handleVisibilityChange);
    clearHeartbeatWatchdog();
    clearRetryTimer();
    controller?.abort();
    controller = null;
  });

  return { connected };
}
