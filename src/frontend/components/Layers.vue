<script setup lang="ts">
import { ref, watch } from "vue";
import LayersIcon from "./icons/IconLayers.vue";
import IconClose from "@/components/icons/IconClose.vue";
import Maps, { type MapsType } from "@/utils/maps";
import { t } from "@/i18n";

const props = defineProps<{
  currentMap?: MapsType;
}>();

const emit = defineEmits<{
  mapChange: [newMap: MapsType];
}>();

const isPickerVisible = ref(false);
const selectedMap = ref<MapsType>(props.currentMap ?? Maps.Default);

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
            <img :alt="t('layers.default')" src="./icons/streets_96.png" />
          </span>
          {{ t("layers.default") }}
        </button>
        <button
          :class="{ selected: selectedMap === Maps.Satellite }"
          @click="changeMap(Maps.Satellite)"
        >
          <span class="icon">
            <img :alt="t('layers.satellite')" src="./icons/satellite_96.png" />
          </span>
          {{ t("layers.satellite") }}
        </button>
        <button
          :class="{ selected: selectedMap === Maps.Terrain }"
          @click="changeMap(Maps.Terrain)"
        >
          <span class="icon">
            <img :alt="t('layers.terrain')" src="./icons/terrain_96.png" />
          </span>
          {{ t("layers.terrain") }}
        </button>
      </div>
    </div>
  </Transition>
</template>
