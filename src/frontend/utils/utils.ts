import type { Ref } from "vue";

/**
 * Store/merge a daily payload onto a Vue Ref cache object keyed by date (YYYY-MM-DD).
 * Fixed from legacy utils.js to update `targetRef.value[key]` rather than mutating the Ref wrapper.
 */
export function addObjectToKey<T extends object>(
  targetRef: Ref<Record<string, T>>,
  key: string,
  newObject: T
): void {
  if (!targetRef.value[key]) {
    targetRef.value[key] = {} as T;
  }
  Object.assign(targetRef.value[key]!, newObject);
}

/**
 * Default initial date: 3 days ago (YYYY-MM-DD).
 */
export function getInitialDate(): string {
  const date = new Date();
  date.setUTCDate(date.getUTCDate() - 3);
  return date.toISOString().slice(0, 10);
}

/**
 * Shift an ISO date string (YYYY-MM-DD) by `offset` days (UTC-safe to avoid DST shifts).
 */
export function calculateDate(dateString: string, offset: number): string {
  const date = new Date(`${dateString}T00:00:00Z`);
  date.setUTCDate(date.getUTCDate() + offset);
  const year = date.getUTCFullYear();
  const month = String(date.getUTCMonth() + 1).padStart(2, "0");
  const day = String(date.getUTCDate()).padStart(2, "0");
  return `${year}-${month}-${day}`;
}
