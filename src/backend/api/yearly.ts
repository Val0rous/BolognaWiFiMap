import { Hono } from "hono";
import type { WorkerEnv } from "@backend/index";
import { DatabaseHelper } from "@backend/utils/DatabaseHelper";
import {
  fetchYearlyWeatherFromOpenMeteo,
  putYearlyWeatherToR2,
  yearlyWeatherR2Key,
} from "@backend/models/WeatherData";
import {
  putWeekdayArcsToR2,
  putWeekdayZonesToR2,
  weekdayArcsR2Key,
  weekdayZonesR2Key,
} from "@backend/models/WeekdayProfiles";
import {
  isValidYearlySlot,
  putYearlyStatsToR2,
  yearlyStatsR2Key,
} from "@backend/models/YearlyStats";
import type {
  ApiResponse,
  WeekdayArcsPayload,
  WeekdayZonesPayload,
  YearlyStatsPayload,
  YearlyStatsSlot,
  YearlyWeatherPayload,
} from "@shared/types";

export const yearlyRoute = new Hono<{ Bindings: WorkerEnv }>();

/**
 * GET /api/yearly?year=YYYY&slot=max|00..23
 *
 * Backward-compatible Worker route (used in local dev, older mobile builds, and 404 fallback
 * when a new year hasn't been populated yet). Production clients read raw JSON directly from
 * `https://bologna-stats.valorous.dev/{yearly,profiles,weather}/...` (0 Worker calls).
 * Only discrete integer hours ("00".."23") or "max" are accepted (no interpolation).
 */
yearlyRoute.get("/", async (c) => {
  // Optional historical hourly weather query served via the existing `/api/yearly` WAF-whitelisted route:
  //   GET /api/yearly?weather=YYYY
  const weatherParam = c.req.query("weather");
  if (weatherParam !== undefined) {
    const nowYear = new Date().getUTCFullYear();
    const weatherYear = Number.parseInt(weatherParam, 10);
    if (!Number.isInteger(weatherYear) || weatherYear < 2021 || weatherYear > nowYear + 1) {
      return c.json<ApiResponse<YearlyWeatherPayload>>(
        { success: false, message: "Invalid weather year parameter (expected 2021..present)" },
        400
      );
    }
    const isPastYear = weatherYear < nowYear;
    const weatherCacheHeader = isPastYear
      ? "public, max-age=3600, s-maxage=604800"
      : "public, max-age=1800, s-maxage=43200";
    try {
      if (c.env.STATS) {
        const obj = await c.env.STATS.get(yearlyWeatherR2Key(weatherYear));
        if (obj) {
          const rawJson = await obj.text();
          // Auto-refresh legacy R2 weather objects once if they predate European AQI (`q`) or feels-like (`f`) inclusion
          const hasAqi = weatherYear < 2023 || rawJson.includes('"q":');
          const hasFeelsLike = rawJson.includes('"f":');
          if (hasAqi && hasFeelsLike) {
            return new Response(`{"success":true,"results":${rawJson}}`, {
              status: 200,
              headers: {
                "Content-Type": "application/json; charset=utf-8",
                "Cache-Control": weatherCacheHeader,
                "X-Stats-Source": "r2",
              },
            });
          }
        }
      }
      const payload = await fetchYearlyWeatherFromOpenMeteo(weatherYear);
      const hasWeatherDays = Object.keys(payload.days).length > 0;
      if (c.env.STATS && hasWeatherDays) {
        c.executionCtx.waitUntil(
          putYearlyWeatherToR2(c.env.STATS, payload).catch((err) => {
            console.warn(`Failed to lazy-cache weather/${weatherYear}.json in R2:`, err);
          })
        );
      }
      c.header("Cache-Control", hasWeatherDays ? weatherCacheHeader : "public, max-age=300");
      c.header("X-Stats-Source", "open-meteo-fallback");
      return c.json<ApiResponse<YearlyWeatherPayload>>({ success: true, results: payload });
    } catch (error) {
      const message = error instanceof Error ? error.message : "Failed to load weather data";
      return c.json({ success: false, message }, 500);
    }
  }

  // Optional weekday profile queries served via the existing `/api/yearly` WAF-whitelisted route:
  //   GET /api/yearly?weekday=zones
  //   GET /api/yearly?weekday=arcs&dow=0..6
  const weekdayScope = c.req.query("weekday");
  if (weekdayScope === "zones" || weekdayScope === "arcs") {
    const profileCacheHeader = "public, max-age=3600, s-maxage=604800";
    try {
      if (weekdayScope === "zones") {
        if (c.env.STATS) {
          const obj = await c.env.STATS.get(weekdayZonesR2Key());
          if (obj) {
            const rawJson = await obj.text();
            if (rawJson.includes('"city":')) {
              return new Response(`{"success":true,"results":${rawJson}}`, {
                status: 200,
                headers: {
                  "Content-Type": "application/json; charset=utf-8",
                  "Cache-Control": profileCacheHeader,
                  "X-Stats-Source": "r2",
                },
              });
            }
          }
        }
        const db = DatabaseHelper.fromD1(c.env.DB);
        const payload = await db.getWeekdayZoneProfiles();
        const hasZones = Object.keys(payload.zones).length > 0;
        if (c.env.STATS && hasZones) {
          c.executionCtx.waitUntil(
            putWeekdayZonesToR2(c.env.STATS, payload).catch((err) => {
              console.warn("Failed to lazy-cache weekday_zones.json in R2:", err);
            })
          );
        }
        c.header("Cache-Control", hasZones ? profileCacheHeader : "public, max-age=300");
        c.header("X-Stats-Source", "d1-fallback");
        return c.json<ApiResponse<WeekdayZonesPayload>>({ success: true, results: payload });
      }

      const dowParam = c.req.query("dow");
      const dow = dowParam !== undefined ? Number.parseInt(dowParam, 10) : -1;
      if (!Number.isInteger(dow) || dow < 0 || dow > 6) {
        return c.json<ApiResponse<WeekdayArcsPayload>>(
          { success: false, message: "Invalid dow parameter (expected 0=Mon..6=Sun)" },
          400
        );
      }

      if (c.env.STATS) {
        const obj = await c.env.STATS.get(weekdayArcsR2Key(dow));
        if (obj) {
          const rawJson = await obj.text();
          return new Response(`{"success":true,"results":${rawJson}}`, {
            status: 200,
            headers: {
              "Content-Type": "application/json; charset=utf-8",
              "Cache-Control": profileCacheHeader,
              "X-Stats-Source": "r2",
            },
          });
        }
      }
      const db = DatabaseHelper.fromD1(c.env.DB);
      const payload = await db.getWeekdayArcProfiles(dow);
      if (c.env.STATS && payload.dayCount > 0) {
        c.executionCtx.waitUntil(
          putWeekdayArcsToR2(c.env.STATS, payload).catch((err) => {
            console.warn(`Failed to lazy-cache weekday_arcs_${dow}.json in R2:`, err);
          })
        );
      }
      c.header("Cache-Control", payload.dayCount > 0 ? profileCacheHeader : "public, max-age=300");
      c.header("X-Stats-Source", "d1-fallback");
      return c.json<ApiResponse<WeekdayArcsPayload>>({ success: true, results: payload });
    } catch (error) {
      const message = error instanceof Error ? error.message : "Failed to load weekday profiles";
      return c.json({ success: false, message }, 500);
    }
  }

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
