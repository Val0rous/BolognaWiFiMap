<script setup lang="ts">
withDefaults(
  defineProps<{
    size?: number;
  }>(),
  {
    size: 26,
  }
);
</script>

<template>
  <span
    class="brand-mark"
    :style="{ width: `${size}px`, height: `${size}px` }"
    aria-hidden="true"
  >
    <svg viewBox="0 0 512 512" fill="none" xmlns="http://www.w3.org/2000/svg">
      <!-- Subtle top-center radial sheen -->
      <circle cx="256" cy="172" r="168" fill="#FFFFFF" opacity="0.14" />

      <!-- Radiating Wi-Fi arcs above the Two Towers -->
      <g stroke="#FFFFFF" stroke-linecap="round">
        <path d="M 124 166 A 168 168 0 0 1 388 166" stroke-width="28" opacity="0.92" />
        <path d="M 166 206 A 112 112 0 0 1 346 206" stroke-width="28" opacity="0.96" />
        <path d="M 208 242 A 58 58 0 0 1 304 242" stroke-width="26" />
      </g>

      <!-- Base plaza arc -->
      <path
        d="M 106 420 Q 256 398 406 420"
        stroke="#FFFFFF"
        stroke-width="14"
        stroke-linecap="round"
        opacity="0.58"
      />

      <!-- Torre degli Asinelli -->
      <g transform="translate(200, 252)">
        <polygon points="10,0 46,0 54,154 2,154" fill="#FFFFFF" />
        <rect x="6" y="-12" width="44" height="15" rx="4" fill="#FFFFFF" />
      </g>

      <!-- Leaning Torre della Garisenda -->
      <g transform="translate(280, 298) rotate(7.5 20 108)">
        <polygon points="4,0 40,0 44,108 0,108" fill="#FFFFFF" opacity="0.82" />
        <rect x="1" y="-10" width="42" height="13" rx="3" fill="#FFFFFF" opacity="0.9" />
      </g>
    </svg>
  </span>
</template>

<style lang="scss" scoped>
.brand-mark {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 9px;
  overflow: hidden;
  flex-shrink: 0;
  background: linear-gradient(
    135deg,
    color-mix(in srgb, var(--md-primary) 92%, #ffffff 8%) 0%,
    var(--md-primary) 54%,
    color-mix(in srgb, var(--md-primary) 68%, #000000 32%) 100%
  );
  box-shadow: 0 0 0 3.5px color-mix(in srgb, var(--md-primary) 24%, transparent);
  transition: background 260ms var(--md-emphasized),
    box-shadow 260ms var(--md-emphasized);

  svg {
    width: 100%;
    height: 100%;
    display: block;
  }
}

:root[data-theme="dark"] .brand-mark {
  background: linear-gradient(
    135deg,
    color-mix(in srgb, var(--md-primary) 80%, #0b0e14 20%) 0%,
    color-mix(in srgb, var(--md-primary) 64%, #0b0e14 36%) 55%,
    color-mix(in srgb, var(--md-primary) 42%, #0b0e14 58%) 100%
  );
  box-shadow: 0 0 0 3.5px color-mix(in srgb, var(--md-primary) 26%, transparent);
}
</style>
