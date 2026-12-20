<script setup lang="ts">
import { onMounted, ref } from "vue";
import Map from "@/components/Map.vue";
import TopBar from "@/components/TopBar.vue";
import View, { type ViewType } from "@/utils/views";
import Maps, { type MapsType } from "@/utils/maps";
import { getInitialDate } from "@/utils/utils";
import { fetchMetadata } from "@/scripts/api";

const view = ref<ViewType>(View.Areas);
const maps = ref<MapsType>(Maps.Default);
const date = ref<string>(getInitialDate());
const hour = ref<number>(12);
const minDate = ref<string | undefined>(undefined);
const maxDate = ref<string | undefined>(undefined);

const updateView = (newView: ViewType) => {
  view.value = newView;
};

const updateMaps = (newMap: MapsType) => {
  maps.value = newMap;
};

const updateDate = (newDate: string) => {
  date.value = newDate;
};

const updateHour = (newHour: number) => {
  hour.value = newHour;
};

onMounted(async () => {
  const metadata = await fetchMetadata();
  if (!metadata) return;

  const earliest = metadata.crowding_attendance.min_date ?? metadata.movements.min_date;
  const latest = metadata.crowding_attendance.max_date ?? metadata.movements.max_date;

  if (earliest) minDate.value = earliest;
  if (latest) {
    maxDate.value = latest;
    if (date.value > latest) {
      date.value = latest;
    }
  }
});
</script>

<template>
  <header>
    <TopBar
      :date="date"
      :hour="hour"
      :min-date="minDate"
      :max-date="maxDate"
      @update:date="updateDate"
      @update:hour="updateHour"
    />
  </header>
  <main>
    <Map
      :date="date"
      :hour="hour"
      :maps="maps"
      :view="view"
      @update:view="updateView"
      @update:maps="updateMaps"
    />
  </main>
</template>

<style scoped>
</style>
