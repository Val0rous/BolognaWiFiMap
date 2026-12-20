<script setup lang="ts">
import { ref, watch } from "vue";
import CrowdingIcon from "./icons/IconCrowding.vue";
import AttendanceIcon from "./icons/IconAttendance.vue";
import PassengersIcon from "./icons/IconPassengers.vue";
import MediansIcon from "./icons/IconMedians.vue";
import View, { type ViewType } from "@/utils/views";
import { t } from "@/i18n";

const props = defineProps<{
  currentView?: ViewType;
}>();

const emit = defineEmits<{
  viewChange: [view: ViewType];
}>();

const selectedView = ref<ViewType>(props.currentView ?? View.Areas);

watch(
  () => props.currentView,
  (newView) => {
    if (newView) selectedView.value = newView;
  }
);

const changeView = (newView: ViewType) => {
  const oldView = selectedView.value;
  const view = oldView !== newView ? newView : View.Areas;
  selectedView.value = view;
  emit("viewChange", view);
};
</script>

<template>
  <div class="view-buttons" @touchstart.stop @touchmove.stop>
    <button
      :class="{ selected: selectedView === View.Crowding }"
      class="map-button crowding"
      @click="changeView(View.Crowding)"
    >
      <span class="icon">
        <CrowdingIcon />
      </span>
      <span class="label">{{ t("views.crowding") }}</span>
    </button>

    <button
      :class="{ selected: selectedView === View.Attendance }"
      class="map-button attendance"
      @click="changeView(View.Attendance)"
    >
      <span class="icon">
        <AttendanceIcon />
      </span>
      <span class="label">{{ t("views.attendance") }}</span>
    </button>

    <button
      :class="{ selected: selectedView === View.Movements }"
      class="map-button movements"
      @click="changeView(View.Movements)"
    >
      <span class="icon">
        <PassengersIcon />
      </span>
      <span class="label">{{ t("views.movements") }}</span>
    </button>

    <button
      :class="{ selected: selectedView === View.Medians }"
      class="map-button medians"
      @click="changeView(View.Medians)"
    >
      <span class="icon">
        <MediansIcon />
      </span>
      <span class="label">{{ t("views.medians") }}</span>
    </button>
  </div>
</template>

<style lang="scss" scoped>
</style>
