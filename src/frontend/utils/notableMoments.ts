import View, { type ViewType } from "@/utils/views";

export type MomentCategory = "trophy" | "rain" | "sun" | "film" | "festive" | "lockdown";

export interface NotableMoment {
  id: string;
  date: string; // YYYY-MM-DD
  hour: number; // 0..23
  view: Exclude<ViewType, typeof View.Areas>;
  category: MomentCategory;
  titleEn: string;
  titleIt: string;
  descEn: string;
  descIt: string;
}

export interface LoadedDateBounds {
  crowdingMin: string | null;
  crowdingMax: string | null;
  movementsMin: string | null;
  movementsMax: string | null;
}

/**
 * Data-verified iconic Bologna moments spanning the 2021-2026 archive.
 * Newest moments appear first; older dates unlock automatically once remote D1
 * historical backfill reaches them.
 */
export const NOTABLE_MOMENTS: readonly NotableMoment[] = [
  {
    id: "immacolata-2026",
    date: "2026-12-05",
    hour: 17,
    view: View.Movements,
    category: "festive",
    titleEn: "Immacolata Weekend Rush",
    titleIt: "Corsa pre-Immacolata",
    descEn: "Crisp winter Saturday as holiday crowds surge across Bologna's porticoes.",
    descIt: "Sabato d'inverno con flussi da record sotto i portici in festa.",
  },
  {
    id: "ferragosto-2026",
    date: "2026-08-15",
    hour: 15,
    view: View.Crowding,
    category: "sun",
    titleEn: "Ferragosto Heatwave Quiet",
    titleIt: "Ferragosto silenzioso",
    descEn: "A 34 °C mid-August afternoon when the historic center nearly empties out.",
    descIt: "Pomeriggio d'agosto a 34 °C con il centro storico quasi deserto.",
  },
  {
    id: "san-petronio-2025",
    date: "2025-10-04",
    hour: 16,
    view: View.Attendance,
    category: "festive",
    titleEn: "San Petronio Patron Day",
    titleIt: "Festa di San Petronio",
    descEn: "Sunny autumn holiday dedicated to Bologna's patron saint.",
    descIt: "Pomeriggio di sole in centro per il santo patrono di Bologna.",
  },
  {
    id: "cinema-ritrovato-2025",
    date: "2025-06-21",
    hour: 21,
    view: View.Crowding,
    category: "film",
    titleEn: "Cinema Ritrovato Solstice",
    titleIt: "Cinema Ritrovato al solstizio",
    descEn: "Warm 23 °C open-air screening night filling Piazza Maggiore.",
    descIt: "Serata estiva a 23 °C con il cinema all'aperto in Piazza Maggiore.",
  },
  {
    id: "coppa-italia-parade-2025",
    date: "2025-05-25",
    hour: 17,
    view: View.Attendance,
    category: "trophy",
    titleEn: "Coppa Italia Trophy Parade",
    titleIt: "Parata della Coppa Italia",
    descEn: "Rossoblù supporters line the center for the open-top bus celebration.",
    descIt: "I tifosi rossoblù invadono il centro per la sfilata del trofeo.",
  },
  {
    id: "coppa-italia-win-2025",
    date: "2025-05-14",
    hour: 22,
    view: View.Crowding,
    category: "trophy",
    titleEn: "Coppa Italia Victory Night",
    titleIt: "Notte della Coppa Italia",
    descEn: "Late-night crowd surge as Bologna celebrates its first trophy in 51 years.",
    descIt: "Esplosione di presenze a tarda sera per il primo trofeo dopo 51 anni.",
  },
  {
    id: "christmas-rush-2024",
    date: "2024-12-21",
    hour: 18,
    view: View.Movements,
    category: "festive",
    titleEn: "Pre-Christmas Saturday Peak",
    titleIt: "Picco natalizio in centro",
    descEn: "One of the busiest mobility evenings on record during holiday shopping.",
    descIt: "Una delle sere con più spostamenti di sempre per lo shopping.",
  },
  {
    id: "bologna-flood-2024",
    date: "2024-10-19",
    hour: 12,
    view: View.Crowding,
    category: "rain",
    titleEn: "October 2024 Cloudburst",
    titleIt: "Alluvione di ottobre 2024",
    descEn: "Nearly 60 mm of torrential rain empties the streets by dusk.",
    descIt: "Quasi 60 mm di pioggia intensa svuotano le strade fino a sera.",
  },
  {
    id: "champions-parade-2024",
    date: "2024-05-22",
    hour: 19,
    view: View.Crowding,
    category: "trophy",
    titleEn: "Champions League Parade",
    titleIt: "Festa Champions League",
    descEn: "All-time crowding record as Bologna celebrates its return to Europe.",
    descIt: "Record assoluto di affollamento per lo storico ritorno in Europa.",
  },
  {
    id: "emilia-flood-2023",
    date: "2023-05-16",
    hour: 16,
    view: View.Movements,
    category: "rain",
    titleEn: "Emilia-Romagna Flood Alert",
    titleIt: "Allerta alluvione 2023",
    descEn: "Red weather alert and 58 mm of rain cut city movement by over 70%.",
    descIt: "Allerta rossa e 58 mm di pioggia riducono gli spostamenti di oltre il 70%.",
  },
  {
    id: "red-zone-2021",
    date: "2021-03-15",
    hour: 16,
    view: View.Crowding,
    category: "lockdown",
    titleEn: "Spring 2021 Red Zone",
    titleIt: "Zona rossa primavera 2021",
    descEn: "Pandemic-era stillness across Bologna's usually lively historic center.",
    descIt: "Il silenzio delle restrizioni nel centro storico di Bologna.",
  },
];

export function isMomentAvailable(moment: NotableMoment, bounds: LoadedDateBounds): boolean {
  const isMov = moment.view === View.Movements || moment.view === View.Medians;
  const minD = isMov ? bounds.movementsMin : bounds.crowdingMin;
  const maxD = isMov ? bounds.movementsMax : bounds.crowdingMax;
  if (!minD) return false;
  if (moment.date < minD) return false;
  if (maxD && moment.date > maxD) return false;
  return true;
}
