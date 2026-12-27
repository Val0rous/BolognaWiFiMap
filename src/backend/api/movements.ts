import { Hono, type Context } from "hono";
import { DatabaseHelper } from "@backend/utils/DatabaseHelper";
import { addDays, isValidIsoDate, todayIsoDate } from "@backend/utils/utils";
import type { WorkerEnv } from "@backend/index";
import type { ApiResponse, MovementsMedians } from "@shared/types";

/**
 * Translated from legacy/src/backend/api/movements.php
 * Supports GET (?date=YYYY-MM-DD) and POST ({ "date": "YYYY-MM-DD" }).
 */
export const movementsRoute = new Hono<{ Bindings: WorkerEnv }>();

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

async function handleMovements(c: Context<{ Bindings: WorkerEnv }>) {
  const date = await extractDate(c);
  if (!date) {
    return c.json<ApiResponse<MovementsMedians>>(
      { success: false, message: "Date parameter is required." },
      400
    );
  }
  if (!isValidIsoDate(date)) {
    return c.json<ApiResponse<MovementsMedians>>(
      { success: false, message: "Invalid date format. Expected YYYY-MM-DD." },
      400
    );
  }

  try {
    const db = DatabaseHelper.fromD1(c.env.DB);
    const results = await db.getMovements(date);
    const hasData =
      Object.keys(results.tot_pass).length > 0 || Object.keys(results.percentile_50).length > 0;
    // Movements publish 3-4 days behind; only long-cache non-empty dates strictly older than 4 days
    const isHistorical = hasData && date < addDays(todayIsoDate(), -4);
    c.header(
      "Cache-Control",
      isHistorical
        ? "public, max-age=86400, s-maxage=604800"
        : "public, max-age=300, s-maxage=1800"
    );
    return c.json<ApiResponse<MovementsMedians>>({ success: true, results });
  } catch (error) {
    const message = error instanceof Error ? error.message : "Unknown error";
    return c.json<ApiResponse<MovementsMedians>>({ success: false, message }, 500);
  }
}

movementsRoute.get("/", handleMovements);
movementsRoute.post("/", handleMovements);
