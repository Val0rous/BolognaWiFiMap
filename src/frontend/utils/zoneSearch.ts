import type {
  Area,
  AttendanceByDate,
  CrowdingByDate,
  MediansByDate,
  MovementsByDate,
} from "@shared/types";
import View, { type ViewType } from "@/utils/views";
import {
  calculateDate,
  formatDurationSeconds,
  sampleHourlyMedian,
  sampleHourlyValue,
} from "@/utils/utils";

export interface ZoneSearchItem {
  zoneId: string;
  zoneName: string;
  value: number;
  valueLabel: string;
  secondaryLabel: string;
  ratio: number;
}

export interface RouteSearchItem {
  fromId: string;
  toId: string;
  fromName: string;
  toName: string;
  value: number;
  primaryLabel: string;
  secondaryLabel: string;
  ratio: number;
}

export function normalizeSearchText(text: string): string {
  return text
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .toLowerCase()
    .trim();
}

function computeZoneFlows(
  date: string,
  hour: number,
  minute: number,
  interpolated: boolean,
  movements: MovementsByDate
): Map<string, { inflow: number; outflow: number }> {
  const result = new Map<string, { inflow: number; outflow: number }>();
  const daily = movements[date];
  if (!daily) return result;
  const nextDate = hour === 23 && interpolated && minute > 0 ? calculateDate(date, 1) : null;
  const nextDay = nextDate ? movements[nextDate] : undefined;

  for (const fromId of Object.keys(daily)) {
    const dests = daily[fromId];
    if (!dests) continue;
    for (const toId of Object.keys(dests)) {
      if (toId === fromId) continue;
      const v = sampleHourlyValue(
        dests[toId],
        hour,
        minute,
        interpolated,
        nextDay?.[fromId]?.[toId]?.[0]
      );
      if (!Number.isFinite(v) || v <= 0) continue;
      let fromAcc = result.get(fromId);
      if (!fromAcc) {
        fromAcc = { inflow: 0, outflow: 0 };
        result.set(fromId, fromAcc);
      }
      fromAcc.outflow += v;

      let toAcc = result.get(toId);
      if (!toAcc) {
        toAcc = { inflow: 0, outflow: 0 };
        result.set(toId, toAcc);
      }
      toAcc.inflow += v;
    }
  }
  return result;
}

function computeZoneMedians(
  date: string,
  hour: number,
  minute: number,
  interpolated: boolean,
  movements: MovementsByDate,
  medians: MediansByDate
): Map<string, number> {
  const weightedSum = new Map<string, number>();
  const weightTot = new Map<string, number>();
  const dailyMed = medians[date];
  if (!dailyMed) return new Map();
  const dailyPass = movements[date];
  const nextDate = hour === 23 && interpolated && minute > 0 ? calculateDate(date, 1) : null;
  const nextDayMed = nextDate ? medians[nextDate] : undefined;
  const nextDayPass = nextDate ? movements[nextDate] : undefined;

  for (const fromId of Object.keys(dailyMed)) {
    const dests = dailyMed[fromId];
    if (!dests) continue;
    for (const toId of Object.keys(dests)) {
      if (toId === fromId) continue;
      const med = sampleHourlyMedian(
        dests[toId],
        hour,
        minute,
        interpolated,
        nextDayMed?.[fromId]?.[toId]?.[0]
      );
      if (!Number.isFinite(med) || med <= 0) continue;
      const pass = sampleHourlyValue(
        dailyPass?.[fromId]?.[toId],
        hour,
        minute,
        interpolated,
        nextDayPass?.[fromId]?.[toId]?.[0]
      );
      const w = Number.isFinite(pass) && pass > 0 ? pass : 1;
      weightedSum.set(fromId, (weightedSum.get(fromId) ?? 0) + med * w);
      weightTot.set(fromId, (weightTot.get(fromId) ?? 0) + w);
      weightedSum.set(toId, (weightedSum.get(toId) ?? 0) + med * w);
      weightTot.set(toId, (weightTot.get(toId) ?? 0) + w);
    }
  }

  const out = new Map<string, number>();
  for (const [zId, wt] of weightTot.entries()) {
    if (wt > 0) out.set(zId, (weightedSum.get(zId) ?? 0) / wt);
  }
  return out;
}

export function buildAllZoneSearchItems(params: {
  areas: Area[];
  view: ViewType;
  date: string;
  hour: number;
  minute: number;
  interpolated: boolean;
  crowding: CrowdingByDate;
  attendance: AttendanceByDate;
  movements: MovementsByDate;
  medians?: MediansByDate;
}): ZoneSearchItem[] {
  const {
    areas,
    view,
    date,
    hour,
    minute,
    interpolated,
    crowding,
    attendance,
    movements,
    medians,
  } = params;
  const nextDate = hour === 23 && interpolated && minute > 0 ? calculateDate(date, 1) : null;
  const flowMap =
    view === View.Movements
      ? computeZoneFlows(date, hour, minute, interpolated, movements)
      : null;
  const medMap =
    view === View.Medians && medians
      ? computeZoneMedians(date, hour, minute, interpolated, movements, medians)
      : null;

  return areas
    .map((area) => {
      let value = 0;
      let valueLabel = "";
      let secondaryLabel = "";

      if (view === View.Movements && flowMap) {
        const f = flowMap.get(area.zone_id);
        if (f) {
          const total = f.inflow + f.outflow;
          if (total > 0) {
            value = total;
            valueLabel = String(Math.round(total));
            const net = Math.round(f.inflow - f.outflow);
            secondaryLabel = net > 0 ? `+${net}` : `${net}`;
          }
        }
      } else if (view === View.Medians && medMap) {
        const avgMed = medMap.get(area.zone_id) ?? 0;
        if (avgMed > 0) {
          value = avgMed;
          valueLabel = formatDurationSeconds(Math.round(avgMed));
        }
      } else if (view === View.Attendance) {
        const v = sampleHourlyValue(
          attendance[date]?.[area.zone_id],
          hour,
          minute,
          interpolated,
          nextDate ? attendance[nextDate]?.[area.zone_id]?.[0] : undefined
        );
        if (Number.isFinite(v) && v > 0) {
          value = v;
          valueLabel = String(Math.round(v));
        }
      } else {
        // Crowding & Areas both show active crowding when loaded
        const v = sampleHourlyValue(
          crowding[date]?.[area.zone_id],
          hour,
          minute,
          interpolated,
          nextDate ? crowding[nextDate]?.[area.zone_id]?.[0] : undefined
        );
        if (Number.isFinite(v) && v > 0) {
          value = v;
          valueLabel = String(Math.round(v));
        }
      }

      return {
        zoneId: area.zone_id,
        zoneName: area.zone_name,
        value,
        valueLabel,
        secondaryLabel,
        ratio: 0,
      };
    })
    .sort((a, b) => a.zoneName.localeCompare(b.zoneName, undefined, { sensitivity: "base" }));
}

export function getBusiestZones(items: ZoneSearchItem[], limit = 5): ZoneSearchItem[] {
  const ranked = items
    .filter((i) => i.value > 0)
    .sort((a, b) => b.value - a.value || a.zoneName.localeCompare(b.zoneName))
    .slice(0, limit);
  const peak = ranked[0]?.value ?? 0;
  if (peak <= 0) return [];
  return ranked.map((item) => ({
    ...item,
    ratio: Math.max(0.06, Math.min(1, item.value / peak)),
  }));
}

export function getBusiestRoutes(params: {
  areas: Area[];
  view: ViewType;
  date: string;
  hour: number;
  minute: number;
  interpolated: boolean;
  movements: MovementsByDate;
  medians: MediansByDate;
  passengersUnit: string;
  limit?: number;
}): RouteSearchItem[] {
  const {
    areas,
    view,
    date,
    hour,
    minute,
    interpolated,
    movements,
    medians,
    passengersUnit,
    limit = 5,
  } = params;
  if (view !== View.Movements && view !== View.Medians) return [];

  const dailyPass = movements[date];
  const dailyMed = medians[date];
  if (!dailyPass && !dailyMed) return [];

  const nextDate = hour === 23 && interpolated && minute > 0 ? calculateDate(date, 1) : null;
  const areaById = new Map(areas.map((a) => [a.zone_id, a.zone_name]));
  const candidates: {
    fromId: string;
    toId: string;
    pass: number;
    med: number;
  }[] = [];

  const source = view === View.Medians ? (dailyMed ?? dailyPass) : dailyPass;
  if (!source) return [];

  for (const fromId of Object.keys(source)) {
    const dests = source[fromId];
    if (!dests) continue;
    for (const toId of Object.keys(dests)) {
      if (toId === fromId) continue;
      const passRaw = sampleHourlyValue(
        dailyPass?.[fromId]?.[toId],
        hour,
        minute,
        interpolated,
        nextDate ? movements[nextDate]?.[fromId]?.[toId]?.[0] : undefined
      );
      const medRaw = sampleHourlyMedian(
        dailyMed?.[fromId]?.[toId],
        hour,
        minute,
        interpolated,
        nextDate ? medians[nextDate]?.[fromId]?.[toId]?.[0] : undefined
      );
      const pass = Number.isFinite(passRaw) && passRaw > 0 ? passRaw : 0;
      const med = Number.isFinite(medRaw) && medRaw > 0 ? medRaw : 0;

      if (view === View.Movements && pass >= 1) {
        candidates.push({ fromId, toId, pass, med });
      } else if (view === View.Medians && med > 0) {
        candidates.push({ fromId, toId, pass, med });
      }
    }
  }

  if (candidates.length === 0) return [];

  let pool = candidates;
  if (view === View.Medians) {
    // Prefer meaningful active corridors (>= 5 passengers) over 1-trip noise when available
    const activePool = candidates.filter((c) => c.pass >= 5);
    if (activePool.length >= 3) pool = activePool;
  }

  const sorted = pool
    .sort((a, b) => (view === View.Medians ? b.med - a.med : b.pass - a.pass))
    .slice(0, limit);

  const peak =
    view === View.Medians ? (sorted[0]?.med ?? 0) : (sorted[0]?.pass ?? 0);
  if (peak <= 0) return [];

  return sorted.map((c) => {
    const val = view === View.Medians ? c.med : c.pass;
    const fromName = areaById.get(c.fromId) ?? c.fromId;
    const toName = areaById.get(c.toId) ?? c.toId;
    const primaryLabel =
      view === View.Medians ? formatDurationSeconds(c.med) : String(Math.round(c.pass));
    const secondaryLabel =
      view === View.Medians
        ? c.pass >= 1
          ? `${Math.round(c.pass)} ${passengersUnit}`
          : ""
        : c.med > 0
          ? formatDurationSeconds(c.med)
          : "";
    return {
      fromId: c.fromId,
      toId: c.toId,
      fromName,
      toName,
      value: val,
      primaryLabel,
      secondaryLabel,
      ratio: Math.max(0.08, Math.min(1, val / peak)),
    };
  });
}

export function filterZonesByQuery(items: ZoneSearchItem[], rawQuery: string): ZoneSearchItem[] {
  const normQuery = normalizeSearchText(rawQuery);
  if (!normQuery) return items;
  const tokens = normQuery.split(/\s+/).filter(Boolean);
  if (tokens.length === 0) return items;

  const scored: { item: ZoneSearchItem; rank: number }[] = [];
  for (const item of items) {
    const nameNorm = normalizeSearchText(item.zoneName);
    const idNorm = item.zoneId.toLowerCase();
    const matchesAll = tokens.every((tok) => nameNorm.includes(tok) || idNorm === tok);
    if (!matchesAll) continue;

    let rank = 2;
    if (nameNorm.startsWith(normQuery)) {
      rank = 0;
    } else if (
      nameNorm.includes(` ${normQuery}`) ||
      tokens.every((tok) => nameNorm.startsWith(tok) || nameNorm.includes(` ${tok}`))
    ) {
      rank = 1;
    }
    scored.push({ item, rank });
  }

  return scored
    .sort((a, b) => a.rank - b.rank || a.item.zoneName.localeCompare(b.item.zoneName))
    .map((s) => s.item);
}
