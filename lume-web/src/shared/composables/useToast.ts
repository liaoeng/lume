import { ref } from "vue";

export type ToastTone = "success" | "error" | "info";

export interface ToastItem {
  id: number;
  title: string;
  description?: string;
  tone: ToastTone;
}

const toasts = ref<ToastItem[]>([]);
let seq = 0;

export function useToast() {
  function push(title: string, tone: ToastTone = "info", description?: string, durationMs = 3200) {
    const id = ++seq;
    toasts.value = [...toasts.value, { id, title, description, tone }];
    window.setTimeout(() => {
      dismiss(id);
    }, durationMs);
  }

  function dismiss(id: number) {
    toasts.value = toasts.value.filter((item) => item.id !== id);
  }

  return {
    toasts,
    dismiss,
    success: (title: string, description?: string) => push(title, "success", description),
    error: (title: string, description?: string) => push(title, "error", description, 4500),
    info: (title: string, description?: string) => push(title, "info", description),
  };
}
