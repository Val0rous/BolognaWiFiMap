import View, { type ViewType } from "@/utils/views";
import maxValues from "@/utils/maxValues.json";
import Colors, { type ColorKey } from "@/utils/colors";

type MetricView = Exclude<ViewType, typeof View.Areas>;

export interface MapStyleOptions {
  color: string;
  fillColor: string;
  fillOpacity: number;
  weight: number;
}

const shades = ["50", "100", "200", "300", "400", "500", "600", "700", "800", "900"] as const;
const lineShades = ["A100", "A200", "A400", "A700"] as const;

const colorMapping: Record<MetricView, "Orange" | "Red" | "DeepPurple" | "Purple"> = {
  [View.Crowding]: "Orange",
  [View.Attendance]: "Red",
  [View.Movements]: "DeepPurple",
  [View.Medians]: "Purple",
};

const maxValuesByView: Record<MetricView, number> = {
  [View.Attendance]: maxValues.Attendance,
  [View.Crowding]: maxValues.Crowding,
  [View.Movements]: maxValues.Movements,
  [View.Medians]: maxValues.Medians,
};

const colorFactory = (view: MetricView) => colorMapping[view];

const shadeFactory = (view: ViewType, value: number, isPolyline = false): ColorKey => {
  if (view === View.Areas) {
    return "Blue600";
  }

  const maxValue = maxValuesByView[view];
  if (Number.isNaN(value) || value <= 0) {
    return "Gray500";
  }
  if (value >= maxValue) {
    return `${colorFactory(view)}900` as ColorKey;
  }

  const normalizedValue = value / maxValue; // Scale to [0, 1]
  const pseudoLogValue = Math.sqrt(normalizedValue); // Adjust for smaller differences at low values

  if (isPolyline) {
    const index = Math.min(
      lineShades.length - 1,
      Math.floor(pseudoLogValue * lineShades.length)
    );
    return `${colorFactory(view)}${lineShades[index]!}` as ColorKey;
  }

  const index = Math.min(shades.length - 1, Math.floor(pseudoLogValue * shades.length));
  return `${colorFactory(view)}${shades[index]!}` as ColorKey;
};

const weightFactory = (view: ViewType, value: number): number => {
  if (view === View.Areas || Number.isNaN(value) || value <= 0) {
    return 1.5;
  }
  const maxValue = maxValuesByView[view];
  const normalizedValue = Math.min(1, value / maxValue);
  const pseudoLogValue = Math.sqrt(normalizedValue);
  return (Math.floor(pseudoLogValue * lineShades.length) + 1) * 1.5;
};

/**
 * Generates map styling options (color, fillColor, fillOpacity, weight) preserving
 * the original thesis BolognaWiFiMap 4-metric color scale.
 */
const mapOptionsFactory = (
  view: ViewType,
  value: number,
  isPolyline = false
): MapStyleOptions => {
  const shade = Colors[shadeFactory(view, value, isPolyline)];

  if (isPolyline) {
    return {
      color: shade,
      fillColor: shade,
      fillOpacity: 1,
      weight: weightFactory(view, value),
    };
  }

  return {
    color: shade,
    fillColor: shade,
    fillOpacity: 0.5,
    weight: 1.5,
  };
};

/**
 * Generates polygon styling for Movements & Medians views based on signed net people flow:
 * - No movement activity (`totalFlow <= 0`) -> muted Gray500
 * - Emptying out (`netFlow < 0`, outflow > inflow) -> lighter shades (50..300)
 * - Balanced (`netFlow ≈ 0`) -> mid shades (400..500)
 * - Filling up (`netFlow > 0`, inflow > outflow) -> darker shades (600..900)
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

  const baseColor = colorFactory(view);
  const scale = Math.max(maxAbsNetFlow, 20);
  // Signed pseudo-log in [-1, +1] so moderate imbalances are still clearly legible
  const signedScore = Math.sign(netFlow) * Math.sqrt(Math.min(1, Math.abs(netFlow) / scale));
  // Map [-1, +1] -> [0, shades.length - 1] (50 = emptying fast, 400/500 = balanced, 900 = filling fast)
  const normalized = (signedScore + 1) / 2;
  const index = Math.max(
    0,
    Math.min(shades.length - 1, Math.round(normalized * (shades.length - 1)))
  );
  const fillShade = Colors[`${baseColor}${shades[index]!}` as ColorKey];
  // Slightly stronger stroke on very light emptying polygons so their outlines stay crisp
  const strokeIndex = Math.max(3, index);
  const strokeShade = Colors[`${baseColor}${shades[strokeIndex]!}` as ColorKey];

  return {
    color: strokeShade,
    fillColor: fillShade,
    fillOpacity: 0.56,
    weight: 1.5,
  };
}

export default mapOptionsFactory;
