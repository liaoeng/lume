import { onScopeDispose, ref, watch, type Ref } from "vue";

/**
 * Returns a debounced mirror ref that updates after {@code delayMs} of inactivity.
 * Optionally invokes {@code onDebounced} after the value settles (e.g. resetting pagination to page 1).
 */
export function useDebouncedRef<T>(
  source: Ref<T>,
  delayMs = 250,
  onDebounced?: (value: T) => void,
): Ref<T> {
  const debounced = ref(source.value) as Ref<T>;
  let timer: number | null = null;

  watch(source, (next) => {
    if (timer !== null) {
      window.clearTimeout(timer);
    }
    timer = window.setTimeout(() => {
      debounced.value = next;
      onDebounced?.(next);
      timer = null;
    }, delayMs);
  });

  onScopeDispose(() => {
    if (timer !== null) {
      window.clearTimeout(timer);
    }
  });

  return debounced;
}
