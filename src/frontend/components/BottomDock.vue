<script setup lang="ts">
import { computed } from "vue";
import View, { type ViewType } from "@/utils/views";
import { t } from "@/i18n";
import TimeMachine from "./TimeMachine.vue";
import Navbar from "./Navbar.vue";

export interface DockSnackbar {
  message: string;
  isPending: boolean;
  jumpDate: string | null;
  isError?: boolean;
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
  hourlyActivity: number[];
  yearlyActivity: { epochMs: number; value: number }[];
  snackbar: DockSnackbar | null;
}>();

const emit = defineEmits<{
  "update:date": [newDate: string];
  "update:hour": [newHour: number];
  "update:minute": [newMinute: number];
  "update:view": [newView: ViewType];
  reset: [];
  "jump-date": [targetDate: string];
  retry: [];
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
</script>

<template>
  <div class="bottom-dock-scrim">
    <div class="bottom-dock-wrap">
      <Transition name="snackbar-pop">
        <div
          v-if="snackbar"
          class="dock-snackbar"
          role="status"
          aria-live="polite"
        >
          <span
            class="snackbar-dot"
            :style="{ backgroundColor: snackbar.isError ? '#e53935' : snackbarAccent }"
          />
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
          :hourly-activity="hourlyActivity"
          :yearly-activity="yearlyActivity"
          @update:date="emit('update:date', $event)"
          @update:hour="emit('update:hour', $event)"
          @update:minute="emit('update:minute', $event)"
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
  background: linear-gradient(
    to bottom,
    transparent 0%,
    color-mix(in srgb, var(--md-scrim) 68%, transparent) 58%,
    var(--md-scrim) 100%
  );
  padding: 16px 12px max(10px, env(safe-area-inset-bottom));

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
  gap: 8px;
  pointer-events: none;
}

.dock-snackbar {
  pointer-events: auto;
  display: inline-flex;
  align-items: center;
  gap: 9px;
  max-width: 100%;
  padding: 8px 12px 8px 14px;
  border-radius: var(--md-shape-pill);
  background: var(--md-surface-container-low);
  backdrop-filter: blur(20px) saturate(1.45);
  -webkit-backdrop-filter: blur(20px) saturate(1.45);
  border: 1px solid var(--md-outline-variant);
  box-shadow: var(--md-shadow-dock);
  color: var(--md-on-surface);
  font-size: 12.5px;
  line-height: 1.3;

  .snackbar-dot {
    width: 8px;
    height: 8px;
    border-radius: 50%;
    flex-shrink: 0;
  }

  .snackbar-text {
    font-weight: 500;
    color: var(--md-on-surface);
  }

  .snackbar-action {
    flex-shrink: 0;
    padding: 4px 10px;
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

.snackbar-pop-enter-active,
.snackbar-pop-leave-active {
  transition: opacity 180ms var(--md-emphasized), transform 240ms var(--md-spring);
}

.snackbar-pop-enter-from,
.snackbar-pop-leave-to {
  opacity: 0;
  transform: translateY(10px) scale(0.96);
}

.bottom-dock-surface {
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
