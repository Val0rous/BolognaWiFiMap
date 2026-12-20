import {
  fetchAreas,
  type FetchAreasResult,
} from "@backend/integrations/areas_coordinates";
import {
  fetchCrowdingAttendance,
  type FetchCrowdingAttendanceResult,
} from "@backend/integrations/crowding_attendance";
import {
  fetchMovements,
  type FetchMovementsResult,
} from "@backend/integrations/movements";
import type { DatabaseHelper } from "@backend/utils/DatabaseHelper";

export interface SyncSummary {
  areas: FetchAreasResult;
  crowdingAttendance: FetchCrowdingAttendanceResult;
  movements: FetchMovementsResult;
}

/**
 * Worker-safe daily incremental sync (used by Cloudflare Cron Trigger & POST /api/sync).
 * Makes only ~4 HTTP requests total, well inside Cloudflare Workers Free tier limits.
 */
export async function runIncrementalSync(
  db: DatabaseHelper,
  options: { sinceDate?: string; logger?: (msg: string) => void } = {}
): Promise<SyncSummary> {
  const areas = await fetchAreas(db, {
    includeHistorical: false,
    logger: options.logger,
  });

  // Fetch crowding+attendance and movements in parallel!
  const [crowdingAttendance, movements] = await Promise.all([
    fetchCrowdingAttendance(db, {
      mode: "incremental",
      sinceDate: options.sinceDate,
      logger: options.logger,
    }),
    fetchMovements(db, {
      mode: "incremental",
      sinceDate: options.sinceDate,
      logger: options.logger,
    }),
  ]);

  return { areas, crowdingAttendance, movements };
}
