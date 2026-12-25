import type { EntityId } from "@/shared/api/types";

/**
 * Converts a form ID value to a precision-safe {@link EntityId}.
 * Preserves 64-bit Snowflake IDs (> Number.MAX_SAFE_INTEGER) as exact strings.
 */
export function toEntityId(raw: string | number | null | undefined): EntityId | null {
  if (raw === null || raw === undefined) {
    return null;
  }
  const trimmed = String(raw).trim();
  if (!trimmed) {
    return null;
  }
  if (/^-?\d+$/.test(trimmed)) {
    const num = Number(trimmed);
    if (Number.isSafeInteger(num)) {
      return num;
    }
  }
  return trimmed;
}

export function toEntityIdOrRoot(raw: string | number | null | undefined): EntityId {
  return toEntityId(raw) ?? 0;
}

export function toEntityIds(rawList: Array<string | number>): EntityId[] {
  return rawList
    .map((item) => toEntityId(item))
    .filter((value): value is EntityId => value !== null);
}
