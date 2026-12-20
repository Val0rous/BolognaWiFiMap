import type { AreaInput } from "@backend/models/Areas";
import type { CoordinateInput } from "@backend/models/Coordinates";
import type { DatabaseHelper } from "@backend/utils/DatabaseHelper";
import urls from "@backend/routes/urls.json";
import {
  convertToReadableTime,
  fetchJsonWithRetry,
  runWithConcurrency,
} from "@backend/utils/utils";

interface GeoShape {
  geometry?: {
    type?: string;
    coordinates?: number[][][] | number[][][][];
  };
}

interface ElencoAreaRecord {
  id: string;
  name: string;
  geo_point_2d?: { lat: number; lon: number };
  geo_shape?: GeoShape;
}

export interface FetchAreasOptions {
  /** Also scan historical 2021-2025 datasets for retired zones so foreign keys never fail. */
  includeHistorical?: boolean;
  concurrency?: number;
  logger?: (msg: string) => void;
}

export interface FetchAreasResult {
  totalAreas: number;
  addedAreas: number;
  addedCoordinates: number;
  elapsedSeconds: number;
}

function extractRing(shape?: GeoShape): [number, number][] {
  const geom = shape?.geometry;
  if (!geom || !geom.coordinates) return [];

  if (geom.type === "Polygon") {
    const ring = (geom.coordinates as number[][][])[0];
    return Array.isArray(ring) ? ring.map((c) => [c[1]!, c[0]!]) : [];
  }
  if (geom.type === "MultiPolygon") {
    const ring = (geom.coordinates as number[][][][])[0]?.[0];
    return Array.isArray(ring) ? ring.map((c) => [c[1]!, c[0]!]) : [];
  }
  return [];
}

function computeCentroid(ring: [number, number][]): { lat: number; lon: number } {
  if (ring.length === 0) return { lat: 44.4949, lon: 11.3426 };
  let sumLat = 0;
  let sumLon = 0;
  for (const [lat, lon] of ring) {
    sumLat += lat;
    sumLon += lon;
  }
  return { lat: sumLat / ring.length, lon: sumLon / ring.length };
}

/**
 * Translated & optimized from legacy/src/backend/integrations/areas_coordinates.php
 * Uses Bologna OpenData's `bolognawifi-elenco-aree-segnale/exports/json` (1 request for all areas)
 * and optionally scans historical datasets for retired zones during full backfill.
 */
export async function fetchAreas(
  db: DatabaseHelper,
  options: FetchAreasOptions = {}
): Promise<FetchAreasResult> {
  const startMs = Date.now();
  const log = options.logger ?? console.log;
  const concurrency = options.concurrency ?? 6;

  log("Fetching areas...");

  const existingZoneIds = new Set(await db.getAllZoneIds());
  const exportUrl = `${urls.base_url}/${urls.areas_dataset}/exports/json`;
  const records = await fetchJsonWithRetry<ElencoAreaRecord[]>(exportUrl);

  const areasToInsert: AreaInput[] = [];
  const coordsToInsert: CoordinateInput[] = [];
  const seenZoneIds = new Set<string>(existingZoneIds);

  for (const record of records) {
    if (!record.id || seenZoneIds.has(record.id)) continue;
    seenZoneIds.add(record.id);

    const ring = extractRing(record.geo_shape);
    const centroid = record.geo_point_2d ?? computeCentroid(ring);

    areasToInsert.push({
      zoneId: record.id,
      zoneName: record.name || record.id,
      latitude: centroid.lat,
      longitude: centroid.lon,
    });

    ring.forEach(([lat, lon], index) => {
      coordsToInsert.push({
        latitude: lat,
        longitude: lon,
        order: index,
        zoneId: record.id,
      });
    });
  }

  // Optionally discover retired zones from historical datasets (2021-2025)
  if (options.includeHistorical) {
    log("Scanning historical datasets for any retired zone IDs...");
    const missingZones = new Map<
      string,
      { dataset: string; zoneField: string; nameField: string; shapeField: string }
    >();

    const historicalSources = [
      ...urls.historical.crowding,
      ...urls.historical.attendance,
    ];

    await runWithConcurrency(historicalSources, concurrency, async (src) => {
      const groupUrl =
        `${urls.base_url}/${src.dataset}/records` +
        `?select=${encodeURIComponent(src.zoneField)}` +
        `&group_by=${encodeURIComponent(src.zoneField)}` +
        `&limit=100`;
      try {
        const res = await fetchJsonWithRetry<{ results: Record<string, string>[] }>(groupUrl);
        for (const row of res.results) {
          const zId = row[src.zoneField];
          if (zId && !seenZoneIds.has(zId) && !missingZones.has(zId)) {
            missingZones.set(zId, src);
          }
        }
      } catch (err) {
        log(`Warning: could not scan historical zones from ${src.dataset}: ${String(err)}`);
      }
    });

    if (missingZones.size > 0) {
      log(`Found ${missingZones.size} retired historical zone(s) to fetch...`);
      const entries = Array.from(missingZones.entries());

      await runWithConcurrency(entries, concurrency, async ([zoneId, src]) => {
        const selectFields = `${src.zoneField},${src.nameField},${src.shapeField}`;
        const whereClause = `${src.zoneField}="${zoneId}"`;
        const recUrl =
          `${urls.base_url}/${src.dataset}/records` +
          `?select=${encodeURIComponent(selectFields)}` +
          `&where=${encodeURIComponent(whereClause)}` +
          `&limit=1`;
        try {
          const res = await fetchJsonWithRetry<{ results: Record<string, unknown>[] }>(recUrl);
          const item = res.results[0];
          if (!item) return;

          const zoneName = String(item[src.nameField] ?? zoneId);
          const ring = extractRing(item[src.shapeField] as GeoShape | undefined);
          const centroid = computeCentroid(ring);

          seenZoneIds.add(zoneId);
          areasToInsert.push({
            zoneId,
            zoneName,
            latitude: centroid.lat,
            longitude: centroid.lon,
          });
          ring.forEach(([lat, lon], index) => {
            coordsToInsert.push({
              latitude: lat,
              longitude: lon,
              order: index,
              zoneId,
            });
          });
        } catch (err) {
          log(`Warning: failed to fetch retired zone ${zoneId}: ${String(err)}`);
        }
      });
    }
  }

  if (areasToInsert.length > 0) {
    await db.addAreasBatch(areasToInsert);
  }
  if (coordsToInsert.length > 0) {
    await db.addCoordinatesBatch(coordsToInsert);
  }

  const elapsedSeconds = (Date.now() - startMs) / 1000;
  log(
    `Areas sync complete: +${areasToInsert.length} areas, +${coordsToInsert.length} coordinates ` +
      `(total known: ${seenZoneIds.size}) in ${convertToReadableTime(elapsedSeconds)}`
  );

  return {
    totalAreas: seenZoneIds.size,
    addedAreas: areasToInsert.length,
    addedCoordinates: coordsToInsert.length,
    elapsedSeconds,
  };
}
