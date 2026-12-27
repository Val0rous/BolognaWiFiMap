import { Hono } from "hono";
import { cache } from "hono/cache";
import { cors } from "hono/cors";
import { areasRoute } from "@backend/api/areas";
import { crowdingAttendanceRoute } from "@backend/api/crowding_attendance";
import { movementsRoute } from "@backend/api/movements";
import { yearlyRoute } from "@backend/api/yearly";
import { runIncrementalSync } from "@backend/controllers/sync";
import { fetchYearlyWeatherFromOpenMeteo, putYearlyWeatherToR2 } from "@backend/models/WeatherData";
import { putWeekdayArcsToR2, putWeekdayZonesToR2 } from "@backend/models/WeekdayProfiles";
import { putAllYearlyStatsToR2 } from "@backend/models/YearlyStats";
import { DatabaseHelper } from "@backend/utils/DatabaseHelper";
import type { ApiResponse, DateRangeMetadata } from "@shared/types";

export interface WorkerEnv {
  DB: D1Database;
  /** R2 bucket `bologna-stats` (served directly at `bologna-stats.valorous.dev` and bound for cron updates & `/api/yearly` fallback) */
  STATS?: R2Bucket;
  /** Optional secret token for manual POST /api/sync triggers (set via `wrangler secret put SYNC_API_TOKEN`) */
  SYNC_API_TOKEN?: string;
}

async function refreshCurrentYearStats(db: DatabaseHelper, statsBucket?: R2Bucket): Promise<number[]> {
  if (!statsBucket) return [];
  const now = new Date();
  const currentYear = now.getUTCFullYear();
  const yearsToRefresh = [currentYear];
  // During the first 7 days of January, also refresh the previous year for Dec 29-31 late arrivals
  if (now.getUTCMonth() === 0 && now.getUTCDate() <= 7) {
    yearsToRefresh.push(currentYear - 1);
  }

  for (const year of yearsToRefresh) {
    const allSlots = await db.getAllYearlyStatsForYear(year);
    if (allSlots.max.dates.length > 0) {
      await putAllYearlyStatsToR2(statsBucket, allSlots);
    }
  }
  return yearsToRefresh;
}

async function refreshWeekdayProfiles(db: DatabaseHelper, statsBucket?: R2Bucket): Promise<boolean> {
  if (!statsBucket) return false;
  const { zones, arcs } = await db.getAllWeekdayProfiles();
  const uploads: Promise<void>[] = [];
  if (Object.keys(zones.zones).length > 0) {
    uploads.push(putWeekdayZonesToR2(statsBucket, zones));
  }
  for (const arc of arcs) {
    if (arc.dayCount > 0) {
      uploads.push(putWeekdayArcsToR2(statsBucket, arc));
    }
  }
  await Promise.all(uploads);
  return true;
}

async function refreshCurrentYearWeather(statsBucket?: R2Bucket): Promise<number[]> {
  if (!statsBucket) return [];
  const now = new Date();
  const currentYear = now.getUTCFullYear();
  const years = [currentYear];
  if (now.getUTCMonth() === 0 && now.getUTCDate() <= 10) {
    years.push(currentYear - 1);
  }
  const refreshed: number[] = [];
  for (const year of years) {
    try {
      const payload = await fetchYearlyWeatherFromOpenMeteo(year);
      if (Object.keys(payload.days).length > 0) {
        await putYearlyWeatherToR2(statsBucket, payload);
        refreshed.push(year);
      }
    } catch (err) {
      console.warn(`Failed to refresh weather/${year}.json in R2:`, err);
    }
  }
  return refreshed;
}

const app = new Hono<{ Bindings: WorkerEnv }>();

app.use(
  "/api/*",
  cors({
    origin: "*",
    allowMethods: ["GET", "POST", "OPTIONS"],
    allowHeaders: ["Content-Type", "Authorization", "X-Requested-With", "X-Bologna-Client"],
  })
);

// Cloudflare Edge cache (per-PoP, Free plan) for read-only GET API endpoints.
// Respects each route's Cache-Control `s-maxage` / `max-age` header and skips POST, /api/health, and /api/sync.
const edgeCache = cache({
  cacheName: "bwfm-edge-v1",
  wait: false,
});

for (const path of [
  "/api/metadata",
  "/api/areas",
  "/api/crowding_attendance",
  "/api/movements",
  "/api/yearly",
]) {
  app.get(path, edgeCache);
}


// Core translated API routes (mirroring legacy PHP endpoints) + precomputed yearly stats
app.route("/api/areas", areasRoute);
app.route("/api/crowding_attendance", crowdingAttendanceRoute);
app.route("/api/movements", movementsRoute);
app.route("/api/yearly", yearlyRoute);

// Health check & DB row count overview
app.get("/api/health", async (c) => {
  try {
    const db = DatabaseHelper.fromD1(c.env.DB);
    const [counts, ranges] = await Promise.all([db.getRowCounts(), db.getDateRanges()]);
    return c.json({
      success: true,
      results: {
        status: "ok",
        counts,
        ranges,
      },
    });
  } catch (error) {
    const message = error instanceof Error ? error.message : "Unknown error";
    return c.json({ success: false, message }, 500);
  }
});

// Date ranges metadata (ready for TimeMachine slider & dynamic initial date)
app.get("/api/metadata", async (c) => {
  try {
    const db = DatabaseHelper.fromD1(c.env.DB);
    const ranges = await db.getDateRanges();
    c.header("Cache-Control", "public, max-age=300, s-maxage=1800");
    return c.json<ApiResponse<DateRangeMetadata>>({ success: true, results: ranges });
  } catch (error) {
    const message = error instanceof Error ? error.message : "Unknown error";
    return c.json<ApiResponse<DateRangeMetadata>>({ success: false, message }, 500);
  }
});

// Optional manual incremental sync endpoint (protected by SYNC_API_TOKEN if configured)
app.post("/api/sync", async (c) => {
  const expectedToken = c.env.SYNC_API_TOKEN;
  if (expectedToken) {
    const authHeader = c.req.header("authorization");
    const provided = authHeader?.startsWith("Bearer ") ? authHeader.slice(7) : null;
    if (provided !== expectedToken) {
      return c.json({ success: false, message: "Unauthorized" }, 401);
    }
  }

  try {
    const db = DatabaseHelper.fromD1(c.env.DB);
    const summary = await runIncrementalSync(db);
    const refreshedYears = await refreshCurrentYearStats(db, c.env.STATS);
    const refreshedWeekdays =
      c.req.query("weekdays") === "1" ? await refreshWeekdayProfiles(db, c.env.STATS) : false;
    const refreshedWeather =
      c.req.query("weather") === "1" ? await refreshCurrentYearWeather(c.env.STATS) : [];
    return c.json({
      success: true,
      results: { ...summary, refreshedYearlyStats: refreshedYears, refreshedWeekdays, refreshedWeather },
    });
  } catch (error) {
    const message = error instanceof Error ? error.message : "Unknown error";
    return c.json({ success: false, message }, 500);
  }
});

export default {
  fetch: app.fetch,

  /**
   * Cloudflare Cron Trigger handler (configured in wrangler.jsonc: 06:00 & 09:30 UTC).
   */
  async scheduled(
      _controller: ScheduledController,
      env: WorkerEnv,
      ctx: ExecutionContext
  ): Promise<void> {
    const db = DatabaseHelper.fromD1(env.DB);
    ctx.waitUntil(
        (async () => {
          const now = new Date();
          const isSecondRun = now.getUTCHours() >= 9;
          const isWeeklyWindow = now.getUTCDay() === 0 && isSecondRun;

          const beforeRanges = await db.getDateRanges();
          const summary = await runIncrementalSync(db, { syncAreas: isWeeklyWindow });
          const afterRanges = await db.getDateRanges();

          const hasNewDate =
              afterRanges.crowding_attendance.max_date !== beforeRanges.crowding_attendance.max_date ||
              afterRanges.movements.max_date !== beforeRanges.movements.max_date;

          // Refresh yearly R2 stats when a new date arrives, or once daily on the 09:30 UTC run
          // to capture any late 1-day-overlap partial fills without scanning twice unnecessarily.
          const refreshedYears =
              hasNewDate || isSecondRun ? await refreshCurrentYearStats(db, env.STATS) : [];

          // Refresh multi-year weekday histograms once per week (Sunday 09:30 UTC cron)
          const refreshedWeekdays = isWeeklyWindow
              ? await refreshWeekdayProfiles(db, env.STATS)
              : false;

          // Refresh current year's hourly weather in R2 once per day (06:00 UTC cron)
          const refreshedWeather = !isSecondRun
              ? await refreshCurrentYearWeather(env.STATS)
              : [];

          console.log(
              "Daily scheduled sync finished:",
              JSON.stringify({
                ...summary,
                hasNewDate,
                refreshedYearlyStats: refreshedYears,
                refreshedWeekdays,
                refreshedWeather,
              })
          );
        })()
    );
  },
} satisfies ExportedHandler<WorkerEnv>;
