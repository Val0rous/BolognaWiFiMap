<script setup lang="ts">
import type { ViewType } from "@/utils/views";
import TimeMachine from "./TimeMachine.vue";
import Navbar from "./Navbar.vue";

defineProps<{
  date: string;
  hour: number;
  minute: number;
  minDate: string;
  maxDate: string;
  latestDate: string;
  latestHour: number;
  view: ViewType;
  hourlyActivity: number[];
}>();

const emit = defineEmits<{
  "update:date": [newDate: string];
  "update:hour": [newHour: number];
  "update:minute": [newMinute: number];
  "update:view": [newView: ViewType];
  reset: [];
}>();
</script>

<template>
  <div class="bottom-dock-scrim">
    <div class="bottom-dock-wrap">
      <div class="bottom-dock-surface">
        <TimeMachine
          :date="date"
          :hour="hour"
          :minute="minute"
          :min-date="minDate"
          :max-date="maxDate"
          :latest-date="latestDate"
          :latest-hour="latestHour"
          :view="view"
          :hourly-activity="hourlyActivity"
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
  pointer-events: auto;
}

.bottom-dock-surface {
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
