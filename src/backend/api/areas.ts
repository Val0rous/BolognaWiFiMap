import { Hono } from "hono";
import { DatabaseHelper } from "@backend/utils/DatabaseHelper";
import type { WorkerEnv } from "@backend/index";
import type { ApiResponse, Area } from "@shared/types";

/**
 * Translated from legacy/src/backend/api/areas.php
 * Supports both GET and POST (for backward compatibility with legacy frontend).
 */
export const areasRoute = new Hono<{ Bindings: WorkerEnv }>();

async function handleAreas(dbBinding: D1Database): Promise<ApiResponse<Area[]>> {
  const db = DatabaseHelper.fromD1(dbBinding);
  const areas = await db.getAllAreas();
  return { success: true, results: areas };
}

areasRoute.get("/", async (c) => {
  try {
    c.header("Cache-Control", "public, max-age=3600, s-maxage=86400");
    return c.json(await handleAreas(c.env.DB));
  } catch (error) {
    const message = error instanceof Error ? error.message : "Unknown error";
    return c.json<ApiResponse<Area[]>>({ success: false, message }, 500);
  }
});

areasRoute.post("/", async (c) => {
  try {
    c.header("Cache-Control", "public, max-age=3600");
    return c.json(await handleAreas(c.env.DB));
  } catch (error) {
    const message = error instanceof Error ? error.message : "Unknown error";
    return c.json<ApiResponse<Area[]>>({ success: false, message }, 500);
  }
});
