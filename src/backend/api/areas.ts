import { Hono } from "hono";
import { DatabaseHelper } from "@backend/utils/DatabaseHelper";
import type { WorkerEnv } from "@backend/index";
import type { ApiResponse, Area } from "@shared/types";

/**
 * Read-only GET endpoint for Bologna's 81 Wi-Fi coverage areas and polygon coordinates.
 */
export const areasRoute = new Hono<{ Bindings: WorkerEnv }>();

areasRoute.get("/", async (c) => {
  try {
    const db = DatabaseHelper.fromD1(c.env.DB);
    const areas = await db.getAllAreas();
    c.header("Cache-Control", "public, max-age=3600, s-maxage=86400");
    return c.json<ApiResponse<Area[]>>({ success: true, results: areas });
  } catch (error) {
    const message = error instanceof Error ? error.message : "Unknown error";
    return c.json<ApiResponse<Area[]>>({ success: false, message }, 500);
  }
});
