<script setup lang="ts">
import View, { type ViewType } from "@/utils/views";
import IconMap from "./icons/IconMap.vue";
import IconCrowding from "./icons/IconCrowding.vue";
import IconAttendance from "./icons/IconAttendance.vue";
import IconPassengers from "./icons/IconPassengers.vue";
import IconMedians from "./icons/IconMedians.vue";
import { t, type TranslationKey } from "@/i18n";

defineProps<{
  currentView: ViewType;
}>();

const emit = defineEmits<{
  viewChange: [view: ViewType];
}>();

interface NavItem {
  view: ViewType;
  labelKey: TranslationKey;
  colorClass: string;
  icon: typeof IconMap;
}

const navItems: NavItem[] = [
  { view: View.Areas, labelKey: "views.areas", colorClass: "areas", icon: IconMap },
  { view: View.Crowding, labelKey: "views.crowding", colorClass: "crowding", icon: IconCrowding },
  { view: View.Attendance, labelKey: "views.attendance", colorClass: "attendance", icon: IconAttendance },
  { view: View.Movements, labelKey: "views.movements", colorClass: "movements", icon: IconPassengers },
  { view: View.Medians, labelKey: "views.medians", colorClass: "medians", icon: IconMedians },
];
</script>

<template>
  <nav class="m3e-navbar" role="tablist" :aria-label="t('guide.viewsTitle')">
    <button
      v-for="item in navItems"
      :key="item.view"
      role="tab"
      class="nav-item"
      :class="[item.colorClass, { selected: currentView === item.view }]"
      :aria-selected="currentView === item.view"
      :title="t(item.labelKey)"
      @click="emit('viewChange', item.view)"
    >
      <span class="nav-pill">
        <component :is="item.icon" class="nav-icon" />
        <span class="nav-label">{{ t(item.labelKey) }}</span>
      </span>
    </button>
  </nav>
</template>

<style lang="scss" scoped>
.m3e-navbar {
  display: flex;
  align-items: center;
  width: 100%;
  padding: 6px 6px;
  gap: 2px;
}

.nav-item {
  flex: 1;
  min-width: 0;
  height: 46px;
  padding: 0 2px;
  border: none;
  background: transparent;
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  color: var(--md-on-surface-variant);

  .nav-pill {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    gap: 6px;
    width: 100%;
    max-width: 88px;
    height: 40px;
    padding: 0 10px;
    border-radius: var(--md-shape-pill);
    transition: background-color 140ms var(--md-emphasized),
      color 140ms var(--md-emphasized),
      transform 160ms var(--md-spring);

    @media (min-width: 600px) {
      max-width: none;
    }
  }

  .nav-icon {
    width: 22px;
    height: 22px;
    flex-shrink: 0;
  }

  .nav-label {
    display: none;
    font-size: 12px;
    font-weight: 600;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;

    @media (min-width: 600px) {
      display: inline;
    }
  }

  &:hover:not(.selected) .nav-pill {
    background: var(--md-surface-container-high);
    color: var(--md-on-surface);
  }

  &:active .nav-pill {
    transform: scale(0.94);
  }

  &.selected {
    .nav-pill {
      max-width: 92px;

      @media (min-width: 600px) {
        max-width: none;
      }
    }

    &.areas .nav-pill {
      background: var(--view-areas-container);
      color: var(--view-areas-on-container);
    }

    &.crowding .nav-pill {
      background: var(--view-crowding-container);
      color: var(--view-crowding-on-container);
    }

    &.attendance .nav-pill {
      background: var(--view-attendance-container);
      color: var(--view-attendance-on-container);
    }

    &.movements .nav-pill {
      background: var(--view-movements-container);
      color: var(--view-movements-on-container);
    }

    &.medians .nav-pill {
      background: var(--view-medians-container);
      color: var(--view-medians-on-container);
    }
  }
}
</style>
