import type { SqlAdapter } from "@backend/utils/DatabaseHelper";
import { HOUR_SLOTS } from "@backend/models/YearlyStats";
import type {
  WeekdayArcProfile,
  WeekdayArcsPayload,
  WeekdayZoneProfile,
  WeekdayZonesPayload,
} from "@shared/types";

const DOW_EXPR = "((CAST(strftime('%w', date) AS INTEGER) + 6) % 7)";

function emptySevenBy24(): number[][] {
  return Array.from({ length: 7 }, () => new Array<number>(24).fill(0));
}

function round1(n: number): number {
  if (!Number.isFinite(n) || n <= 0) return 0;
  return Math.round(n * 10) / 10;
}

function roundInt(n: number): number {
  if (!Number.isFinite(n) || n <= 0) return 0;
  return Math.round(n);
}

/**
 * Computes Google Maps-style discrete 24-hour weekday averages (0 = Monday .. 6 = Sunday)
 * for all 81 Wi-Fi zones and directed O-D arcs, stored in the private `bologna-stats` R2 bucket.
 */
export class WeekdayProfilesModel {
  constructor(private readonly db: SqlAdapter) {}

  async computeZoneProfiles(): Promise<WeekdayZonesPayload> {
    const cCols = HOUR_SLOTS.map((h) => `AVG(avg_crowding_${h}) AS c${h}`).join(", ");
    const aCols = HOUR_SLOTS.map((h) => `AVG(avg_attendance_${h}) AS a${h}`).join(", ");
    const pCols = HOUR_SLOTS.map((h) => `SUM(tot_pass_${h}) AS p${h}`).join(", ");
    const mCols = HOUR_SLOTS.map((h) => `AVG(NULLIF(percentile_50_${h}, 0)) AS m${h}`).join(", ");

    const [caDayRows, movDayRows, caRows, outRows, inRows, cityMedRows] = await Promise.all([
      this.db.all<{ dow: number; cnt: number }>(
        `SELECT ${DOW_EXPR} AS dow, COUNT(DISTINCT date) AS cnt
         FROM crowding_attendance
         GROUP BY dow`
      ),
      this.db.all<{ dow: number; cnt: number }>(
        `SELECT ${DOW_EXPR} AS dow, COUNT(DISTINCT date) AS cnt
         FROM movements
         GROUP BY dow`
      ),
      this.db.all<Record<string, unknown>>(
        `SELECT zone_id, ${DOW_EXPR} AS dow, ${cCols}, ${aCols}
         FROM crowding_attendance
         GROUP BY zone_id, dow`
      ),
      this.db.all<Record<string, unknown>>(
        `SELECT zone_id_from AS zone_id, ${DOW_EXPR} AS dow, ${pCols}
         FROM movements
         WHERE zone_id_from != zone_id_to
         GROUP BY zone_id_from, dow`
      ),
      this.db.all<Record<string, unknown>>(
        `SELECT zone_id_to AS zone_id, ${DOW_EXPR} AS dow, ${pCols}
         FROM movements
         WHERE zone_id_from != zone_id_to
         GROUP BY zone_id_to, dow`
      ),
      this.db.all<Record<string, unknown>>(
        `SELECT ${DOW_EXPR} AS dow, ${mCols}
         FROM movements
         WHERE zone_id_from != zone_id_to
         GROUP BY dow`
      ),
    ]);

    const caDayCounts = new Array<number>(7).fill(0);
    for (const r of caDayRows) {
      const dow = Number(r.dow);
      if (dow >= 0 && dow < 7) caDayCounts[dow] = Number(r.cnt) || 0;
    }

    const movDayCounts = new Array<number>(7).fill(0);
    for (const r of movDayRows) {
      const dow = Number(r.dow);
      if (dow >= 0 && dow < 7) movDayCounts[dow] = Number(r.cnt) || 0;
    }

    const zones: Record<string, WeekdayZoneProfile> = {};
    const ensureZone = (zoneId: string): WeekdayZoneProfile => {
      let z = zones[zoneId];
      if (!z) {
        z = { c: emptySevenBy24(), a: emptySevenBy24(), f: emptySevenBy24() };
        zones[zoneId] = z;
      }
      return z;
    };

    for (const r of caRows) {
      const zoneId = String(r.zone_id ?? "");
      const dow = Number(r.dow);
      if (!zoneId || dow < 0 || dow > 6) continue;
      const z = ensureZone(zoneId);
      const cArr = z.c[dow]!;
      const aArr = z.a[dow]!;
      for (let h = 0; h < 24; h++) {
        const slot = HOUR_SLOTS[h]!;
        cArr[h] = roundInt(Number(r[`c${slot}`]));
        aArr[h] = roundInt(Number(r[`a${slot}`]));
      }
    }

    // Accumulate inflow + outflow sums per (zone, dow, hour), then divide by `2 * movDayCount`
    const flowSums = new Map<string, number[][]>();
    const accumulateFlow = (rows: Record<string, unknown>[]) => {
      for (const r of rows) {
        const zoneId = String(r.zone_id ?? "");
        const dow = Number(r.dow);
        if (!zoneId || dow < 0 || dow > 6) continue;
        let mat = flowSums.get(zoneId);
        if (!mat) {
          mat = emptySevenBy24();
          flowSums.set(zoneId, mat);
        }
        const rowArr = mat[dow]!;
        for (let h = 0; h < 24; h++) {
          const slot = HOUR_SLOTS[h]!;
          const v = Number(r[`p${slot}`]);
          if (Number.isFinite(v) && v > 0) rowArr[h] = (rowArr[h] ?? 0) + v;
        }
      }
    };

    accumulateFlow(outRows);
    accumulateFlow(inRows);

    for (const [zoneId, mat] of flowSums.entries()) {
      const z = ensureZone(zoneId);
      for (let dow = 0; dow < 7; dow++) {
        const days = movDayCounts[dow] ?? 0;
        if (days <= 0) continue;
        const src = mat[dow]!;
        const dst = z.f[dow]!;
        for (let h = 0; h < 24; h++) {
          dst[h] = round1((src[h] ?? 0) / (2 * days));
        }
      }
    }

    // Build citywide 7x24 averages (crowding, attendance, movements, median travel time)
    const cityC = emptySevenBy24();
    const cityA = emptySevenBy24();
    const cityM = emptySevenBy24();
    const cityMed = emptySevenBy24();

    for (const z of Object.values(zones)) {
      for (let dow = 0; dow < 7; dow++) {
        const zc = z.c[dow]!;
        const za = z.a[dow]!;
        const cc = cityC[dow]!;
        const ca = cityA[dow]!;
        for (let h = 0; h < 24; h++) {
          cc[h] = (cc[h] ?? 0) + (zc[h] ?? 0);
          ca[h] = (ca[h] ?? 0) + (za[h] ?? 0);
        }
      }
    }

    const cityOutSums = emptySevenBy24();
    for (const r of outRows) {
      const dow = Number(r.dow);
      if (dow < 0 || dow > 6) continue;
      const dst = cityOutSums[dow]!;
      for (let h = 0; h < 24; h++) {
        const slot = HOUR_SLOTS[h]!;
        const v = Number(r[`p${slot}`]);
        if (Number.isFinite(v) && v > 0) dst[h] = (dst[h] ?? 0) + v;
      }
    }
    for (let dow = 0; dow < 7; dow++) {
      const days = movDayCounts[dow] ?? 0;
      if (days <= 0) continue;
      for (let h = 0; h < 24; h++) {
        cityM[dow]![h] = roundInt((cityOutSums[dow]![h] ?? 0) / days);
      }
    }
    for (const r of cityMedRows) {
      const dow = Number(r.dow);
      if (dow < 0 || dow > 6) continue;
      for (let h = 0; h < 24; h++) {
        const slot = HOUR_SLOTS[h]!;
        cityMed[dow]![h] = roundInt(Number(r[`m${slot}`]));
      }
    }

    return {
      generatedAt: new Date().toISOString(),
      dayCounts: caDayCounts,
      city: { c: cityC, a: cityA, m: cityM, med: cityMed },
      zones,
    };
  }

  async computeArcProfiles(dow: number): Promise<WeekdayArcsPayload> {
    const cleanDow = Math.max(0, Math.min(6, Math.trunc(dow)));
    const sqliteW = (cleanDow + 1) % 7;

    const pCols = HOUR_SLOTS.map((h) => `SUM(tot_pass_${h}) AS p${h}`).join(", ");
    const mCols = HOUR_SLOTS.map((h) => `AVG(NULLIF(percentile_50_${h}, 0)) AS m${h}`).join(", ");

    const [dayRow, pairRows] = await Promise.all([
      this.db.first<{ cnt: number }>(
        `SELECT COUNT(DISTINCT date) AS cnt
         FROM movements
         WHERE CAST(strftime('%w', date) AS INTEGER) = ?`,
        [sqliteW]
      ),
      this.db.all<Record<string, unknown>>(
        `SELECT zone_id_from, zone_id_to, ${pCols}, ${mCols}
         FROM movements
         WHERE CAST(strftime('%w', date) AS INTEGER) = ?
           AND zone_id_from != zone_id_to
         GROUP BY zone_id_from, zone_id_to`,
        [sqliteW]
      ),
    ]);

    const dayCount = Math.max(0, Number(dayRow?.cnt) || 0);
    const pairs: Record<string, WeekdayArcProfile> = {};

    if (dayCount > 0) {
      for (const r of pairRows) {
        const fromId = String(r.zone_id_from ?? "");
        const toId = String(r.zone_id_to ?? "");
        if (!fromId || !toId || fromId === toId) continue;

        const p = new Array<number>(24).fill(0);
        const m = new Array<number>(24).fill(0);
        let anyPositive = false;

        for (let h = 0; h < 24; h++) {
          const slot = HOUR_SLOTS[h]!;
          const avgP = round1((Number(r[`p${slot}`]) || 0) / dayCount);
          const avgM = roundInt(Number(r[`m${slot}`]) || 0);
          p[h] = avgP;
          m[h] = avgM;
          if (avgP > 0 || avgM > 0) anyPositive = true;
        }

        if (anyPositive) {
          pairs[`${fromId}|${toId}`] = { p, m };
        }
      }
    }

    return {
      dow: cleanDow,
      generatedAt: new Date().toISOString(),
      dayCount,
      pairs,
    };
  }
}

export function weekdayZonesR2Key(): string {
  return "profiles/weekday_zones.json";
}

export function weekdayArcsR2Key(dow: number): string {
  return `profiles/weekday_arcs_${Math.max(0, Math.min(6, Math.trunc(dow)))}.json`;
}

export async function putWeekdayZonesToR2(
  bucket: R2Bucket,
  payload: WeekdayZonesPayload
): Promise<void> {
  await bucket.put(weekdayZonesR2Key(), JSON.stringify(payload), {
    httpMetadata: {
      contentType: "application/json; charset=utf-8",
      cacheControl: "public, max-age=3600, s-maxage=604800",
    },
  });
}

export async function putWeekdayArcsToR2(
  bucket: R2Bucket,
  payload: WeekdayArcsPayload
): Promise<void> {
  await bucket.put(weekdayArcsR2Key(payload.dow), JSON.stringify(payload), {
    httpMetadata: {
      contentType: "application/json; charset=utf-8",
      cacheControl: "public, max-age=3600, s-maxage=604800",
    },
  });
}
