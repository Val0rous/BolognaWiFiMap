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
  areas: FetchAreasResult | null;
  crowdingAttendance: FetchCrowdingAttendanceResult;
  movements: FetchMovementsResult;
}

/**
 * Worker-safe daily incremental sync (used by Cloudflare Cron Trigger & POST /api/sync).
 * Makes only ~4 HTTP requests total, well inside Cloudflare Workers Free tier limits.
 * Skips redundant area upserts when `syncAreas: false`, but automatically runs `fetchAreas`
 * and retries any dataset that encounters an unknown zone_id.
 */
export async function runIncrementalSync(
    db: DatabaseHelper,
    options: { sinceDate?: string; syncAreas?: boolean; logger?: (msg: string) => void } = {}
): Promise<SyncSummary> {
  const shouldSyncAreas = options.syncAreas ?? true;
  let areas: FetchAreasResult | null = shouldSyncAreas
      ? await fetchAreas(db, { includeHistorical: false, logger: options.logger })
      : null;

  // Fetch crowding+attendance and movements in parallel!
  let [crowdingAttendance, movements] = await Promise.all([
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

  // Self-heal: if areas sync was skipped and OpenData introduced a new zone_id,
  // sync areas now and re-run only the dataset(s) that skipped unknown zones.
  if (
      !shouldSyncAreas &&
      (crowdingAttendance.skippedUnknownZones > 0 || movements.skippedUnknownZones > 0)
  ) {
    areas = await fetchAreas(db, { includeHistorical: false, logger: options.logger });
    if (crowdingAttendance.skippedUnknownZones > 0) {
      crowdingAttendance = await fetchCrowdingAttendance(db, {
        mode: "incremental",
        sinceDate: options.sinceDate,
        logger: options.logger,
      });
    }
    if (movements.skippedUnknownZones > 0) {
      movements = await fetchMovements(db, {
        mode: "incremental",
        sinceDate: options.sinceDate,
        logger: options.logger,
      });
    }
  }

  return { areas, crowdingAttendance, movements };
}
