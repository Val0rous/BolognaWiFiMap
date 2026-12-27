import type { DailyWeatherHours, YearlyWeatherPayload } from "@shared/types";

/** Bologna Piazza Maggiore coordinates for citywide historical weather (Open-Meteo ERA5). */
export const BOLOGNA_WEATHER_LAT = 44.4949;
export const BOLOGNA_WEATHER_LON = 11.3426;
export const BOLOGNA_WEATHER_TZ = "Europe/Rome";

export function yearlyWeatherR2Key(year: number): string {
  return `weather/${year}.json`;
}

interface OpenMeteoHourlyResponse {
  hourly?: {
    time?: string[];
    temperature_2m?: (number | null)[];
    apparent_temperature?: (number | null)[];
    relative_humidity_2m?: (number | null)[];
    wind_speed_10m?: (number | null)[];
    precipitation?: (number | null)[];
    weather_code?: (number | null)[];
    european_aqi?: (number | null)[];
  };
}

interface DayAccumulator {
  t: (number | null)[];
  f: (number | null)[];
  h: (number | null)[];
  s: (number | null)[];
  p: (number | null)[];
  w: (number | null)[];
  q: (number | null)[];
}

function formatUtcIsoDate(date: Date): string {
  return date.toISOString().slice(0, 10);
}

function addUtcDays(isoDate: string, deltaDays: number): string {
  const ms = Date.parse(`${isoDate}T12:00:00Z`) + deltaDays * 86_400_000;
  return formatUtcIsoDate(new Date(ms));
}

function mergeOpenMeteoHourly(
  target: Map<string, DayAccumulator>,
  res: OpenMeteoHourlyResponse,
  yearPrefix: string,
  overwriteExisting: boolean
): void {
  const hourly = res.hourly;
  if (!hourly?.time) return;

  const times = hourly.time;
  const temps = hourly.temperature_2m ?? [];
  const apparents = hourly.apparent_temperature ?? [];
  const humidities = hourly.relative_humidity_2m ?? [];
  const winds = hourly.wind_speed_10m ?? [];
  const precips = hourly.precipitation ?? [];
  const codes = hourly.weather_code ?? [];
  const aqis = hourly.european_aqi ?? [];

  for (let i = 0; i < times.length; i++) {
    const stamp = times[i];
    if (!stamp || !stamp.startsWith(yearPrefix) || stamp.length < 13) continue;
    const dateKey = stamp.slice(0, 10);
    const hr = Number.parseInt(stamp.slice(11, 13), 10);
    if (!Number.isInteger(hr) || hr < 0 || hr > 23) continue;

    let acc = target.get(dateKey);
    if (!acc) {
      acc = {
        t: new Array<number | null>(24).fill(null),
        f: new Array<number | null>(24).fill(null),
        h: new Array<number | null>(24).fill(null),
        s: new Array<number | null>(24).fill(null),
        p: new Array<number | null>(24).fill(null),
        w: new Array<number | null>(24).fill(null),
        q: new Array<number | null>(24).fill(null),
      };
      target.set(dateKey, acc);
    }

    const tVal = temps[i];
    const fVal = apparents[i];
    const hVal = humidities[i];
    const sVal = winds[i];
    const pVal = precips[i];
    const wVal = codes[i];
    const qVal = aqis[i];

    if (typeof tVal === "number" && Number.isFinite(tVal) && (overwriteExisting || acc.t[hr] === null)) {
      acc.t[hr] = Math.round(tVal * 2) / 2;
    }
    if (typeof fVal === "number" && Number.isFinite(fVal) && (overwriteExisting || acc.f[hr] === null)) {
      acc.f[hr] = Math.round(fVal * 2) / 2;
    }
    if (typeof hVal === "number" && Number.isFinite(hVal) && (overwriteExisting || acc.h[hr] === null)) {
      acc.h[hr] = Math.max(0, Math.min(100, Math.round(hVal)));
    }
    if (typeof sVal === "number" && Number.isFinite(sVal) && (overwriteExisting || acc.s[hr] === null)) {
      acc.s[hr] = Math.max(0, Math.round(sVal));
    }
    if (typeof pVal === "number" && Number.isFinite(pVal) && (overwriteExisting || acc.p[hr] === null)) {
      acc.p[hr] = Math.round(Math.max(0, pVal) * 10) / 10;
    }
    if (typeof wVal === "number" && Number.isFinite(wVal) && (overwriteExisting || acc.w[hr] === null)) {
      acc.w[hr] = Math.trunc(wVal);
    }
    if (typeof qVal === "number" && Number.isFinite(qVal) && qVal >= 0 && (overwriteExisting || acc.q[hr] === null)) {
      acc.q[hr] = Math.round(qVal);
    }
  }
}

function fillMissingHour<T>(arr: (T | null)[], fallback: T, interpolateNumeric = false): T[] {
  const out: T[] = new Array<T>(24);
  for (let h = 0; h < 24; h++) {
    const cur = arr[h];
    if (cur !== null && cur !== undefined) {
      out[h] = cur;
      continue;
    }
    // Find nearest valid neighbor (handles Europe/Rome DST spring-forward skipped 02:00 hour)
    let prev: T | null = null;
    for (let k = h - 1; k >= 0; k--) {
      if (arr[k] !== null && arr[k] !== undefined) {
        prev = arr[k]!;
        break;
      }
    }
    let next: T | null = null;
    for (let k = h + 1; k < 24; k++) {
      if (arr[k] !== null && arr[k] !== undefined) {
        next = arr[k]!;
        break;
      }
    }
    if (interpolateNumeric && typeof prev === "number" && typeof next === "number") {
      out[h] = (Math.round(((prev + next) / 2) * 2) / 2) as T;
    } else if (prev !== null) {
      out[h] = prev;
    } else if (next !== null) {
      out[h] = next;
    } else {
      out[h] = fallback;
    }
  }
  return out;
}

async function fetchJsonSafe(url: string): Promise<OpenMeteoHourlyResponse | null> {
  const response = await fetch(url, {
    headers: { Accept: "application/json" },
  });
  if (!response.ok) {
    console.warn(`Open-Meteo HTTP ${response.status} for ${url}`);
    return null;
  }
  return (await response.json()) as OpenMeteoHourlyResponse;
}

/**
 * Fetch compact hourly weather for Bologna for a full calendar year from Open-Meteo:
 * - ERA5 Archive API covers 2021..today-2d
 * - Forecast API (`past_days=10&forecast_days=1`) seamlessly bridges the ERA5 ~5-day lag
 *   for the current year up to today.
 */
export async function fetchYearlyWeatherFromOpenMeteo(year: number): Promise<YearlyWeatherPayload> {
  const now = new Date();
  const currentYear = now.getUTCFullYear();
  const todayIso = formatUtcIsoDate(now);
  const startDate = `${year}-01-01`;
  const yearPrefix = `${year}-`;

  const byDate = new Map<string, DayAccumulator>();

  // 1. Historical ERA5 Archive
  const maxArchiveEnd = year < currentYear ? `${year}-12-31` : addUtcDays(todayIso, -2);
  if (maxArchiveEnd >= startDate) {
    const archiveUrl =
      `https://archive-api.open-meteo.com/v1/archive` +
      `?latitude=${BOLOGNA_WEATHER_LAT}&longitude=${BOLOGNA_WEATHER_LON}` +
      `&start_date=${startDate}&end_date=${maxArchiveEnd}` +
      `&hourly=temperature_2m,apparent_temperature,relative_humidity_2m,wind_speed_10m,precipitation,weather_code` +
      `&timezone=${encodeURIComponent(BOLOGNA_WEATHER_TZ)}`;
    const archiveData = await fetchJsonSafe(archiveUrl);
    if (archiveData) {
      mergeOpenMeteoHourly(byDate, archiveData, yearPrefix, true);
    }
  }

  // 2. Recent days via Forecast API (`past_days=10`) to bridge ERA5 lag for current year (and Jan 1-7 previous year)
  const needsRecentBridge =
    year === currentYear || (year === currentYear - 1 && now.getUTCMonth() === 0 && now.getUTCDate() <= 10);
  if (needsRecentBridge) {
    const recentUrl =
      `https://api.open-meteo.com/v1/forecast` +
      `?latitude=${BOLOGNA_WEATHER_LAT}&longitude=${BOLOGNA_WEATHER_LON}` +
      `&hourly=temperature_2m,apparent_temperature,relative_humidity_2m,wind_speed_10m,precipitation,weather_code` +
      `&timezone=${encodeURIComponent(BOLOGNA_WEATHER_TZ)}` +
      `&past_days=10&forecast_days=1`;
    const recentData = await fetchJsonSafe(recentUrl);
    if (recentData) {
      // Only fill missing slots (keeps ERA5 reanalysis for settled days, fills last ~5 days cleanly)
      mergeOpenMeteoHourly(byDate, recentData, yearPrefix, false);
    }
  }

  // 3. Hourly European AQI from Open-Meteo Air Quality API (Copernicus CAMS, available Aug 2022+)
  if (year >= 2022) {
    const aqStart = year === 2022 ? "2022-08-01" : startDate;
    const aqEnd = year < currentYear ? `${year}-12-31` : todayIso;
    if (aqEnd >= aqStart) {
      const aqUrl =
        `https://air-quality-api.open-meteo.com/v1/air-quality` +
        `?latitude=${BOLOGNA_WEATHER_LAT}&longitude=${BOLOGNA_WEATHER_LON}` +
        `&start_date=${aqStart}&end_date=${aqEnd}` +
        `&hourly=european_aqi` +
        `&timezone=${encodeURIComponent(BOLOGNA_WEATHER_TZ)}`;
      const aqData = await fetchJsonSafe(aqUrl);
      if (aqData) {
        mergeOpenMeteoHourly(byDate, aqData, yearPrefix, true);
      }
    }
  }

  const days: Record<string, DailyWeatherHours> = {};
  const sortedDates = Array.from(byDate.keys()).sort();

  for (const d of sortedDates) {
    // Skip any date strictly after today
    if (d > todayIso) continue;
    const acc = byDate.get(d)!;
    // Require at least 12 valid temperature readings so incomplete/future days aren't cached as flat zeros
    const validTemps = acc.t.filter((v) => v !== null).length;
    if (validTemps < 12) continue;

    const validAqis = acc.q.filter((v) => v !== null).length;
    const validFeels = acc.f.filter((v) => v !== null).length;
    const validHumid = acc.h.filter((v) => v !== null).length;
    const validWinds = acc.s.filter((v) => v !== null).length;
    const entry: DailyWeatherHours = {
      t: fillMissingHour(acc.t, 0, true),
      p: fillMissingHour(acc.p, 0, false),
      w: fillMissingHour(acc.w, 0, false),
    };
    if (validAqis >= 12) {
      entry.q = fillMissingHour(acc.q, 0, true).map((v) => Math.max(0, Math.round(v)));
    }
    if (validFeels >= 12) {
      entry.f = fillMissingHour(acc.f, 0, true);
    }
    if (validHumid >= 12) {
      entry.h = fillMissingHour(acc.h, 0, true).map((v) => Math.max(0, Math.min(100, Math.round(v))));
    }
    if (validWinds >= 12) {
      entry.s = fillMissingHour(acc.s, 0, true).map((v) => Math.max(0, Math.round(v)));
    }
    days[d] = entry;
  }

  return {
    year,
    generatedAt: now.toISOString(),
    days,
  };
}

export async function putYearlyWeatherToR2(
  bucket: R2Bucket,
  payload: YearlyWeatherPayload
): Promise<void> {
  const isPastYear = payload.year < new Date().getUTCFullYear();
  await bucket.put(yearlyWeatherR2Key(payload.year), JSON.stringify(payload), {
    httpMetadata: {
      contentType: "application/json; charset=utf-8",
      cacheControl: isPastYear
        ? "public, max-age=3600, s-maxage=604800"
        : "public, max-age=1800, s-maxage=43200",
    },
  });
}
