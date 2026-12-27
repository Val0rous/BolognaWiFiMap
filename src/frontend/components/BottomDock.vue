<script setup lang="ts">
import { computed } from "vue";
import View, { type ViewType } from "@/utils/views";
import { t } from "@/i18n";
import TimeMachine from "./TimeMachine.vue";
import Navbar from "./Navbar.vue";
import WeatherBadge from "./WeatherBadge.vue";
import type { ActiveWeatherSample } from "@/utils/weather";
import type { LoadedDateBounds, NotableMoment } from "@/utils/notableMoments";
import IconMap from "@/components/icons/IconMap.vue";
import IconCrowding from "@/components/icons/IconCrowding.vue";
import IconAttendance from "@/components/icons/IconAttendance.vue";
import IconPassengers from "@/components/icons/IconPassengers.vue";
import IconMedians from "@/components/icons/IconMedians.vue";

export interface DockSnackbar {
  message: string;
  isPending: boolean;
  jumpDate: string | null;
  isError?: boolean;
  isSuccess?: boolean;
}

const props = defineProps<{
  date: string;
  hour: number;
  minute: number;
  minDate: string;
  maxDate: string;
  latestDate: string;
  latestHour: number;
  latestMinute: number;
  view: ViewType;
  range?: "Day" | "Year";
  hourlyActivity: { epochMs: number; value: number }[];
  weekdayBaseline?: (number[] | null)[];
  yearlyActivity: { epochMs: number; value: number }[];
  weather?: ActiveWeatherSample | null;
  snackbar: DockSnackbar | null;
  loadedBounds?: LoadedDateBounds;
}>();

const emit = defineEmits<{
  "update:date": [newDate: string];
  "update:hour": [newHour: number];
  "update:minute": [newMinute: number];
  "update:view": [newView: ViewType];
  "update:range": [newRange: "Day" | "Year"];
  "select-moment": [moment: NotableMoment];
  reset: [];
  "jump-date": [targetDate: string];
  retry: [];
  "open-weather": [];
}>();

const snackbarAccent = computed(() => {
  switch (props.view) {
    case View.Crowding:
      return "var(--view-crowding)";
    case View.Attendance:
      return "var(--view-attendance)";
    case View.Movements:
      return "var(--view-movements)";
    case View.Medians:
      return "var(--view-medians)";
    default:
      return "var(--view-areas)";
  }
});

const snackbarViewClass = computed(() => {
  if (props.snackbar?.isError) return "warning";
  if (props.snackbar?.isSuccess) return "success";
  switch (props.view) {
    case View.Crowding:
      return "crowding";
    case View.Attendance:
      return "attendance";
    case View.Movements:
      return "movements";
    case View.Medians:
      return "medians";
    default:
      return "areas";
  }
});

const snackbarIconComponent = computed(() => {
  switch (props.view) {
    case View.Crowding:
      return IconCrowding;
    case View.Attendance:
      return IconAttendance;
    case View.Movements:
      return IconPassengers;
    case View.Medians:
      return IconMedians;
    default:
      return IconMap;
  }
});
</script>

<template>
  <div class="bottom-dock-scrim">
    <div class="bottom-dock-wrap">
      <div v-if="weather" class="dock-weather-row">
        <WeatherBadge :weather="weather" @open="emit('open-weather')" />
      </div>

      <Transition name="snackbar-slide">
        <div v-if="snackbar" class="snackbar-slot">
          <div
            class="dock-snackbar"
            role="status"
            aria-live="polite"
          >
            <span
              class="snackbar-icon"
              :class="snackbarViewClass"
              aria-hidden="true"
            >
              <svg
                v-if="snackbar.isError"
                viewBox="0 -960 960 960"
                fill="currentColor"
              >
                <path
                  d="M109-120q-11 0-20-5.5T75-140q-5-9-5.5-19.5T75-180l370-640q6-10 15.5-15t19.5-5q10 0 19.5 5t15.5 15l370 640q6 10 5.5 20.5T885-140q-5 9-14 14.5t-20 5.5H109Zm371-120q17 0 28.5-11.5T520-280q0-17-11.5-28.5T480-320q-17 0-28.5 11.5T440-280q0 17 11.5 28.5T480-240Zm0-120q17 0 28.5-11.5T520-400v-120q0-17-11.5-28.5T480-560q-17 0-28.5 11.5T440-520v120q0 17 11.5 28.5T480-360Z"
                />
              </svg>
              <svg
                v-else-if="snackbar.isSuccess"
                viewBox="0 -960 960 960"
                fill="currentColor"
              >
                <path d="M382-240 154-468l57-57 171 171 367-367 57 57-424 424Z" />
              </svg>
              <template v-else>
                <component :is="snackbarIconComponent" />
                <svg class="snackbar-slash" viewBox="0 0 28 28" fill="none">
                  <line
                    x1="6"
                    y1="6"
                    x2="22"
                    y2="22"
                    stroke="var(--slash-knockout)"
                    stroke-width="3.6"
                    stroke-linecap="round"
                  />
                  <line
                    x1="6"
                    y1="6"
                    x2="22"
                    y2="22"
                    stroke="currentColor"
                    stroke-width="1.9"
                    stroke-linecap="round"
                  />
                </svg>
              </template>
            </span>
            <span class="snackbar-text">{{ snackbar.message }}</span>
            <button
              v-if="snackbar.isError"
              class="snackbar-action"
              :style="{ color: snackbarAccent }"
              @click="emit('retry')"
            >
              {{ t("snackbar.retry") }}
            </button>
            <button
              v-else-if="snackbar.jumpDate"
              class="snackbar-action"
              :style="{ color: snackbarAccent }"
              @click="emit('jump-date', snackbar.jumpDate)"
            >
              {{ t("snackbar.jumpToLatest") }}
            </button>
          </div>
        </div>
      </Transition>

      <div class="bottom-dock-surface">
        <TimeMachine
          :date="date"
          :hour="hour"
          :minute="minute"
          :min-date="minDate"
          :max-date="maxDate"
          :latest-date="latestDate"
          :latest-hour="latestHour"
          :latest-minute="latestMinute"
          :view="view"
          :range="range"
          :hourly-activity="hourlyActivity"
          :weekday-baseline="weekdayBaseline"
          :yearly-activity="yearlyActivity"
          :loaded-bounds="loadedBounds"
          @update:date="emit('update:date', $event)"
          @update:hour="emit('update:hour', $event)"
          @update:minute="emit('update:minute', $event)"
          @update:range="emit('update:range', $event)"
          @select-moment="emit('select-moment', $event)"
          @reset="emit('reset')"
        />
        <Navbar
          :current-view="view"
          @view-change="emit('update:view', $event)"
        />
      </div>
    </div>
  </div>
</template>

<style lang="scss" scoped>
.bottom-dock-scrim {
  position: fixed;
  left: 0;
  right: 0;
  bottom: 0;
  z-index: 20;
  pointer-events: none;
  background: none;
  padding: 12px 12px max(10px, env(safe-area-inset-bottom));

  @media (min-width: 768px) {
    background: none;
    padding: 0 16px 14px;
  }
}

.bottom-dock-wrap {
  width: 100%;
  max-width: 620px;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 0;
  pointer-events: none;
}

.snackbar-slot {
  position: relative;
  z-index: 1;
  width: 100%;
  display: flex;
  justify-content: center;
  max-height: 96px;
  margin-bottom: 8px;
  pointer-events: none;
}

.dock-snackbar {
  pointer-events: auto;
  display: inline-flex;
  align-items: center;
  gap: 10px;
  max-width: 100%;
  padding: 7px 10px 7px 9px;
  border-radius: var(--md-shape-pill);
  background: var(--md-surface-container-low);
  backdrop-filter: blur(20px) saturate(1.45);
  -webkit-backdrop-filter: blur(20px) saturate(1.45);
  border: 1px solid var(--md-outline-variant);
  box-shadow: var(--md-shadow-dock);
  color: var(--md-on-surface);
  font-size: 12.5px;
  line-height: 1.25;

  .snackbar-icon {
    position: relative;
    display: inline-flex;
    align-items: center;
    justify-content: center;
    width: 28px;
    height: 28px;
    border-radius: 10px;
    flex-shrink: 0;

    :deep(svg:not(.snackbar-slash)) {
      width: 16px;
      height: 16px;
    }

    .snackbar-slash {
      position: absolute;
      inset: 0;
      width: 100%;
      height: 100%;
      pointer-events: none;
    }

    &.areas {
      --slash-knockout: var(--view-areas-container);
      background: var(--view-areas-container);
      color: var(--view-areas-on-container);
    }
    &.crowding {
      --slash-knockout: var(--view-crowding-container);
      background: var(--view-crowding-container);
      color: var(--view-crowding-on-container);
    }
    &.attendance {
      --slash-knockout: var(--view-attendance-container);
      background: var(--view-attendance-container);
      color: var(--view-attendance-on-container);
    }
    &.movements {
      --slash-knockout: var(--view-movements-container);
      background: var(--view-movements-container);
      color: var(--view-movements-on-container);
    }
    &.medians {
      --slash-knockout: var(--view-medians-container);
      background: var(--view-medians-container);
      color: var(--view-medians-on-container);
    }
    &.warning {
      background: #fef3c7;
      color: #b45309;

      :global(html.dark) & {
        background: #5c4100;
        color: #fde68a;
      }
    }
    &.success {
      background: #dcfce7;
      color: #15803d;

      :global(html.dark) & {
        background: #14532d;
        color: #86efac;
      }
    }
  }

  .snackbar-text {
    font-weight: 500;
    letter-spacing: -0.01em;
    text-wrap: balance;
    color: var(--md-on-surface);
  }

  .snackbar-action {
    flex-shrink: 0;
    white-space: nowrap;
    padding: 5px 11px;
    border-radius: var(--md-shape-pill);
    border: none;
    background: var(--md-surface-container-high);
    font-size: 12px;
    font-weight: 700;
    cursor: pointer;
    transition: background-color 140ms ease, transform 140ms var(--md-spring);

    &:hover {
      background: var(--md-surface-container-highest);
    }

    &:active {
      transform: scale(0.95);
    }
  }
}

.snackbar-slide-enter-active,
.snackbar-slide-leave-active {
  transition:
    max-height 260ms var(--md-spring),
    margin-bottom 260ms var(--md-spring),
    opacity 200ms var(--md-emphasized),
    transform 260ms var(--md-spring);
}

.snackbar-slide-enter-from,
.snackbar-slide-leave-to {
  max-height: 0;
  margin-bottom: 0;
  opacity: 0;
  transform: translateY(16px);
}

.dock-weather-row {
  position: relative;
  z-index: 2;
  width: 100%;
  display: flex;
  justify-content: flex-start;
  padding: 0 4px;
  margin-bottom: 8px;
  pointer-events: none;
}

.bottom-dock-surface {
  position: relative;
  z-index: 2;
  pointer-events: auto;
  width: 100%;
  border-radius: var(--md-shape-dock);
  background: var(--md-surface-container-low);
  backdrop-filter: blur(20px) saturate(1.45);
  -webkit-backdrop-filter: blur(20px) saturate(1.45);
  border: 1px solid var(--md-outline-variant);
  box-shadow: var(--md-shadow-dock);
  display: flex;
  flex-direction: column;
  align-items: center;
  transition: background-color 220ms var(--md-emphasized),
    border-color 220ms var(--md-emphasized);
}
</style>
