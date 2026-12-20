<script setup lang="ts">
import { computed, ref, watch } from "vue";
import LayersIcon from "./icons/IconLayers.vue";
import IconClose from "@/components/icons/IconClose.vue";
import Maps, { type MapsType } from "@/utils/maps";
import { isDark } from "@/utils/theme";
import { t } from "@/i18n";

import streetsLight from "./icons/streets_96.png";
import streetsDark from "./icons/streets_dark_96.png";
import satelliteLight from "./icons/satellite_96.png";
import satelliteDark from "./icons/satellite_dark_96.png";
import terrainLight from "./icons/terrain_96.png";
import terrainDark from "./icons/terrain_dark_96.png";

const props = defineProps<{
  currentMap?: MapsType;
}>();

const emit = defineEmits<{
  mapChange: [newMap: MapsType];
}>();

const isPickerVisible = ref(false);
const selectedMap = ref<MapsType>(props.currentMap ?? Maps.Default);

const streetsImg = computed(() => (isDark.value ? streetsDark : streetsLight));
const satelliteImg = computed(() => (isDark.value ? satelliteDark : satelliteLight));
const terrainImg = computed(() => (isDark.value ? terrainDark : terrainLight));

watch(
  () => props.currentMap,
  (newMap) => {
    if (newMap) selectedMap.value = newMap;
  }
);

const togglePicker = () => {
  isPickerVisible.value = !isPickerVisible.value;
};

const hidePicker = () => {
  isPickerVisible.value = false;
};

const changeMap = (newMap: MapsType) => {
  selectedMap.value = newMap;
  emit("mapChange", newMap);
  hidePicker();
};
</script>

<template>
  <div class="layers-fab">
    <button
      :aria-label="t('layers.mapType')"
      :title="t('layers.mapType')"
      @click="togglePicker"
    >
      <LayersIcon />
    </button>
  </div>

  <Transition name="layer-sheet">
    <div v-if="isPickerVisible" class="layer-picker">
      <div class="layer-picker-topbar">
        <span class="label">{{ t("layers.mapType") }}</span>
        <button class="close-btn" :aria-label="t('sheet.close')" @click="hidePicker">
          <IconClose />
        </button>
      </div>
      <div class="layer-picker-bottombar">
        <button
          :class="{ selected: selectedMap === Maps.Default }"
          @click="changeMap(Maps.Default)"
        >
          <span class="icon">
            <img :alt="t('layers.default')" :src="streetsImg" />
          </span>
          {{ t("layers.default") }}
        </button>
        <button
          :class="{ selected: selectedMap === Maps.Satellite }"
          @click="changeMap(Maps.Satellite)"
        >
          <span class="icon">
            <img :alt="t('layers.satellite')" :src="satelliteImg" />
          </span>
          {{ t("layers.satellite") }}
        </button>
        <button
          :class="{ selected: selectedMap === Maps.Terrain }"
          @click="changeMap(Maps.Terrain)"
        >
          <span class="icon">
            <img :alt="t('layers.terrain')" :src="terrainImg" />
          </span>
          {{ t("layers.terrain") }}
        </button>
      </div>
    </div>
  </Transition>
</template>
