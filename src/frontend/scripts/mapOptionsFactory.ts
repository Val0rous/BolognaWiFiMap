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

const maxValuesByView: Record<MetricView, number> = {
  [View.Attendance]: maxValues.Attendance,
  [View.Crowding]: maxValues.Crowding,
  [View.Movements]: maxValues.Movements,
  [View.Medians]: maxValues.Medians,
};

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
  [View.Medians]: shades.map((s) => parseHexRgb(Colors[`Purple${s}` as ColorKey])),
};

const lineRamps: Record<MetricView, readonly Rgb[]> = {
  [View.Crowding]: lineShades.map((s) => parseHexRgb(Colors[`Orange${s}` as ColorKey])),
  [View.Attendance]: lineShades.map((s) => parseHexRgb(Colors[`Red${s}` as ColorKey])),
  [View.Movements]: lineShades.map((s) => parseHexRgb(Colors[`DeepPurple${s}` as ColorKey])),
  [View.Medians]: lineShades.map((s) => parseHexRgb(Colors[`Purple${s}` as ColorKey])),
};

const weightFactory = (view: ViewType, value: number): number => {
  if (view === View.Areas || Number.isNaN(value) || value <= 0) {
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

  if (Number.isNaN(value) || value <= 0) {
    const shade = Colors.Gray500;
    return {
      color: shade,
      fillColor: shade,
      fillOpacity: isPolyline ? 1 : 0.5,
      weight: 1.5,
    };
  }

  const maxValue = maxValuesByView[view];
  const normalizedValue = Math.min(1, value / maxValue);
  const pseudoLogValue = Math.sqrt(normalizedValue);

  if (isPolyline) {
    const shade = interpolateRamp(lineRamps[view], pseudoLogValue);
    return {
      color: shade,
      fillColor: shade,
      fillOpacity: 1,
      weight: weightFactory(view, value),
    };
  }

  const ramp = areaRamps[view];
  const fillShade = interpolateRamp(ramp, pseudoLogValue);
  const strokeShade = interpolateRamp(ramp, Math.max(0.25, pseudoLogValue));

  return {
    color: strokeShade,
    fillColor: fillShade,
    fillOpacity: 0.5,
    weight: 1.5,
  };
};

/**
 * Generates polygon styling for Movements & Medians views based on signed net people flow:
 * - No movement activity (`totalFlow <= 0`) -> muted Gray500
 * - Emptying out (`netFlow < 0`, outflow > inflow) -> lighter continuous shades (50..300)
 * - Balanced (`netFlow ≈ 0`) -> mid shades (400..500)
 * - Filling up (`netFlow > 0`, inflow > outflow) -> darker continuous shades (600..900)
 */
export function movementNetFlowOptionsFactory(
  view: typeof View.Movements | typeof View.Medians,
  netFlow: number,
  totalFlow: number,
  maxAbsNetFlow: number
): MapStyleOptions {
  if (totalFlow <= 0) {
    return {
      color: Colors.Gray500,
      fillColor: Colors.Gray500,
      fillOpacity: 0.3,
      weight: 1.2,
    };
  }

  const ramp = areaRamps[view];
  const scale = Math.max(maxAbsNetFlow, 20);
  // Signed pseudo-log in [-1, +1] so moderate imbalances are still clearly legible
  const signedScore = Math.sign(netFlow) * Math.sqrt(Math.min(1, Math.abs(netFlow) / scale));
  // Continuous mapping [-1, +1] -> [0, 1] (50 = emptying fast, 450 = balanced, 900 = filling fast)
  const normalized = (signedScore + 1) / 2;
  const fillShade = interpolateRamp(ramp, normalized);
  // Keep outlines crisp even on very pale emptying polygons
  const strokeShade = interpolateRamp(ramp, Math.max(3 / 9, normalized));

  return {
    color: strokeShade,
    fillColor: fillShade,
    fillOpacity: 0.56,
    weight: 1.5,
  };
}

export default mapOptionsFactory;
