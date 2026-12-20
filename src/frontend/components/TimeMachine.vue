<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from "vue";
import View, { type ViewType } from "@/utils/views";
import { isDark } from "@/utils/theme";
import { settings } from "@/utils/settings";
import { dateHourToEpochMs, epochMsToDateHour } from "@/utils/utils";
import { t } from "@/i18n";

type TimeMachineMode = "Day" | "Year";

const props = defineProps<{
  date: string;
  hour: number;
  minute: number;
  minDate: string;
  maxDate: string;
  latestDate: string;
  latestHour: number;
  view: ViewType;
  /** Normalized 24-hour city-wide activity curve (0..1) for the current date & view */
  hourlyActivity: number[];
}>();

const emit = defineEmits<{
  "update:date": [newDate: string];
  "update:hour": [newHour: number];
  "update:minute": [newMinute: number];
  reset: [];
}>();

const mode = ref<TimeMachineMode>("Day");
const showHourPicker = ref(false);
const isPlaying = ref(false);
const canvasRef = ref<HTMLCanvasElement | null>(null);
const dateInputRef = ref<HTMLInputElement | null>(null);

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
const maxEpochMs = computed(() =>
  dateHourToEpochMs(props.maxDate, 23, settings.dataMode === "interpolated" ? 59 : 0)
);

const isAtLatest = computed(
  () =>
    props.date === props.latestDate &&
    props.hour === props.latestHour &&
    props.minute === 0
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
  const weekday = new Intl.DateTimeFormat("en-US", {
    weekday: "short",
    timeZone: "UTC",
  }).format(d);
  const rest = new Intl.DateTimeFormat("en-US", {
    month: "short",
    day: "numeric",
    year: "numeric",
    timeZone: "UTC",
  }).format(d);
  return `${weekday} ${rest}`.replace(/,/g, "").toUpperCase();
});

const formattedHour = computed(
  () => `${String(props.hour).padStart(2, "0")}:${String(props.minute).padStart(2, "0")}`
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
  showHourPicker.value = false;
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
    } else if (settings.dataMode === "interpolated") {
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
      // Raw hourly discrete playback: 1 hour every 750ms at 1x speed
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
  } else if (settings.dataMode === "interpolated") {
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

watch(
  () => settings.dataMode,
  (newMode) => {
    if (newMode === "raw" && props.minute !== 0) {
      emit("update:minute", 0);
      visualEpochMs.value = dateHourToEpochMs(props.date, props.hour, 0);
      drawCanvas();
    }
  }
);

watch([mode, isDark, () => props.view, () => props.hourlyActivity], () => {
  drawCanvas();
});

const toggleMode = () => {
  cancelFling();
  stopPlayback();
  showHourPicker.value = false;
  mode.value = mode.value === "Day" ? "Year" : "Day";
  visualEpochMs.value = dateHourToEpochMs(props.date, props.hour, props.minute);
  drawCanvas();
};

const handleReset = () => {
  cancelFling();
  stopPlayback();
  showHourPicker.value = false;
  emit("reset");
};

const openDatePicker = () => {
  cancelFling();
  stopPlayback();
  showHourPicker.value = false;
  const input = dateInputRef.value;
  if (!input) return;
  if (typeof input.showPicker === "function") {
    try {
      input.showPicker();
      return;
    } catch {
      // Fallback for Safari/older browsers
    }
  }
  input.focus();
  input.click();
};

const onNativeDateChange = (event: Event) => {
  const value = (event.target as HTMLInputElement).value;
  if (!value) return;
  cancelFling();
  stopPlayback();
  const clamped = clampEpoch(dateHourToEpochMs(value, props.hour, props.minute));
  const next = epochMsToDateHour(clamped);
  visualEpochMs.value = clamped;
  emit("update:date", next.date);
  drawCanvas();
};

const selectHourFromPopover = (h: number) => {
  cancelFling();
  stopPlayback();
  showHourPicker.value = false;
  visualEpochMs.value = dateHourToEpochMs(props.date, h, 0);
  emit("update:hour", h);
  emit("update:minute", 0);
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
  showHourPicker.value = false;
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
      : settings.dataMode === "interpolated"
        ? 900_000 // 15-minute smooth wheel steps in interpolated mode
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

    // 1B. Live 24h city-wide activity sparkline for the active date tinted in the view's accent color
    const activity = props.hourlyActivity;
    if (activity.length === 24) {
      const dayBaseMs = dateHourToEpochMs(props.date, 0);
      const points: { x: number; y: number }[] = [];
      for (let hr = 0; hr < 24; hr++) {
        const ptMs = dayBaseMs + hr * 3_600_000;
        const x = center + (ptMs - currentMs) / mpp;
        const val = Math.max(0, Math.min(1, activity[hr] ?? 0));
        const y = h - 4 - val * (h - 20);
        points.push({ x, y });
      }

      if (points.length > 1) {
        // Filled translucent area wave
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

        const areaGrad = ctx.createLinearGradient(0, 10, 0, h);
        areaGrad.addColorStop(0, `${accent}77`);
        areaGrad.addColorStop(1, `${accent}14`);
        ctx.fillStyle = areaGrad;
        ctx.fill();

        // Crisp glowing top stroke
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

      if (hr % 2 === 0) {
        if (isMidnight) {
          const dayLabel = new Intl.DateTimeFormat("en-US", {
            month: "short",
            day: "numeric",
            timeZone: "UTC",
          })
            .format(tickDate)
            .toUpperCase();
          drawOutlinedLabel(ctx, "00", x, h / 2, true, dark);
          drawOutlinedLabel(ctx, dayLabel, x, h - 13, false, dark, 9);
        } else {
          drawOutlinedLabel(ctx, String(hr).padStart(2, "0"), x, h / 2, false, dark);
        }
      }

      tickMs += 3_600_000;
    }
  } else {
    // Year mode: subtle seasonal daylight ribbon inspired by Helios YearRibbon
    ctx.fillStyle = dark ? "#181d29" : "#8b9ab8";
    ctx.fillRect(0, 0, w, h);

    // Draw centered luminous daylight band whose height swells in summer (Jun) & narrows in winter (Dec)
    const stepDays = 3;
    const stepMs = stepDays * 86_400_000;
    const anchorStart = Math.floor(startMs / stepMs) * stepMs;

    ctx.beginPath();
    const topPts: { x: number; y: number }[] = [];
    const botPts: { x: number; y: number }[] = [];
    for (let tMs = anchorStart; tMs <= endMs + stepMs; tMs += stepMs) {
      const x = center + (tMs - currentMs) / mpp;
      const d = new Date(tMs);
      const startOfYear = Date.UTC(d.getUTCFullYear(), 0, 1);
      const doy = (tMs - startOfYear) / 86_400_000;
      // Peaks near summer solstice (day ~172)
      const daylightFrac = 0.42 + 0.28 * Math.cos(((doy - 172) / 365.25) * Math.PI * 2);
      const bandHalf = (h * daylightFrac) / 2;
      topPts.push({ x, y: h / 2 - bandHalf });
      botPts.push({ x, y: h / 2 + bandHalf });
    }
    if (topPts.length > 1) {
      ctx.moveTo(topPts[0]!.x, topPts[0]!.y);
      for (const p of topPts) ctx.lineTo(p.x, p.y);
      for (let i = botPts.length - 1; i >= 0; i--) ctx.lineTo(botPts[i]!.x, botPts[i]!.y);
      ctx.closePath();

      const bandGrad = ctx.createLinearGradient(0, 0, 0, h);
      bandGrad.addColorStop(0, `${accent}33`);
      bandGrad.addColorStop(0.5, dark ? `${accent}66` : `${accent}88`);
      bandGrad.addColorStop(1, `${accent}33`);
      ctx.fillStyle = bandGrad;
      ctx.fill();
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

        const monthLabel = new Intl.DateTimeFormat("en-US", {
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
    <!-- Quick 24-hour popover when clicking the centered hour readout -->
    <Transition name="popover">
      <div v-if="showHourPicker" class="hour-popover" @click.stop>
        <button
          v-for="h in 24"
          :key="h - 1"
          class="hour-chip"
          :class="{ active: hour === h - 1 }"
          @click="selectHourFromPopover(h - 1)"
        >
          {{ String(h - 1).padStart(2, "0") }}
        </button>
      </div>
    </Transition>

    <!-- Header row: Date | Centered Hour | Morphing Live/Reset + Day/Year toggle -->
    <div class="tm-header">
      <div class="tm-left">
        <button
          class="tm-text-btn tm-date-btn"
          :title="t('timeMachine.selectDate')"
          @click="openDatePicker"
        >
          {{ formattedDate }}
        </button>
        <input
          ref="dateInputRef"
          class="sr-date-input"
          type="date"
          :value="date"
          :min="minDate"
          :max="maxDate"
          tabindex="-1"
          aria-hidden="true"
          @change="onNativeDateChange"
        />
      </div>

      <button
        class="tm-text-btn tm-time-btn"
        :title="t('timeMachine.selectHour')"
        @click="showHourPicker = !showHourPicker"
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

.sr-date-input {
  position: absolute;
  opacity: 0;
  pointer-events: none;
  width: 1px;
  height: 1px;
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

.hour-popover {
  position: absolute;
  bottom: calc(100% + 10px);
  left: 50%;
  transform: translateX(-50%);
  width: min(304px, calc(100% - 16px));
  display: grid;
  grid-template-columns: repeat(6, 1fr);
  gap: 5px;
  padding: 10px;
  border-radius: var(--md-shape-card);
  background: var(--md-surface-container-low);
  backdrop-filter: blur(18px);
  -webkit-backdrop-filter: blur(18px);
  border: 1px solid var(--md-outline-variant);
  box-shadow: var(--md-shadow-dock);
  z-index: 30;
}

.hour-chip {
  height: 32px;
  border-radius: 12px;
  border: 1px solid transparent;
  background: var(--md-surface-container);
  color: var(--md-on-surface);
  font-size: 12.5px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  cursor: pointer;
  transition: transform 140ms var(--md-spring), background-color 140ms ease;

  &:hover {
    background: var(--md-surface-container-high);
  }

  &.active {
    background: var(--tm-accent, var(--md-primary));
    color: #ffffff;
  }

  &:active {
    transform: scale(0.92);
  }
}

.popover-enter-active,
.popover-leave-active {
  transition: opacity 180ms var(--md-emphasized), transform 220ms var(--md-spring);
}

.popover-enter-from,
.popover-leave-to {
  opacity: 0;
  transform: translate(-50%, 8px) scale(0.96);
}
</style>
