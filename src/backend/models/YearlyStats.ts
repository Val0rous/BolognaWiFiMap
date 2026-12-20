import type { SqlAdapter } from "@backend/utils/DatabaseHelper";
import type {
  YearlyStatsPayload,
  YearlyStatsSlot,
  YearlyZoneSeries,
} from "@shared/types";

export const HOUR_SLOTS = [
  "00", "01", "02", "03", "04", "05",
  "06", "07", "08", "09", "10", "11",
  "12", "13", "14", "15", "16", "17",
  "18", "19", "20", "21", "22", "23",
] as const;

export const ALL_YEARLY_SLOTS: readonly YearlyStatsSlot[] = ["max", ...HOUR_SLOTS];

const VALID_SLOT_SET = new Set<string>(ALL_YEARLY_SLOTS);

export function isValidYearlySlot(value: string): value is YearlyStatsSlot {
  return VALID_SLOT_SET.has(value);
}

const MAX_CROWDING_EXPR = `MAX(${HOUR_SLOTS.map((h) => `avg_crowding_${h}`).join(", ")})`;
const MAX_ATTENDANCE_EXPR = `MAX(${HOUR_SLOTS.map((h) => `avg_attendance_${h}`).join(", ")})`;
const SUM_PASS_EXPR = HOUR_SLOTS.map((h) => `tot_pass_${h}`).join(" + ");

interface SlotCrowdingRow {
  date: string;
  zone_id: string;
  val_c: number;
  val_a: number;
}

interface SlotFlowRow {
  date: string;
  zone_id: string;
  val_pass: number;
}

/**
 * Computes compact precomputed yearly rollups for all 25 slots (`max` + discrete hours `00`..`23`)
 * for storage in the private `bologna-stats` R2 bucket (`yearly/YYYY/{slot}.json`).
 */
export class YearlyStatsModel {
  constructor(private readonly db: SqlAdapter) {}

  /**
   * Compute a single slot (`max` or discrete hour `00`..`23`) via targeted SQLite queries.
   * Used for on-demand D1 fallback when an R2 object isn't populated yet.
   */
  async computeSlot(year: number, slot: YearlyStatsSlot): Promise<YearlyStatsPayload> {
    const startDate = `${year}-01-01`;
    const endDate = `${year}-12-31`;

    const cExpr = slot === "max" ? MAX_CROWDING_EXPR : `avg_crowding_${slot}`;
    const aExpr = slot === "max" ? MAX_ATTENDANCE_EXPR : `avg_attendance_${slot}`;
    const passExpr = slot === "max" ? SUM_PASS_EXPR : `tot_pass_${slot}`;

    const [caRows, outflowRows, inflowRows] = await Promise.all([
      this.db.all<SlotCrowdingRow>(
        `SELECT date, zone_id, ${cExpr} AS val_c, ${aExpr} AS val_a
         FROM crowding_attendance
         WHERE date BETWEEN ? AND ?
         ORDER BY date ASC, zone_id ASC`,
        [startDate, endDate]
      ),
      this.db.all<SlotFlowRow>(
        `SELECT date, zone_id_from AS zone_id, SUM(${passExpr}) AS val_pass
         FROM movements
         WHERE date BETWEEN ? AND ? AND zone_id_from != zone_id_to
         GROUP BY date, zone_id_from`,
        [startDate, endDate]
      ),
      this.db.all<SlotFlowRow>(
        `SELECT date, zone_id_to AS zone_id, SUM(${passExpr}) AS val_pass
         FROM movements
         WHERE date BETWEEN ? AND ? AND zone_id_from != zone_id_to
         GROUP BY date, zone_id_to`,
        [startDate, endDate]
      ),
    ]);

    const dateSet = new Set<string>();
    const zoneSet = new Set<string>();

    for (const r of caRows) {
      dateSet.add(r.date);
      zoneSet.add(r.zone_id);
    }
    for (const r of outflowRows) {
      dateSet.add(r.date);
      zoneSet.add(r.zone_id);
    }
    for (const r of inflowRows) {
      dateSet.add(r.date);
      zoneSet.add(r.zone_id);
    }

    const dates = Array.from(dateSet).sort();
    const dateIndex = new Map<string, number>();
    dates.forEach((d, idx) => dateIndex.set(d, idx));

    const n = dates.length;
    const cityCrowding = new Array<number>(n).fill(0);
    const cityAttendance = new Array<number>(n).fill(0);
    const cityMovements = new Array<number>(n).fill(0);

    const zones: Record<string, YearlyZoneSeries> = {};
    for (const zoneId of Array.from(zoneSet).sort()) {
      zones[zoneId] = {
        c: new Array<number>(n).fill(0),
        a: new Array<number>(n).fill(0),
        in: new Array<number>(n).fill(0),
        out: new Array<number>(n).fill(0),
      };
    }

    for (const r of caRows) {
      const idx = dateIndex.get(r.date);
      const z = zones[r.zone_id];
      if (idx === undefined || !z) continue;
      const vc = Math.max(0, Math.round(Number(r.val_c) || 0));
      const va = Math.max(0, Math.round(Number(r.val_a) || 0));
      z.c[idx] = vc;
      z.a[idx] = va;
      cityCrowding[idx] = (cityCrowding[idx] ?? 0) + vc;
      cityAttendance[idx] = (cityAttendance[idx] ?? 0) + va;
    }

    for (const r of outflowRows) {
      const idx = dateIndex.get(r.date);
      const z = zones[r.zone_id];
      if (idx === undefined || !z) continue;
      const vp = Math.max(0, Math.round(Number(r.val_pass) || 0));
      z.out[idx] = vp;
      cityMovements[idx] = (cityMovements[idx] ?? 0) + vp;
    }

    for (const r of inflowRows) {
      const idx = dateIndex.get(r.date);
      const z = zones[r.zone_id];
      if (idx === undefined || !z) continue;
      const vp = Math.max(0, Math.round(Number(r.val_pass) || 0));
      z.in[idx] = vp;
    }

    return {
      year,
      slot,
      generatedAt: new Date().toISOString(),
      dates,
      city: {
        crowding: cityCrowding,
        attendance: cityAttendance,
        movements: cityMovements,
      },
      zones,
    };
  }

  /**
   * Compute ALL 25 slots (`max` + `00`..`23`) for a year in ONE single DB pass!
   * Used by `npm run stats:build`, `npm run stats:upload`, and the daily Worker cron.
   */
  async computeAllSlotsForYear(year: number): Promise<Record<YearlyStatsSlot, YearlyStatsPayload>> {
    const startDate = `${year}-01-01`;
    const endDate = `${year}-12-31`;

    const sumCols = HOUR_SLOTS.map((h) => `SUM(tot_pass_${h}) AS p_${h}`).join(", ");
    const caCols = [
      "date",
      "zone_id",
      ...HOUR_SLOTS.map((h) => `avg_crowding_${h}`),
      ...HOUR_SLOTS.map((h) => `avg_attendance_${h}`),
    ].join(", ");

    const [caRows, outflowRows, inflowRows] = await Promise.all([
      this.db.all<Record<string, unknown>>(
        `SELECT ${caCols} FROM crowding_attendance WHERE date BETWEEN ? AND ?`,
        [startDate, endDate]
      ),
      this.db.all<Record<string, unknown>>(
        `SELECT date, zone_id_from AS zone_id, ${sumCols}
         FROM movements
         WHERE date BETWEEN ? AND ? AND zone_id_from != zone_id_to
         GROUP BY date, zone_id_from`,
        [startDate, endDate]
      ),
      this.db.all<Record<string, unknown>>(
        `SELECT date, zone_id_to AS zone_id, ${sumCols}
         FROM movements
         WHERE date BETWEEN ? AND ? AND zone_id_from != zone_id_to
         GROUP BY date, zone_id_to`,
        [startDate, endDate]
      ),
    ]);

    const dateSet = new Set<string>();
    const zoneSet = new Set<string>();

    for (const r of caRows) {
      dateSet.add(String(r.date));
      zoneSet.add(String(r.zone_id));
    }
    for (const r of outflowRows) {
      dateSet.add(String(r.date));
      zoneSet.add(String(r.zone_id));
    }
    for (const r of inflowRows) {
      dateSet.add(String(r.date));
      zoneSet.add(String(r.zone_id));
    }

    const dates = Array.from(dateSet).sort();
    const sortedZones = Array.from(zoneSet).sort();
    const dateIndex = new Map<string, number>();
    dates.forEach((d, idx) => dateIndex.set(d, idx));

    const n = dates.length;
    const generatedAt = new Date().toISOString();

    const result = {} as Record<YearlyStatsSlot, YearlyStatsPayload>;
    for (const slot of ALL_YEARLY_SLOTS) {
      const zones: Record<string, YearlyZoneSeries> = {};
      for (const zoneId of sortedZones) {
        zones[zoneId] = {
          c: new Array<number>(n).fill(0),
          a: new Array<number>(n).fill(0),
          in: new Array<number>(n).fill(0),
          out: new Array<number>(n).fill(0),
        };
      }
      result[slot] = {
        year,
        slot,
        generatedAt,
        dates,
        city: {
          crowding: new Array<number>(n).fill(0),
          attendance: new Array<number>(n).fill(0),
          movements: new Array<number>(n).fill(0),
        },
        zones,
      };
    }

    const maxPayload = result.max;

    for (const r of caRows) {
      const idx = dateIndex.get(String(r.date));
      const zoneId = String(r.zone_id);
      if (idx === undefined) continue;

      let maxC = 0;
      let maxA = 0;
      for (const h of HOUR_SLOTS) {
        const vc = Math.max(0, Math.round(Number(r[`avg_crowding_${h}`]) || 0));
        const va = Math.max(0, Math.round(Number(r[`avg_attendance_${h}`]) || 0));
        if (vc > maxC) maxC = vc;
        if (va > maxA) maxA = va;

        const hp = result[h];
        const hz = hp.zones[zoneId];
        if (hz) {
          hz.c[idx] = vc;
          hz.a[idx] = va;
        }
        hp.city.crowding[idx] = (hp.city.crowding[idx] ?? 0) + vc;
        hp.city.attendance[idx] = (hp.city.attendance[idx] ?? 0) + va;
      }

      const mz = maxPayload.zones[zoneId];
      if (mz) {
        mz.c[idx] = maxC;
        mz.a[idx] = maxA;
      }
      maxPayload.city.crowding[idx] = (maxPayload.city.crowding[idx] ?? 0) + maxC;
      maxPayload.city.attendance[idx] = (maxPayload.city.attendance[idx] ?? 0) + maxA;
    }

    for (const r of outflowRows) {
      const idx = dateIndex.get(String(r.date));
      const zoneId = String(r.zone_id);
      if (idx === undefined) continue;

      let totalOut = 0;
      for (const h of HOUR_SLOTS) {
        const vp = Math.max(0, Math.round(Number(r[`p_${h}`]) || 0));
        totalOut += vp;
        const hp = result[h];
        const hz = hp.zones[zoneId];
        if (hz) hz.out[idx] = vp;
        hp.city.movements[idx] = (hp.city.movements[idx] ?? 0) + vp;
      }

      const mz = maxPayload.zones[zoneId];
      if (mz) mz.out[idx] = totalOut;
      maxPayload.city.movements[idx] = (maxPayload.city.movements[idx] ?? 0) + totalOut;
    }

    for (const r of inflowRows) {
      const idx = dateIndex.get(String(r.date));
      const zoneId = String(r.zone_id);
      if (idx === undefined) continue;

      let totalIn = 0;
      for (const h of HOUR_SLOTS) {
        const vp = Math.max(0, Math.round(Number(r[`p_${h}`]) || 0));
        totalIn += vp;
        const hp = result[h];
        const hz = hp.zones[zoneId];
        if (hz) hz.in[idx] = vp;
      }

      const mz = maxPayload.zones[zoneId];
      if (mz) mz.in[idx] = totalIn;
    }

    return result;
  }
}

export function yearlyStatsR2Key(year: number, slot: YearlyStatsSlot): string {
  return `yearly/${year}/${slot}.json`;
}

export async function putYearlyStatsToR2(
  bucket: R2Bucket,
  payload: YearlyStatsPayload
): Promise<void> {
  const currentYear = new Date().getUTCFullYear();
  const isHistorical = payload.year < currentYear;
  await bucket.put(yearlyStatsR2Key(payload.year, payload.slot), JSON.stringify(payload), {
    httpMetadata: {
      contentType: "application/json; charset=utf-8",
      cacheControl: isHistorical
        ? "public, max-age=3600, s-maxage=604800"
        : "public, max-age=1800, s-maxage=43200",
    },
  });
}

export async function putAllYearlyStatsToR2(
  bucket: R2Bucket,
  slots: Record<YearlyStatsSlot, YearlyStatsPayload>
): Promise<void> {
  // Upload in small parallel batches of 5 to stay crisp and fast inside Worker cron limits
  const batchSize = 5;
  for (let i = 0; i < ALL_YEARLY_SLOTS.length; i += batchSize) {
    const batch = ALL_YEARLY_SLOTS.slice(i, i + batchSize);
    await Promise.all(batch.map((slot) => putYearlyStatsToR2(bucket, slots[slot])));
  }
}
