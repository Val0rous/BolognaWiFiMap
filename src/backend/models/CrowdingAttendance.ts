import type { SqlAdapter, SqlStatement } from "@backend/utils/DatabaseHelper";
import type { Attendance, Crowding, CrowdingAttendance, HourlyData } from "@shared/types";

export interface CrowdingAttendanceInput {
  date: string;
  day: string;
  avgCrowding: HourlyData;
  avgAttendance: HourlyData;
  zoneId: string;
}

const HOURS = Array.from({ length: 24 }, (_, i) => String(i).padStart(2, "0"));
const CROWDING_COLS = HOURS.map((h) => `avg_crowding_${h}`);
const ATTENDANCE_COLS = HOURS.map((h) => `avg_attendance_${h}`);
const ALL_HOURLY_COLS = [...CROWDING_COLS, ...ATTENDANCE_COLS];

const INSERT_SQL = `
  INSERT INTO crowding_attendance (
    date, day,
    ${CROWDING_COLS.join(", ")},
    ${ATTENDANCE_COLS.join(", ")},
    zone_id
  )
  VALUES (
    ?, ?,
    ${ALL_HOURLY_COLS.map(() => "?").join(", ")},
    ?
  )
  ON CONFLICT(date, zone_id) DO UPDATE SET
    day = CASE WHEN excluded.day != '' THEN excluded.day ELSE crowding_attendance.day END,
    ${ALL_HOURLY_COLS.map((c) => `${c} = MAX(crowding_attendance.${c}, excluded.${c})`).join(", ")}
  WHERE (crowding_attendance.day = '' AND excluded.day != '')
     OR ${ALL_HOURLY_COLS.map((c) => `excluded.${c} > crowding_attendance.${c}`).join(" OR ")}
`;

const SELECT_BY_DATE_SQL = `
  SELECT zone_id, ${ALL_HOURLY_COLS.join(", ")}
  FROM crowding_attendance
  WHERE date = ?
`;

/**
 * Translated from legacy/src/backend/models/CrowdingAttendance.php
 */
export class CrowdingAttendanceModel {
  constructor(private readonly db: SqlAdapter) {}

  private buildInsertStatement(row: CrowdingAttendanceInput): SqlStatement {
    if (row.avgCrowding.length !== 24) {
      throw new Error(`avgCrowding array length must be 24. Current length: ${row.avgCrowding.length}`);
    }
    if (row.avgAttendance.length !== 24) {
      throw new Error(`avgAttendance array length must be 24. Current length: ${row.avgAttendance.length}`);
    }
    return {
      sql: INSERT_SQL,
      params: [row.date, row.day, ...row.avgCrowding, ...row.avgAttendance, row.zoneId],
    };
  }

  async addCrowdingAttendance(
    date: string,
    day: string,
    avgCrowding: HourlyData,
    avgAttendance: HourlyData,
    zoneId: string
  ): Promise<void> {
    const stmt = this.buildInsertStatement({ date, day, avgCrowding, avgAttendance, zoneId });
    await this.db.run(stmt.sql, stmt.params);
  }

  async addCrowdingAttendanceBatch(rows: CrowdingAttendanceInput[]): Promise<number> {
    return this.db.batch(rows.map((r) => this.buildInsertStatement(r)));
  }

  async getCrowdingAttendance(date: string): Promise<CrowdingAttendance> {
    const rows = await this.db.all<Record<string, string | number>>(SELECT_BY_DATE_SQL, [date]);
    const crowding: Crowding = {};
    const attendance: Attendance = {};

    for (const row of rows) {
      const zoneId = String(row["zone_id"]);
      crowding[zoneId] = CROWDING_COLS.map((col) => Number(row[col] ?? 0)) as HourlyData;
      attendance[zoneId] = ATTENDANCE_COLS.map((col) => Number(row[col] ?? 0)) as HourlyData;
    }

    return { crowding, attendance };
  }

  async getLastCrowdingAttendanceDate(): Promise<string | null> {
    const row = await this.db.first<{ max_date: string | null }>(
      "SELECT MAX(date) AS max_date FROM crowding_attendance"
    );
    return row?.max_date ?? null;
  }
}
