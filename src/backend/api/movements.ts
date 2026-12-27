import { Hono } from "hono";
import { DatabaseHelper } from "@backend/utils/DatabaseHelper";
import { addDays, isValidIsoDate, todayIsoDate } from "@backend/utils/utils";
import type { WorkerEnv } from "@backend/index";
import type { ApiResponse, MovementsMedians } from "@shared/types";

/**
 * Read-only GET endpoint for daily O-D movements & median travel times (`?date=YYYY-MM-DD`).
 */
export const movementsRoute = new Hono<{ Bindings: WorkerEnv }>();

movementsRoute.get("/", async (c) => {
  const date = c.req.query("date");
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
});
