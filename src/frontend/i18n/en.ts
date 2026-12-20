const en = {
  app: {
    title: "Bologna WiFi Map",
    openDataAlt: "Open Data Bologna",
  },
  views: {
    areas: "Areas",
    crowding: "Crowding",
    attendance: "Attendance",
    movements: "Movements: Passengers",
    medians: "Movements: Medians",
  },
  layers: {
    mapType: "Map type",
    default: "Default",
    satellite: "Satellite",
    terrain: "Terrain",
  },
  popup: {
    value: "Value",
    from: "From",
    to: "To",
    movements: "Movements",
    medianMovements: "Median Movements",
    noData: "No data",
  },
} as const;

export default en;
export type MessageSchema = typeof en;
