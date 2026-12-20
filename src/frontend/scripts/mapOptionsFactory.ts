import type L from "leaflet";
import View, { type ViewType } from "@/utils/views";
import maxValues from "@/utils/maxValues.json";
import Colors, { type ColorKey } from "@/utils/colors";

type MetricView = Exclude<ViewType, typeof View.Areas>;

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
 * Generates Leaflet PathOptions with the appropriate color, shade, and polyline weight
 * (translated from legacy/src/frontend/scripts/mapOptionsFactory.js).
 */
const mapOptionsFactory = (
  view: ViewType,
  value: number,
  isPolyline = false
): L.PathOptions => {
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
  };
};

export default mapOptionsFactory;
