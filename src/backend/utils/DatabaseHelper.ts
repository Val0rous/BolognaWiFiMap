import { AreasModel, type AreaInput } from "@backend/models/Areas";
import { CoordinatesModel, type CoordinateInput } from "@backend/models/Coordinates";
import {
  CrowdingAttendanceModel,
  type CrowdingAttendanceInput,
} from "@backend/models/CrowdingAttendance";
import { MovementsModel, type MovementInput } from "@backend/models/Movements";
import { WeekdayProfilesModel } from "@backend/models/WeekdayProfiles";
import { YearlyStatsModel } from "@backend/models/YearlyStats";
import type {
  Area,
  CrowdingAttendance,
  DateRangeMetadata,
  HourlyData,
  LatLngTuple,
  MovementsMedians,
  WeekdayArcsPayload,
  WeekdayZonesPayload,
  YearlyStatsPayload,
  YearlyStatsSlot,
} from "@shared/types";

export type SqlValue = string | number | null;

export interface SqlStatement {
  sql: string;
  params?: SqlValue[];
}

/**
 * Minimal database adapter interface allowing DatabaseHelper to run identically
 * on Cloudflare D1 (Workers runtime) and local Node.js SQLite (CLI backfill script).
 */
export interface SqlAdapter {
  all<T>(sql: string, params?: SqlValue[]): Promise<T[]>;
  first<T>(sql: string, params?: SqlValue[]): Promise<T | null>;
  run(sql: string, params?: SqlValue[]): Promise<void>;
  batch(statements: SqlStatement[]): Promise<number>;
}

/**
 * Adapter wrapping Cloudflare D1Database.
 */
export class D1Adapter implements SqlAdapter {
  constructor(private readonly db: D1Database) {}

  async all<T>(sql: string, params: SqlValue[] = []): Promise<T[]> {
    const stmt = this.db.prepare(sql).bind(...params);
    const { results } = await stmt.all<T>();
    return results;
  }

  async first<T>(sql: string, params: SqlValue[] = []): Promise<T | null> {
    const stmt = this.db.prepare(sql).bind(...params);
    const row = await stmt.first<T>();
    return row ?? null;
  }

  async run(sql: string, params: SqlValue[] = []): Promise<void> {
    await this.db.prepare(sql).bind(...params).run();
  }

  async batch(statements: SqlStatement[]): Promise<number> {
    if (statements.length === 0) return 0;
    let totalChanges = 0;
    // Chunk D1 batches to stay comfortably under D1's per-batch limits
    const CHUNK_SIZE = 100;
    for (let i = 0; i < statements.length; i += CHUNK_SIZE) {
      const chunk = statements.slice(i, i + CHUNK_SIZE);
      const prepared = chunk.map((s) => this.db.prepare(s.sql).bind(...(s.params ?? [])));
      const results = await this.db.batch(prepared);
      for (const res of results) {
        totalChanges += Number(res.meta?.changes ?? 0);
      }
    }
    return totalChanges;
  }
}

/**
 * Unified database helper mirroring legacy/src/backend/utils/DatabaseHelper.php
 * (composing Areas, Coordinates, Movements, and CrowdingAttendance models).
 */
export class DatabaseHelper {
  private readonly areas: AreasModel;
  private readonly coordinates: CoordinatesModel;
  private readonly crowdingAttendance: CrowdingAttendanceModel;
  private readonly movements: MovementsModel;
  private readonly yearlyStats: YearlyStatsModel;
  private readonly weekdayProfiles: WeekdayProfilesModel;

  constructor(private readonly adapter: SqlAdapter) {
    this.coordinates = new CoordinatesModel(adapter);
    this.areas = new AreasModel(adapter, this.coordinates);
    this.crowdingAttendance = new CrowdingAttendanceModel(adapter);
    this.movements = new MovementsModel(adapter);
    this.yearlyStats = new YearlyStatsModel(adapter);
    this.weekdayProfiles = new WeekdayProfilesModel(adapter);
  }

  static fromD1(db: D1Database): DatabaseHelper {
    return new DatabaseHelper(new D1Adapter(db));
  }

  // --- Areas ---
  addArea(zoneId: string, zoneName: string, latitude: number, longitude: number): Promise<void> {
    return this.areas.addArea(zoneId, zoneName, latitude, longitude);
  }

  addAreasBatch(areas: AreaInput[]): Promise<number> {
    return this.areas.addAreasBatch(areas);
  }

  getAllAreas(): Promise<Area[]> {
    return this.areas.getAllAreas();
  }

  getAllZoneIds(): Promise<string[]> {
    return this.areas.getAllZoneIds();
  }

  // --- Coordinates ---
  addCoordinate(latitude: number, longitude: number, order: number, zoneId: string): Promise<void> {
    return this.coordinates.addCoordinate(latitude, longitude, order, zoneId);
  }

  addCoordinatesBatch(coords: CoordinateInput[]): Promise<number> {
    return this.coordinates.addCoordinatesBatch(coords);
  }

  getCoordinates(zoneId: string): Promise<LatLngTuple[]> {
    return this.coordinates.getCoordinates(zoneId);
  }

  // --- Crowding & Attendance ---
  addCrowdingAttendance(
    date: string,
    day: string,
    avgCrowding: HourlyData,
    avgAttendance: HourlyData,
    zoneId: string
  ): Promise<void> {
    return this.crowdingAttendance.addCrowdingAttendance(date, day, avgCrowding, avgAttendance, zoneId);
  }

  addCrowdingAttendanceBatch(rows: CrowdingAttendanceInput[]): Promise<number> {
    return this.crowdingAttendance.addCrowdingAttendanceBatch(rows);
  }

  getCrowdingAttendance(date: string): Promise<CrowdingAttendance> {
    return this.crowdingAttendance.getCrowdingAttendance(date);
  }

  getLastCrowdingAttendanceDate(): Promise<string | null> {
    return this.crowdingAttendance.getLastCrowdingAttendanceDate();
  }

  // --- Movements ---
  addMovement(
    date: string,
    day: string,
    fiftiethPercentile: HourlyData,
    totPass: HourlyData,
    zoneIdTo: string,
    zoneIdFrom: string
  ): Promise<void> {
    return this.movements.addMovement(date, day, fiftiethPercentile, totPass, zoneIdTo, zoneIdFrom);
  }

  addMovementsBatch(rows: MovementInput[]): Promise<number> {
    return this.movements.addMovementsBatch(rows);
  }

  getMovements(date: string): Promise<MovementsMedians> {
    return this.movements.getMovements(date);
  }

  getLastMovementsDate(): Promise<string | null> {
    return this.movements.getLastMovementsDate();
  }

  // --- Metadata & Health ---
  async getDateRanges(): Promise<DateRangeMetadata> {
    const [caRange, movRange] = await Promise.all([
      this.adapter.first<{ min_date: string | null; max_date: string | null }>(
        `SELECT
                (SELECT MIN(date) FROM crowding_attendance) AS min_date,
                (SELECT MAX(date) FROM crowding_attendance) AS max_date`
      ),
      this.adapter.first<{ min_date: string | null; max_date: string | null }>(
        `SELECT
                (SELECT MIN(date) FROM movements) AS min_date,
                (SELECT MAX(date) FROM movements) AS max_date`
      ),
    ]);

    return {
      crowding_attendance: {
        min_date: caRange?.min_date ?? null,
        max_date: caRange?.max_date ?? null,
      },
      movements: {
        min_date: movRange?.min_date ?? null,
        max_date: movRange?.max_date ?? null,
      },
    };
  }

  async getRowCounts(): Promise<{
    areas: number;
    coordinates: number;
    crowding_attendance: number;
    movements: number;
  }> {
    const [a, c, ca, m] = await Promise.all([
      this.adapter.first<{ count: number }>("SELECT COUNT(*) AS count FROM areas"),
      this.adapter.first<{ count: number }>("SELECT COUNT(*) AS count FROM coordinates"),
      this.adapter.first<{ count: number }>("SELECT COUNT(*) AS count FROM crowding_attendance"),
      this.adapter.first<{ count: number }>("SELECT COUNT(*) AS count FROM movements"),
    ]);

    return {
      areas: Number(a?.count ?? 0),
      coordinates: Number(c?.count ?? 0),
      crowding_attendance: Number(ca?.count ?? 0),
      movements: Number(m?.count ?? 0),
    };
  }

  // --- Yearly Precomputed Rollups ---

  async getYearlyStats(
    year: number,
    slot: YearlyStatsSlot = "max"
  ): Promise<YearlyStatsPayload> {
    return this.yearlyStats.computeSlot(year, slot);
  }

  async getAllYearlyStatsForYear(
    year: number
  ): Promise<Record<YearlyStatsSlot, YearlyStatsPayload>> {
    return this.yearlyStats.computeAllSlotsForYear(year);
  }

  // --- Weekday Typical Hourly Profiles ---

  async getWeekdayZoneProfiles(): Promise<WeekdayZonesPayload> {
    return this.weekdayProfiles.computeZoneProfiles();
  }

  async getWeekdayArcProfiles(dow: number): Promise<WeekdayArcsPayload> {
    return this.weekdayProfiles.computeArcProfiles(dow);
  }

  async getAllWeekdayProfiles(): Promise<{
    zones: WeekdayZonesPayload;
    arcs: WeekdayArcsPayload[];
  }> {
    return this.weekdayProfiles.computeAllProfiles();
  }

}
