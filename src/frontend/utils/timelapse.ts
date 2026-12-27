import {
  buildTimelapseFilename,
  computeCardDimensions,
  drawSnapshotCard,
  type SnapshotMeta,
} from "@/utils/snapshot";
import type { ViewType } from "@/utils/views";

export type TimelapseRangeMode = "fullDay" | "interval";

export interface TimelapseRecordOptions {
  view: ViewType;
  date: string;
  mode: TimelapseRangeMode;
  startHour: number;
  endHour: number;
  interpolated: boolean;
  showPlaceLabels: boolean;
  signal?: AbortSignal;
  getMapCanvas: () => HTMLCanvasElement | null;
  setPoiOverride: (show: boolean | null) => Promise<void>;
  subscribeRender: (cb: (canvas: HTMLCanvasElement) => void) => () => void;
  triggerRepaint: () => void;
  stepTime: (hour: number, minute: number) => void;
  getMeta: () => SnapshotMeta;
  onProgress: (progress: number, hour: number, minute: number) => void;
}

export interface RenderedTimelapse {
  blob: Blob;
  mimeType: string;
  extension: "mp4" | "webm";
  filename: string;
}

const MIME_CANDIDATES = [
  "video/mp4;codecs=avc1.42E01E",
  "video/mp4;codecs=avc1",
  "video/mp4",
  "video/webm;codecs=vp9",
  "video/webm;codecs=vp8",
  "video/webm",
] as const;

export function pickSupportedVideoMimeType(): string | null {
  if (typeof window === "undefined" || typeof MediaRecorder === "undefined") return null;
  for (const mime of MIME_CANDIDATES) {
    try {
      if (MediaRecorder.isTypeSupported(mime)) return mime;
    } catch {
      // Ignore unsupported probe
    }
  }
  return "";
}

export function isTimelapseRecordingSupported(): boolean {
  if (typeof window === "undefined" || typeof MediaRecorder === "undefined") return false;
  const testCanvas = document.createElement("canvas");
  return typeof testCanvas.captureStream === "function" && pickSupportedVideoMimeType() !== null;
}

/**
 * Record a clean editorial timelapse clip directly from the live MapLibre WebGL canvas,
 * compositing each frame with the Bologna Wi-Fi Map brand pill, live ticking clock, weather/AQI,
 * KPI, and subtle watermark while excluding all app menus and chrome.
 */
export async function recordMapTimelapse(
  opts: TimelapseRecordOptions
): Promise<RenderedTimelapse> {
  const mimeType = pickSupportedVideoMimeType();
  if (mimeType === null) {
    throw new Error("MediaRecorder is not supported in this browser");
  }

  const startHour = opts.mode === "fullDay" ? 0 : Math.max(0, Math.min(22, Math.round(opts.startHour)));
  const endHour =
    opts.mode === "fullDay"
      ? 23
      : Math.max(startHour + 1, Math.min(23, Math.round(opts.endHour)));
  const spanHours = Math.max(1, endHour - startHour);

  await opts.setPoiOverride(opts.showPlaceLabels);

  const rawCanvas = opts.getMapCanvas();
  if (!rawCanvas || rawCanvas.width <= 0 || rawCanvas.height <= 0) {
    await opts.setPoiOverride(null);
    throw new Error("Map canvas is unavailable");
  }

  // Cap at 1280px long edge with even pixel dimensions for crisp, fast H.264/VP9 encoding
  const dims = computeCardDimensions(rawCanvas.width, rawCanvas.height, 1280, 900);
  const outCanvas = document.createElement("canvas");
  outCanvas.width = dims.outW;
  outCanvas.height = dims.outH;
  const ctx = outCanvas.getContext("2d");
  if (!ctx) {
    await opts.setPoiOverride(null);
    throw new Error("Could not initialize 2D composite context");
  }

  // Step immediately to the opening hour before starting the recorder
  let currentHour = startHour;
  let currentMinute = 0;
  opts.stepTime(currentHour, currentMinute);
  opts.onProgress(0, currentHour, currentMinute);

  // Schedule timing
  const startHoldMs = opts.interpolated ? 500 : 0;
  const endHoldMs = opts.interpolated ? 850 : 450;
  const numDiscreteHours = spanHours + 1;
  const msPerDiscreteHour = Math.max(340, Math.min(720, Math.round(8000 / numDiscreteHours)));
  const sweepMs = opts.interpolated
    ? Math.max(4500, Math.min(8600, spanHours * 370))
    : numDiscreteHours * msPerDiscreteHour;
  const totalMs = startHoldMs + sweepMs + endHoldMs;

  const stream = outCanvas.captureStream(30);
  const recorderOpts: MediaRecorderOptions = {
    videoBitsPerSecond: 4_500_000,
  };
  if (mimeType) recorderOpts.mimeType = mimeType;

  const chunks: BlobPart[] = [];
  const recorder = new MediaRecorder(stream, recorderOpts);
  recorder.ondataavailable = (ev) => {
    if (ev.data && ev.data.size > 0) chunks.push(ev.data);
  };

  let unsubRender: (() => void) | null = null;
  let rafId: number | null = null;
  let cleanedUp = false;

  const cleanup = async () => {
    if (cleanedUp) return;
    cleanedUp = true;
    if (rafId !== null) {
      cancelAnimationFrame(rafId);
      rafId = null;
    }
    unsubRender?.();
    unsubRender = null;
    stream.getTracks().forEach((t) => t.stop());
    await opts.setPoiOverride(null);
  };

  // Paint every freshly rendered MapLibre WebGL frame directly onto the composite recording canvas
  unsubRender = opts.subscribeRender((liveWebglCanvas) => {
    try {
      drawSnapshotCard(ctx, liveWebglCanvas, dims, opts.getMeta());
    } catch {
      // Ignore transient frame draw errors
    }
  });

  // Trigger one initial frame so the canvas is populated before MediaRecorder starts
  await new Promise<void>((resolve) => {
    opts.triggerRepaint();
    window.setTimeout(resolve, 60);
  });

  return new Promise<RenderedTimelapse>((resolve, reject) => {
    let aborted = false;

    const handleAbort = () => {
      aborted = true;
      try {
        if (recorder.state !== "inactive") recorder.stop();
      } catch {
        // Ignore
      }
      void cleanup().finally(() => reject(new DOMException("Timelapse cancelled", "AbortError")));
    };

    if (opts.signal) {
      if (opts.signal.aborted) {
        handleAbort();
        return;
      }
      opts.signal.addEventListener("abort", handleAbort, { once: true });
    }

    recorder.onerror = () => {
      if (aborted) return;
      opts.signal?.removeEventListener("abort", handleAbort);
      void cleanup().finally(() => reject(new Error("Video recorder error")));
    };

    recorder.onstop = () => {
      opts.signal?.removeEventListener("abort", handleAbort);
      if (aborted) return;
      const actualMime = recorder.mimeType || mimeType || "video/webm";
      const ext: "mp4" | "webm" = actualMime.toLowerCase().includes("mp4") ? "mp4" : "webm";
      const blob = new Blob(chunks, { type: actualMime });
      void cleanup().finally(() => {
        resolve({
          blob,
          mimeType: actualMime,
          extension: ext,
          filename: buildTimelapseFilename(opts.view, opts.date, ext),
        });
      });
    };

    recorder.start(200);
    const startTimeMs = performance.now();

    const tick = (now: number) => {
      if (aborted) return;
      const elapsed = now - startTimeMs;
      const progress = Math.min(1, elapsed / totalMs);

      let targetHour = startHour;
      let targetMinute = 0;

      if (opts.interpolated) {
        if (elapsed <= startHoldMs) {
          targetHour = startHour;
          targetMinute = 0;
        } else if (elapsed >= startHoldMs + sweepMs) {
          targetHour = endHour;
          targetMinute = 0;
        } else {
          const frac = (elapsed - startHoldMs) / sweepMs;
          const totalMin = Math.round(startHour * 60 + frac * spanHours * 60);
          targetHour = Math.max(0, Math.min(23, Math.floor(totalMin / 60)));
          targetMinute = targetHour >= endHour ? 0 : totalMin % 60;
        }
      } else {
        const stepIdx = Math.min(numDiscreteHours - 1, Math.floor(elapsed / msPerDiscreteHour));
        targetHour = startHour + stepIdx;
        targetMinute = 0;
      }

      if (targetHour !== currentHour || targetMinute !== currentMinute) {
        currentHour = targetHour;
        currentMinute = targetMinute;
        opts.stepTime(currentHour, currentMinute);
      }

      opts.onProgress(progress, currentHour, currentMinute);
      opts.triggerRepaint();

      if (elapsed >= totalMs) {
        if (recorder.state !== "inactive") {
          recorder.stop();
        }
        return;
      }

      rafId = requestAnimationFrame(tick);
    };

    rafId = requestAnimationFrame(tick);
  });
}
