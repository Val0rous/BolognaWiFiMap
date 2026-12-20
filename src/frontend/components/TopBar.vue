<script setup lang="ts">
import { computed, ref, watch } from "vue";
import { useDark } from "@vueuse/core";
import DateIcon from "./icons/IconDate.vue";
import TimeIcon from "./icons/IconTime.vue";
import MenuIcon from "./icons/IconMenu.vue";
import IconKeyboardArrowLeft from "@/components/icons/IconKeyboardArrowLeft.vue";
import IconKeyboardArrowRight from "@/components/icons/IconKeyboardArrowRight.vue";
import { calculateDate } from "@/utils/utils";
import { t } from "@/i18n";

const props = defineProps<{
  date: string;
  hour: number;
  minDate?: string;
  maxDate?: string;
}>();

const emit = defineEmits<{
  "update:date": [newDate: string];
  "update:hour": [newHour: number];
}>();

const date = ref<string>(props.date);
const hour = ref<number>(props.hour);

// Keep local inputs synchronized if parent adjusts date (e.g., clamping to latest DB date)
watch(
  () => props.date,
  (newDate) => {
    date.value = newDate;
  }
);

watch(
  () => props.hour,
  (newHour) => {
    hour.value = newHour;
  }
);

const updateDate = () => {
  if (date.value) {
    emit("update:date", date.value);
  }
};

const updateHour = () => {
  const clamped = Math.max(0, Math.min(23, Math.round(hour.value || 0)));
  hour.value = clamped;
  emit("update:hour", clamped);
};

const increaseHour = () => {
  if (hour.value < 23) {
    hour.value += 1;
    emit("update:hour", hour.value);
  } else {
    hour.value = 0;
    emit("update:hour", hour.value);
    date.value = calculateDate(date.value, 1);
    emit("update:date", date.value);
  }
};

const decreaseHour = () => {
  if (hour.value > 0) {
    hour.value -= 1;
    emit("update:hour", hour.value);
  } else {
    hour.value = 23;
    emit("update:hour", hour.value);
    date.value = calculateDate(date.value, -1);
    emit("update:date", date.value);
  }
};

const isDark = useDark();
const lightLogo = new URL("@/assets/opendata.png", import.meta.url).href;
const darkLogo = new URL("@/assets/opendata_bw.png", import.meta.url).href;
const currentLogo = computed(() => (isDark.value ? darkLogo : lightLogo));
</script>

<template>
  <div class="header">
    <div class="menu">
      <MenuIcon class="icon" />
      {{ t("app.title") }}
    </div>
    <div class="logo">
      <img :src="currentLogo" :alt="t('app.openDataAlt')" />
    </div>
  </div>
  <div class="datetime-setup">
    <div class="date-setup">
      <DateIcon class="icon" />
      <input
        id="date"
        v-model="date"
        type="date"
        :min="minDate"
        :max="maxDate"
        @change="updateDate"
      />
    </div>

    <div class="time-setup">
      <TimeIcon class="icon" />
      <IconKeyboardArrowLeft class="variation-icon minus icon" @click="decreaseHour" />
      <input
        id="hour"
        v-model.number="hour"
        max="23"
        min="0"
        type="number"
        @change="updateHour"
      />
      <IconKeyboardArrowRight class="variation-icon plus icon" @click="increaseHour" />
    </div>
  </div>
</template>
