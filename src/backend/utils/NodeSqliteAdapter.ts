import { DatabaseSync } from "node:sqlite";
import { existsSync, readdirSync, readFileSync } from "node:fs";
import { join, resolve } from "node:path";
import type { SqlAdapter, SqlStatement, SqlValue } from "./DatabaseHelper";

/**
 * Node.js built-in SQLite adapter (Node 22+/26+ `node:sqlite`) used by the local CLI
 * backfill script so it can write directly to Wrangler's local D1 SQLite database.
 */
export class NodeSqliteAdapter implements SqlAdapter {
  private readonly db: DatabaseSync;

  constructor(public readonly dbPath: string) {
    this.db = new DatabaseSync(dbPath);
    this.db.exec("PRAGMA foreign_keys = ON;");
    this.db.exec("PRAGMA journal_mode = WAL;");
    this.db.exec("PRAGMA synchronous = NORMAL;");
  }

  async all<T>(sql: string, params: SqlValue[] = []): Promise<T[]> {
    const stmt = this.db.prepare(sql);
    return stmt.all(...params) as T[];
  }

  async first<T>(sql: string, params: SqlValue[] = []): Promise<T | null> {
    const stmt = this.db.prepare(sql);
    const row = stmt.get(...params) as T | undefined;
    return row ?? null;
  }

  async run(sql: string, params: SqlValue[] = []): Promise<void> {
    const stmt = this.db.prepare(sql);
    stmt.run(...params);
  }

  async batch(statements: SqlStatement[]): Promise<number> {
    if (statements.length === 0) return 0;
    let totalChanges = 0;
    this.db.exec("BEGIN TRANSACTION;");
    try {
      const cache = new Map<string, ReturnType<DatabaseSync["prepare"]>>();
      for (const s of statements) {
        let prepared = cache.get(s.sql);
        if (!prepared) {
          prepared = this.db.prepare(s.sql);
          cache.set(s.sql, prepared);
        }
        const res = prepared.run(...(s.params ?? []));
        totalChanges += Number(res.changes ?? 0);
      }
      this.db.exec("COMMIT;");
      return totalChanges;
    } catch (error) {
      this.db.exec("ROLLBACK;");
      throw error;
    }
  }

  execSqlFile(schemaPath: string): void {
    const sql = readFileSync(schemaPath, "utf8");
    this.db.exec(sql);
  }

  close(): void {
    this.db.close();
  }
}

/**
 * Locate Wrangler's local D1 SQLite database file inside `.wrangler/state/v3/d1/`.
 */
export function findWranglerLocalD1Path(rootDir = process.cwd()): string | null {
  const d1Dir = resolve(rootDir, ".wrangler/state/v3/d1/miniflare-D1DatabaseObject");
  if (!existsSync(d1Dir)) return null;

  const files = readdirSync(d1Dir).filter((f) => f.endsWith(".sqlite"));
  if (files.length === 0) return null;

  return join(d1Dir, files[0]!);
}
