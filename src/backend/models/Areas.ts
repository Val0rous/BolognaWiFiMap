import type { SqlAdapter, SqlStatement } from "@backend/utils/DatabaseHelper";
import type { Area, LatLngTuple } from "@shared/types";
import type { CoordinatesModel } from "./Coordinates";

export interface AreaInput {
  zoneId: string;
  zoneName: string;
  latitude: number;
  longitude: number;
}

interface AreaRow {
  zone_id: string;
  zone_name: string;
  geo_point_2d_lat: number;
  geo_point_2d_lon: number;
}

/**
 * Translated from legacy/src/backend/models/Areas.php
 */
export class AreasModel {
  constructor(
    private readonly db: SqlAdapter,
    private readonly coordinates: CoordinatesModel
  ) {}

  private buildInsertStatement(area: AreaInput): SqlStatement {
    return {
      sql: `INSERT INTO areas (zone_id, zone_name, geo_point_2d_lat, geo_point_2d_lon)
            VALUES (?, ?, ?, ?)
            ON CONFLICT(zone_id) DO UPDATE SET
              zone_name = excluded.zone_name,
              geo_point_2d_lat = excluded.geo_point_2d_lat,
              geo_point_2d_lon = excluded.geo_point_2d_lon
            WHERE areas.zone_name != excluded.zone_name
               OR areas.geo_point_2d_lat != excluded.geo_point_2d_lat
               OR areas.geo_point_2d_lon != excluded.geo_point_2d_lon`,
      params: [area.zoneId, area.zoneName, area.latitude, area.longitude],
    };
  }

  async addArea(
    zoneId: string,
    zoneName: string,
    latitude: number,
    longitude: number
  ): Promise<void> {
    const stmt = this.buildInsertStatement({ zoneId, zoneName, latitude, longitude });
    await this.db.run(stmt.sql, stmt.params);
  }

  async addAreasBatch(areas: AreaInput[]): Promise<number> {
    return this.db.batch(areas.map((a) => this.buildInsertStatement(a)));
  }

  /**
   * Get all areas together with their ordered coordinate lists.
   * Optimized from N+1 queries in PHP to 2 bulk queries in SQLite/D1.
   */
  async getAllAreas(): Promise<Area[]> {
    const [areaRows, coordsByZone] = await Promise.all([
      this.db.all<AreaRow>(
        "SELECT zone_id, zone_name, geo_point_2d_lat, geo_point_2d_lon FROM areas ORDER BY zone_id"
      ),
      this.coordinates.getAllCoordinatesGrouped(),
    ]);

    return areaRows.map((row) => ({
      zone_id: row.zone_id,
      zone_name: row.zone_name,
      latitude: Number(row.geo_point_2d_lat),
      longitude: Number(row.geo_point_2d_lon),
      coordinates: coordsByZone.get(row.zone_id) ?? ([] as LatLngTuple[]),
    }));
  }

  /** Returns empty array if nothing is found */
  async getAllZoneIds(): Promise<string[]> {
    const rows = await this.db.all<{ zone_id: string }>("SELECT zone_id FROM areas");
    return rows.map((r) => r.zone_id);
  }
}
