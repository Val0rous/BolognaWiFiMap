import { Hono, type Context } from "hono";
import { DatabaseHelper } from "@backend/utils/DatabaseHelper";
import { addDays, isValidIsoDate, todayIsoDate } from "@backend/utils/utils";
import type { WorkerEnv } from "@backend/index";
import type { ApiResponse, CrowdingAttendance } from "@shared/types";

/**
 * Translated from legacy/src/backend/api/crowding_attendance.php
 * Supports GET (?date=YYYY-MM-DD) and POST ({ "date": "YYYY-MM-DD" }).
 */
export const crowdingAttendanceRoute = new Hono<{ Bindings: WorkerEnv }>();

async function extractDate(c: Context<{ Bindings: WorkerEnv }>): Promise<string | null> {
  const queryDate = c.req.query("date");
  if (queryDate) return queryDate;

  if (c.req.method === "POST") {
    const contentType = c.req.header("content-type") ?? "";
    if (contentType.includes("application/json")) {
      const body = await c.req.json<{ date?: string }>().catch(() => null);
      if (body?.date) return body.date;
    } else if (contentType.includes("application/x-www-form-urlencoded")) {
      const body = await c.req.parseBody();
      if (typeof body["date"] === "string") return body["date"];
    }
  }
  return null;
}

async function handleCrowdingAttendance(c: Context<{ Bindings: WorkerEnv }>) {
  const date = await extractDate(c);
  if (!date) {
    return c.json<ApiResponse<CrowdingAttendance>>(
      { success: false, message: "Date parameter is required." },
      400
    );
  }
  if (!isValidIsoDate(date)) {
    return c.json<ApiResponse<CrowdingAttendance>>(
      { success: false, message: "Invalid date format. Expected YYYY-MM-DD." },
      400
    );
  }

  try {
    const db = DatabaseHelper.fromD1(c.env.DB);
    const results = await db.getCrowdingAttendance(date);
    const hasData =
      Object.keys(results.crowding).length > 0 || Object.keys(results.attendance).length > 0;
    // Historical dates strictly older than 4 days with data are immutable; never long-cache empty responses
    const isHistorical = hasData && date < addDays(todayIsoDate(), -4);
    c.header(
      "Cache-Control",
      isHistorical
        ? "public, max-age=86400, s-maxage=604800"
        : "public, max-age=300, s-maxage=1800"
    );
    return c.json<ApiResponse<CrowdingAttendance>>({ success: true, results });
  } catch (error) {
    const message = error instanceof Error ? error.message : "Unknown error";
    return c.json<ApiResponse<CrowdingAttendance>>({ success: false, message }, 500);
  }
}

crowdingAttendanceRoute.get("/", handleCrowdingAttendance);
crowdingAttendanceRoute.post("/", handleCrowdingAttendance);
