import type { Ref, ShallowRef } from "vue";
import L from "leaflet";
import type {
  Area,
  AttendanceByDate,
  CrowdingByDate,
  MediansByDate,
  MovementsByDate,
} from "@shared/types";
import mapOptionsFactory from "@/scripts/mapOptionsFactory";
import View, { type ViewType } from "@/utils/views";
import maxValues from "@/utils/maxValues.json";
import { fetchCrowdingAttendance, fetchMovements } from "@/scripts/api";
import { t } from "@/i18n";

export interface MapPropsLike {
  view: ViewType;
  date: string;
  hour: number;
}

export interface MapDataStore {
  areas: Ref<Area[]>;
  crowding: Ref<CrowdingByDate>;
  attendance: Ref<AttendanceByDate>;
  movements: Ref<MovementsByDate>;
  medians: Ref<MediansByDate>;
  polygons: ShallowRef<Record<string, L.Polygon>>;
  polylines: ShallowRef<L.Polyline[]>;
  clickedPolygon: ShallowRef<L.Polygon | null>;
}

/**
 * Setup polygons for the first time (translated from legacy/src/frontend/scripts/polygons.js).
 */
export const setupPolygons = (
  props: MapPropsLike,
  data: MapDataStore,
  map: ShallowRef<L.Map | undefined>
): void => {
  const mapInstance = map.value;
  if (!mapInstance) return;

  if (data.areas.value.length > 0) {
    data.areas.value.forEach((area) => {
      const polygon = L.polygon(area.coordinates, mapOptionsFactory(props.view, NaN)).addTo(
        mapInstance
      );
      data.polygons.value[area.zone_id] = polygon;

      const popupContent = `<b>${area.zone_name}</b><br/>`;
      polygon.bindPopup(popupContent);

      // Click event to highlight and zoom to polygon
      polygon.on("click", () => {
        if (data.clickedPolygon.value !== polygon) {
          const oldPolygon = data.clickedPolygon.value;
          data.clickedPolygon.value = polygon;
          if (oldPolygon !== null) {
            oldPolygon.setStyle({ fillOpacity: 0.5 });
          }
        }
        polygon.setStyle({ fillOpacity: 0.8 });

        const bounds = polygon.getBounds();
        const approxArea = Math.abs(
          (bounds.getNorthEast().lat - bounds.getSouthWest().lat) *
            (bounds.getNorthEast().lng - bounds.getSouthWest().lng)
        );

        let targetZoom: number;
        if (approxArea < 0.000001) {
          targetZoom = 19; // Very small polygons -> High zoom level
        } else if (approxArea < 0.00001) {
          targetZoom = 17; // Medium polygons -> Moderate zoom level
        } else {
          targetZoom = 15; // Large polygons -> Lower zoom level
        }

        mapInstance.fitBounds(bounds, {
          padding: [20, 20],
          maxZoom: targetZoom,
        });
      });
    });
  }

  mapInstance.on("popupclose", () => {
    if (data.clickedPolygon.value !== null) {
      data.clickedPolygon.value.setStyle({ fillOpacity: 0.5 });
      data.clickedPolygon.value = null;
    }
  });
};

const getNewData = async (date: string, data: MapDataStore): Promise<void> => {
  await Promise.all([
    fetchCrowdingAttendance(date, data.crowding, data.attendance),
    fetchMovements(date, data.movements, data.medians),
  ]);
};

const clearPolylines = (data: MapDataStore): void => {
  data.polylines.value.forEach((polyline) => {
    polyline.remove();
  });
  data.polylines.value = [];
};

/**
 * Update polygon styles, popups, and movement polylines when view/date/hour changes.
 */
export const updatePolygons = async (
  props: MapPropsLike,
  data: MapDataStore,
  map: ShallowRef<L.Map | undefined>,
  newView: ViewType,
  newDate: string,
  newHour: number,
  oldDate?: string
): Promise<void> => {
  const mapInstance = map.value;
  if (!mapInstance) return;

  if (newDate !== oldDate) {
    await getNewData(newDate, data);
  }

  if (newView === View.Crowding || newView === View.Attendance) {
    clearPolylines(data);
    const viewByDate = newView === View.Crowding ? data.crowding.value : data.attendance.value;
    const dailyByZone = viewByDate[newDate];
    const maxValue =
      newView === View.Crowding ? maxValues.Crowding : maxValues.Attendance;

    data.areas.value.forEach((area) => {
      const polygon = data.polygons.value[area.zone_id];
      if (!polygon) return;

      const hourly = dailyByZone?.[area.zone_id];
      const value = hourly !== undefined ? (hourly[newHour] ?? NaN) : NaN;
      const valueLabel = Number.isNaN(value) ? t("popup.noData") : `${value} / ${maxValue}`;
      const popupContent = `<b>${area.zone_name}</b><br/>${t("popup.value")}: ${valueLabel}`;

      polygon.setStyle(mapOptionsFactory(newView, value));
      polygon.setPopupContent(popupContent);
    });
  } else if (newView === View.Movements || newView === View.Medians) {
    data.areas.value.forEach((area) => {
      const polygon = data.polygons.value[area.zone_id];
      if (!polygon) return;
      polygon.setPopupContent(`<b>${area.zone_name}</b><br/>`);
    });

    clearPolylines(data);
    const viewByDate = newView === View.Movements ? data.movements.value : data.medians.value;
    const list = viewByDate[newDate];
    const areaLookup = new Map(data.areas.value.map((a) => [a.zone_id, a]));

    data.areas.value.forEach((area) => {
      const polygon = data.polygons.value[area.zone_id];
      if (!polygon) return;

      const destinations = list?.[area.zone_id];
      if (destinations !== undefined) {
        let isNonZero = false;

        for (const zoneIdTo of Object.keys(destinations)) {
          const areaTo = areaLookup.get(zoneIdTo);
          const hourly = destinations[zoneIdTo];
          if (!areaTo || !hourly) continue;

          const value = hourly[newHour] ?? 0;
          if (value === 0) continue;

          isNonZero = true;
          const polyline = L.polyline(
            [
              [area.latitude, area.longitude],
              [areaTo.latitude, areaTo.longitude],
            ],
            mapOptionsFactory(newView, value, true)
          );
          polyline.addTo(mapInstance);

          const popupLabel =
            newView === View.Medians ? t("popup.medianMovements") : t("popup.movements");
          const popupContent =
            `<b>${t("popup.from")}: ${area.zone_name}</b><br/>` +
            `<b>${t("popup.to")}: ${areaTo.zone_name}</b><br/>` +
            `${popupLabel}: ${value}`;
          polyline.bindPopup(popupContent);
          data.polylines.value.push(polyline);
        }

        const polygonValue = isNonZero ? 2000 : 0;
        polygon.setStyle(mapOptionsFactory(newView, polygonValue));
      } else {
        polygon.setStyle(mapOptionsFactory(newView, 0));
        polygon.setPopupContent(`<b>${area.zone_name}</b><br/>`);
      }
    });
  } else {
    clearPolylines(data);
    data.areas.value.forEach((area) => {
      const polygon = data.polygons.value[area.zone_id];
      if (!polygon) return;
      polygon.setStyle(mapOptionsFactory(newView, NaN));
      polygon.setPopupContent(`<b>${area.zone_name}</b><br/>`);
    });
  }
};
