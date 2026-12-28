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

function interpolateRamp(stops: readonly Rgb[], t: number): string {
  if (stops.length === 0) return Colors.Gray500;
  if (stops.length === 1) {
    const [r, g, b] = stops[0]!;
    return `#${toHexByte(r)}${toHexByte(g)}${toHexByte(b)}`;
  }
  const clamped = Math.max(0, Math.min(1, t));
  const scaled = clamped * (stops.length - 1);
  const i0 = Math.floor(scaled);
  const i1 = Math.min(stops.length - 1, i0 + 1);
  const frac = scaled - i0;
  const c0 = stops[i0]!;
  const c1 = stops[i1]!;
  const r = c0[0] + (c1[0] - c0[0]) * frac;
  const g = c0[1] + (c1[1] - c0[1]) * frac;
  const b = c0[2] + (c1[2] - c0[2]) * frac;
  return `#${toHexByte(r)}${toHexByte(g)}${toHexByte(b)}`;
}

const areaRamps: Record<MetricView, readonly Rgb[]> = {
  [View.Crowding]: shades.map((s) => parseHexRgb(Colors[`Orange${s}` as ColorKey])),
  [View.Attendance]: shades.map((s) => parseHexRgb(Colors[`Red${s}` as ColorKey])),
  [View.Movements]: shades.map((s) => parseHexRgb(Colors[`DeepPurple${s}` as ColorKey])),
  [View.Medians]: shades.map((s) => parseHexRgb(Colors[`Pink${s}` as ColorKey])),
};

const overviewAreaRamp: readonly Rgb[] = shades.map((s) =>
  parseHexRgb(Colors[`Blue${s}` as ColorKey])
);

// High-saturation Cyan -> Sky -> Orchid -> Hot Pink ramp for Overview travel-time paths over Blue zones
const overviewLineRamp: readonly Rgb[] = [
  parseHexRgb("#00E5FF"),
  parseHexRgb("#40C4FF"),
  parseHexRgb("#E040FB"),
  parseHexRgb("#F50057"),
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
    const shade = Colors.Blue600;
    return {
      color: shade,
      fillColor: shade,
      fillOpacity: isPolyline ? 1 : 0.5,
      weight: 1.5,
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
 * Generates Blue 50..900 polygon styling for Overview (`View.Areas`) from a blended
 * Crowding + Attendance presence ratio (`0..1+`, where 1.0 = p99.5 historical presence).
 */
export function overviewAreaOptionsFactory(presenceRatio: number): MapStyleOptions {
  if (!Number.isFinite(presenceRatio) || presenceRatio <= 0) {
    return {
      color: Colors.Gray500,
      fillColor: Colors.Gray500,
      fillOpacity: 0.3,
      weight: 1.2,
    };
  }
  const pseudoLog = Math.sqrt(Math.min(1, presenceRatio));
  const fillShade = interpolateRamp(overviewAreaRamp, pseudoLog);
  const strokeShade = interpolateRamp(overviewAreaRamp, Math.max(0.25, pseudoLog));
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
 * - Color reflects travel time along a high-contrast Cyan -> Pink ramp
 */
export function overviewPathOptionsFactory(
  passengers: number,
  medianSeconds: number
): MapStyleOptions {
  const weight = weightFactory(View.Movements, passengers);
  const colorT =
    Number.isFinite(medianSeconds) && medianSeconds > 0
      ? Math.sqrt(Math.min(1, medianSeconds / maxValues.Medians))
      : 0.25;
  const shade = interpolateRamp(overviewLineRamp, colorT);
  return {
    color: shade,
    fillColor: shade,
    fillOpacity: 1,
    weight,
  };
}

export default mapOptionsFactory;
