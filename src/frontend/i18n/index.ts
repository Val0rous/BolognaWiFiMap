import { computed, ref } from "vue";
import en, { type MessageSchema } from "./en";
import it from "./it";

export type Locale = "en" | "it";

const STORAGE_KEY = "bologna-wifi-locale";

const messages: Record<Locale, MessageSchema> = {
  en,
  it,
};

function detectSystemLocale(): Locale {
  if (typeof navigator === "undefined") return "en";
  const candidates = navigator.languages?.length ? navigator.languages : [navigator.language];
  for (const lang of candidates) {
    if (!lang) continue;
    const lower = lang.toLowerCase();
    if (lower.startsWith("it")) return "it";
    if (lower.startsWith("en")) return "en";
  }
  return "en";
}

function loadInitialLocale(): Locale {
  if (typeof localStorage !== "undefined") {
    const saved = localStorage.getItem(STORAGE_KEY);
    if (saved === "en" || saved === "it") {
      return saved;
    }
  }
  return detectSystemLocale();
}

export const currentLocale = ref<Locale>(loadInitialLocale());

export const intlLocale = computed(() => (currentLocale.value === "it" ? "it-IT" : "en-US"));

function applyDocumentLang(locale: Locale): void {
  if (typeof document !== "undefined") {
    document.documentElement.lang = locale;
  }
}

applyDocumentLang(currentLocale.value);

export function setLocale(locale: Locale): void {
  currentLocale.value = locale;
  applyDocumentLang(locale);
  if (typeof localStorage !== "undefined") {
    localStorage.setItem(STORAGE_KEY, locale);
  }
}

type NestedKeyOf<T> = {
  [K in keyof T & string]: T[K] extends Record<string, unknown>
    ? `${K}.${NestedKeyOf<T[K]>}`
    : K;
}[keyof T & string];

export type TranslationKey = NestedKeyOf<MessageSchema>;

/**
 * Lightweight reactive i18n helper supporting English ("en") & Italian ("it").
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
