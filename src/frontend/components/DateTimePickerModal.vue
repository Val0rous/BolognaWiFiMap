<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from "vue";
import IconClose from "@/components/icons/IconClose.vue";
import { isContinuousTime, settings } from "@/utils/settings";
import { formatClockTime, formatHourAmPm, getCurrentTime } from "@/utils/utils";
import { currentLocale, intlLocale, t } from "@/i18n";
import View, { type ViewType } from "@/utils/views";
import {
  isMomentAvailable,
  NOTABLE_MOMENTS,
  type LoadedDateBounds,
  type NotableMoment,
} from "@/utils/notableMoments";

export type PickerTab = "date" | "time";

const props = defineProps<{
  open: boolean;
  initialTab: PickerTab;
  hourOnly?: boolean;
  date: string;
  hour: number;
  minute: number;
  minDate: string;
  maxDate: string;
  latestDate: string;
  accentHex: string;
  hourlyActivity: number[];
  loadedBounds?: LoadedDateBounds;
}>();

const emit = defineEmits<{
  close: [];
  "update:date": [newDate: string];
  "update:hour": [newHour: number];
  "update:minute": [newMinute: number];
  "select-moment": [moment: NotableMoment];
}>();

const activeTab = ref<PickerTab>(props.initialTab);
const dateSubTab = ref<"calendar" | "moments">("calendar");
const showYearMonth = ref(false);
const viewYear = ref<number>(2026);
const viewMonth = ref<number>(0); // 0..11

// Material 3 Expressive time picker state
type DialFocus = "hour" | "minute";
const dialFocus = ref<DialFocus>("hour");
const keyboardMode = ref(false);
const dialRef = ref<SVGSVGElement | null>(null);
const isDialDragging = ref(false);
const hourDraft = ref("");
const minuteDraft = ref("");

const allowMinutes = computed(() => !props.hourOnly && isContinuousTime.value);
const effectiveMinute = computed(() => (allowMinutes.value ? props.minute : 0));

function parseIsoParts(iso: string): { year: number; month: number; day: number } {
  const [yStr, mStr, dStr] = iso.split("-");
  const year = Number.parseInt(yStr ?? "2026", 10) || 2026;
  const month = (Number.parseInt(mStr ?? "1", 10) || 1) - 1;
  const day = Number.parseInt(dStr ?? "1", 10) || 1;
  return { year, month, day };
}

function formatIso(year: number, monthZeroBased: number, day: number): string {
  return `${year}-${String(monthZeroBased + 1).padStart(2, "0")}-${String(day).padStart(2, "0")}`;
}

function formatHourDraft(h: number): string {
  if (settings.use24HourTime) return String(h).padStart(2, "0");
  const h12 = h % 12 === 0 ? 12 : h % 12;
  return String(h12);
}

const isPm = computed(() => props.hour >= 12);
const displayHourText = computed(() => formatHourDraft(props.hour));

const setPeriod = (pm: boolean) => {
  const base12 = props.hour % 12;
  selectHour(pm ? base12 + 12 : base12);
};

watch(
  () => props.open,
  (isOpen) => {
    if (isOpen) {
      activeTab.value = props.hourOnly ? "time" : props.initialTab;
      dateSubTab.value = "calendar";
      showYearMonth.value = false;
      dialFocus.value = "hour";
      keyboardMode.value = false;
      hourDraft.value = formatHourDraft(props.hour);
      minuteDraft.value = String(effectiveMinute.value).padStart(2, "0");
      const { year, month } = parseIsoParts(props.date);
      viewYear.value = year;
      viewMonth.value = month;
      if (!props.hourOnly && !isContinuousTime.value && props.minute !== 0) {
        emit("update:minute", 0);
      }
    }
  }
);

watch(allowMinutes, (allowed) => {
  if (!allowed) {
    dialFocus.value = "hour";
    minuteDraft.value = "00";
    if (!props.hourOnly && props.minute !== 0) {
      emit("update:minute", 0);
    }
  }
});

watch(
  [() => props.hour, () => settings.use24HourTime],
  ([h]) => {
    hourDraft.value = formatHourDraft(h);
  }
);

watch(
  () => effectiveMinute.value,
  (m) => {
    minuteDraft.value = String(m).padStart(2, "0");
  }
);

watch(
  () => props.date,
  (d) => {
    const { year, month } = parseIsoParts(d);
    viewYear.value = year;
    viewMonth.value = month;
  }
);

const minParts = computed(() => parseIsoParts(props.minDate));
const maxParts = computed(() => parseIsoParts(props.maxDate));

const availableYears = computed<number[]>(() => {
  const list: number[] = [];
  for (let y = maxParts.value.year; y >= minParts.value.year; y--) {
    list.push(y);
  }
  return list;
});

const monthNamesShort = computed<string[]>(() => {
  const fmt = new Intl.DateTimeFormat(intlLocale.value, { month: "short", timeZone: "UTC" });
  return Array.from({ length: 12 }, (_, m) => {
    const label = fmt.format(new Date(Date.UTC(2024, m, 15)));
    return label.charAt(0).toUpperCase() + label.slice(1).replace(/\.$/, "");
  });
});

const currentMonthYearLabel = computed(() => {
  const fmt = new Intl.DateTimeFormat(intlLocale.value, {
    month: "long",
    year: "numeric",
    timeZone: "UTC",
  });
  const str = fmt.format(new Date(Date.UTC(viewYear.value, viewMonth.value, 15)));
  return str.charAt(0).toUpperCase() + str.slice(1);
});

const formattedSelectedDate = computed(() => {
  const d = new Date(`${props.date}T12:00:00Z`);
  if (Number.isNaN(d.getTime())) return props.date;
  const str = new Intl.DateTimeFormat(intlLocale.value, {
    weekday: "short",
    day: "numeric",
    month: "short",
    year: "numeric",
    timeZone: "UTC",
  }).format(d);
  return str.charAt(0).toUpperCase() + str.slice(1);
});

const formattedSelectedTime = computed(() =>
  formatClockTime(props.hour, effectiveMinute.value, settings.use24HourTime)
);

// Monday-first weekday headers (European / Bologna convention)
const weekdayHeaders = computed<string[]>(() => {
  const fmt = new Intl.DateTimeFormat(intlLocale.value, { weekday: "narrow", timeZone: "UTC" });
  // 2024-01-01 is a Monday
  return Array.from({ length: 7 }, (_, i) => fmt.format(new Date(Date.UTC(2024, 0, 1 + i))));
});

interface CalendarCell {
  iso: string;
  day: number;
  inMonth: boolean;
  disabled: boolean;
  selected: boolean;
  isLatest: boolean;
}

const calendarCells = computed<CalendarCell[]>(() => {
  const y = viewYear.value;
  const m = viewMonth.value;
  const firstDayUtc = new Date(Date.UTC(y, m, 1));
  // Convert Sunday=0..Saturday=6 into Monday=0..Sunday=6
  const startOffset = (firstDayUtc.getUTCDay() + 6) % 7;
  const daysInMonth = new Date(Date.UTC(y, m + 1, 0)).getUTCDate();

  const cells: CalendarCell[] = [];

  // Leading days from previous month
  const prevMonthDays = new Date(Date.UTC(y, m, 0)).getUTCDate();
  for (let i = startOffset - 1; i >= 0; i--) {
    const d = prevMonthDays - i;
    const prevDate = new Date(Date.UTC(y, m - 1, d));
    const iso = formatIso(prevDate.getUTCFullYear(), prevDate.getUTCMonth(), prevDate.getUTCDate());
    cells.push({
      iso,
      day: d,
      inMonth: false,
      disabled: iso < props.minDate || iso > props.maxDate,
      selected: iso === props.date,
      isLatest: iso === props.latestDate,
    });
  }

  // Current month days
  for (let d = 1; d <= daysInMonth; d++) {
    const iso = formatIso(y, m, d);
    cells.push({
      iso,
      day: d,
      inMonth: true,
      disabled: iso < props.minDate || iso > props.maxDate,
      selected: iso === props.date,
      isLatest: iso === props.latestDate,
    });
  }

  // Trailing days to complete 6 rows (42 cells) so dialog height never jumps between months!
  const remaining = 42 - cells.length;
  for (let d = 1; d <= remaining; d++) {
    const nextDate = new Date(Date.UTC(y, m + 1, d));
    const iso = formatIso(nextDate.getUTCFullYear(), nextDate.getUTCMonth(), nextDate.getUTCDate());
    cells.push({
      iso,
      day: d,
      inMonth: false,
      disabled: iso < props.minDate || iso > props.maxDate,
      selected: iso === props.date,
      isLatest: iso === props.latestDate,
    });
  }

  return cells;
});

const canGoPrevMonth = computed(() => {
  if (viewYear.value > minParts.value.year) return true;
  return viewYear.value === minParts.value.year && viewMonth.value > minParts.value.month;
});

const canGoNextMonth = computed(() => {
  if (viewYear.value < maxParts.value.year) return true;
  return viewYear.value === maxParts.value.year && viewMonth.value < maxParts.value.month;
});

const stepMonth = (delta: number) => {
  let y = viewYear.value;
  let m = viewMonth.value + delta;
  if (m < 0) {
    m = 11;
    y--;
  } else if (m > 11) {
    m = 0;
    y++;
  }
  viewYear.value = y;
  viewMonth.value = m;
};

const isMonthDisabled = (year: number, month: number): boolean => {
  const firstDay = formatIso(year, month, 1);
  const lastDayNum = new Date(Date.UTC(year, month + 1, 0)).getUTCDate();
  const lastDay = formatIso(year, month, lastDayNum);
  return lastDay < props.minDate || firstDay > props.maxDate;
};

const selectMonth = (month: number) => {
  if (isMonthDisabled(viewYear.value, month)) return;
  viewMonth.value = month;
  showYearMonth.value = false;
};

const selectDay = (cell: CalendarCell) => {
  if (cell.disabled) return;
  emit("update:date", cell.iso);
};

const jumpToLatest = () => {
  emit("update:date", props.latestDate);
  const { year, month } = parseIsoParts(props.latestDate);
  viewYear.value = year;
  viewMonth.value = month;
  showYearMonth.value = false;
};

const momentItems = computed(() =>
  NOTABLE_MOMENTS.map((m) => ({
    moment: m,
    available: props.loadedBounds ? isMomentAvailable(m, props.loadedBounds) : false,
    title: currentLocale.value === "it" ? m.titleIt : m.titleEn,
    description: currentLocale.value === "it" ? m.descIt : m.descEn,
    dateLabel: formatMomentDate(m.date),
    hourLabel: settings.use24HourTime
      ? `${String(m.hour).padStart(2, "0")}:00`
      : formatHourAmPm(m.hour, false),
    viewLabel: momentViewLabel(m.view),
    viewClass: m.view.toLowerCase(),
  }))
);

const hasUnavailableMoments = computed(() => momentItems.value.some((item) => !item.available));

function formatMomentDate(iso: string): string {
  const d = new Date(`${iso}T12:00:00Z`);
  if (Number.isNaN(d.getTime())) return iso;
  return new Intl.DateTimeFormat(intlLocale.value, {
    day: "numeric",
    month: "short",
    year: "numeric",
    timeZone: "UTC",
  }).format(d);
}

function momentViewLabel(v: ViewType): string {
  switch (v) {
    case View.Crowding:
      return t("views.crowding");
    case View.Attendance:
      return t("views.attendance");
    case View.Movements:
      return t("views.movements");
    case View.Medians:
      return t("views.medians");
    default:
      return t("views.areas");
  }
}

const selectMoment = (moment: NotableMoment, available: boolean) => {
  if (!available) return;
  emit("select-moment", moment);
  emit("close");
};

// --- Material 3 Expressive 24-hour Clock Dial geometry (256x256 viewBox) ---
const DIAL_CENTER = 128;
const OUTER_RING_R = 96;
const INNER_RING_R = 61;
const RING_SPLIT_R = 78;

const outerHours = [12, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11];
const innerHours = [0, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23];
const minuteMarks = [0, 5, 10, 15, 20, 25, 30, 35, 40, 45, 50, 55];

function polarPos(index12: number, radius: number): { x: number; y: number } {
  const rad = ((index12 * 30 - 90) * Math.PI) / 180;
  return {
    x: DIAL_CENTER + Math.cos(rad) * radius,
    y: DIAL_CENTER + Math.sin(rad) * radius,
  };
}

function minutePos(minuteVal: number, radius: number): { x: number; y: number } {
  const rad = ((minuteVal * 6 - 90) * Math.PI) / 180;
  return {
    x: DIAL_CENTER + Math.cos(rad) * radius,
    y: DIAL_CENTER + Math.sin(rad) * radius,
  };
}

const isSelectedInnerHour = computed(
  () => settings.use24HourTime && (props.hour === 0 || props.hour >= 13)
);

const handTarget = computed(() => {
  if (dialFocus.value === "hour") {
    const idx = props.hour % 12;
    const r = isSelectedInnerHour.value ? INNER_RING_R : OUTER_RING_R;
    return { ...polarPos(idx, r), knobR: isSelectedInnerHour.value ? 18 : 20 };
  }
  return { ...minutePos(effectiveMinute.value, OUTER_RING_R), knobR: 20 };
});

const selectHour = (h: number) => {
  const clean = ((Math.round(h) % 24) + 24) % 24;
  emit("update:hour", clean);
  if (!allowMinutes.value) {
    emit("update:minute", 0);
  }
};

const selectMinute = (m: number) => {
  if (!allowMinutes.value) {
    emit("update:minute", 0);
    return;
  }
  emit("update:minute", ((Math.round(m) % 60) + 60) % 60);
};

const focusMinutes = () => {
  if (!allowMinutes.value) return;
  dialFocus.value = "minute";
};

function updateFromDialPointer(e: PointerEvent) {
  const svg = dialRef.value;
  if (!svg) return;
  const rect = svg.getBoundingClientRect();
  if (rect.width <= 0 || rect.height <= 0) return;

  const scaleX = 256 / rect.width;
  const scaleY = 256 / rect.height;
  const dx = (e.clientX - rect.left) * scaleX - DIAL_CENTER;
  const dy = (e.clientY - rect.top) * scaleY - DIAL_CENTER;
  const dist = Math.hypot(dx, dy);

  // Angle clockwise from 12 o'clock in [0, 360)
  let deg = (Math.atan2(dy, dx) * 180) / Math.PI + 90;
  if (deg < 0) deg += 360;

  if (dialFocus.value === "hour") {
    const step = Math.round(deg / 30) % 12;
    let nextHour: number;
    if (settings.use24HourTime) {
      const isInner = dist < RING_SPLIT_R;
      nextHour = isInner ? (step === 0 ? 0 : step + 12) : step === 0 ? 12 : step;
    } else {
      nextHour = isPm.value ? step + 12 : step;
    }
    if (nextHour !== props.hour) selectHour(nextHour);
  } else if (allowMinutes.value) {
    const nextMin = Math.round(deg / 6) % 60;
    if (nextMin !== props.minute) selectMinute(nextMin);
  }
}

const onDialPointerDown = (e: PointerEvent) => {
  if (e.button !== 0 && e.pointerType === "mouse") return;
  isDialDragging.value = true;
  (e.currentTarget as Element | null)?.setPointerCapture?.(e.pointerId);
  updateFromDialPointer(e);
};

const onDialPointerMove = (e: PointerEvent) => {
  if (!isDialDragging.value) return;
  updateFromDialPointer(e);
};

const onDialPointerUp = (e: PointerEvent) => {
  if (!isDialDragging.value) return;
  isDialDragging.value = false;
  (e.currentTarget as Element | null)?.releasePointerCapture?.(e.pointerId);
  if (dialFocus.value === "hour" && allowMinutes.value) {
    dialFocus.value = "minute";
  }
};

const onHourInput = (e: Event) => {
  const raw = (e.target as HTMLInputElement).value.replace(/\D/g, "").slice(0, 2);
  hourDraft.value = raw;
  const parsed = Number.parseInt(raw, 10);
  if (settings.use24HourTime) {
    if (Number.isFinite(parsed) && parsed >= 0 && parsed <= 23) {
      selectHour(parsed);
    }
  } else if (Number.isFinite(parsed) && parsed >= 1 && parsed <= 12) {
    const base = parsed % 12;
    selectHour(isPm.value ? base + 12 : base);
  }
};

const onHourBlur = () => {
  hourDraft.value = formatHourDraft(props.hour);
};

const onMinuteInput = (e: Event) => {
  if (!allowMinutes.value) {
    minuteDraft.value = "00";
    return;
  }
  const raw = (e.target as HTMLInputElement).value.replace(/\D/g, "").slice(0, 2);
  minuteDraft.value = raw;
  const parsed = Number.parseInt(raw, 10);
  if (Number.isFinite(parsed) && parsed >= 0 && parsed <= 59) {
    selectMinute(parsed);
  }
};

const onMinuteBlur = () => {
  minuteDraft.value = String(effectiveMinute.value).padStart(2, "0");
};

const stepHour = (delta: number) => {
  selectHour(props.hour + delta);
};

const stepMinute = (delta: number) => {
  if (!allowMinutes.value) return;
  selectMinute(effectiveMinute.value + delta);
};

const jumpToCurrentHour = () => {
  const nowTime = getCurrentTime(allowMinutes.value);
  emit("update:hour", nowTime.hour);
  emit("update:minute", allowMinutes.value ? nowTime.minute : 0);
};

const onKeydown = (e: KeyboardEvent) => {
  if (e.key === "Escape" && props.open) {
    emit("close");
  }
};

onMounted(() => window.addEventListener("keydown", onKeydown));
onBeforeUnmount(() => window.removeEventListener("keydown", onKeydown));
</script>

<template>
  <Teleport to="body">
    <Transition name="dt-modal">
      <div
        v-if="open"
        class="dt-backdrop"
        :style="{ '--picker-accent': accentHex }"
        role="dialog"
        aria-modal="true"
        :aria-label="activeTab === 'date' ? t('timeMachine.selectDate') : t('timeMachine.selectHour')"
        @click.self="emit('close')"
      >
        <div class="dt-surface">
          <div class="sheet-handle-row">
            <span class="sheet-handle" />
          </div>

          <!-- Header with M3E Date / Time segmented switcher (or focused Hour title when hourOnly) -->
          <div class="dt-header">
            <h3 v-if="hourOnly" class="dt-hour-only-title">{{ t("timeMachine.selectHour") }}</h3>
            <div v-else class="tab-switcher" role="tablist">
              <button
                role="tab"
                :aria-selected="activeTab === 'date'"
                class="tab-btn"
                :class="{ active: activeTab === 'date' }"
                @click="activeTab = 'date'"
              >
                <svg width="15" height="15" viewBox="0 -960 960 960" fill="currentColor">
                  <path
                    d="M200-80q-33 0-56.5-23.5T120-160v-560q0-33 23.5-56.5T200-800h40v-80h80v80h320v-80h80v80h40q33 0 56.5 23.5T840-720v560q0 33-23.5 56.5T760-80H200Zm0-80h560v-400H200v400Zm0-480h560v-80H200v80Zm0 0v-80 80Z"
                  />
                </svg>
                <span>{{ t("picker.dateTab") }}</span>
              </button>
              <button
                role="tab"
                :aria-selected="activeTab === 'time'"
                class="tab-btn"
                :class="{ active: activeTab === 'time' }"
                @click="activeTab = 'time'"
              >
                <svg width="15" height="15" viewBox="0 -960 960 960" fill="currentColor">
                  <path
                    d="M582-298 440-440v-200h80v167l118 118-56 57ZM480-80q-83 0-156-31.5T197-197q-54-54-85.5-127T80-480q0-83 31.5-156T197-763q54-54 127-85.5T480-880q83 0 156 31.5T763-763q54 54 85.5 127T880-480q0 83-31.5 156T763-197q-54 54-127 85.5T480-80Zm0-80q134 0 227-93t93-227q0-134-93-227t-227-93q-134 0-227 93t-93 227q0 134 93 227t227 93Z"
                  />
                </svg>
                <span>{{ t("picker.timeTab") }}</span>
              </button>
            </div>

            <button class="close-btn" :aria-label="t('sheet.close')" @click="emit('close')">
              <IconClose />
            </button>
          </div>

          <!-- Selected summary strip -->
          <div v-if="!hourOnly" class="dt-summary">
            <button
              class="summary-pill"
              :class="{ highlighted: activeTab === 'date' }"
              @click="activeTab = 'date'"
            >
              {{ formattedSelectedDate }}
            </button>
            <button
              class="summary-pill time-pill"
              :class="{ highlighted: activeTab === 'time' }"
              @click="activeTab = 'time'"
            >
              {{ formattedSelectedTime }}
            </button>
          </div>

          <div class="dt-body">
            <!-- DATE TAB -->
            <template v-if="activeTab === 'date'">
              <!-- Calendar | Notable Moments segmented switcher -->
              <div class="date-subtab-switcher" role="tablist">
                <button
                  type="button"
                  role="tab"
                  :aria-selected="dateSubTab === 'calendar'"
                  class="subtab-btn"
                  :class="{ active: dateSubTab === 'calendar' }"
                  @click="dateSubTab = 'calendar'"
                >
                  <svg width="14" height="14" viewBox="0 -960 960 960" fill="currentColor" aria-hidden="true">
                    <path d="M200-80q-33 0-56.5-23.5T120-160v-560q0-33 23.5-56.5T200-800h40v-80h80v80h320v-80h80v80h40q33 0 56.5 23.5T840-720v560q0 33-23.5 56.5T760-80H200Zm0-80h560v-400H200v400Zm0-480h560v-80H200v80Z" />
                  </svg>
                  <span>{{ t("picker.calendarTab") }}</span>
                </button>
                <button
                  type="button"
                  role="tab"
                  :aria-selected="dateSubTab === 'moments'"
                  class="subtab-btn"
                  :class="{ active: dateSubTab === 'moments' }"
                  @click="dateSubTab = 'moments'; showYearMonth = false"
                >
                  <svg width="14" height="14" viewBox="0 -960 960 960" fill="currentColor" aria-hidden="true">
                    <path d="m354-287 126-76 126 77-33-144 111-96-146-13-58-136-58 135-146 13 111 97-33 143ZM233-120l65-281L80-590l288-25 112-265 112 265 288 25-218 189 65 281-247-149-247 149Zm247-350Z" />
                  </svg>
                  <span>{{ t("picker.momentsTab") }}</span>
                </button>
              </div>

              <template v-if="dateSubTab === 'calendar'">
              <div class="cal-nav">
                <button
                  class="month-year-btn"
                  :title="t('picker.chooseYearMonth')"
                  @click="showYearMonth = !showYearMonth"
                >
                  <span>{{ currentMonthYearLabel }}</span>
                  <svg
                    class="chevron"
                    :class="{ flipped: showYearMonth }"
                    width="18"
                    height="18"
                    viewBox="0 -960 960 960"
                    fill="currentColor"
                  >
                    <path d="M480-344 240-584l56-56 184 184 184-184 56 56-240 240Z" />
                  </svg>
                </button>

                <div v-if="!showYearMonth" class="nav-arrows">
                  <button
                    class="arrow-btn"
                    :disabled="!canGoPrevMonth"
                    :aria-label="t('picker.prevMonth')"
                    @click="stepMonth(-1)"
                  >
                    <svg width="18" height="18" viewBox="0 -960 960 960" fill="currentColor">
                      <path d="M560-240 320-480l240-240 56 56-184 184 184 184-56 56Z" />
                    </svg>
                  </button>
                  <button
                    class="arrow-btn"
                    :disabled="!canGoNextMonth"
                    :aria-label="t('picker.nextMonth')"
                    @click="stepMonth(1)"
                  >
                    <svg width="18" height="18" viewBox="0 -960 960 960" fill="currentColor">
                      <path d="M504-480 320-664l56-56 240 240-240 240-56-56 184-184Z" />
                    </svg>
                  </button>
                </div>
              </div>

              <!-- Year + Month quick jump grid -->
              <div v-if="showYearMonth" class="ym-panel">
                <div class="year-strip">
                  <button
                    v-for="yr in availableYears"
                    :key="yr"
                    class="year-chip"
                    :class="{ active: yr === viewYear }"
                    @click="viewYear = yr"
                  >
                    {{ yr }}
                  </button>
                </div>
                <div class="month-grid">
                  <button
                    v-for="(label, idx) in monthNamesShort"
                    :key="idx"
                    class="month-chip"
                    :class="{ active: idx === viewMonth }"
                    :disabled="isMonthDisabled(viewYear, idx)"
                    @click="selectMonth(idx)"
                  >
                    {{ label }}
                  </button>
                </div>
              </div>

              <!-- Standard 7-column calendar grid -->
              <div v-else class="cal-grid-wrap">
                <div class="weekday-row">
                  <span v-for="(wd, idx) in weekdayHeaders" :key="idx" class="weekday-cell">
                    {{ wd }}
                  </span>
                </div>
                <div class="days-grid">
                  <button
                    v-for="cell in calendarCells"
                    :key="cell.iso"
                    class="day-cell"
                    :class="{
                      muted: !cell.inMonth,
                      selected: cell.selected,
                      latest: cell.isLatest && !cell.selected,
                    }"
                    :disabled="cell.disabled"
                    @click="selectDay(cell)"
                  >
                    {{ cell.day }}
                  </button>
                </div>
              </div>
              </template>

              <!-- Notable Bologna Moments list -->
              <div v-else class="moments-panel">
                <p class="moments-subtitle">{{ t("picker.momentsSubtitle") }}</p>
                <div class="moments-list">
                  <button
                    v-for="item in momentItems"
                    :key="item.moment.id"
                    type="button"
                    class="moment-card"
                    :class="{ unavailable: !item.available }"
                    :disabled="!item.available"
                    @click="selectMoment(item.moment, item.available)"
                  >
                    <span class="moment-icon" :class="item.viewClass" aria-hidden="true">
                      <svg v-if="item.moment.category === 'trophy'" viewBox="0 -960 960 960" fill="currentColor">
                        <path d="M280-120v-80h160v-124q-49-11-87.5-41.5T296-442q-75-9-125.5-65.5T120-640v-40q0-33 23.5-56.5T200-760h80v-80h400v80h80q33 0 56.5 23.5T840-680v40q0 76-50.5 132.5T664-442q-18 46-56.5 76.5T520-324v124h160v80H280Zm0-408v-152h-80v40q0 38 22 68.5t58 43.5Zm200 128q50 0 85-35t35-85v-240H360v240q0 50 35 85t85 35Zm200-128q36-13 58-43.5t22-68.5v-40h-80v152Zm-200-52Z" />
                      </svg>
                      <svg v-else-if="item.moment.category === 'rain'" viewBox="0 -960 960 960" fill="currentColor">
                        <path d="M260-320q-91 0-155.5-63T40-537q0-78 47-139t123-78q25-92 100-149t170-57q117 0 198.5 81.5T760-680q69 8 114.5 59.5T920-500q0 75-52.5 127.5T740-320H260Zm40 240q-17 0-28.5-11.5T260-120q0-12 6.5-22.5l33.5-53.5q9-14 25-14t25 14l33.5 53.5Q390-132 390-120q0 17-11.5 28.5T350-80h-50Zm260 0q-17 0-28.5-11.5T520-120q0-12 6.5-22.5L560-196q9-14 25-14t25 14l33.5 53.5Q650-132 650-120q0 17-11.5 28.5T610-80h-50Z" />
                      </svg>
                      <svg v-else-if="item.moment.category === 'sun'" viewBox="0 -960 960 960" fill="currentColor">
                        <path d="M440-760v-160h80v160h-80Zm266 110-55-55 112-115 56 57-113 113Zm54 210v-80h160v80H760ZM440-40v-160h80v160h-80ZM254-652 140-763l57-56 113 113-56 54Zm508 512L651-255l54-54 114 110-57 59ZM40-440v-80h160v80H40Zm157 300-56-57 112-112 29 27 29 28-114 114Zm283-100q-100 0-170-70t-70-170q0-100 70-170t170-70q100 0 170 70t70 170q0 100-70 170t-170 70Z" />
                      </svg>
                      <svg v-else-if="item.moment.category === 'film'" viewBox="0 -960 960 960" fill="currentColor">
                        <path d="m160-800 80 160h120l-80-160h80l80 160h120l-80-160h80l80 160h120l-80-160h120q33 0 56.5 23.5T880-720v480q0 33-23.5 56.5T800-160H160q-33 0-56.5-23.5T80-240v-480q0-33 23.5-56.5T160-800Zm0 240v320h640v-320H160Z" />
                      </svg>
                      <svg v-else-if="item.moment.category === 'lockdown'" viewBox="0 -960 960 960" fill="currentColor">
                        <path d="M240-80q-33 0-56.5-23.5T160-160v-400q0-33 23.5-56.5T240-640h40v-80q0-83 58.5-141.5T480-920q83 0 141.5 58.5T680-720v80h40q33 0 56.5 23.5T800-560v400q0 33-23.5 56.5T720-80H240Zm240-200q33 0 56.5-23.5T560-360q0-33-23.5-56.5T480-440q-33 0-56.5 23.5T400-360q0 33 23.5 56.5T480-280ZM360-640h240v-80q0-50-35-85t-85-35q-50 0-85 35t-35 85v80Z" />
                      </svg>
                      <svg v-else viewBox="0 -960 960 960" fill="currentColor">
                        <path d="m354-287 126-76 126 77-33-144 111-96-146-13-58-136-58 135-146 13 111 97-33 143ZM233-120l65-281L80-590l288-25 112-265 112 265 288 25-218 189 65 281-247-149-247 149Z" />
                      </svg>
                    </span>
                    <div class="moment-info">
                      <div class="moment-title-row">
                        <span class="moment-title">{{ item.title }}</span>
                        <span v-if="!item.available" class="moment-lock-pill">
                          {{ t("picker.momentUnavailable") }}
                        </span>
                      </div>
                      <p class="moment-desc">{{ item.description }}</p>
                      <div class="moment-meta">
                        <span class="moment-date">{{ item.dateLabel }} · {{ item.hourLabel }}</span>
                        <span class="moment-view-chip" :class="item.viewClass">{{ item.viewLabel }}</span>
                      </div>
                    </div>
                  </button>
                </div>
                <p v-if="hasUnavailableMoments" class="moments-hint">
                  {{ t("picker.momentBackfillHint") }}
                </p>
              </div>
            </template>

            <!-- TIME TAB (Material 3 Expressive 24h Clock Dial + Keyboard Input) -->
            <template v-else>
              <div class="m3-time-panel">
                <!-- Large M3E Digital Hour : Minute Display / Inputs -->
                <div class="m3-time-display">
                  <div class="m3-time-field-wrap">
                    <input
                      v-if="keyboardMode"
                      :value="hourDraft"
                      type="text"
                      inputmode="numeric"
                      maxlength="2"
                      class="m3-time-box m3-time-input"
                      :class="{ active: dialFocus === 'hour' }"
                      :aria-label="t('picker.hour')"
                      @focus="dialFocus = 'hour'; ($event.target as HTMLInputElement).select()"
                      @input="onHourInput"
                      @blur="onHourBlur"
                      @keydown.up.prevent="stepHour(1)"
                      @keydown.down.prevent="stepHour(-1)"
                    />
                    <button
                      v-else
                      type="button"
                      class="m3-time-box"
                      :class="{ active: dialFocus === 'hour' }"
                      :aria-label="t('picker.hour')"
                      @click="dialFocus = 'hour'"
                    >
                      {{ displayHourText }}
                    </button>
                    <span v-if="keyboardMode" class="m3-field-caption">{{ t("picker.hour") }}</span>
                  </div>

                  <span class="m3-time-colon" aria-hidden="true">:</span>

                  <div class="m3-time-field-wrap">
                    <input
                      v-if="keyboardMode"
                      :value="allowMinutes ? minuteDraft : '00'"
                      type="text"
                      inputmode="numeric"
                      maxlength="2"
                      :disabled="!allowMinutes"
                      class="m3-time-box m3-time-input"
                      :class="{ active: dialFocus === 'minute' && allowMinutes, locked: !allowMinutes }"
                      :aria-label="t('picker.minutes')"
                      @focus="focusMinutes(); ($event.target as HTMLInputElement).select()"
                      @input="onMinuteInput"
                      @blur="onMinuteBlur"
                      @keydown.up.prevent="stepMinute(1)"
                      @keydown.down.prevent="stepMinute(-1)"
                    />
                    <button
                      v-else
                      type="button"
                      class="m3-time-box"
                      :class="{ active: dialFocus === 'minute' && allowMinutes, locked: !allowMinutes }"
                      :disabled="!allowMinutes"
                      :aria-label="t('picker.minutes')"
                      @click="focusMinutes"
                    >
                      {{ String(effectiveMinute).padStart(2, "0") }}
                    </button>
                    <span v-if="keyboardMode" class="m3-field-caption">{{ t("picker.minutes") }}</span>
                  </div>

                  <div v-if="!settings.use24HourTime" class="m3-period-toggle" role="radiogroup">
                    <button
                      type="button"
                      role="radio"
                      :aria-checked="!isPm"
                      class="m3-period-btn"
                      :class="{ active: !isPm }"
                      @click="setPeriod(false)"
                    >
                      AM
                    </button>
                    <button
                      type="button"
                      role="radio"
                      :aria-checked="isPm"
                      class="m3-period-btn"
                      :class="{ active: isPm }"
                      @click="setPeriod(true)"
                    >
                      PM
                    </button>
                  </div>
                </div>

                <!-- Interactive M3E Clock Dial -->
                <div v-if="!keyboardMode" class="m3-dial-wrap">
                  <svg
                    ref="dialRef"
                    class="m3-dial-svg"
                    viewBox="0 0 256 256"
                    role="slider"
                    :aria-label="dialFocus === 'hour' ? t('picker.hour') : t('picker.minutes')"
                    :aria-valuemin="0"
                    :aria-valuemax="dialFocus === 'hour' ? 23 : 59"
                    :aria-valuenow="dialFocus === 'hour' ? hour : effectiveMinute"
                    @pointerdown="onDialPointerDown"
                    @pointermove="onDialPointerMove"
                    @pointerup="onDialPointerUp"
                    @pointercancel="isDialDragging = false"
                  >
                    <!-- Dial face -->
                    <circle cx="128" cy="128" r="124" class="dial-face" />

                    <!-- Selector hand + knob -->
                    <line
                      x1="128"
                      y1="128"
                      :x2="handTarget.x"
                      :y2="handTarget.y"
                      class="dial-hand"
                    />
                    <circle cx="128" cy="128" r="4.5" class="dial-center-dot" />
                    <circle
                      :cx="handTarget.x"
                      :cy="handTarget.y"
                      :r="handTarget.knobR"
                      class="dial-knob"
                    />
                    <!-- Tiny center pip when minute is not on a 5-min tick -->
                    <circle
                      v-if="dialFocus === 'minute' && effectiveMinute % 5 !== 0"
                      :cx="handTarget.x"
                      :cy="handTarget.y"
                      r="3"
                      class="dial-knob-pip"
                    />

                    <!-- Hour mode: Outer 12,1..11 (+ Inner 00,13..23 when 24-hour clock is active) -->
                    <template v-if="dialFocus === 'hour'">
                      <text
                        v-for="(h, idx) in outerHours"
                        :key="'oh-' + h"
                        :x="polarPos(idx, OUTER_RING_R).x"
                        :y="polarPos(idx, OUTER_RING_R).y"
                        class="dial-label outer"
                        :class="{
                          selected: settings.use24HourTime
                            ? hour === h
                            : (hour % 12 === 0 ? 12 : hour % 12) === h,
                        }"
                      >
                        {{ h }}
                      </text>
                      <template v-if="settings.use24HourTime">
                        <text
                          v-for="(h, idx) in innerHours"
                          :key="'ih-' + h"
                          :x="polarPos(idx, INNER_RING_R).x"
                          :y="polarPos(idx, INNER_RING_R).y"
                          class="dial-label inner"
                          :class="{ selected: hour === h }"
                        >
                          {{ String(h).padStart(2, "0") }}
                        </text>
                      </template>
                    </template>

                    <!-- Minute mode: 00, 05 .. 55 -->
                    <template v-else>
                      <text
                        v-for="(m, idx) in minuteMarks"
                        :key="'m-' + m"
                        :x="polarPos(idx, OUTER_RING_R).x"
                        :y="polarPos(idx, OUTER_RING_R).y"
                        class="dial-label outer"
                        :class="{ selected: effectiveMinute === m }"
                      >
                        {{ String(m).padStart(2, "0") }}
                      </text>
                    </template>
                  </svg>
                </div>

                <!-- Keyboard quick +/- steppers for ergonomic desktop/touch tweaking -->
                <div v-else class="m3-kb-steppers">
                  <div class="m3-kb-stepper-group">
                    <button type="button" class="kb-step-btn" aria-label="-1h" @click="stepHour(-1)">−</button>
                    <button type="button" class="kb-step-btn" aria-label="+1h" @click="stepHour(1)">+</button>
                  </div>
                  <div class="m3-kb-stepper-group">
                    <button
                      type="button"
                      class="kb-step-btn"
                      :disabled="!allowMinutes"
                      aria-label="-5m"
                      @click="stepMinute(-5)"
                    >
                      −
                    </button>
                    <button
                      type="button"
                      class="kb-step-btn"
                      :disabled="!allowMinutes"
                      aria-label="+5m"
                      @click="stepMinute(5)"
                    >
                      +
                    </button>
                  </div>
                </div>

                <p v-if="!allowMinutes" class="m3-locked-hint">
                  {{ t("picker.minutesLocked") }}
                </p>
              </div>
            </template>
          </div>

          <div v-if="!(activeTab === 'date' && dateSubTab === 'moments')" class="dt-footer">
            <div class="footer-left">
              <button
                v-if="activeTab === 'time'"
                type="button"
                class="mode-icon-btn"
                :title="keyboardMode ? t('picker.dialMode') : t('picker.keyboardMode')"
                :aria-label="keyboardMode ? t('picker.dialMode') : t('picker.keyboardMode')"
                @click="keyboardMode = !keyboardMode"
              >
                <!-- Clock icon when in keyboard mode -->
                <svg v-if="keyboardMode" width="18" height="18" viewBox="0 -960 960 960" fill="currentColor">
                  <path
                    d="M582-298 440-440v-200h80v167l118 118-56 57ZM480-80q-83 0-156-31.5T197-197q-54-54-85.5-127T80-480q0-83 31.5-156T197-763q54-54 127-85.5T480-880q83 0 156 31.5T763-763q54 54 85.5 127T880-480q0 83-31.5 156T763-197q-54 54-127 85.5T480-80Zm0-80q134 0 227-93t93-227q0-134-93-227t-227-93q-134 0-227 93t-93 227q0 134 93 227t227 93Z"
                  />
                </svg>
                <!-- Keyboard icon when in clock dial mode -->
                <svg v-else width="18" height="18" viewBox="0 -960 960 960" fill="currentColor">
                  <path
                    d="M160-200q-33 0-56.5-23.5T80-280v-400q0-33 23.5-56.5T160-760h640q33 0 56.5 23.5T880-680v400q0 33-23.5 56.5T800-200H160Zm0-80h640v-400H160v400Zm160-40h320v-80H320v80ZM200-440h80v-80h-80v80Zm120 0h80v-80h-80v80Zm120 0h80v-80h-80v80Zm120 0h80v-80h-80v80Zm120 0h80v-80h-80v80ZM200-560h80v-80h-80v80Zm120 0h80v-80h-80v80Zm120 0h80v-80h-80v80Zm120 0h80v-80h-80v80Zm120 0h80v-80h-80v80Z"
                  />
                </svg>
              </button>

              <button
                v-if="activeTab === 'date'"
                class="secondary-btn"
                @click="jumpToLatest"
              >
                {{ t("picker.latest") }}
              </button>
              <button
                v-else
                class="secondary-btn"
                @click="jumpToCurrentHour"
              >
                {{ t("picker.now") }}
              </button>
            </div>

            <button class="primary-btn" @click="emit('close')">
              {{ t("picker.done") }}
            </button>
          </div>
        </div>
      </div>
    </Transition>
  </Teleport>
</template>

<style lang="scss" scoped>
.dt-backdrop {
  position: fixed;
  inset: 0;
  z-index: 65;
  display: flex;
  align-items: flex-end;
  justify-content: center;
  background: rgba(10, 14, 22, 0.44);
  backdrop-filter: blur(6px);
  -webkit-backdrop-filter: blur(6px);

  @media (min-width: 640px) {
    align-items: center;
    padding: 24px;
  }
}

.dt-surface {
  width: 100%;
  max-height: 88dvh;
  display: flex;
  flex-direction: column;
  border-radius: 28px 28px 0 0;
  background: var(--md-surface-container-low);
  backdrop-filter: blur(24px) saturate(1.45);
  -webkit-backdrop-filter: blur(24px) saturate(1.45);
  border: none;
  box-shadow: var(--md-shadow-dock);
  color: var(--md-on-surface);
  overflow: hidden;
  padding-bottom: max(14px, env(safe-area-inset-bottom));

  @media (min-width: 640px) {
    max-width: 396px;
    border-radius: 28px;
    border: 1px solid var(--md-outline-variant);
    padding-bottom: 16px;
  }
}

.sheet-handle-row {
  display: flex;
  justify-content: center;
  padding: 10px 0 2px;
  flex-shrink: 0;

  @media (min-width: 640px) {
    display: none;
  }

  .sheet-handle {
    width: 36px;
    height: 4px;
    border-radius: var(--md-shape-pill);
    background: var(--md-outline-variant);
  }
}

.dt-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 12px 16px 8px;
  flex-shrink: 0;

  @media (min-width: 640px) {
    padding-top: 16px;
  }

  .dt-hour-only-title {
    margin: 0;
    padding-left: 2px;
    font-family: var(--font-display);
    font-size: 18px;
    font-weight: 700;
    color: var(--md-on-surface);
  }

  .close-btn {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    width: 34px;
    height: 34px;
    border-radius: 50%;
    border: none;
    background: var(--md-surface-container-high);
    color: var(--md-on-surface);
    cursor: pointer;
    flex-shrink: 0;

    &:hover {
      background: var(--md-surface-container-highest);
    }
  }
}

.tab-switcher {
  display: inline-flex;
  gap: 4px;
  padding: 4px;
  border-radius: var(--md-shape-pill);
  background: var(--md-surface-container);
  border: 1px solid var(--md-outline-variant);

  .tab-btn {
    display: inline-flex;
    align-items: center;
    gap: 6px;
    height: 32px;
    padding: 0 14px;
    border-radius: var(--md-shape-pill);
    border: none;
    background: transparent;
    color: var(--md-on-surface-variant);
    font-size: 13px;
    font-weight: 600;
    cursor: pointer;
    transition: background-color 150ms var(--md-emphasized),
      color 150ms var(--md-emphasized),
      transform 140ms var(--md-spring);

    &.active {
      background: var(--picker-accent, var(--md-primary));
      color: #ffffff;
      font-weight: 700;
    }

    &:active {
      transform: scale(0.95);
    }
  }
}

.dt-summary {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 0 16px 10px;
  flex-shrink: 0;

  .summary-pill {
    padding: 6px 12px;
    border-radius: 14px;
    border: 1px solid var(--md-outline-variant);
    background: var(--md-surface-container);
    color: var(--md-on-surface-variant);
    font-family: var(--font-display);
    font-size: 13px;
    font-weight: 600;
    cursor: pointer;
    transition: border-color 150ms ease, color 150ms ease;

    &.time-pill {
      font-variant-numeric: tabular-nums;
      margin-left: auto;
    }

    &.highlighted {
      color: var(--md-on-surface);
      border-color: color-mix(in srgb, var(--picker-accent, var(--md-primary)) 55%, transparent);
    }
  }
}

.dt-body {
  padding: 0 16px 6px;
  overflow-y: auto;
  min-height: 0;
  flex: 1 1 auto;
}

.cal-nav {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;

  .month-year-btn {
    display: inline-flex;
    align-items: center;
    gap: 4px;
    height: 36px;
    padding: 0 12px;
    border-radius: var(--md-shape-pill);
    border: none;
    background: var(--md-surface-container);
    color: var(--md-on-surface);
    font-family: var(--font-display);
    font-size: 14.5px;
    font-weight: 700;
    cursor: pointer;
    transition: background-color 140ms ease;

    &:hover {
      background: var(--md-surface-container-high);
    }

    .chevron {
      transition: transform 200ms var(--md-spring);

      &.flipped {
        transform: rotate(180deg);
      }
    }
  }

  .nav-arrows {
    display: inline-flex;
    gap: 6px;
  }

  .arrow-btn {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    width: 34px;
    height: 34px;
    border-radius: 50%;
    border: none;
    background: var(--md-surface-container);
    color: var(--md-on-surface);
    cursor: pointer;
    transition: background-color 140ms ease, transform 140ms var(--md-spring);

    &:hover:not(:disabled) {
      background: var(--md-surface-container-high);
    }

    &:active:not(:disabled) {
      transform: scale(0.92);
    }

    &:disabled {
      opacity: 0.32;
      cursor: not-allowed;
    }
  }
}

.ym-panel {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 8px 0 6px;

  .year-strip {
    display: grid;
    grid-template-columns: repeat(3, 1fr);
    gap: 6px;
  }

  .year-chip,
  .month-chip {
    height: 38px;
    border-radius: 14px;
    border: 1px solid var(--md-outline-variant);
    background: var(--md-surface-container);
    color: var(--md-on-surface);
    font-size: 13px;
    font-weight: 600;
    font-variant-numeric: tabular-nums;
    cursor: pointer;
    transition: background-color 140ms ease, color 140ms ease, transform 140ms var(--md-spring);

    &:hover:not(:disabled):not(.active) {
      background: var(--md-surface-container-high);
    }

    &.active {
      background: var(--picker-accent, var(--md-primary));
      border-color: var(--picker-accent, var(--md-primary));
      color: #ffffff;
      font-weight: 700;
    }

    &:disabled {
      opacity: 0.28;
      cursor: not-allowed;
    }

    &:active:not(:disabled) {
      transform: scale(0.95);
    }
  }

  .month-grid {
    display: grid;
    grid-template-columns: repeat(4, 1fr);
    gap: 6px;
  }
}

.cal-grid-wrap {
  padding: 6px 8px 8px;
  border-radius: 20px;
  background: var(--md-surface-container);
  border: 1px solid var(--md-outline-variant);
}

.weekday-row {
  display: grid;
  grid-template-columns: repeat(7, 1fr);
  margin-bottom: 4px;

  .weekday-cell {
    text-align: center;
    font-size: 11px;
    font-weight: 700;
    color: var(--md-on-surface-variant);
    padding: 4px 0;
  }
}

.days-grid {
  display: grid;
  grid-template-columns: repeat(7, 1fr);
  place-items: center;
  row-gap: 4px;
  column-gap: 2px;
}

.day-cell {
  width: 38px;
  height: 38px;
  max-width: 100%;
  aspect-ratio: 1;
  padding: 0;
  border-radius: 50%;
  border: 1.5px solid transparent;
  background: transparent;
  color: var(--md-on-surface);
  font-size: 13px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  transition: background-color 130ms ease,
    transform 140ms var(--md-spring),
    color 130ms ease,
    box-shadow 150ms ease;

  &.muted {
    color: var(--md-on-surface-variant);
    opacity: 0.45;
  }

  &:hover:not(:disabled):not(.selected) {
    background: var(--md-surface-container-high);
  }

  &.latest {
    border-color: var(--picker-accent, var(--md-primary));
    color: var(--picker-accent, var(--md-primary));
    font-weight: 700;
  }

  &.selected {
    background: var(--picker-accent, var(--md-primary));
    color: var(--md-on-primary);
    font-weight: 700;
    opacity: 1;
    box-shadow: 0 2px 8px color-mix(in srgb, var(--picker-accent, var(--md-primary)) 38%, transparent);
  }

  &:disabled {
    opacity: 0.22;
    cursor: not-allowed;
  }

  &:active:not(:disabled) {
    transform: scale(0.9);
  }
}

.m3-time-panel {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 16px;
  padding: 6px 0 4px;
}

.m3-time-display {
  display: flex;
  align-items: flex-start;
  justify-content: center;
  gap: 8px;
}

.m3-time-field-wrap {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
}

.m3-time-box {
  width: 92px;
  height: 74px;
  border-radius: 18px;
  border: 2px solid transparent;
  background: var(--md-surface-container-high);
  color: var(--md-on-surface);
  font-family: var(--font-display);
  font-size: 40px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
  letter-spacing: -0.02em;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  text-align: center;
  cursor: pointer;
  outline: none;
  transition: background-color 150ms var(--md-emphasized),
    color 150ms var(--md-emphasized),
    border-color 150ms ease,
    transform 140ms var(--md-spring);

  &.active {
    background: color-mix(in srgb, var(--picker-accent, var(--md-primary)) 18%, var(--md-surface-container));
    border-color: var(--picker-accent, var(--md-primary));
    color: var(--picker-accent, var(--md-primary));
  }

  &.locked,
  &:disabled {
    opacity: 0.42;
    cursor: not-allowed;
    border-color: var(--md-outline-variant);
    background: var(--md-surface-container);
    color: var(--md-on-surface-variant);
  }

  &:active:not(:disabled) {
    transform: scale(0.96);
  }
}

.m3-time-input {
  padding: 0;
  appearance: none;
  -moz-appearance: textfield;
}

.m3-field-caption {
  font-size: 11px;
  font-weight: 600;
  color: var(--md-on-surface-variant);
}

.m3-time-colon {
  height: 74px;
  display: inline-flex;
  align-items: center;
  font-family: var(--font-display);
  font-size: 38px;
  font-weight: 700;
  line-height: 1;
  color: var(--md-on-surface);
  user-select: none;
}

.m3-period-toggle {
  display: flex;
  flex-direction: column;
  height: 74px;
  width: 52px;
  margin-left: 6px;
  border-radius: 16px;
  border: 1.5px solid var(--md-outline-variant);
  overflow: hidden;
  background: var(--md-surface-container);
}

.m3-period-btn {
  flex: 1;
  border: none;
  background: transparent;
  color: var(--md-on-surface-variant);
  font-family: var(--font-display);
  font-size: 13px;
  font-weight: 700;
  cursor: pointer;
  transition: background-color 140ms ease, color 140ms ease;

  & + & {
    border-top: 1px solid var(--md-outline-variant);
  }

  &.active {
    background: color-mix(in srgb, var(--picker-accent, var(--md-primary)) 20%, var(--md-surface-container));
    color: var(--picker-accent, var(--md-primary));
  }
}

.m3-dial-wrap {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
}

.m3-dial-svg {
  width: 248px;
  height: 248px;
  touch-action: none;
  user-select: none;
  -webkit-user-select: none;
  cursor: pointer;

  .dial-face {
    fill: var(--md-surface-container);
    stroke: var(--md-outline-variant);
    stroke-width: 1;
  }

  .dial-hand {
    stroke: var(--picker-accent, var(--md-primary));
    stroke-width: 2.5;
    stroke-linecap: round;
  }

  .dial-center-dot,
  .dial-knob {
    fill: var(--picker-accent, var(--md-primary));
  }

  .dial-knob-pip {
    fill: #ffffff;
  }

  .dial-label {
    text-anchor: middle;
    dominant-baseline: central;
    font-family: var(--font-display);
    font-variant-numeric: tabular-nums;
    pointer-events: none;
    transition: fill 120ms ease;

    &.outer {
      font-size: 15px;
      font-weight: 600;
      fill: var(--md-on-surface);
    }

    &.inner {
      font-size: 12.5px;
      font-weight: 600;
      fill: var(--md-on-surface-variant);
    }

    &.selected {
      fill: #ffffff;
      font-weight: 700;
    }
  }
}

.m3-kb-steppers {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 28px;
  padding-top: 2px;
}

.m3-kb-stepper-group {
  display: inline-flex;
  gap: 8px;
}

.kb-step-btn {
  width: 40px;
  height: 36px;
  border-radius: var(--md-shape-pill);
  border: 1px solid var(--md-outline-variant);
  background: var(--md-surface-container);
  color: var(--md-on-surface);
  font-size: 18px;
  font-weight: 600;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  transition: background-color 140ms ease, transform 140ms var(--md-spring);

  &:hover:not(:disabled) {
    background: var(--md-surface-container-high);
  }

  &:active:not(:disabled) {
    transform: scale(0.93);
  }

  &:disabled {
    opacity: 0.34;
    cursor: not-allowed;
  }
}

.m3-locked-hint {
  margin: 0;
  padding: 5px 12px;
  border-radius: var(--md-shape-pill);
  background: var(--md-surface-container);
  color: var(--md-on-surface-variant);
  font-size: 11.5px;
  font-weight: 500;
  text-align: center;
}

.dt-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 12px 16px 0;
  flex-shrink: 0;

  .footer-left {
    display: inline-flex;
    align-items: center;
    gap: 8px;
  }

  .mode-icon-btn {
    width: 40px;
    height: 40px;
    border-radius: 50%;
    border: 1px solid var(--md-outline-variant);
    background: var(--md-surface-container);
    color: var(--md-on-surface);
    display: inline-flex;
    align-items: center;
    justify-content: center;
    cursor: pointer;
    transition: background-color 140ms ease, transform 140ms var(--md-spring);

    &:hover {
      background: var(--md-surface-container-high);
    }

    &:active {
      transform: scale(0.93);
    }
  }

  .secondary-btn,
  .primary-btn {
    height: 40px;
    min-height: 40px;
    padding: 0 18px;
    border-radius: var(--md-shape-pill);
    border: none;
    font-size: 13.5px;
    font-weight: 700;
    cursor: pointer;
    transition: transform 150ms var(--md-spring), filter 150ms ease, background-color 150ms ease;

    &:active {
      transform: scale(0.96);
    }
  }

  .secondary-btn {
    background: var(--md-surface-container-high);
    color: var(--md-on-surface);

    &:hover {
      background: var(--md-surface-container-highest);
    }
  }

  .primary-btn {
    background: var(--picker-accent, var(--md-primary));
    color: #ffffff;
    min-width: 96px;

    &:hover {
      filter: brightness(1.06);
    }
  }
}

.dt-modal-enter-active,
.dt-modal-leave-active {
  transition: opacity 180ms var(--md-emphasized);

  .dt-surface {
    transition: transform 260ms var(--md-spring), opacity 180ms var(--md-emphasized);
  }
}

.dt-modal-enter-from,
.dt-modal-leave-to {
  opacity: 0;

  .dt-surface {
    opacity: 0;
    transform: translateY(24px) scale(0.97);
  }
}

.date-subtab-switcher {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 4px;
  padding: 3px;
  margin-bottom: 12px;
  border-radius: var(--md-shape-pill);
  background: var(--md-surface-container-high);
  border: 1px solid var(--md-outline-variant);

  .subtab-btn {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    gap: 6px;
    height: 34px;
    border: none;
    border-radius: var(--md-shape-pill);
    background: transparent;
    color: var(--md-on-surface-variant);
    font-size: 12.5px;
    font-weight: 600;
    cursor: pointer;
    transition: background-color 150ms ease, color 150ms ease;

    &.active {
      background: var(--picker-accent, var(--md-primary));
      color: #ffffff;
      font-weight: 700;
    }
  }
}

.moments-panel {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding-bottom: 4px;
}

.moments-subtitle {
  margin: 0;
  font-size: 12px;
  font-weight: 500;
  color: var(--md-on-surface-variant);
  text-align: center;
}

.moments-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.moment-card {
  width: 100%;
  display: flex;
  align-items: flex-start;
  gap: 12px;
  padding: 11px 12px;
  border-radius: 18px;
  border: 1px solid var(--md-outline-variant);
  background: var(--md-surface-container);
  color: var(--md-on-surface);
  text-align: left;
  cursor: pointer;
  transition: background-color 150ms ease, border-color 150ms ease, transform 140ms var(--md-spring);

  &:hover:not(:disabled) {
    background: var(--md-surface-container-high);
    border-color: var(--picker-accent, var(--md-primary));
  }

  &:active:not(:disabled) {
    transform: scale(0.985);
  }

  &.unavailable,
  &:disabled {
    opacity: 0.45;
    cursor: not-allowed;
    filter: grayscale(0.45);
  }
}

.moment-icon {
  width: 36px;
  height: 36px;
  border-radius: 12px;
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;

  svg {
    width: 19px;
    height: 19px;
  }

  &.crowding {
    background: var(--view-crowding-container);
    color: var(--view-crowding-on-container);
  }
  &.attendance {
    background: var(--view-attendance-container);
    color: var(--view-attendance-on-container);
  }
  &.movements {
    background: var(--view-movements-container);
    color: var(--view-movements-on-container);
  }
  &.medians {
    background: var(--view-medians-container);
    color: var(--view-medians-on-container);
  }
}

.moment-info {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.moment-title-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.moment-title {
  font-size: 13.5px;
  font-weight: 700;
  color: var(--md-on-surface);
  line-height: 1.25;
}

.moment-lock-pill {
  flex-shrink: 0;
  font-size: 10px;
  font-weight: 700;
  padding: 2px 7px;
  border-radius: var(--md-shape-pill);
  background: var(--md-surface-container-highest);
  color: var(--md-on-surface-variant);
}

.moment-desc {
  margin: 0;
  font-size: 12px;
  line-height: 1.38;
  color: var(--md-on-surface-variant);
}

.moment-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-top: 3px;
}

.moment-date {
  font-size: 11px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  color: var(--md-on-surface-variant);
}

.moment-view-chip {
  font-size: 10.5px;
  font-weight: 700;
  padding: 2px 8px;
  border-radius: var(--md-shape-pill);

  &.crowding {
    background: var(--view-crowding-container);
    color: var(--view-crowding-on-container);
  }
  &.attendance {
    background: var(--view-attendance-container);
    color: var(--view-attendance-on-container);
  }
  &.movements {
    background: var(--view-movements-container);
    color: var(--view-movements-on-container);
  }
  &.medians {
    background: var(--view-medians-container);
    color: var(--view-medians-on-container);
  }
}

.moments-hint {
  margin: 2px 4px 0;
  font-size: 11px;
  line-height: 1.4;
  color: var(--md-on-surface-variant);
  text-align: center;
}
</style>
