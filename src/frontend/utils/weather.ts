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

export type WeatherAlertSeverity = "moderate" | "severe" | "extreme";

export type WeatherAlertKind =
  | "heat"
  | "rain"
  | "storm"
  | "wind"
  | "cold"
  | "snow"
  | "aqi";

export interface WeatherAlert {
  kind: WeatherAlertKind;
  severity: WeatherAlertSeverity;
  /** Optional numeric details so UI can format localized descriptions cleanly */
  actualTempC: number;
  feelsLikeC: number | null;
  precipMm: number;
  dayPrecipMm: number;
  windSpeedKmh: number | null;
  aqi: number | null;
  aqiLevel: AqiLevel | null;
}

export interface ActiveWeatherSample {
  /** Displayed temperature (°C): feels-like when active and available, otherwise actual air temp */
  tempC: number;
  /** Actual air temperature at 2m (°C) */
  actualTempC: number;
  /** Apparent ("feels like") temperature (°C) when available, else null */
  feelsLikeC: number | null;
  /** True when `tempLabel` is displaying feels-like temperature */
  isFeelsLike: boolean;
  /** Relative humidity at 2m (0..100%) when available, else null */
  humidity: number | null;
  /** Wind speed at 10m (km/h) when available, else null */
  windSpeedKmh: number | null;
  /** Hourly precipitation (mm) */
  precipMm: number;
  /** Raw WMO weather code */
  wmoCode: number;
  /** Visual icon category (day/night aware) */
  category: WeatherCategory;
  /** i18n key under `weather.*` */
  labelKey: WeatherLabelKey;
  /** Formatted compact temperature (e.g. "11°C", or "~39°C" in feels-like mode when marked) */
  tempLabel: string;
  /** Formatted actual air temperature (e.g. "33°C") */
  actualTempLabel: string;
  /** Formatted feels-like temperature (e.g. "39°C") when available, else null */
  feelsLikeLabel: string | null;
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
  interpolated: boolean,
  useFeelsLike = false,
  showFeelsLikeTilde = true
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

  let actualTempC = t0;
  let feelsRaw: number | null =
    dayData.f && dayData.f.length >= 24 ? (dayData.f[h] ?? null) : null;
  let humidRaw: number | null =
    dayData.h && dayData.h.length >= 24 ? (dayData.h[h] ?? null) : null;
  let windRaw: number | null =
    dayData.s && dayData.s.length >= 24 ? (dayData.s[h] ?? null) : null;
  let precipMm = p0;
  let wmoCode = w0;
  let aqiRaw: number | null =
    dayData.q && dayData.q.length >= 24 ? (dayData.q[h] ?? null) : null;

  if (interpolated && minute > 0) {
    const frac = Math.max(0, Math.min(1, minute / 60));
    let t1 = t0;
    let f1 = feelsRaw;
    let h1 = humidRaw;
    let s1 = windRaw;
    let p1 = p0;
    let w1 = w0;
    let q1 = aqiRaw;
    if (h < 23) {
      t1 = dayData.t[h + 1]!;
      p1 = dayData.p[h + 1]!;
      w1 = dayData.w[h + 1]!;
      if (dayData.f && dayData.f.length >= 24) f1 = dayData.f[h + 1] ?? f1;
      if (dayData.h && dayData.h.length >= 24) h1 = dayData.h[h + 1] ?? h1;
      if (dayData.s && dayData.s.length >= 24) s1 = dayData.s[h + 1] ?? s1;
      if (dayData.q && dayData.q.length >= 24) q1 = dayData.q[h + 1] ?? q1;
    } else {
      const nextDate = calculateDate(date, 1);
      const nextYear = Number.parseInt(nextDate.slice(0, 4), 10);
      const nextDay = weatherByYear[nextYear]?.days[nextDate];
      if (nextDay && nextDay.t.length >= 1) {
        t1 = nextDay.t[0]!;
        p1 = nextDay.p[0] ?? p0;
        w1 = nextDay.w[0] ?? w0;
        if (nextDay.f && nextDay.f.length >= 1) f1 = nextDay.f[0] ?? f1;
        if (nextDay.h && nextDay.h.length >= 1) h1 = nextDay.h[0] ?? h1;
        if (nextDay.s && nextDay.s.length >= 1) s1 = nextDay.s[0] ?? s1;
        if (nextDay.q && nextDay.q.length >= 1) q1 = nextDay.q[0] ?? q1;
      }
    }
    actualTempC = t0 + (t1 - t0) * frac;
    if (feelsRaw !== null && f1 !== null) feelsRaw = feelsRaw + (f1 - feelsRaw) * frac;
    if (humidRaw !== null && h1 !== null) humidRaw = humidRaw + (h1 - humidRaw) * frac;
    if (windRaw !== null && s1 !== null) windRaw = windRaw + (s1 - windRaw) * frac;
    precipMm = Math.max(0, p0 + (p1 - p0) * frac);
    wmoCode = frac >= 0.5 ? w1 : w0;
    if (aqiRaw !== null && q1 !== null) {
      aqiRaw = aqiRaw + (q1 - aqiRaw) * frac;
    }
  }

  const fmtDegC = (v: number): string => {
    const r = Math.round(v);
    return `${Object.is(r, -0) ? 0 : r}°C`;
  };

  const feelsLikeC = feelsRaw !== null && Number.isFinite(feelsRaw) ? feelsRaw : null;
  const isFeelsLike = Boolean(useFeelsLike && feelsLikeC !== null);
  const tempC = isFeelsLike ? feelsLikeC! : actualTempC;
  const actualTempLabel = fmtDegC(actualTempC);
  const feelsLikeLabel = feelsLikeC !== null ? fmtDegC(feelsLikeC) : null;
  const tempLabel = isFeelsLike
    ? `${showFeelsLikeTilde ? "~" : ""}${fmtDegC(tempC)}`
    : actualTempLabel;

  const humidity =
    humidRaw !== null && Number.isFinite(humidRaw)
      ? Math.max(0, Math.min(100, Math.round(humidRaw)))
      : null;
  const windSpeedKmh =
    windRaw !== null && Number.isFinite(windRaw)
      ? Math.max(0, Math.round(windRaw))
      : null;

  const { category, labelKey } = classifyWmoCode(wmoCode, h);
  const precipLabel = precipMm >= 0.2 ? `${precipMm.toFixed(1)} mm` : null;
  const aqi = aqiRaw !== null && Number.isFinite(aqiRaw) ? Math.max(0, Math.round(aqiRaw)) : null;
  const aqiInfo = aqi !== null ? classifyEuropeanAqi(aqi) : null;

  return {
    tempC,
    actualTempC,
    feelsLikeC,
    isFeelsLike,
    humidity,
    windSpeedKmh,
    precipMm,
    wmoCode,
    category,
    labelKey,
    tempLabel,
    actualTempLabel,
    feelsLikeLabel,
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
  hasFeelsLike: boolean;
  hasAqi: boolean;
  alerts: WeatherAlert[];
  hours: HourlyWeatherEntry[];
}

const SEVERITY_RANK: Record<WeatherAlertSeverity, number> = {
  moderate: 1,
  severe: 2,
  extreme: 3,
};

/**
 * Derive Bologna-calibrated historical severe-weather warnings purely client-side
 * from the active hour sample and daily rainfall total (0 extra API/R2 bytes).
 */
export function deriveWeatherAlerts(
  active: ActiveWeatherSample,
  dayPrecipMm: number
): WeatherAlert[] {
  const alerts: WeatherAlert[] = [];
  const push = (kind: WeatherAlertKind, severity: WeatherAlertSeverity) => {
    alerts.push({
      kind,
      severity,
      actualTempC: active.actualTempC,
      feelsLikeC: active.feelsLikeC,
      precipMm: active.precipMm,
      dayPrecipMm,
      windSpeedKmh: active.windSpeedKmh,
      aqi: active.aqi,
      aqiLevel: active.aqiLevel,
    });
  };

  const t = active.actualTempC;
  const f = active.feelsLikeC;
  const p = active.precipMm;
  const w = active.wmoCode;
  const s = active.windSpeedKmh;
  const q = active.aqi;

  // 1. Heat (35°C actual or 37°C perceived = Red Heatwave; 38°C / 41°C = Purple Extreme)
  if (t >= 38 || (f !== null && f >= 41)) {
    push("heat", "extreme");
  } else if (t >= 35 || (f !== null && f >= 37)) {
    push("heat", "severe");
  } else if (t >= 32 || (f !== null && f >= 34)) {
    push("heat", "moderate");
  }

  // 2. Cold / Freeze
  if (t <= -5 || (f !== null && f <= -9)) {
    push("cold", "extreme");
  } else if (t <= -3 || (f !== null && f <= -7)) {
    push("cold", "severe");
  } else if (t <= 0 || (f !== null && f <= -3)) {
    push("cold", "moderate");
  }

  // 3. Thunderstorm (WMO 95 / 96 / 99)
  if (w === 99 || (w === 96 && p >= 15)) {
    push("storm", "extreme");
  } else if (w === 96 || (w === 95 && (p >= 9 || (s !== null && s >= 30)))) {
    push("storm", "severe");
  } else if (w === 95) {
    push("storm", "moderate");
  }

  // 4. Heavy Rain / Flood risk (ERA5 hourly rate & daily accumulation)
  if (p >= 15 || dayPrecipMm >= 55) {
    push("rain", "extreme");
  } else if (p >= 9 || dayPrecipMm >= 45) {
    push("rain", "severe");
  } else if (p >= 4 || dayPrecipMm >= 25) {
    push("rain", "moderate");
  }

  // 5. Snowfall (WMO 71-77, 85-86)
  if ((w === 75 || w === 86) && dayPrecipMm >= 15) {
    push("snow", "extreme");
  } else if (w === 75 || w === 86) {
    push("snow", "severe");
  } else if (w === 71 || w === 73 || w === 77 || w === 85) {
    push("snow", "moderate");
  }

  // 6. Strong Wind (ERA5 10m hourly mean speed)
  if (s !== null) {
    if (s >= 42) {
      push("wind", "extreme");
    } else if (s >= 36) {
      push("wind", "severe");
    } else if (s >= 28) {
      push("wind", "moderate");
    }
  }

  // 7. Air Quality (EEA European AQI scale)
  if (q !== null) {
    if (q > 100) {
      push("aqi", "extreme");
    } else if (q > 80) {
      push("aqi", "severe");
    } else if (q > 60) {
      push("aqi", "moderate");
    }
  }

  alerts.sort((a, b) => SEVERITY_RANK[b.severity] - SEVERITY_RANK[a.severity]);
  return alerts;
}

/**
 * Build the full 24-hour weather & AQI breakdown for the active date (powers WeatherModal).
 */
export function buildDailyWeatherDetail(
  weatherByYear: Record<number, YearlyWeatherPayload>,
  date: string,
  hour: number,
  minute: number,
  interpolated: boolean,
  useFeelsLike = false,
  showFeelsLikeTilde = true
): DailyWeatherDetail | null {
  const active = sampleActiveWeather(
    weatherByYear,
    date,
    hour,
    minute,
    interpolated,
    useFeelsLike,
    showFeelsLikeTilde
  );
  if (!active) return null;
  const year = Number.parseInt(date.slice(0, 4), 10);
  const dayData = weatherByYear[year]?.days[date];
  if (!dayData || dayData.t.length < 24 || dayData.p.length < 24 || dayData.w.length < 24) {
    return null;
  }

  const hasFeelsLike = Boolean(dayData.f && dayData.f.length >= 24);
  const tempSeries = useFeelsLike && hasFeelsLike ? dayData.f! : dayData.t;

  let minTempC = Infinity;
  let maxTempC = -Infinity;
  let totalPrecipMm = 0;
  let hasAqi = false;

  const hours: HourlyWeatherEntry[] = [];
  for (let hr = 0; hr < 24; hr++) {
    const tempC = tempSeries[hr]!;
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
    hasFeelsLike,
    hasAqi,
    alerts: deriveWeatherAlerts(active, totalPrecipMm),
    hours,
  };
}
