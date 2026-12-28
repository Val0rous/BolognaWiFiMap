<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from "vue";
import View, { type ViewType } from "@/utils/views";
import { isDark } from "@/utils/theme";
import { isContinuousTime, settings } from "@/utils/settings";
import {
  dateHourToEpochMs,
  epochMsToDateHour,
  formatClockTime,
  formatHourAmPm,
} from "@/utils/utils";
import { intlLocale, t } from "@/i18n";
import DateTimePickerModal, { type PickerTab } from "./DateTimePickerModal.vue";
import type { LoadedDateBounds, NotableMoment } from "@/utils/notableMoments";

type TimeMachineMode = "Day" | "Year";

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
  /** Normalized cached hourly activity points (epochMs, 0..1) for the Day TimeMachine ribbon */
  hourlyActivity: { epochMs: number; value: number }[];
  /** Normalized 7x24 typical-weekday background histogram (Mon=0..Sun=6) for the Day TimeMachine ribbon */
  weekdayBaseline?: (number[] | null)[];
  /** Normalized cached yearly daily-peak activity points (epochMs, 0..1) for the Year TimeMachine ribbon */
  yearlyActivity: { epochMs: number; value: number }[];
  /** Synced Day/Year ribbon mode */
  range?: TimeMachineMode;
  loadedBounds?: LoadedDateBounds;
}>();

const emit = defineEmits<{
  "update:date": [newDate: string];
  "update:hour": [newHour: number];
  "update:minute": [newMinute: number];
  "update:range": [newRange: TimeMachineMode];
  "select-moment": [moment: NotableMoment];
  reset: [];
}>();

const mode = ref<TimeMachineMode>(props.range ?? "Day");
watch(
  () => props.range,
  (next) => {
    if (next && next !== mode.value) {
      mode.value = next;
      drawCanvas();
    }
  }
);
const isPickerOpen = ref(false);
const pickerInitialTab = ref<PickerTab>("date");
const isPlaying = ref(false);
const canvasRef = ref<HTMLCanvasElement | null>(null);

// Continuous visual epoch (ms UTC) for ultra-smooth sub-hour dragging, fling, and timelapse
const visualEpochMs = ref<number>(dateHourToEpochMs(props.date, props.hour, props.minute));
let isDragging = false;
let pointerId: number | null = null;
let dragStartX = 0;
let lastPointerX = 0;
let lastPointerTime = 0;
let pointerVelocityPxPerMs = 0;
let hasMovedSignificantly = false;
let flingRafId: number | null = null;
let playRafId: number | null = null;
let lastPlayStepMs = 0;
let resizeObserver: ResizeObserver | null = null;

const minEpochMs = computed(() => dateHourToEpochMs(props.minDate, 0, 0));

const activeDayHourlyActivity = computed<number[]>(() => {
  if (props.hourlyActivity.length === 0) return [];
  const dayStart = dateHourToEpochMs(props.date, 0, 0);
  const dayEnd = dayStart + 24 * 3_600_000;
  const arr = new Array<number>(24).fill(0);
  let hasAny = false;
  for (const p of props.hourlyActivity) {
    if (p.epochMs >= dayStart && p.epochMs < dayEnd) {
      const hr = Math.round((p.epochMs - dayStart) / 3_600_000);
      if (hr >= 0 && hr < 24) {
        arr[hr] = p.value;
        if (p.value > 0) hasAny = true;
      }
    }
  }
  return hasAny ? arr : [];
});
const maxEpochMs = computed(() =>
  dateHourToEpochMs(props.maxDate, 23, isContinuousTime.value ? 59 : 0)
);

const isAtLatest = computed(
  () =>
    props.date === props.latestDate &&
    props.hour === props.latestHour &&
    props.minute === props.latestMinute
);

const accentHex = computed(() => {
  const dark = isDark.value;
  switch (props.view) {
    case View.Crowding:
      return dark ? "#FFB74D" : "#FB8C00";
    case View.Attendance:
      return dark ? "#EF6C6A" : "#E53935";
    case View.Movements:
      return dark ? "#B39DDB" : "#673AB7";
    case View.Medians:
      return dark ? "#CE93D8" : "#9C27B0";
    default:
      return dark ? "#64B5F6" : "#1E88E5";
  }
});

const formattedDate = computed(() => {
  const d = new Date(`${props.date}T12:00:00Z`);
  if (Number.isNaN(d.getTime())) return props.date;
  const loc = intlLocale.value;
  const weekday = new Intl.DateTimeFormat(loc, {
    weekday: "short",
    timeZone: "UTC",
  }).format(d);
  const rest = new Intl.DateTimeFormat(loc, {
    month: "short",
    day: "numeric",
    year: "numeric",
    timeZone: "UTC",
  }).format(d);
  return `${weekday} ${rest}`.replace(/,/g, "").toUpperCase();
});

const formattedHour = computed(() =>
  formatClockTime(props.hour, props.minute, settings.use24HourTime)
);

const clampEpoch = (ms: number): number =>
  Math.max(minEpochMs.value, Math.min(maxEpochMs.value, ms));

const cancelFling = () => {
  if (flingRafId !== null) {
    cancelAnimationFrame(flingRafId);
    flingRafId = null;
  }
};

const stopPlayback = () => {
  isPlaying.value = false;
  if (playRafId !== null) {
    cancelAnimationFrame(playRafId);
    playRafId = null;
  }
};

const togglePlayback = () => {
  if (isPlaying.value) {
    stopPlayback();
    return;
  }
  cancelFling();
  isPickerOpen.value = false;
  isPlaying.value = true;
  lastPlayStepMs = performance.now();

  const loop = (now: number) => {
    if (!isPlaying.value) {
      playRafId = null;
      return;
    }
    playRafId = requestAnimationFrame(loop);

    if (document.hidden) {
      lastPlayStepMs = now;
      return;
    }

    const dt = now - lastPlayStepMs;
    const speed = settings.timelapseSpeed;

    if (mode.value === "Year") {
      const intervalMs = 360 / speed;
      if (dt < intervalMs) return;
      lastPlayStepMs = now;
      const next = visualEpochMs.value + 86_400_000;
      if (next > maxEpochMs.value) {
        stopPlayback();
        return;
      }
      commitEpoch(next, true);
    } else if (isContinuousTime.value) {
      // Smooth continuous playback: 1 simulated hour every 1.6s at 1x speed
      if (dt < 28) return;
      lastPlayStepMs = now;
      const simMsPerRealMs = (3_600_000 / 1600) * speed;
      let next = visualEpochMs.value + dt * simMsPerRealMs;
      // If we hit the end of maxDate, wrap smoothly back to 00:00 of maxDate for continuous looping!
      if (next > maxEpochMs.value) {
        next = dateHourToEpochMs(props.maxDate, 0, 0);
      }
      commitEpoch(next, false);
    } else {
      // Discrete hourly playback: 1 hour every 750ms at 1x speed
      const intervalMs = 750 / speed;
      if (dt < intervalMs) return;
      lastPlayStepMs = now;
      let next = dateHourToEpochMs(props.date, props.hour, 0) + 3_600_000;
      if (next > maxEpochMs.value) {
        next = dateHourToEpochMs(props.maxDate, 0, 0);
      }
      commitEpoch(next, false);
    }
  };

  playRafId = requestAnimationFrame(loop);
};

const commitEpoch = (epochMs: number, snapToDay = false) => {
  const clamped = clampEpoch(epochMs);
  visualEpochMs.value = clamped;

  let next: { date: string; hour: number; minute: number };
  if (snapToDay) {
    const dayStart = Math.round(clamped / 86_400_000) * 86_400_000;
    const snapped = clampEpoch(dayStart + props.hour * 3_600_000 + props.minute * 60_000);
    next = epochMsToDateHour(snapped);
  } else if (isContinuousTime.value) {
    const roundedMinMs = Math.round(clamped / 60_000) * 60_000;
    next = epochMsToDateHour(clampEpoch(roundedMinMs));
  } else {
    const roundedHourMs = Math.round(clamped / 3_600_000) * 3_600_000;
    const snapped = epochMsToDateHour(clampEpoch(roundedHourMs));
    next = { date: snapped.date, hour: snapped.hour, minute: 0 };
  }

  if (next.date !== props.date) emit("update:date", next.date);
  if (next.hour !== props.hour) emit("update:hour", next.hour);
  if (next.minute !== props.minute) emit("update:minute", next.minute);
  drawCanvas();
};

// Sync external prop changes (e.g. clicking chart hour, reset, date picker)
watch([() => props.date, () => props.hour, () => props.minute], ([newDate, newHour, newMinute]) => {
  if (!isDragging && flingRafId === null && !isPlaying.value) {
    visualEpochMs.value = dateHourToEpochMs(newDate, newHour, newMinute);
    drawCanvas();
  }
});

watch(isContinuousTime, (continuous) => {
  if (!continuous && props.minute !== 0) {
    emit("update:minute", 0);
    visualEpochMs.value = dateHourToEpochMs(props.date, props.hour, 0);
    drawCanvas();
  }
});

watch(
  [
    mode,
    isDark,
    intlLocale,
    () => settings.use24HourTime,
    () => props.view,
    () => props.hourlyActivity,
    () => props.weekdayBaseline,
    () => props.yearlyActivity,
  ],
  () => {
    drawCanvas();
  }
);

const toggleMode = () => {
  cancelFling();
  stopPlayback();
  isPickerOpen.value = false;
  mode.value = mode.value === "Day" ? "Year" : "Day";
  emit("update:range", mode.value);
  visualEpochMs.value = dateHourToEpochMs(props.date, props.hour, props.minute);
  drawCanvas();
};

const handleReset = () => {
  cancelFling();
  stopPlayback();
  isPickerOpen.value = false;
  emit("reset");
};

const openPicker = (tab: PickerTab) => {
  cancelFling();
  stopPlayback();
  pickerInitialTab.value = tab;
  isPickerOpen.value = true;
};

const handlePickerDateChange = (newDate: string) => {
  cancelFling();
  stopPlayback();
  const clamped = clampEpoch(dateHourToEpochMs(newDate, props.hour, props.minute));
  const next = epochMsToDateHour(clamped);
  visualEpochMs.value = clamped;
  emit("update:date", next.date);
  drawCanvas();
};

const handlePickerHourChange = (h: number) => {
  cancelFling();
  stopPlayback();
  const min = isContinuousTime.value ? props.minute : 0;
  visualEpochMs.value = dateHourToEpochMs(props.date, h, min);
  emit("update:hour", h);
  if (!isContinuousTime.value && props.minute !== 0) {
    emit("update:minute", 0);
  }
  drawCanvas();
};

const handlePickerMinuteChange = (m: number) => {
  cancelFling();
  stopPlayback();
  visualEpochMs.value = dateHourToEpochMs(props.date, props.hour, m);
  emit("update:minute", m);
  drawCanvas();
};

// --- Pointer Drag, Tap Stepping & Momentum Fling (ported from Helios TimeMachine.kt) ---

function msPerPixel(widthPx: number): number {
  const safeW = Math.max(widthPx, 1);
  return mode.value === "Day" ? 86_400_000 / safeW : (365 * 86_400_000) / safeW;
}

const onPointerDown = (e: PointerEvent) => {
  const canvas = canvasRef.value;
  if (!canvas) return;
  cancelFling();
  stopPlayback();
  isPickerOpen.value = false;
  isDragging = true;
  pointerId = e.pointerId;
  dragStartX = e.clientX;
  lastPointerX = e.clientX;
  lastPointerTime = performance.now();
  pointerVelocityPxPerMs = 0;
  hasMovedSignificantly = false;
  canvas.setPointerCapture(e.pointerId);
};

const onPointerMove = (e: PointerEvent) => {
  if (!isDragging || e.pointerId !== pointerId) return;
  const canvas = canvasRef.value;
  if (!canvas) return;

  const dx = e.clientX - lastPointerX;
  const now = performance.now();
  const dt = Math.max(now - lastPointerTime, 1);

  if (Math.abs(e.clientX - dragStartX) > 4) {
    hasMovedSignificantly = true;
  }

  // Smooth exponential velocity estimate
  const instVelocity = dx / dt;
  pointerVelocityPxPerMs = pointerVelocityPxPerMs * 0.65 + instVelocity * 0.35;

  const deltaMs = -dx * msPerPixel(canvas.clientWidth);
  commitEpoch(visualEpochMs.value + deltaMs, mode.value === "Year");

  lastPointerX = e.clientX;
  lastPointerTime = now;
};

const onPointerUp = (e: PointerEvent) => {
  if (!isDragging || e.pointerId !== pointerId) return;
  const canvas = canvasRef.value;
  isDragging = false;
  pointerId = null;

  if (!canvas) return;
  if (canvas.hasPointerCapture(e.pointerId)) {
    canvas.releasePointerCapture(e.pointerId);
  }

  if (!hasMovedSignificantly) {
    // Discrete Tap Stepping with center V-notch safety buffer dead zone (exact Helios UX!)
    const rect = canvas.getBoundingClientRect();
    const x = e.clientX - rect.left;
    const center = rect.width / 2;
    const triBaseHalf = 16; // 2x triHeight(8px)
    if (Math.abs(x - center) <= triBaseHalf) {
      return;
    }
    const dir = x < center ? -1 : 1;
    const stepMs = mode.value === "Day" ? 3_600_000 : 86_400_000;
    const snapped = Math.round(visualEpochMs.value / stepMs) * stepMs;
    commitEpoch(snapped + dir * stepMs, mode.value === "Year");
    return;
  }

  // Physics-based momentum fling deceleration
  let velocity = pointerVelocityPxPerMs;
  if (Math.abs(velocity) < 0.08) {
    visualEpochMs.value = dateHourToEpochMs(props.date, props.hour, props.minute);
    drawCanvas();
    return;
  }

  let prevTime = performance.now();
  const stepFling = (now: number) => {
    const dt = Math.min(now - prevTime, 32);
    prevTime = now;

    const dx = velocity * dt;
    const deltaMs = -dx * msPerPixel(canvas.clientWidth);
    const nextMs = visualEpochMs.value + deltaMs;
    const clamped = clampEpoch(nextMs);
    commitEpoch(clamped, mode.value === "Year");

    // Stop cleanly if we hit min/max bounds or friction decays velocity
    const hitBound = clamped !== nextMs;
    velocity *= Math.pow(0.992, dt);

    if (hitBound || Math.abs(velocity) < 0.03) {
      flingRafId = null;
      visualEpochMs.value = dateHourToEpochMs(props.date, props.hour, props.minute);
      drawCanvas();
      return;
    }
    flingRafId = requestAnimationFrame(stepFling);
  };
  flingRafId = requestAnimationFrame(stepFling);
};

const onWheel = (e: WheelEvent) => {
  e.preventDefault();
  cancelFling();
  stopPlayback();
  const delta = Math.abs(e.deltaX) > Math.abs(e.deltaY) ? e.deltaX : e.deltaY;
  if (delta === 0) return;
  const dir = delta > 0 ? 1 : -1;
  const stepMs =
    mode.value === "Year"
      ? 86_400_000
      : isContinuousTime.value
        ? 600_000 // 10-minute smooth wheel steps in continuous mode (e.g. 17:10..17:50)
        : 3_600_000;
  commitEpoch(
    dateHourToEpochMs(props.date, props.hour, props.minute) + dir * stepMs,
    mode.value === "Year"
  );
};

// --- Canvas Drawing (Helios V-Notched Border + Option A Circadian & Activity Ribbon) ---

function buildNotchedPath(
  ctx: CanvasRenderingContext2D,
  w: number,
  h: number,
  strokePx: number
) {
  const half = strokePx / 2;
  const center = w / 2;
  const r = Math.max(0, 20 - half);
  const triH = 8;
  const triHalf = Math.min(triH * 2, Math.max(0, w / 2 - half - r));

  ctx.beginPath();
  ctx.moveTo(half + r, half);
  ctx.lineTo(center - triHalf, half);
  ctx.lineTo(center, half + triH);
  ctx.lineTo(center + triHalf, half);
  ctx.lineTo(w - half - r, half);
  ctx.arcTo(w - half, half, w - half, half + r, r);
  ctx.lineTo(w - half, h - half - r);
  ctx.arcTo(w - half, h - half, w - half - r, h - half, r);
  ctx.lineTo(center + triHalf, h - half);
  ctx.lineTo(center, h - half - triH);
  ctx.lineTo(center - triHalf, h - half);
  ctx.lineTo(half + r, h - half);
  ctx.arcTo(half, h - half, half, h - half - r, r);
  ctx.lineTo(half, half + r);
  ctx.arcTo(half, half, half + r, half, r);
  ctx.closePath();
}

/**
 * Subtle circadian color stop for a given UTC hour (0..24), adapting nicely to Light/Dark M3E themes.
 */
function circadianColorForHour(hourFloat: number, dark: boolean): string {
  const h = ((hourFloat % 24) + 24) % 24;
  // Cosine curve: 0 at 01:00 (deep night), 1 at 13:00 (bright midday)
  const dayFactor = (1 - Math.cos(((h - 1) / 24) * Math.PI * 2)) / 2;
  // Dawn/dusk warmth around 06:30 and 19:00
  const dawnPeak = Math.exp(-Math.pow((h - 6.5) / 2.2, 2));
  const duskPeak = Math.exp(-Math.pow((h - 19.0) / 2.4, 2));
  const twilight = Math.max(dawnPeak, duskPeak);

  if (dark) {
    const r = Math.round(24 + dayFactor * 36 + twilight * 28);
    const g = Math.round(28 + dayFactor * 44 + twilight * 14);
    const b = Math.round(44 + dayFactor * 54 - twilight * 6);
    return `rgb(${r}, ${g}, ${b})`;
  }
  const r = Math.round(140 + dayFactor * 96 + twilight * 16);
  const g = Math.round(152 + dayFactor * 88 + twilight * 6);
  const b = Math.round(186 + dayFactor * 60 - twilight * 18);
  return `rgb(${r}, ${g}, ${b})`;
}

function drawOutlinedLabel(
  ctx: CanvasRenderingContext2D,
  text: string,
  x: number,
  y: number,
  bold: boolean,
  dark: boolean,
  fontSizePx = 11
) {
  ctx.font = `${bold ? "700" : "600"} ${fontSizePx}px "Roboto Flex", -apple-system, sans-serif`;
  ctx.textAlign = "center";
  ctx.textBaseline = "middle";
  ctx.lineJoin = "round";
  ctx.lineWidth = fontSizePx < 10 ? 2.5 : 3;
  ctx.strokeStyle = dark ? "rgba(10, 12, 18, 0.85)" : "rgba(22, 28, 42, 0.72)";
  ctx.strokeText(text, x, y);
  ctx.fillStyle = "#F5F7FC";
  ctx.fillText(text, x, y);
}

function drawCanvas() {
  const canvas = canvasRef.value;
  if (!canvas) return;
  const w = canvas.clientWidth;
  const h = canvas.clientHeight;
  if (w <= 0 || h <= 0) return;

  const dpr = Math.min(window.devicePixelRatio || 1, 2);
  if (canvas.width !== Math.round(w * dpr) || canvas.height !== Math.round(h * dpr)) {
    canvas.width = Math.round(w * dpr);
    canvas.height = Math.round(h * dpr);
  }

  const ctx = canvas.getContext("2d");
  if (!ctx) return;

  ctx.save();
  ctx.scale(dpr, dpr);
  ctx.clearRect(0, 0, w, h);

  const dark = isDark.value;
  const strokePx = 1;
  const center = w / 2;
  const mpp = msPerPixel(w);
  const halfWidthMs = center * mpp;
  const currentMs = visualEpochMs.value;
  const startMs = currentMs - halfWidthMs;
  const endMs = currentMs + halfWidthMs;
  const borderColor = dark ? "rgba(182, 190, 206, 0.35)" : "rgba(70, 82, 102, 0.35)";
  const accent = accentHex.value;

  // Clip everything inside Helios's notched rounded-rect path
  ctx.save();
  buildNotchedPath(ctx, w, h, strokePx);
  ctx.clip();

  if (mode.value === "Day") {
    // 1A. Circadian horizontal gradient glued to absolute 15-minute anchors (no jitter!)
    const stepMs = 15 * 60_000;
    const anchorStart = Math.floor(startMs / stepMs) * stepMs;
    const grad = ctx.createLinearGradient(0, 0, w, 0);
    for (let tMs = anchorStart; tMs <= endMs + stepMs; tMs += stepMs) {
      const frac = Math.max(0, Math.min(1, (tMs - startMs) / (halfWidthMs * 2)));
      const d = new Date(tMs);
      const hourFloat = d.getUTCHours() + d.getUTCMinutes() / 60;
      grad.addColorStop(frac, circadianColorForHour(hourFloat, dark));
    }
    ctx.fillStyle = grad;
    ctx.fillRect(0, 0, w, h);

    // 1A-bis. Subtle discrete 24-hour typical-weekday background histogram (excluding Areas)
    const baseline = props.weekdayBaseline;
    if (props.view !== View.Areas && baseline && baseline.length === 7) {
      const hourMs = 3_600_000;
      const barW = Math.max(3, (hourMs / mpp) * 0.66);
      const halfBarW = barW / 2;
      const maxBarR = Math.min(2.5, barW * 0.45);
      ctx.fillStyle = dark ? "rgba(255, 255, 255, 0.14)" : "rgba(18, 28, 48, 0.14)";
      const firstBarMs = Math.floor(startMs / hourMs) * hourMs - hourMs;
      for (let barMs = firstBarMs; barMs <= endMs + hourMs; barMs += hourMs) {
        const d = new Date(barMs);
        const dow = (d.getUTCDay() + 6) % 7;
        const hr = d.getUTCHours();
        const rawVal = baseline[dow]?.[hr] ?? 0;
        if (rawVal <= 0.005) continue;
        const val = Math.max(0, Math.min(1, rawVal));
        const cx = center + (barMs + hourMs * 0.5 - currentMs) / mpp;
        const barTop = h - 4 - val * (h - 20);
        const barR = Math.min(maxBarR, Math.max(0, (h - barTop) * 0.6));
        const x0 = cx - halfBarW;
        const x1 = cx + halfBarW;
        ctx.beginPath();
        ctx.moveTo(x0, h);
        ctx.lineTo(x0, barTop + barR);
        ctx.quadraticCurveTo(x0, barTop, x0 + barR, barTop);
        ctx.lineTo(x1 - barR, barTop);
        ctx.quadraticCurveTo(x1, barTop, x1, barTop + barR);
        ctx.lineTo(x1, h);
        ctx.closePath();
        ctx.fill();
      }
    }

    // 1B. Continuous multi-day activity curve from cached days only (split cleanly across uncached gaps)
    if (props.view !== View.Areas && props.hourlyActivity.length > 1) {
      const visibleHourly = props.hourlyActivity.filter(
        (p) => p.epochMs >= startMs - 2 * 3_600_000 && p.epochMs <= endMs + 2 * 3_600_000
      );

      if (visibleHourly.length > 1) {
        const segments: { x: number; y: number }[][] = [];
        let curSeg: { x: number; y: number }[] = [];
        let prevEpoch = -Infinity;

        for (const p of visibleHourly) {
          if (curSeg.length > 0 && p.epochMs - prevEpoch > 5_400_000) {
            if (curSeg.length > 1) segments.push(curSeg);
            curSeg = [];
          }
          const x = center + (p.epochMs + 1_800_000 - currentMs) / mpp;
          const val = Math.max(0, Math.min(1, p.value));
          const y = h - 4 - val * (h - 20);
          curSeg.push({ x, y });
          prevEpoch = p.epochMs;
        }
        if (curSeg.length > 1) segments.push(curSeg);

        const areaGrad = ctx.createLinearGradient(0, 10, 0, h);
        areaGrad.addColorStop(0, `${accent}77`);
        areaGrad.addColorStop(1, `${accent}14`);

        for (const points of segments) {
          ctx.beginPath();
          ctx.moveTo(points[0]!.x, h);
          ctx.lineTo(points[0]!.x, points[0]!.y);
          for (let i = 0; i < points.length - 1; i++) {
            const curr = points[i]!;
            const next = points[i + 1]!;
            const midX = (curr.x + next.x) / 2;
            const midY = (curr.y + next.y) / 2;
            ctx.quadraticCurveTo(curr.x, curr.y, midX, midY);
          }
          const last = points[points.length - 1]!;
          ctx.lineTo(last.x, last.y);
          ctx.lineTo(last.x, h);
          ctx.closePath();
          ctx.fillStyle = areaGrad;
          ctx.fill();

          ctx.beginPath();
          ctx.moveTo(points[0]!.x, points[0]!.y);
          for (let i = 0; i < points.length - 1; i++) {
            const curr = points[i]!;
            const next = points[i + 1]!;
            const midX = (curr.x + next.x) / 2;
            const midY = (curr.y + next.y) / 2;
            ctx.quadraticCurveTo(curr.x, curr.y, midX, midY);
          }
          ctx.lineTo(last.x, last.y);
          ctx.strokeStyle = accent;
          ctx.lineWidth = 2;
          ctx.stroke();
        }
      }
    }

    // 1C. Hourly ticks + 2-hour labels + midnight date marker
    const majorLen = 8;
    let tickMs = Math.floor(startMs / 3_600_000) * 3_600_000;
    while (tickMs <= endMs) {
      const x = center + (tickMs - currentMs) / mpp;
      const tickDate = new Date(tickMs);
      const hr = tickDate.getUTCHours();
      const isMidnight = hr === 0;

      ctx.strokeStyle = isMidnight ? accent : borderColor;
      ctx.lineWidth = isMidnight ? 1.6 : 1;
      ctx.beginPath();
      ctx.moveTo(x, strokePx);
      ctx.lineTo(x, strokePx + (isMidnight ? majorLen + 2 : majorLen));
      ctx.moveTo(x, h - strokePx);
      ctx.lineTo(x, h - strokePx - (isMidnight ? 4 : majorLen));
      ctx.stroke();

      const labelStep = settings.use24HourTime ? 2 : 3;
      const labelSize = settings.use24HourTime ? 11 : 10;
      if (hr % labelStep === 0) {
        if (isMidnight) {
          const dayLabel = new Intl.DateTimeFormat(intlLocale.value, {
            month: "short",
            day: "numeric",
            timeZone: "UTC",
          })
            .format(tickDate)
            .toUpperCase();
          drawOutlinedLabel(ctx, formatHourAmPm(0, settings.use24HourTime), x, h / 2, true, dark, labelSize);
          drawOutlinedLabel(ctx, dayLabel, x, h - 13, false, dark, 9);
        } else {
          drawOutlinedLabel(ctx, formatHourAmPm(hr, settings.use24HourTime), x, h / 2, false, dark, labelSize);
        }
      }

      tickMs += 3_600_000;
    }
  } else {
    // Year mode: plot ONLY real cached yearly points (split across missing/uncached gaps, zero placeholder waves)
    ctx.fillStyle = dark ? "#181d29" : "#8b9ab8";
    ctx.fillRect(0, 0, w, h);

    const visibleYearly =
      props.view === View.Areas
        ? []
        : props.yearlyActivity.filter(
            (p) => p.epochMs >= startMs - 7 * 86_400_000 && p.epochMs <= endMs + 7 * 86_400_000
          );

    if (visibleYearly.length > 1) {
      // Split into contiguous data runs (break on gaps > 4 days so uncached years/outages stay blank)
      const runs: { epochMs: number; value: number }[][] = [];
      let curRun: { epochMs: number; value: number }[] = [];
      let prevEpoch = -Infinity;
      for (const p of visibleYearly) {
        if (curRun.length > 0 && p.epochMs - prevEpoch > 4 * 86_400_000) {
          if (curRun.length > 1) runs.push(curRun);
          curRun = [];
        }
        curRun.push(p);
        prevEpoch = p.epochMs;
      }
      if (curRun.length > 1) runs.push(curRun);

      const binWidth = 3;
      const binCount = Math.ceil(w / binWidth) + 2;
      const areaGrad = ctx.createLinearGradient(0, 10, 0, h);
      areaGrad.addColorStop(0, `${accent}77`);
      areaGrad.addColorStop(1, `${accent}14`);

      for (const run of runs) {
        const binMax = new Float32Array(binCount).fill(-1);
        for (const p of run) {
          const x = center + (p.epochMs - currentMs) / mpp;
          const bin = Math.floor(x / binWidth) + 1;
          if (bin >= 0 && bin < binCount && p.value > binMax[bin]!) {
            binMax[bin] = p.value;
          }
        }

        const wavePts: { x: number; y: number }[] = [];
        for (let b = 0; b < binCount; b++) {
          const v = binMax[b]!;
          if (v < 0) continue;
          wavePts.push({
            x: (b - 0.5) * binWidth,
            y: h - 10 - v * (h - 24),
          });
        }

        if (wavePts.length > 1) {
          ctx.beginPath();
          ctx.moveTo(wavePts[0]!.x, h);
          ctx.lineTo(wavePts[0]!.x, wavePts[0]!.y);
          for (let i = 1; i < wavePts.length; i++) {
            ctx.lineTo(wavePts[i]!.x, wavePts[i]!.y);
          }
          const last = wavePts[wavePts.length - 1]!;
          ctx.lineTo(last.x, h);
          ctx.closePath();
          ctx.fillStyle = areaGrad;
          ctx.fill();

          ctx.beginPath();
          ctx.moveTo(wavePts[0]!.x, wavePts[0]!.y);
          for (let i = 1; i < wavePts.length; i++) {
            ctx.lineTo(wavePts[i]!.x, wavePts[i]!.y);
          }
          ctx.strokeStyle = accent;
          ctx.lineWidth = 1.75;
          ctx.stroke();
        }
      }
    }

    // Monthly ticks + bold year labels
    const startD = new Date(startMs);
    let y = startD.getUTCFullYear();
    let m = startD.getUTCMonth();
    const majorLen = 8;

    while (true) {
      const tickMs = Date.UTC(y, m, 1);
      if (tickMs > endMs) break;
      if (tickMs >= startMs - 32 * 86_400_000) {
        const x = center + (tickMs - currentMs) / mpp;
        const isJan = m === 0;

        ctx.strokeStyle = isJan ? accent : borderColor;
        ctx.lineWidth = isJan ? 1.6 : 1;
        ctx.beginPath();
        ctx.moveTo(x, strokePx);
        ctx.lineTo(x, strokePx + majorLen);
        ctx.moveTo(x, h - strokePx);
        ctx.lineTo(x, h - strokePx - (isJan ? 4 : majorLen));
        ctx.stroke();

        const monthLabel = new Intl.DateTimeFormat(intlLocale.value, {
          month: "short",
          timeZone: "UTC",
        })
          .format(new Date(tickMs))
          .toUpperCase();

        if (isJan) {
          drawOutlinedLabel(ctx, monthLabel, x, h / 2, true, dark);
          drawOutlinedLabel(ctx, String(y), x, h - 13, true, dark, 9.5);
        } else {
          drawOutlinedLabel(ctx, monthLabel, x, h / 2, false, dark);
        }
      }
      m++;
      if (m > 11) {
        m = 0;
        y++;
      }
    }
  }

  // Shade out-of-bounds regions (< minDate or > maxDate) subtly so range boundaries feel tangible
  const minX = center + (minEpochMs.value - currentMs) / mpp;
  const maxX = center + (maxEpochMs.value - currentMs) / mpp;
  ctx.fillStyle = dark ? "rgba(8, 10, 14, 0.55)" : "rgba(25, 32, 46, 0.35)";
  if (minX > 0) ctx.fillRect(0, 0, Math.min(w, minX), h);
  if (maxX < w) ctx.fillRect(Math.max(0, maxX), 0, w - Math.max(0, maxX), h);

  // Subtle center crosshair guide inside the ribbon
  ctx.strokeStyle = dark ? "rgba(255,255,255,0.22)" : "rgba(255,255,255,0.45)";
  ctx.lineWidth = 1;
  ctx.beginPath();
  ctx.moveTo(center, 9);
  ctx.lineTo(center, h - 9);
  ctx.stroke();

  ctx.restore();

  // Stroke the continuous notched rounded-rect border
  buildNotchedPath(ctx, w, h, strokePx);
  ctx.strokeStyle = borderColor;
  ctx.lineWidth = strokePx;
  ctx.lineJoin = "miter";
  ctx.stroke();

  ctx.restore();
}

onMounted(() => {
  drawCanvas();
  if (canvasRef.value) {
    resizeObserver = new ResizeObserver(() => drawCanvas());
    resizeObserver.observe(canvasRef.value);
  }
});

onBeforeUnmount(() => {
  cancelFling();
  stopPlayback();
  resizeObserver?.disconnect();
});
</script>

<template>
  <div class="timemachine" :style="{ '--tm-accent': accentHex }">
    <!-- Header row: Date | Centered Hour | Morphing Live/Reset + Play + Day/Year toggle -->
    <div class="tm-header">
      <div class="tm-left">
        <button
          class="tm-text-btn tm-date-btn"
          :title="t('timeMachine.selectDate')"
          @click="openPicker('date')"
        >
          {{ formattedDate }}
        </button>
      </div>

      <button
        class="tm-text-btn tm-time-btn"
        :title="t('timeMachine.selectHour')"
        @click="openPicker('time')"
      >
        {{ formattedHour }}
      </button>

      <div class="tm-right">
        <!-- Morphing Live/Latest dot -> Reset button (inspired by Helios LiveOrResetControl) -->
        <div class="live-reset-slot" :class="{ 'is-scrolled': !isAtLatest }">
          <span
            v-if="isAtLatest"
            class="live-dot"
            :title="t('timeMachine.latest')"
          />
          <button
            v-else
            class="reset-btn"
            :title="t('timeMachine.resetToLatest')"
            :aria-label="t('timeMachine.resetToLatest')"
            @click="handleReset"
          >
            <svg width="15" height="15" viewBox="0 -960 960 960" fill="currentColor">
              <path
                d="M480-120q-138 0-240.5-91.5T122-440h82q14 104 92.5 172T480-200q117 0 198.5-81.5T760-480q0-117-81.5-198.5T480-760q-69 0-129 32t-101 88h110v80H120v-240h80v94q51-64 124.5-99T480-840q75 0 140.5 28.5t114 77q48.5 48.5 77 114T840-480q0 75-28.5 140.5t-77 114q-48.5 48.5-114 77T480-120Zm112-192L440-464v-216h80v184l128 128-56 56Z"
              />
            </svg>
          </button>
        </div>

        <button
          class="play-btn"
          :class="{ playing: isPlaying }"
          :title="isPlaying ? t('timeMachine.pause') : t('timeMachine.play')"
          :aria-label="isPlaying ? t('timeMachine.pause') : t('timeMachine.play')"
          @click="togglePlayback"
        >
          <svg v-if="isPlaying" width="15" height="15" viewBox="0 -960 960 960" fill="currentColor">
            <path d="M560-200v-560h160v560H560Zm-320 0v-560h160v560H240Z" />
          </svg>
          <svg v-else width="15" height="15" viewBox="0 -960 960 960" fill="currentColor">
            <path d="M320-200v-560l440 280-440 280Z" />
          </svg>
        </button>

        <button class="mode-pill" @click="toggleMode">
          {{ mode === "Day" ? t("timeMachine.day") : t("timeMachine.year") }}
        </button>
      </div>
    </div>

    <!-- Signature V-notched draggable canvas scrubber -->
    <div class="tm-canvas-wrap">
      <canvas
        ref="canvasRef"
        class="tm-canvas"
        @pointerdown="onPointerDown"
        @pointermove="onPointerMove"
        @pointerup="onPointerUp"
        @pointercancel="onPointerUp"
        @wheel="onWheel"
      />
    </div>

    <!-- Multiplatform M3E Date & Time Picker Modal -->
    <DateTimePickerModal
      :open="isPickerOpen"
      :initial-tab="pickerInitialTab"
      :date="date"
      :hour="hour"
      :minute="minute"
      :min-date="minDate"
      :max-date="maxDate"
      :latest-date="latestDate"
      :accent-hex="accentHex"
      :hourly-activity="activeDayHourlyActivity"
      :loaded-bounds="loadedBounds"
      @close="isPickerOpen = false"
      @update:date="handlePickerDateChange"
      @update:hour="handlePickerHourChange"
      @update:minute="handlePickerMinuteChange"
      @select-moment="stopPlayback(); emit('select-moment', $event)"
    />
  </div>
</template>

<style lang="scss" scoped>
.timemachine {
  position: relative;
  width: 100%;
  padding-top: 2px;
  user-select: none;
}

.tm-header {
  display: flex;
  align-items: center;
  width: 100%;
  height: 42px;
  padding: 0 10px;
}

.tm-left,
.tm-right {
  flex: 1;
  display: flex;
  align-items: center;
  min-width: 0;
}

.tm-left {
  position: relative;
  justify-content: flex-start;
}

.tm-right {
  justify-content: flex-end;
  gap: 8px;
}

.tm-text-btn {
  background: transparent;
  border: none;
  border-radius: var(--md-shape-pill);
  color: var(--tm-accent, var(--md-primary));
  cursor: pointer;
  padding: 4px 6px;
  transition: background-color 160ms var(--md-emphasized),
    transform 160ms var(--md-spring);

  &:hover {
    background: color-mix(in srgb, var(--tm-accent, var(--md-primary)) 12%, transparent);
  }

  &:active {
    transform: scale(0.95);
  }
}

.tm-date-btn {
  font-size: 13px;
  font-weight: 600;
  letter-spacing: 0.02em;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.tm-time-btn {
  font-size: 17px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
  flex-shrink: 0;
}

.live-reset-slot {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: flex-start;
  height: 28px;
  padding-left: 2px;
  transition: justify-content 240ms var(--md-spring);

  &.is-scrolled {
    justify-content: flex-end;
    padding-right: 2px;
  }
}

.live-dot {
  position: relative;
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--tm-accent, var(--md-primary));

  &::after {
    content: "";
    position: absolute;
    inset: -5px;
    border-radius: 50%;
    border: 1.5px solid var(--tm-accent, var(--md-primary));
    background: color-mix(in srgb, var(--tm-accent, var(--md-primary)) 30%, transparent);
    animation: livePulse 1.6s cubic-bezier(0.2, 0, 0, 1) infinite;
  }
}

@keyframes livePulse {
  0% {
    transform: scale(0.45);
    opacity: 0.9;
  }
  100% {
    transform: scale(1.25);
    opacity: 0;
  }
}

.reset-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  border-radius: 50%;
  border: 1px solid color-mix(in srgb, var(--tm-accent, var(--md-primary)) 45%, transparent);
  background: var(--md-secondary-container);
  color: var(--tm-accent, var(--md-primary));
  cursor: pointer;
  animation: resetPop 280ms var(--md-spring);
  transition: transform 160ms var(--md-spring), background-color 160ms ease;

  &:hover {
    background: color-mix(in srgb, var(--tm-accent, var(--md-primary)) 18%, var(--md-secondary-container));
  }

  &:active {
    transform: scale(0.9);
  }
}

@keyframes resetPop {
  0% {
    transform: scale(0.45) rotate(-55deg);
    opacity: 0;
  }
  100% {
    transform: scale(1) rotate(0deg);
    opacity: 1;
  }
}

.play-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  border-radius: 50%;
  border: 1px solid var(--md-outline-variant);
  background: var(--md-secondary-container);
  color: var(--md-on-secondary-container);
  cursor: pointer;
  flex-shrink: 0;
  transition: transform 160ms var(--md-spring),
    background-color 160ms ease,
    color 160ms ease,
    border-color 160ms ease;

  &:hover {
    background: var(--md-surface-container-highest);
  }

  &.playing {
    background: var(--tm-accent, var(--md-primary));
    border-color: var(--tm-accent, var(--md-primary));
    color: #ffffff;
  }

  &:active {
    transform: scale(0.9);
  }
}

.mode-pill {
  height: 28px;
  min-width: 58px;
  padding: 0 12px;
  border-radius: var(--md-shape-pill);
  border: 1px solid var(--md-outline-variant);
  background: var(--md-secondary-container);
  color: var(--md-on-secondary-container);
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  white-space: nowrap;
  transition: transform 160ms var(--md-spring), background-color 160ms ease;

  &:hover {
    background: var(--md-surface-container-highest);
  }

  &:active {
    transform: scale(0.94);
  }
}

.tm-canvas-wrap {
  width: 100%;
  padding: 0 8px 2px;
  height: 58px;
}

.tm-canvas {
  display: block;
  width: 100%;
  height: 100%;
  touch-action: none;
  cursor: grab;

  &:active {
    cursor: grabbing;
  }
}
</style>
