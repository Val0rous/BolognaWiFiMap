<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from "vue";
import { t } from "@/i18n";

const props = withDefaults(
  defineProps<{
    bearing: number;
    pitch: number;
    hasInstallBelow3d?: boolean;
  }>(),
  { hasInstallBelow3d: false }
);

const emit = defineEmits<{
  rotate: [bearing: number];
  "reset-north": [];
}>();

const dialRef = ref<HTMLButtonElement | null>(null);
const isDragging = ref(false);

let startPointerAngle = 0;
let startBearing = 0;
let didDrag = false;

const isRotated = computed(() => {
  const norm = ((props.bearing % 360) + 360) % 360;
  return norm > 1.5 && norm < 358.5;
});

// Google Maps-style auto-hide on mobile/tablet:
// stays visible while rotated, and lingers briefly (~1.5s) after returning to North before fading out.
const showMobileCompass = ref(false);
let hideTimer: ReturnType<typeof setTimeout> | null = null;

watch(
  isRotated,
  (rotated) => {
    if (hideTimer) {
      clearTimeout(hideTimer);
      hideTimer = null;
    }
    if (rotated) {
      showMobileCompass.value = true;
    } else if (showMobileCompass.value) {
      hideTimer = setTimeout(() => {
        showMobileCompass.value = false;
        hideTimer = null;
      }, 1500);
    }
  },
  { immediate: true }
);

onBeforeUnmount(() => {
  if (hideTimer) clearTimeout(hideTimer);
});

// Google Earth-style 3D perspective tilt + live rotation of the desktop compass rose
const roseStyle = computed(() => ({
  transform: `perspective(140px) rotateX(${Math.min(52, props.pitch * 0.65).toFixed(1)}deg) rotateZ(${(-props.bearing).toFixed(1)}deg)`,
}));

const mobileNeedleStyle = computed(() => ({
  transform: `rotate(${(-props.bearing).toFixed(1)}deg)`,
}));

function angleFromCenter(e: PointerEvent): number {
  const el = dialRef.value;
  if (!el) return 0;
  const rect = el.getBoundingClientRect();
  const cx = rect.left + rect.width / 2;
  const cy = rect.top + rect.height / 2;
  return (Math.atan2(e.clientY - cy, e.clientX - cx) * 180) / Math.PI;
}

const onPointerDown = (e: PointerEvent) => {
  if (e.button !== 0) return;
  isDragging.value = true;
  didDrag = false;
  startPointerAngle = angleFromCenter(e);
  startBearing = props.bearing;
  dialRef.value?.setPointerCapture(e.pointerId);
};

const onPointerMove = (e: PointerEvent) => {
  if (!isDragging.value) return;
  const curAngle = angleFromCenter(e);
  let delta = curAngle - startPointerAngle;
  if (delta > 180) delta -= 360;
  if (delta < -180) delta += 360;
  if (Math.abs(delta) > 2.5) didDrag = true;
  if (didDrag) {
    emit("rotate", startBearing - delta);
  }
};

const onPointerUp = (e: PointerEvent) => {
  if (!isDragging.value) return;
  isDragging.value = false;
  if (dialRef.value?.hasPointerCapture(e.pointerId)) {
    dialRef.value.releasePointerCapture(e.pointerId);
  }
  if (!didDrag) {
    emit("reset-north");
  }
};
</script>

<template>
  <!-- Desktop (>=960px): Interactive Google Earth-style 3D compass dial in bottom-right corner -->
  <div class="desktop-compass-wrap">
    <button
      ref="dialRef"
      type="button"
      class="compass-dial"
      :class="{ dragging: isDragging, rotated: isRotated }"
      :title="t('layers.compassHint')"
      :aria-label="t('layers.compassHint')"
      @pointerdown="onPointerDown"
      @pointermove="onPointerMove"
      @pointerup="onPointerUp"
      @pointercancel="onPointerUp"
    >
      <div class="compass-rose" :style="roseStyle">
        <svg viewBox="0 0 64 64" aria-hidden="true">
          <circle cx="32" cy="32" r="27" fill="none" stroke="currentColor" stroke-opacity="0.18" stroke-width="1.2" />
          <line x1="32" y1="4" x2="32" y2="8.5" stroke="#e53935" stroke-width="2" stroke-linecap="round" />
          <line x1="32" y1="55.5" x2="32" y2="60" stroke="currentColor" stroke-opacity="0.4" stroke-width="1.6" stroke-linecap="round" />
          <line x1="4" y1="32" x2="8.5" y2="32" stroke="currentColor" stroke-opacity="0.4" stroke-width="1.6" stroke-linecap="round" />
          <line x1="55.5" y1="32" x2="60" y2="32" stroke="currentColor" stroke-opacity="0.4" stroke-width="1.6" stroke-linecap="round" />
          <line x1="12.2" y1="12.2" x2="14.9" y2="14.9" stroke="currentColor" stroke-opacity="0.25" stroke-width="1.3" stroke-linecap="round" />
          <line x1="51.8" y1="12.2" x2="49.1" y2="14.9" stroke="currentColor" stroke-opacity="0.25" stroke-width="1.3" stroke-linecap="round" />
          <line x1="12.2" y1="51.8" x2="14.9" y2="49.1" stroke="currentColor" stroke-opacity="0.25" stroke-width="1.3" stroke-linecap="round" />
          <line x1="51.8" y1="51.8" x2="49.1" y2="49.1" stroke="currentColor" stroke-opacity="0.25" stroke-width="1.3" stroke-linecap="round" />

          <polygon points="32,12 37,32 32,29 27,32" fill="#e53935" />
          <polygon points="32,52 37,32 32,35 27,32" fill="currentColor" fill-opacity="0.38" />
          <circle cx="32" cy="32" r="2.6" fill="var(--md-surface-container-low)" stroke="currentColor" stroke-opacity="0.45" stroke-width="1.2" />
        </svg>
      </div>
      <span
        class="compass-n"
        :style="{
          transform: `rotate(${(-props.bearing).toFixed(1)}deg) translateY(-28px) rotate(${props.bearing.toFixed(1)}deg)`,
        }"
      >
        N
      </span>
    </button>
  </div>

  <!-- Mobile & Tablet (<960px): Google Maps-style tap-only compass below Download (or below 3D if installed) -->
  <Transition name="compass-pop">
    <button
      v-if="showMobileCompass"
      type="button"
      class="mobile-compass-fab"
      :class="{ 'below-install': props.hasInstallBelow3d }"
      :title="t('layers.resetNorth')"
      :aria-label="t('layers.resetNorth')"
      @click="emit('reset-north')"
    >
      <svg class="mobile-needle" :style="mobileNeedleStyle" viewBox="0 0 32 32" aria-hidden="true">
        <polygon points="16,4 20,16 16,14 12,16" fill="#e53935" />
        <polygon points="16,28 20,16 16,18 12,16" fill="currentColor" fill-opacity="0.4" />
        <circle cx="16" cy="16" r="2" fill="var(--md-surface-container-low)" stroke="currentColor" stroke-opacity="0.5" stroke-width="1.2" />
      </svg>
    </button>
  </Transition>
</template>

<style lang="scss" scoped>
.desktop-compass-wrap {
  display: none;
  position: fixed;
  right: 16px;
  bottom: 16px;
  z-index: 25;

  @media (min-width: 960px) {
    display: block;
  }
}

.compass-dial {
  position: relative;
  width: 80px;
  height: 80px;
  padding: 0;
  border-radius: 50%;
  border: 1px solid var(--md-outline-variant);
  background: var(--md-surface-container-low);
  backdrop-filter: blur(18px) saturate(1.4);
  -webkit-backdrop-filter: blur(18px) saturate(1.4);
  box-shadow: var(--md-shadow-fab);
  color: var(--md-on-surface);
  cursor: grab;
  user-select: none;
  touch-action: none;
  display: flex;
  align-items: center;
  justify-content: center;
  transition: transform 180ms var(--md-spring),
    border-color 180ms ease,
    box-shadow 180ms ease;

  &:hover {
    border-color: color-mix(in srgb, var(--md-primary) 55%, var(--md-outline-variant));
    transform: scale(1.04);
  }

  &.dragging {
    cursor: grabbing;
    transform: scale(1.06);
    border-color: var(--md-primary);
  }

  &.rotated {
    border-color: color-mix(in srgb, #e53935 45%, var(--md-outline-variant));
  }
}

.compass-rose {
  width: 72px;
  height: 72px;
  display: flex;
  align-items: center;
  justify-content: center;
  pointer-events: none;

  svg {
    width: 100%;
    height: 100%;
    display: block;
  }
}

.compass-n {
  position: absolute;
  left: 50%;
  top: 50%;
  margin-left: -6px;
  margin-top: -6px;
  width: 12px;
  height: 12px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-family: var(--font-display);
  font-size: 9.5px;
  font-weight: 800;
  color: #e53935;
  pointer-events: none;
  text-shadow: 0 0 3px var(--md-surface-container-low);
}

// Mobile & Tablet (<960px): aligned on the right rail directly below Install (+319px)
// or directly below Share (+267px) when the app is already installed and Install FAB is hidden.
.mobile-compass-fab {
  position: fixed;
  top: calc(var(--topbar-height) + env(safe-area-inset-top) + 267px);
  right: 12px;
  z-index: 25;
  width: 42px;
  height: 42px;
  padding: 0;
  border-radius: 50%;
  border: 1px solid var(--md-outline-variant);
  background: var(--md-surface-container-low);
  backdrop-filter: blur(14px);
  -webkit-backdrop-filter: blur(14px);
  box-shadow: var(--md-shadow-fab);
  color: var(--md-on-surface);
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  transition: transform 160ms var(--md-spring), top 200ms var(--md-emphasized);

  &.below-install {
    top: calc(var(--topbar-height) + env(safe-area-inset-top) + 319px);
  }

  &:active {
    transform: scale(0.92);
  }

  .mobile-needle {
    width: 24px;
    height: 24px;
    display: block;
    transition: transform 60ms linear;
  }

  @media (min-width: 960px) {
    display: none;
  }
}

.compass-pop-enter-active,
.compass-pop-leave-active {
  transition: opacity 220ms ease, transform 240ms var(--md-spring);
}

.compass-pop-enter-from,
.compass-pop-leave-to {
  opacity: 0;
  transform: scale(0.82);
}
</style>
