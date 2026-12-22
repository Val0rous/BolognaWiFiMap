import type { YearlyWeatherPayload } from "@shared/types";
import { calculateDate } from "@/utils/utils";

export type WeatherCategory =
  | "clear_day"
  | "clear_night"
  | "partly_cloudy_day"
  | "partly_cloudy_night"
  | "cloudy"
  | "fog"
  | "drizzle"
  | "rain"
  | "snow"
  | "storm";

export type WeatherLabelKey =
  | "clear"
  | "partlyCloudy"
  | "cloudy"
  | "fog"
  | "drizzle"
  | "rain"
  | "snow"
  | "storm";

export type AqiLevel =
  | "good"
  | "fair"
  | "moderate"
  | "poor"
  | "veryPoor"
  | "extremelyPoor";

export interface ActiveWeatherSample {
  /** Temperature (°C), smoothly interpolated when continuous mode is active */
  tempC: number;
  /** Hourly precipitation (mm) */
  precipMm: number;
  /** Raw WMO weather code */
  wmoCode: number;
  /** Visual icon category (day/night aware) */
  category: WeatherCategory;
  /** i18n key under `weather.*` */
  labelKey: WeatherLabelKey;
  /** Formatted compact temperature (e.g. "11°C") */
  tempLabel: string;
  /** Formatted precipitation (e.g. "2.4 mm") when >= 0.2 mm, else null */
  precipLabel: string | null;
  /** Hourly European AQI (0..100+) when available (Aug 2022+), else null */
  aqi: number | null;
  /** EEA 6-tier air quality level when `aqi != null` */
  aqiLevel: AqiLevel | null;
  /** Official EEA hex color for the AQI dot */
  aqiColorHex: string | null;
}

export function classifyEuropeanAqi(aqi: number): { level: AqiLevel; colorHex: string } {
  if (aqi <= 20) return { level: "good", colorHex: "#22C55E" };
  if (aqi <= 40) return { level: "fair", colorHex: "#84CC16" };
  if (aqi <= 60) return { level: "moderate", colorHex: "#F59E0B" };
  if (aqi <= 80) return { level: "poor", colorHex: "#F97316" };
  if (aqi <= 100) return { level: "veryPoor", colorHex: "#EF4444" };
  return { level: "extremelyPoor", colorHex: "#A855F7" };
}

export function classifyWmoCode(
  code: number,
  hour: number
): { category: WeatherCategory; labelKey: WeatherLabelKey } {
  const isNight = hour < 6 || hour >= 20;
  if (code === 0) {
    return { category: isNight ? "clear_night" : "clear_day", labelKey: "clear" };
  }
  if (code === 1 || code === 2) {
    return {
      category: isNight ? "partly_cloudy_night" : "partly_cloudy_day",
      labelKey: "partlyCloudy",
    };
  }
  if (code === 3) {
    return { category: "cloudy", labelKey: "cloudy" };
  }
  if (code === 45 || code === 48) {
    return { category: "fog", labelKey: "fog" };
  }
  if ((code >= 51 && code <= 57)) {
    return { category: "drizzle", labelKey: "drizzle" };
  }
  if ((code >= 61 && code <= 67) || (code >= 80 && code <= 82)) {
    return { category: "rain", labelKey: "rain" };
  }
  if ((code >= 71 && code <= 77) || code === 85 || code === 86) {
    return { category: "snow", labelKey: "snow" };
  }
  if (code >= 95 && code <= 99) {
    return { category: "storm", labelKey: "storm" };
  }
  return { category: "cloudy", labelKey: "cloudy" };
}

/**
 * Sample active weather for `(date, hour, minute)` from the cached per-year weather payloads.
 * Smoothly interpolates temperature and rainfall across consecutive hours when `interpolated` is true.
 */
export function sampleActiveWeather(
  weatherByYear: Record<number, YearlyWeatherPayload>,
  date: string,
  hour: number,
  minute: number,
  interpolated: boolean
): ActiveWeatherSample | null {
  const year = Number.parseInt(date.slice(0, 4), 10);
  if (!Number.isInteger(year)) return null;
  const dayData = weatherByYear[year]?.days[date];
  if (!dayData || dayData.t.length < 24 || dayData.p.length < 24 || dayData.w.length < 24) {
    return null;
  }

  const h = Math.max(0, Math.min(23, hour));
  const t0 = dayData.t[h]!;
  const p0 = dayData.p[h]!;
  const w0 = dayData.w[h]!;

  let tempC = t0;
  let precipMm = p0;
  let wmoCode = w0;
  let aqiRaw: number | null =
    dayData.q && dayData.q.length >= 24 ? (dayData.q[h] ?? null) : null;

  if (interpolated && minute > 0) {
    const frac = Math.max(0, Math.min(1, minute / 60));
    let t1 = t0;
    let p1 = p0;
    let w1 = w0;
    let q1 = aqiRaw;
    if (h < 23) {
      t1 = dayData.t[h + 1]!;
      p1 = dayData.p[h + 1]!;
      w1 = dayData.w[h + 1]!;
      if (dayData.q && dayData.q.length >= 24) q1 = dayData.q[h + 1] ?? q1;
    } else {
      const nextDate = calculateDate(date, 1);
      const nextYear = Number.parseInt(nextDate.slice(0, 4), 10);
      const nextDay = weatherByYear[nextYear]?.days[nextDate];
      if (nextDay && nextDay.t.length >= 1) {
        t1 = nextDay.t[0]!;
        p1 = nextDay.p[0] ?? p0;
        w1 = nextDay.w[0] ?? w0;
        if (nextDay.q && nextDay.q.length >= 1) q1 = nextDay.q[0] ?? q1;
      }
    }
    tempC = t0 + (t1 - t0) * frac;
    precipMm = Math.max(0, p0 + (p1 - p0) * frac);
    wmoCode = frac >= 0.5 ? w1 : w0;
    if (aqiRaw !== null && q1 !== null) {
      aqiRaw = aqiRaw + (q1 - aqiRaw) * frac;
    }
  }

  const { category, labelKey } = classifyWmoCode(wmoCode, h);
  const roundedTemp = Math.round(tempC);
  const tempLabel = `${Object.is(roundedTemp, -0) ? 0 : roundedTemp}°C`;
  const precipLabel = precipMm >= 0.2 ? `${precipMm.toFixed(1)} mm` : null;
  const aqi = aqiRaw !== null && Number.isFinite(aqiRaw) ? Math.max(0, Math.round(aqiRaw)) : null;
  const aqiInfo = aqi !== null ? classifyEuropeanAqi(aqi) : null;

  return {
    tempC,
    precipMm,
    wmoCode,
    category,
    labelKey,
    tempLabel,
    precipLabel,
    aqi,
    aqiLevel: aqiInfo?.level ?? null,
    aqiColorHex: aqiInfo?.colorHex ?? null,
  };
}

/**
 * Compute daily total precipitation (mm) aligned with a yearly chart's `dates` array.
 */
export function computeDailyPrecipTotals(
  weather: YearlyWeatherPayload | null | undefined,
  dates: string[]
): number[] {
  if (!weather || dates.length === 0) return [];
  let hasRain = false;
  const totals = dates.map((d) => {
    const pArr = weather.days[d]?.p;
    if (!pArr) return 0;
    let sum = 0;
    for (let h = 0; h < pArr.length; h++) sum += pArr[h] ?? 0;
    if (sum >= 5) hasRain = true;
    return sum;
  });
  return hasRain ? totals : [];
}

export interface HourlyWeatherEntry {
  hour: number;
  tempC: number;
  tempLabel: string;
  precipMm: number;
  precipLabel: string | null;
  category: WeatherCategory;
  labelKey: WeatherLabelKey;
  aqi: number | null;
  aqiLevel: AqiLevel | null;
  aqiColorHex: string | null;
}

export interface DailyWeatherDetail {
  date: string;
  active: ActiveWeatherSample;
  minTempC: number;
  maxTempC: number;
  totalPrecipMm: number;
  hasAqi: boolean;
  hours: HourlyWeatherEntry[];
}

/**
 * Build the full 24-hour weather & AQI breakdown for the active date (powers WeatherModal).
 */
export function buildDailyWeatherDetail(
  weatherByYear: Record<number, YearlyWeatherPayload>,
  date: string,
  hour: number,
  minute: number,
  interpolated: boolean
): DailyWeatherDetail | null {
  const active = sampleActiveWeather(weatherByYear, date, hour, minute, interpolated);
  if (!active) return null;
  const year = Number.parseInt(date.slice(0, 4), 10);
  const dayData = weatherByYear[year]?.days[date];
  if (!dayData || dayData.t.length < 24 || dayData.p.length < 24 || dayData.w.length < 24) {
    return null;
  }

  let minTempC = Infinity;
  let maxTempC = -Infinity;
  let totalPrecipMm = 0;
  let hasAqi = false;

  const hours: HourlyWeatherEntry[] = [];
  for (let hr = 0; hr < 24; hr++) {
    const tempC = dayData.t[hr]!;
    const precipMm = Math.max(0, dayData.p[hr]!);
    const wmo = dayData.w[hr]!;
    if (tempC < minTempC) minTempC = tempC;
    if (tempC > maxTempC) maxTempC = tempC;
    totalPrecipMm += precipMm;

    const { category, labelKey } = classifyWmoCode(wmo, hr);
    const rounded = Math.round(tempC);
    const tempLabel = `${Object.is(rounded, -0) ? 0 : rounded}°`;
    const precipLabel = precipMm >= 0.2 ? `${precipMm.toFixed(1)} mm` : null;

    const qRaw = dayData.q && dayData.q.length >= 24 ? dayData.q[hr] : undefined;
    const aqi = typeof qRaw === "number" && Number.isFinite(qRaw) ? Math.max(0, Math.round(qRaw)) : null;
    if (aqi !== null) hasAqi = true;
    const aqiInfo = aqi !== null ? classifyEuropeanAqi(aqi) : null;

    hours.push({
      hour: hr,
      tempC,
      tempLabel,
      precipMm,
      precipLabel,
      category,
      labelKey,
      aqi,
      aqiLevel: aqiInfo?.level ?? null,
      aqiColorHex: aqiInfo?.colorHex ?? null,
    });
  }

  return {
    date,
    active,
    minTempC: Number.isFinite(minTempC) ? minTempC : active.tempC,
    maxTempC: Number.isFinite(maxTempC) ? maxTempC : active.tempC,
    totalPrecipMm,
    hasAqi,
    hours,
  };
}
