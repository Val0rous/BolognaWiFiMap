import { Hono } from "hono";
import type { WorkerEnv } from "@backend/index";
import { DatabaseHelper } from "@backend/utils/DatabaseHelper";
import {
  isValidYearlySlot,
  putYearlyStatsToR2,
  yearlyStatsR2Key,
} from "@backend/models/YearlyStats";
import type { ApiResponse, YearlyStatsPayload, YearlyStatsSlot } from "@shared/types";

export const yearlyRoute = new Hono<{ Bindings: WorkerEnv }>();

/**
 * GET /api/yearly?year=YYYY&slot=max|00..23
 *
 * Serves precomputed yearly rollups from the private `bologna-stats` R2 bucket (`yearly/YYYY/{slot}.json`)
 * with 0 D1 reads on hit. Falls back seamlessly to D1 when an object hasn't been uploaded yet (e.g., local dev).
 * Only discrete integer hours ("00".."23") or "max" are accepted (no interpolation).
 */
yearlyRoute.get("/", async (c) => {
  const yearParam = c.req.query("year");
  const slotParam = c.req.query("slot") ?? "max";
  const currentYear = new Date().getUTCFullYear();
  const year = yearParam ? Number.parseInt(yearParam, 10) : currentYear;

  if (!Number.isInteger(year) || year < 2021 || year > currentYear + 1) {
    return c.json<ApiResponse<YearlyStatsPayload>>(
      { success: false, message: "Invalid year parameter (expected 2021..present)" },
      400
    );
  }

  if (!isValidYearlySlot(slotParam)) {
    return c.json<ApiResponse<YearlyStatsPayload>>(
      { success: false, message: "Invalid slot parameter (expected 'max' or '00'..'23')" },
      400
    );
  }

  const slot: YearlyStatsSlot = slotParam;
  const isHistorical = year < currentYear;
  const cacheHeader = isHistorical
    ? "public, max-age=3600, s-maxage=604800"
    : "public, max-age=1800, s-maxage=43200";

  try {
    // 1. Primary path: read precompiled slice JSON straight from private R2 `bologna-stats` (0 D1 reads).
    // Automatically fall through & refresh if a legacy pre-v2 slice is missing per-pair `pairs` data.
    if (c.env.STATS) {
      const obj = await c.env.STATS.get(yearlyStatsR2Key(year, slot));
      if (obj) {
        const rawJson = await obj.text();
        if (rawJson.includes('"pairs":')) {
          return new Response(`{"success":true,"results":${rawJson}}`, {
            status: 200,
            headers: {
              "Content-Type": "application/json; charset=utf-8",
              "Cache-Control": cacheHeader,
              "X-Stats-Source": "r2",
            },
          });
        }
      }
    }

    // 2. Fallback path: compute requested slot from D1 (local dev or before initial R2 upload)
    const db = DatabaseHelper.fromD1(c.env.DB);
    const payload = await db.getYearlyStats(year, slot);

    if (c.env.STATS && payload.dates.length > 0) {
      c.executionCtx.waitUntil(
        putYearlyStatsToR2(c.env.STATS, payload).catch((err) => {
          console.warn(`Failed to lazy-cache yearly/${year}/${slot}.json in R2:`, err);
        })
      );
    }

    c.header("Cache-Control", payload.dates.length > 0 ? cacheHeader : "public, max-age=300");
    c.header("X-Stats-Source", "d1-fallback");
    return c.json<ApiResponse<YearlyStatsPayload>>({ success: true, results: payload });
  } catch (error) {
    const message = error instanceof Error ? error.message : "Failed to load yearly statistics";
    return c.json<ApiResponse<YearlyStatsPayload>>({ success: false, message }, 500);
  }
});
