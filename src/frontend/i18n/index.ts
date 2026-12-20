import { ref } from "vue";
import en, { type MessageSchema } from "./en";

export type Locale = "en";

const messages: Record<Locale, MessageSchema> = {
  en,
};

export const currentLocale = ref<Locale>("en");

type NestedKeyOf<T> = {
  [K in keyof T & string]: T[K] extends Record<string, unknown>
    ? `${K}.${NestedKeyOf<T[K]>}`
    : K;
}[keyof T & string];

export type TranslationKey = NestedKeyOf<MessageSchema>;

/**
 * Lightweight i18n helper (English now; add `it.ts` and register in `messages` later).
 */
export function t(key: TranslationKey): string {
  const parts = key.split(".");
  let current: unknown = messages[currentLocale.value];
  for (const part of parts) {
    if (current && typeof current === "object" && part in current) {
      current = (current as Record<string, unknown>)[part];
    } else {
      return key;
    }
  }
  return typeof current === "string" ? current : key;
}
