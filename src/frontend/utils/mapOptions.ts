import type L from "leaflet";
import Colors from "@/utils/colors";

export const defaultOptions: L.PathOptions = {
  color: Colors.Blue600,
  fillColor: Colors.Blue600,
  fillOpacity: 0.4,
};

export const hoverOptions: L.PathOptions = {
  color: Colors.Orange500,
  fillColor: Colors.Orange500,
  fillOpacity: 0.5,
};

export const clickOptions: L.PathOptions = {
  color: Colors.Red500,
  fillColor: Colors.Red500,
  fillOpacity: 0.6,
};

export const lineOptions: L.PathOptions = {
  color: Colors.DeepPurple500,
  fillColor: Colors.DeepPurple500,
  fillOpacity: 0.8,
  weight: 1.5,
};
