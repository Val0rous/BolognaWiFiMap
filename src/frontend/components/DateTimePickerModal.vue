<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from "vue";
import IconClose from "@/components/icons/IconClose.vue";
import { isContinuousTime } from "@/utils/settings";
import { getCurrentTime } from "@/utils/utils";
import { intlLocale, t } from "@/i18n";

export type PickerTab = "date" | "time";

const props = defineProps<{
  open: boolean;
  initialTab: PickerTab;
  date: string;
  hour: number;
  minute: number;
  minDate: string;
  maxDate: string;
  latestDate: string;
  accentHex: string;
  hourlyActivity: number[];
}>();

const emit = defineEmits<{
  close: [];
  "update:date": [newDate: string];
  "update:hour": [newHour: number];
  "update:minute": [newMinute: number];
}>();

const activeTab = ref<PickerTab>(props.initialTab);
const showYearMonth = ref(false);
const viewYear = ref<number>(2026);
const viewMonth = ref<number>(0); // 0..11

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

watch(
  () => props.open,
  (isOpen) => {
    if (isOpen) {
      activeTab.value = props.initialTab;
      showYearMonth.value = false;
      const { year, month } = parseIsoParts(props.date);
      viewYear.value = year;
      viewMonth.value = month;
    }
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

const formattedSelectedTime = computed(
  () => `${String(props.hour).padStart(2, "0")}:${String(props.minute).padStart(2, "0")}`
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

const timeBands = computed(() => [
  { label: t("picker.night"), hours: [0, 1, 2, 3, 4, 5] },
  { label: t("picker.morning"), hours: [6, 7, 8, 9, 10, 11] },
  { label: t("picker.afternoon"), hours: [12, 13, 14, 15, 16, 17] },
  { label: t("picker.evening"), hours: [18, 19, 20, 21, 22, 23] },
]);

const minuteOptions = [0, 15, 30, 45];

const selectHour = (h: number) => {
  emit("update:hour", h);
  if (!isContinuousTime.value) {
    emit("update:minute", 0);
  }
};

const stepHour = (delta: number) => {
  const next = (props.hour + delta + 24) % 24;
  emit("update:hour", next);
};

const selectMinute = (m: number) => {
  emit("update:minute", Math.max(0, Math.min(59, Math.round(m))));
};

const onMinuteRangeInput = (e: Event) => {
  const val = Number.parseInt((e.target as HTMLInputElement).value, 10);
  if (Number.isFinite(val)) selectMinute(val);
};

const jumpToCurrentHour = () => {
  const nowTime = getCurrentTime(isContinuousTime.value);
  emit("update:hour", nowTime.hour);
  emit("update:minute", nowTime.minute);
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

          <!-- Header with M3E Date / Time segmented switcher -->
          <div class="dt-header">
            <div class="tab-switcher" role="tablist">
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
          <div class="dt-summary">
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

            <!-- TIME TAB -->
            <template v-else>
              <div class="time-hero">
                <button class="step-btn" aria-label="-1h" @click="stepHour(-1)">−</button>
                <div class="hero-readout">{{ formattedSelectedTime }}</div>
                <button class="step-btn" aria-label="+1h" @click="stepHour(1)">+</button>
              </div>

              <div class="time-bands">
                <div v-for="band in timeBands" :key="band.label" class="time-band">
                  <span class="band-label">{{ band.label }}</span>
                  <div class="band-grid">
                    <button
                      v-for="h in band.hours"
                      :key="h"
                      class="hour-tile"
                      :class="{ active: hour === h }"
                      @click="selectHour(h)"
                    >
                      <span class="hour-num">{{ String(h).padStart(2, "0") }}</span>
                      <span v-if="hourlyActivity.length === 24" class="activity-track" aria-hidden="true">
                        <span
                          class="activity-fill"
                          :style="{ width: `${Math.round((hourlyActivity[h] ?? 0) * 100)}%` }"
                        />
                      </span>
                    </button>
                  </div>
                </div>
              </div>

              <div v-if="isContinuousTime" class="minute-panel">
                <div class="minute-row">
                  <span class="minute-label">
                    {{ t("picker.minutes") }} · :{{ String(minute).padStart(2, "0") }}
                  </span>
                  <div class="minute-chips">
                    <button
                      v-for="m in minuteOptions"
                      :key="m"
                      class="minute-chip"
                      :class="{ active: minute === m }"
                      @click="selectMinute(m)"
                    >
                      :{{ String(m).padStart(2, "0") }}
                    </button>
                  </div>
                </div>
                <input
                  type="range"
                  min="0"
                  max="59"
                  step="1"
                  :value="minute"
                  class="minute-slider"
                  :aria-label="t('picker.minutes')"
                  @input="onMinuteRangeInput"
                />
              </div>
            </template>
          </div>

          <div class="dt-footer">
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
  border: 1px solid var(--md-outline-variant);
  box-shadow: var(--md-shadow-dock);
  color: var(--md-on-surface);
  overflow: hidden;
  padding-bottom: max(14px, env(safe-area-inset-bottom));

  @media (min-width: 640px) {
    max-width: 396px;
    border-radius: 28px;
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

.time-hero {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 18px;
  padding: 8px 12px 12px;

  .hero-readout {
    font-family: var(--font-display);
    font-size: 32px;
    font-weight: 700;
    font-variant-numeric: tabular-nums;
    letter-spacing: -0.02em;
    color: var(--md-on-surface);
    min-width: 102px;
    text-align: center;
  }

  .step-btn {
    width: 38px;
    height: 38px;
    border-radius: 50%;
    border: 1px solid var(--md-outline-variant);
    background: var(--md-surface-container);
    color: var(--md-on-surface);
    font-size: 20px;
    font-weight: 600;
    cursor: pointer;
    display: inline-flex;
    align-items: center;
    justify-content: center;
    transition: background-color 140ms ease, transform 140ms var(--md-spring);

    &:hover {
      background: var(--md-surface-container-high);
    }

    &:active {
      transform: scale(0.92);
    }
  }
}

.time-bands {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.time-band {
  display: flex;
  flex-direction: column;
  gap: 5px;

  .band-label {
    font-size: 10.5px;
    font-weight: 700;
    text-transform: uppercase;
    letter-spacing: 0.04em;
    color: var(--md-on-surface-variant);
    padding-left: 2px;
  }

  .band-grid {
    display: grid;
    grid-template-columns: repeat(6, 1fr);
    gap: 5px;
  }
}

.hour-tile {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 4px;
  height: 40px;
  padding: 4px 5px;
  border-radius: 13px;
  border: 1px solid var(--md-outline-variant);
  background: var(--md-surface-container);
  color: var(--md-on-surface);
  cursor: pointer;
  transition: background-color 140ms ease, border-color 140ms ease, transform 140ms var(--md-spring);

  .hour-num {
    font-size: 13px;
    font-weight: 700;
    font-variant-numeric: tabular-nums;
    line-height: 1;
  }

  .activity-track {
    width: 100%;
    height: 3px;
    border-radius: 999px;
    background: color-mix(in srgb, var(--md-outline-variant) 55%, transparent);
    overflow: hidden;
  }

  .activity-fill {
    display: block;
    height: 100%;
    border-radius: 999px;
    background: var(--picker-accent, var(--md-primary));
  }

  &:hover:not(.active) {
    background: var(--md-surface-container-high);
  }

  &.active {
    background: var(--picker-accent, var(--md-primary));
    border-color: var(--picker-accent, var(--md-primary));
    color: #ffffff;

    .activity-track {
      background: rgba(255, 255, 255, 0.3);
    }

    .activity-fill {
      background: #ffffff;
    }
  }

  &:active {
    transform: scale(0.93);
  }
}

.minute-panel {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-top: 10px;
  padding: 9px 11px;
  border-radius: 16px;
  background: var(--md-surface-container);
  border: 1px solid var(--md-outline-variant);
}

.minute-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;

  .minute-label {
    font-size: 12px;
    font-weight: 700;
    font-variant-numeric: tabular-nums;
    color: var(--md-on-surface-variant);
  }

  .minute-chips {
    display: inline-flex;
    gap: 5px;
  }

  .minute-chip {
    height: 28px;
    padding: 0 10px;
    border-radius: var(--md-shape-pill);
    border: none;
    background: var(--md-surface-container-high);
    color: var(--md-on-surface);
    font-size: 11.5px;
    font-weight: 700;
    font-variant-numeric: tabular-nums;
    cursor: pointer;

    &.active {
      background: var(--picker-accent, var(--md-primary));
      color: #ffffff;
    }
  }
}

.minute-slider {
  width: 100%;
  accent-color: var(--picker-accent, var(--md-primary));
  cursor: pointer;
}

.dt-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 12px 16px 0;
  flex-shrink: 0;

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
</style>
