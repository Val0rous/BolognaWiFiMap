import type { SqlAdapter, SqlStatement } from "@backend/utils/DatabaseHelper";
import type { LatLngTuple } from "@shared/types";

export interface CoordinateInput {
  latitude: number;
  longitude: number;
  order: number;
  zoneId: string;
}

interface CoordinateRow {
  zone_id: string;
  latitude: number;
  longitude: number;
}

/**
 * Translated from legacy/src/backend/models/Coordinates.php
 */
export class CoordinatesModel {
  constructor(private readonly db: SqlAdapter) {}

  private buildInsertStatement(coord: CoordinateInput): SqlStatement {
    return {
      sql: `INSERT INTO coordinates (latitude, longitude, "order", zone_id)
            VALUES (?, ?, ?, ?)
            ON CONFLICT(zone_id, "order") DO UPDATE SET
              latitude = excluded.latitude,
              longitude = excluded.longitude
            WHERE coordinates.latitude != excluded.latitude
               OR coordinates.longitude != excluded.longitude`,
      params: [coord.latitude, coord.longitude, coord.order, coord.zoneId],
    };
  }

  async addCoordinate(
    latitude: number,
    longitude: number,
    order: number,
    zoneId: string
  ): Promise<void> {
    const stmt = this.buildInsertStatement({ latitude, longitude, order, zoneId });
    await this.db.run(stmt.sql, stmt.params);
  }

  async addCoordinatesBatch(coords: CoordinateInput[]): Promise<number> {
    return this.db.batch(coords.map((c) => this.buildInsertStatement(c)));
  }

  /** Get all coordinates from an area in the right order, as a list of [lat, lng] */
  async getCoordinates(zoneId: string): Promise<LatLngTuple[]> {
    const rows = await this.db.all<{ latitude: number; longitude: number }>(
      `SELECT latitude, longitude
       FROM coordinates
       WHERE zone_id = ?
       ORDER BY "order"`,
      [zoneId]
    );
    return rows.map((row) => [Number(row.latitude), Number(row.longitude)]);
  }

  /** Bulk fetch all coordinates grouped by zone_id in polygon vertex order */
  async getAllCoordinatesGrouped(): Promise<Map<string, LatLngTuple[]>> {
    const rows = await this.db.all<CoordinateRow>(
      `SELECT zone_id, latitude, longitude
       FROM coordinates
       ORDER BY zone_id, "order"`
    );
    const grouped = new Map<string, LatLngTuple[]>();
    for (const row of rows) {
      let list = grouped.get(row.zone_id);
      if (!list) {
        list = [];
        grouped.set(row.zone_id, list);
      }
      list.push([Number(row.latitude), Number(row.longitude)]);
    }
    return grouped;
  }
}
