import { existsSync, readFileSync } from "node:fs";
import { resolve } from "node:path";

/**
 * Parse a Java-style .properties file (KEY=VALUE, ignoring # / ! comments and blank lines).
 */
export function parseProperties(content: string): Record<string, string> {
  const result: Record<string, string> = {};
  for (const rawLine of content.split(/\r?\n/)) {
    const line = rawLine.trim();
    if (!line || line.startsWith("#") || line.startsWith("!")) continue;
    const eqIndex = line.indexOf("=");
    if (eqIndex === -1) continue;
    const key = line.slice(0, eqIndex).trim();
    let value = line.slice(eqIndex + 1).trim();
    if (
      (value.startsWith('"') && value.endsWith('"')) ||
      (value.startsWith("'") && value.endsWith("'"))
    ) {
      value = value.slice(1, -1);
    }
    if (key) {
      result[key] = value;
    }
  }
  return result;
}

/**
 * Load secrets from `secrets.properties` at the project root (for local Node.js CLI / Vite).
 * Missing files return an empty object so production or CI builds never fail.
 */
export function loadLocalSecrets(filePath = resolve(process.cwd(), "secrets.properties")): Record<string, string> {
  if (!existsSync(filePath)) {
    return {};
  }
  const content = readFileSync(filePath, "utf8");
  return parseProperties(content);
}

/**
 * Get a secret by key, checking `secrets.properties` first and falling back to `process.env`.
 */
export function getLocalSecret(key: string): string | undefined {
  const secrets = loadLocalSecrets();
  return secrets[key] ?? process.env[key];
}
