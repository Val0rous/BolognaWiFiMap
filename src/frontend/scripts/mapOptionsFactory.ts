import View, { type ViewType } from "@/utils/views";
import maxValues from "@/utils/maxValues.json";
import Colors, { type ColorKey } from "@/utils/colors";

type MetricView = Exclude<ViewType, typeof View.Areas>;
type Rgb = readonly [number, number, number];

export interface MapStyleOptions {
  color: string;
  fillColor: string;
  fillOpacity: number;
  weight: number;
}

const shades = ["50", "100", "200", "300", "400", "500", "600", "700", "800", "900"] as const;
const lineShades = ["A100", "A200", "A400", "A700"] as const;

/**
 * Calibrated p99.5 historical reference ceilings (2021–2026 Bologna zone-hours)
 * for area shading, activity-weighted 2D opacity, and 3D Living Skyline heights.
 * Keeps everyday Bologna vivid and time-consistent across hours while rare
 * mega-events extend cleanly above the ceiling in 3D.
 */
export const AREA_SCALE_REF = {
  Crowding: 1800,
  Attendance: 1200,
  ZoneTotalFlow: 2200,
  ZoneAbsNetFlow: 90,
  ZoneAvgMedian: 2400,
} as const;

const maxValuesByView: Record<MetricView, number> = {
  [View.Attendance]: maxValues.Attendance,
  [View.Crowding]: maxValues.Crowding,
  [View.Movements]: maxValues.Movements,
  [View.Medians]: maxValues.Medians,
};

const areaRefByView: Record<MetricView, number> = {
  [View.Attendance]: AREA_SCALE_REF.Attendance,
  [View.Crowding]: AREA_SCALE_REF.Crowding,
  [View.Movements]: AREA_SCALE_REF.ZoneTotalFlow,
  [View.Medians]: AREA_SCALE_REF.ZoneAvgMedian,
};

/**
 * Soft-extended 3D skyline height in meters:
 * - No activity (`<= 0`): 6 m plinth
 * - Normal range (`0..ref`): 14 m .. 354 m via sqrt curve
 * - Extreme mega-events (`> ref`): gentle logarithmic extension up to ~429 m
 */
export function computeExtrusionHeight(value: number, ref: number): number {
  if (!Number.isFinite(value) || value <= 0 || !Number.isFinite(ref) || ref <= 0) {
    return 6;
  }
  const ratio = value / ref;
  const heightT =
    ratio <= 1 ? Math.sqrt(ratio) : 1 + 0.22 * Math.min(1, Math.log1p(ratio - 1));
  return 14 + heightT * 340;
}

function parseHexRgb(hex: string): Rgb {
  const clean = hex.startsWith("#") ? hex.slice(1) : hex;
  const num = Number.parseInt(clean, 16);
  return [(num >> 16) & 0xff, (num >> 8) & 0xff, num & 0xff];
}

function toHexByte(v: number): string {
  return Math.max(0, Math.min(255, Math.round(v)))
    .toString(16)
    .padStart(2, "0")
    .toUpperCase();
}

function interpolateRampRgb(stops: readonly Rgb[], t: number): Rgb {
  if (stops.length === 0) return parseHexRgb(Colors.Gray500);
  if (stops.length === 1) return stops[0]!;
  const clamped = Math.max(0, Math.min(1, t));
  const scaled = clamped * (stops.length - 1);
  const i0 = Math.floor(scaled);
  const i1 = Math.min(stops.length - 1, i0 + 1);
  const frac = scaled - i0;
  const c0 = stops[i0]!;
  const c1 = stops[i1]!;
  return [
    c0[0] + (c1[0] - c0[0]) * frac,
    c0[1] + (c1[1] - c0[1]) * frac,
    c0[2] + (c1[2] - c0[2]) * frac,
  ];
}

function rgbToHex([r, g, b]: Rgb): string {
  return `#${toHexByte(r)}${toHexByte(g)}${toHexByte(b)}`;
}

function interpolateRamp(stops: readonly Rgb[], t: number): string {
  if (stops.length === 0) return Colors.Gray500;
  return rgbToHex(interpolateRampRgb(stops, t));
}

function blendRgb(a: Rgb, b: Rgb, mix: number): string {
  const m = Math.max(0, Math.min(1, mix));
  return rgbToHex([
    a[0] + (b[0] - a[0]) * m,
    a[1] + (b[1] - a[1]) * m,
    a[2] + (b[2] - a[2]) * m,
  ]);
}

const areaRamps: Record<MetricView, readonly Rgb[]> = {
  [View.Crowding]: shades.map((s) => parseHexRgb(Colors[`Orange${s}` as ColorKey])),
  [View.Attendance]: shades.map((s) => parseHexRgb(Colors[`Red${s}` as ColorKey])),
  [View.Movements]: shades.map((s) => parseHexRgb(Colors[`DeepPurple${s}` as ColorKey])),
  [View.Medians]: shades.map((s) => parseHexRgb(Colors[`Pink${s}` as ColorKey])),
};

// High-saturation Violet (Movements, slow/missing) -> Magenta -> Hot Pink (Travel time, fast) ramp
const overviewLineRamp: readonly Rgb[] = [
  parseHexRgb(Colors.DeepPurpleA400), // #651FFF (slow / missing)
  parseHexRgb(Colors.DeepPurpleA200), // #7C4DFF
  parseHexRgb(Colors.PurpleA200),     // #E040FB
  parseHexRgb(Colors.PinkA400),       // #F50057 (fast)
];

const lineRamps: Record<MetricView, readonly Rgb[]> = {
  [View.Crowding]: lineShades.map((s) => parseHexRgb(Colors[`Orange${s}` as ColorKey])),
  [View.Attendance]: lineShades.map((s) => parseHexRgb(Colors[`Red${s}` as ColorKey])),
  [View.Movements]: lineShades.map((s) => parseHexRgb(Colors[`DeepPurple${s}` as ColorKey])),
  [View.Medians]: lineShades.map((s) => parseHexRgb(Colors[`Pink${s}` as ColorKey])),
};

const weightFactory = (view: ViewType, value: number): number => {
  if (view === View.Areas || !Number.isFinite(value) || value <= 0) {
    return 1.5;
  }
  const maxValue = maxValuesByView[view];
  const normalizedValue = Math.min(1, value / maxValue);
  const pseudoLogValue = Math.sqrt(normalizedValue);
  return 1.5 + pseudoLogValue * 4.5;
};

/**
 * Generates map styling options (color, fillColor, fillOpacity, weight) with
 * continuous smooth shading across the Bologna Wi-Fi Map Material palettes.
 */
const mapOptionsFactory = (
  view: ViewType,
  value: number,
  isPolyline = false
): MapStyleOptions => {
  if (view === View.Areas) {
    const shade = Colors.Gray500;
    return {
      color: shade,
      fillColor: shade,
      fillOpacity: isPolyline ? 1 : 0.3,
      weight: isPolyline ? 1.5 : 1.2,
    };
  }

  if (!Number.isFinite(value) || value <= 0) {
    const shade = Colors.Gray500;
    return {
      color: shade,
      fillColor: shade,
      fillOpacity: isPolyline ? 1 : 0.3,
      weight: isPolyline ? 1.5 : 1.2,
    };
  }

  if (isPolyline) {
    const maxValue = maxValuesByView[view];
    const normalizedValue = Math.min(1, value / maxValue);
    const pseudoLogValue = Math.sqrt(normalizedValue);
    const shade = interpolateRamp(lineRamps[view], pseudoLogValue);
    return {
      color: shade,
      fillColor: shade,
      fillOpacity: 1,
      weight: weightFactory(view, value),
    };
  }

  const areaRef = areaRefByView[view];
  const pseudoLogValue = Math.sqrt(Math.min(1, value / areaRef));
  const ramp = areaRamps[view];
  const fillShade = interpolateRamp(ramp, pseudoLogValue);
  const strokeShade = interpolateRamp(ramp, Math.max(0.25, pseudoLogValue));

  return {
    color: strokeShade,
    fillColor: fillShade,
    fillOpacity: 0.36 + 0.28 * pseudoLogValue,
    weight: 1.5,
  };
};

/**
 * Generates polygon styling for Movements & Medians views based on fixed-ceiling signed net flow:
 * - No movement activity (`totalFlow <= 0`) -> muted Gray500
 * - Emptying out (`netFlow < 0`, outflow > inflow) -> lighter continuous shades (50..300)
 * - Balanced (`netFlow ≈ 0`) -> mid shades (400..500)
 * - Filling up (`netFlow > 0`, inflow > outflow) -> darker continuous shades (600..900)
 * Opacity scales with total zone flow (`inflow + outflow`) so quiet areas stay subtle while busy hubs stand out.
 */
export function movementNetFlowOptionsFactory(
  view: typeof View.Movements | typeof View.Medians,
  netFlow: number,
  totalFlow: number
): MapStyleOptions {
  if (!Number.isFinite(totalFlow) || totalFlow <= 0) {
    return {
      color: Colors.Gray500,
      fillColor: Colors.Gray500,
      fillOpacity: 0.3,
      weight: 1.2,
    };
  }

  const ramp = areaRamps[view];
  // Signed pseudo-log in [-1, +1] against fixed historical ceiling so hours stay consistent across the day
  const signedScore =
    Math.sign(netFlow) * Math.sqrt(Math.min(1, Math.abs(netFlow) / AREA_SCALE_REF.ZoneAbsNetFlow));
  // Continuous mapping [-1, +1] -> [0, 1] (50 = emptying fast, 450 = balanced, 900 = filling fast)
  const normalized = (signedScore + 1) / 2;
  const fillShade = interpolateRamp(ramp, normalized);
  // Keep outlines crisp even on very pale emptying polygons
  const strokeShade = interpolateRamp(ramp, Math.max(3 / 9, normalized));
  const activityIntensity = Math.min(1, Math.sqrt(totalFlow / AREA_SCALE_REF.ZoneTotalFlow));

  return {
    color: strokeShade,
    fillColor: fillShade,
    fillOpacity: 0.36 + 0.28 * activityIntensity,
    weight: 1.5,
  };
}

/**
 * Normalize estimated urban travel speed (`km/h`) across Bologna's real O-D distribution
 * (`p05 ≈ 1.5 km/h` slow stroll/congestion -> `p50 ≈ 6.7 km/h` -> `p95 ≈ 20+ km/h` fast transit)
 * onto a smooth `0..1` score (0 = slow or missing, 1 = fast).
 */
export function normalizeSpeedKmh(speedKmh: number): number {
  if (!Number.isFinite(speedKmh) || speedKmh <= 0) return 0;
  const clamped = Math.max(0, Math.min(1, (speedKmh - 1.5) / 18.5));
  return Math.sqrt(clamped);
}

/**
 * Generates Crowding (Orange) -> Attendance (Red) polygon styling for Overview (`View.Areas`):
 * - Brightness, 2D opacity, and 3D height reflect total normalized presence `(c/1800 + a/1200) / 2`
 * - Hue compares normalized Crowding vs. normalized Attendance (`attShare = aNorm / (cNorm + aNorm)`):
 *   - Crowding stronger (`attShare <= 0.45`): pure Crowding Yellow/Orange (`Orange 50..900`)
 *   - Neck-and-neck (`attShare ≈ 0.50`): warm Orange-Coral blend
 *   - Attendance stronger (`attShare >= 0.58`): progressively shifts to pure Attendance Red (`Red 50..900`)
 */
export function overviewAreaOptionsFactory(
  crowding: number,
  attendance: number
): MapStyleOptions {
  const cNorm = Number.isFinite(crowding) && crowding > 0 ? crowding / AREA_SCALE_REF.Crowding : 0;
  const aNorm = Number.isFinite(attendance) && attendance > 0 ? attendance / AREA_SCALE_REF.Attendance : 0;
  const totalNorm = cNorm + aNorm;
  if (totalNorm <= 0) {
    return {
      color: Colors.Gray500,
      fillColor: Colors.Gray500,
      fillOpacity: 0.3,
      weight: 1.2,
    };
  }

  const presenceRatio = totalNorm / 2;
  const pseudoLog = Math.sqrt(Math.min(1, presenceRatio));
  const strokeT = Math.max(0.25, pseudoLog);
  const attShare = aNorm / totalNorm;
  const mix = Math.max(0, Math.min(1, (attShare - 0.45) / 0.13));

  const fillShade = blendRgb(
    interpolateRampRgb(areaRamps[View.Crowding], pseudoLog),
    interpolateRampRgb(areaRamps[View.Attendance], pseudoLog),
    mix
  );
  const strokeShade = blendRgb(
    interpolateRampRgb(areaRamps[View.Crowding], strokeT),
    interpolateRampRgb(areaRamps[View.Attendance], strokeT),
    mix
  );

  return {
    color: strokeShade,
    fillColor: fillShade,
    fillOpacity: 0.36 + 0.28 * pseudoLog,
    weight: 1.5,
  };
}

/**
 * Generates multivariate O-D path styling for Overview (`View.Areas`):
 * - Width (`weight`) reflects passenger trip volume
 * - Color reflects estimated speed (`km/h`) along Movements Violet (slow/missing) -> Travel-time Pink (fast)
 */
export function overviewPathOptionsFactory(
  passengers: number,
  speedKmh: number
): MapStyleOptions {
  const weight = weightFactory(View.Movements, passengers);
  const colorT = normalizeSpeedKmh(speedKmh);
  const shade = interpolateRamp(overviewLineRamp, colorT);
  return {
    color: shade,
    fillColor: shade,
    fillOpacity: 1,
    weight,
  };
}

/**
 * Generates estimated-speed O-D path styling for Travel time (`View.Medians`):
 * - Anchored to estimated speed (`km/h`), shifting along Pink A100 (slow/missing) -> Pink A700 (fast)
 * - Weight scales smoothly with speed so fast corridors stand out crisply
 */
export function travelTimePathOptionsFactory(speedKmh: number): MapStyleOptions {
  const hasSpeed = Number.isFinite(speedKmh) && speedKmh > 0;
  const speedT = hasSpeed ? normalizeSpeedKmh(speedKmh) : 0;
  const shade = interpolateRamp(lineRamps[View.Medians], speedT);
  return {
    color: shade,
    fillColor: shade,
    fillOpacity: 1,
    weight: hasSpeed ? 1.8 + speedT * 4.2 : 1.5,
  };
}

export default mapOptionsFactory;
