import type { SqlAdapter, SqlStatement } from "@backend/utils/DatabaseHelper";
import type { HourlyData, Medians, Movements, MovementsMedians } from "@shared/types";

export interface MovementInput {
  date: string;
  day: string;
  fiftiethPercentile: HourlyData;
  totPass: HourlyData;
  zoneIdTo: string;
  zoneIdFrom: string;
}

const HOURS = Array.from({ length: 24 }, (_, i) => String(i).padStart(2, "0"));
const PERCENTILE_COLS = HOURS.map((h) => `percentile_50_${h}`);
const TOT_PASS_COLS = HOURS.map((h) => `tot_pass_${h}`);
const ALL_HOURLY_COLS = [...PERCENTILE_COLS, ...TOT_PASS_COLS];

const INSERT_SQL = `
  INSERT INTO movements (
    date, day,
    ${PERCENTILE_COLS.join(", ")},
    ${TOT_PASS_COLS.join(", ")},
    zone_id_to, zone_id_from
  )
  VALUES (
    ?, ?,
    ${ALL_HOURLY_COLS.map(() => "?").join(", ")},
    ?, ?
  )
  ON CONFLICT(date, zone_id_from, zone_id_to) DO UPDATE SET
    day = CASE WHEN excluded.day != '' THEN excluded.day ELSE movements.day END,
    ${ALL_HOURLY_COLS.map((c) => `${c} = MAX(movements.${c}, excluded.${c})`).join(", ")}
  WHERE (movements.day = '' AND excluded.day != '')
     OR ${ALL_HOURLY_COLS.map((c) => `excluded.${c} > movements.${c}`).join(" OR ")}
`;

const SELECT_BY_DATE_SQL = `
  SELECT zone_id_from, zone_id_to, ${ALL_HOURLY_COLS.join(", ")}
  FROM movements
  WHERE date = ?
`;

/**
 * Translated from legacy/src/backend/models/Movements.php
 */
export class MovementsModel {
  constructor(private readonly db: SqlAdapter) {}

  private buildInsertStatement(row: MovementInput): SqlStatement {
    if (row.fiftiethPercentile.length !== 24) {
      throw new Error(
        `fiftiethPercentile array length must be 24. Current length: ${row.fiftiethPercentile.length}`
      );
    }
    if (row.totPass.length !== 24) {
      throw new Error(`totPass array length must be 24. Current length: ${row.totPass.length}`);
    }
    return {
      sql: INSERT_SQL,
      params: [
        row.date,
        row.day,
        ...row.fiftiethPercentile,
        ...row.totPass,
        row.zoneIdTo,
        row.zoneIdFrom,
      ],
    };
  }

  async addMovement(
    date: string,
    day: string,
    fiftiethPercentile: HourlyData,
    totPass: HourlyData,
    zoneIdTo: string,
    zoneIdFrom: string
  ): Promise<void> {
    const stmt = this.buildInsertStatement({
      date,
      day,
      fiftiethPercentile,
      totPass,
      zoneIdTo,
      zoneIdFrom,
    });
    await this.db.run(stmt.sql, stmt.params);
  }

  async addMovementsBatch(rows: MovementInput[]): Promise<number> {
    return this.db.batch(rows.map((r) => this.buildInsertStatement(r)));
  }

  async getMovements(date: string): Promise<MovementsMedians> {
    const rows = await this.db.all<Record<string, string | number>>(SELECT_BY_DATE_SQL, [date]);
    const percentile50: Medians = {};
    const totPass: Movements = {};

    for (const row of rows) {
      const zoneIdFrom = String(row["zone_id_from"]);
      const zoneIdTo = String(row["zone_id_to"]);

      if (!percentile50[zoneIdFrom]) percentile50[zoneIdFrom] = {};
      if (!totPass[zoneIdFrom]) totPass[zoneIdFrom] = {};

      percentile50[zoneIdFrom]![zoneIdTo] = PERCENTILE_COLS.map((col) =>
        Number(row[col] ?? 0)
      ) as HourlyData;
      totPass[zoneIdFrom]![zoneIdTo] = TOT_PASS_COLS.map((col) =>
        Number(row[col] ?? 0)
      ) as HourlyData;
    }

    return {
      percentile_50: percentile50,
      tot_pass: totPass,
    };
  }

  async getLastMovementsDate(): Promise<string | null> {
    const row = await this.db.first<{ max_date: string | null }>(
      "SELECT MAX(date) AS max_date FROM movements"
    );
    return row?.max_date ?? null;
  }
}
