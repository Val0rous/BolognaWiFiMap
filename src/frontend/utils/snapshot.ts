import View, { type ViewType } from "@/utils/views";

export interface SnapshotMeta {
  url: string;
  shareTitle: string;
  view: ViewType;
  viewLabel: string;
  headline: string;
  kpiLine: string | null;
  dateTimeLine: string;
  weatherTemp: string | null;
  weatherCondition: string | null;
  aqiValue: number | null;
  aqiColorHex: string | null;
  watermark?: string;
}

export interface RenderedSnapshot {
  dataUrl: string;
  blob: Blob;
  width: number;
  height: number;
}

const VIEW_ACCENT: Record<ViewType, { primary: string; soft: string; glow: string }> = {
  [View.Areas]: { primary: "#1E88E5", soft: "#90CAF9", glow: "#1565C0" },
  [View.Crowding]: { primary: "#FB8C00", soft: "#FFCC80", glow: "#E65100" },
  [View.Attendance]: { primary: "#E53935", soft: "#EF9A9A", glow: "#B71C1C" },
  [View.Movements]: { primary: "#673AB7", soft: "#CEB7FF", glow: "#4527A0" },
  [View.Medians]: { primary: "#9C27B0", soft: "#F0B6FA", glow: "#6A1B9A" },
};

function roundRectPath(
  ctx: CanvasRenderingContext2D,
  x: number,
  y: number,
  w: number,
  h: number,
  r: number
) {
  const rad = Math.min(r, w / 2, h / 2);
  ctx.beginPath();
  ctx.moveTo(x + rad, y);
  ctx.arcTo(x + w, y, x + w, y + h, rad);
  ctx.arcTo(x + w, y + h, x, y + h, rad);
  ctx.arcTo(x, y + h, x, y, rad);
  ctx.arcTo(x, y, x + w, y, rad);
  ctx.closePath();
}

function truncateText(ctx: CanvasRenderingContext2D, text: string, maxWidth: number): string {
  if (ctx.measureText(text).width <= maxWidth) return text;
  const ellipsis = "…";
  let lo = 0;
  let hi = text.length;
  while (lo < hi) {
    const mid = Math.ceil((lo + hi) / 2);
    if (ctx.measureText(text.slice(0, mid) + ellipsis).width <= maxWidth) {
      lo = mid;
    } else {
      hi = mid - 1;
    }
  }
  return text.slice(0, Math.max(1, lo)).trimEnd() + ellipsis;
}

function drawBrandMark(
  ctx: CanvasRenderingContext2D,
  x: number,
  y: number,
  size: number,
  accent: { primary: string; glow: string }
) {
  ctx.save();
  roundRectPath(ctx, x, y, size, size, size * 0.28);
  const grad = ctx.createLinearGradient(x, y, x + size, y + size);
  grad.addColorStop(0, accent.primary);
  grad.addColorStop(1, accent.glow);
  ctx.fillStyle = grad;
  ctx.fill();
  ctx.clip();

  const scale = size / 512;
  ctx.translate(x, y);
  ctx.scale(scale, scale);

  // Subtle top sheen
  ctx.beginPath();
  ctx.ellipse(256, 172, 168, 168, 0, 0, Math.PI * 2);
  ctx.fillStyle = "rgba(255, 255, 255, 0.14)";
  ctx.fill();

  // 3 radiating Wi-Fi arcs above the Two Towers
  const arcs: [number, number, number, number][] = [
    [168, 30, 166, 0.92],
    [112, 30, 206, 0.96],
    [58, 28, 242, 1.0],
  ];
  const deg = Math.PI / 180;
  for (const [r, lw, yEnd, op] of arcs) {
    const cy = yEnd + Math.sqrt(Math.max(0, r * r - (r * 0.78) ** 2)) * 0.45;
    ctx.beginPath();
    ctx.arc(256, cy, r, 218 * deg, 322 * deg, false);
    ctx.strokeStyle = `rgba(255, 255, 255, ${op})`;
    ctx.lineWidth = lw;
    ctx.lineCap = "round";
    ctx.stroke();
  }

  // Base plaza arc
  ctx.beginPath();
  ctx.moveTo(106, 420);
  ctx.quadraticCurveTo(256, 398, 406, 420);
  ctx.strokeStyle = "rgba(255, 255, 255, 0.62)";
  ctx.lineWidth = 14;
  ctx.lineCap = "round";
  ctx.stroke();

  // Torre degli Asinelli
  ctx.beginPath();
  ctx.moveTo(210, 252);
  ctx.lineTo(246, 252);
  ctx.lineTo(254, 406);
  ctx.lineTo(202, 406);
  ctx.closePath();
  ctx.fillStyle = "#FFFFFF";
  ctx.fill();
  roundRectPath(ctx, 206, 240, 44, 15, 4);
  ctx.fill();

  // Leaning Torre della Garisenda (7.5 deg)
  ctx.save();
  ctx.translate(300, 406);
  ctx.rotate(7.5 * deg);
  ctx.translate(-20, -108);
  ctx.beginPath();
  ctx.moveTo(4, 0);
  ctx.lineTo(40, 0);
  ctx.lineTo(44, 108);
  ctx.lineTo(0, 108);
  ctx.closePath();
  ctx.fillStyle = "rgba(255, 255, 255, 0.84)";
  ctx.fill();
  roundRectPath(ctx, 1, -10, 42, 13, 3);
  ctx.fillStyle = "rgba(255, 255, 255, 0.92)";
  ctx.fill();
  ctx.restore();

  ctx.restore();
}

export interface CardDimensions {
  cropX: number;
  cropY: number;
  cropW: number;
  cropH: number;
  outW: number;
  outH: number;
}

/**
 * Compute balanced crop & even-pixel output dimensions (H.264/MP4 friendly) for snapshots and timelapses.
 */
export function computeCardDimensions(
  srcW: number,
  srcH: number,
  maxEdge = 1520,
  minLongEdge = 1040
): CardDimensions {
  const safeW = Math.max(1, srcW);
  const safeH = Math.max(1, srcH);
  const srcRatio = safeW / safeH;

  let cropX = 0;
  let cropY = 0;
  let cropW = safeW;
  let cropH = safeH;
  if (srcRatio > 1.82) {
    cropW = Math.round(safeH * 1.778);
    cropX = Math.round((safeW - cropW) / 2);
  } else if (srcRatio < 0.72) {
    cropH = Math.round(safeW / 0.78);
    cropY = Math.round((safeH - cropH) / 2);
  }

  const rawLong = Math.max(cropW, cropH);
  const scaleFactor =
    rawLong > maxEdge ? maxEdge / rawLong : rawLong < minLongEdge ? minLongEdge / rawLong : 1;

  // Enforce even dimensions so hardware H.264 / MP4 encoders never reject frames
  const outW = Math.max(640, Math.round((cropW * scaleFactor) / 2) * 2);
  const outH = Math.max(540, Math.round((cropH * scaleFactor) / 2) * 2);
  return { cropX, cropY, cropW, cropH, outW, outH };
}

/**
 * Draw a single full editorial card frame (map canvas + brand pill + headline/KPI/date-time + weather/AQI + watermark)
 * onto an existing 2D canvas context. Shared by PNG snapshots and live Web timelapse video recording.
 */
export function drawSnapshotCard(
  ctx: CanvasRenderingContext2D,
  mapCanvas: HTMLCanvasElement,
  dims: CardDimensions,
  meta: SnapshotMeta
): void {
  const { cropX, cropY, cropW, cropH, outW, outH } = dims;

  // 1. Full-bleed crisp map base
  ctx.imageSmoothingEnabled = true;
  ctx.imageSmoothingQuality = "high";
  ctx.drawImage(mapCanvas, cropX, cropY, cropW, cropH, 0, 0, outW, outH);

  const unit = Math.min(outW, outH);
  const pad = Math.round(Math.max(22, unit * 0.036));
  const accent = VIEW_ACCENT[meta.view] ?? VIEW_ACCENT[View.Areas];
  const displayFont = `"Plus Jakarta Sans", -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif`;
  const uiFont = `-apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif`;

  // 2. Subtle top vignette for crisp pill contrast over light maps
  const topGrad = ctx.createLinearGradient(0, 0, 0, Math.round(outH * 0.19));
  topGrad.addColorStop(0, "rgba(8, 12, 20, 0.42)");
  topGrad.addColorStop(1, "rgba(8, 12, 20, 0)");
  ctx.fillStyle = topGrad;
  ctx.fillRect(0, 0, outW, Math.round(outH * 0.2));

  // 3. Smooth multi-stop bottom editorial scrim
  const scrimTop = Math.round(outH * 0.56);
  const botGrad = ctx.createLinearGradient(0, scrimTop, 0, outH);
  botGrad.addColorStop(0, "rgba(8, 12, 20, 0)");
  botGrad.addColorStop(0.42, "rgba(8, 12, 20, 0.46)");
  botGrad.addColorStop(0.76, "rgba(8, 12, 20, 0.78)");
  botGrad.addColorStop(1, "rgba(8, 12, 20, 0.90)");
  ctx.fillStyle = botGrad;
  ctx.fillRect(0, scrimTop, outW, outH - scrimTop);

  // 4. Top-left floating frosted brand pill: [BrandMark] Bologna Wi-Fi Map [View chip]
  const brandFontSize = Math.round(Math.max(17, Math.min(24, unit * 0.025)));
  const chipFontSize = Math.round(Math.max(13, Math.min(18, unit * 0.019)));
  const markSize = Math.round(brandFontSize * 1.48);
  const pillH = Math.round(markSize + Math.max(14, unit * 0.018));
  const pillPadX = Math.round(pillH * 0.24);
  const innerGap = Math.round(brandFontSize * 0.52);

  ctx.font = `700 ${brandFontSize}px ${displayFont}`;
  const brandText = "Bologna Wi-Fi Map";
  const brandW = ctx.measureText(brandText).width;

  ctx.font = `700 ${chipFontSize}px ${uiFont}`;
  const chipPadX = Math.round(chipFontSize * 0.72);
  const chipH = Math.round(chipFontSize * 1.72);
  const chipW = Math.round(ctx.measureText(meta.viewLabel).width + chipPadX * 2);

  const pillW = Math.min(
    outW - pad * 2,
    Math.round(pillPadX + markSize + innerGap + brandW + innerGap + chipW + pillPadX * 0.9)
  );

  ctx.save();
  ctx.shadowColor = "rgba(0, 0, 0, 0.34)";
  ctx.shadowBlur = Math.round(unit * 0.024);
  ctx.shadowOffsetY = Math.round(unit * 0.008);
  roundRectPath(ctx, pad, pad, pillW, pillH, pillH / 2);
  ctx.fillStyle = "rgba(14, 18, 26, 0.80)";
  ctx.fill();
  ctx.restore();

  roundRectPath(ctx, pad, pad, pillW, pillH, pillH / 2);
  ctx.strokeStyle = "rgba(255, 255, 255, 0.22)";
  ctx.lineWidth = Math.max(1, unit * 0.0014);
  ctx.stroke();

  const markX = pad + pillPadX;
  const markY = pad + (pillH - markSize) / 2;
  drawBrandMark(ctx, markX, markY, markSize, accent);

  const brandX = markX + markSize + innerGap;
  ctx.font = `700 ${brandFontSize}px ${displayFont}`;
  ctx.fillStyle = "#F8FAFC";
  ctx.textBaseline = "middle";
  ctx.textAlign = "left";
  ctx.fillText(brandText, brandX, pad + pillH / 2 + 0.5);

  const chipX = brandX + brandW + innerGap;
  const chipY = pad + (pillH - chipH) / 2;
  if (chipX + chipW <= pad + pillW - pillPadX * 0.5) {
    roundRectPath(ctx, chipX, chipY, chipW, chipH, chipH / 2);
    ctx.fillStyle = accent.primary;
    ctx.fill();

    ctx.font = `700 ${chipFontSize}px ${uiFont}`;
    ctx.fillStyle = "#FFFFFF";
    ctx.textBaseline = "middle";
    ctx.textAlign = "center";
    ctx.fillText(meta.viewLabel, chipX + chipW / 2, chipY + chipH / 2 + 0.5);
  }

  // 5. Bottom editorial info bar
  const headlineSize = Math.round(Math.max(24, Math.min(40, unit * 0.041)));
  const kpiSize = Math.round(Math.max(16, Math.min(25, unit * 0.025)));
  const metaSize = Math.round(Math.max(14, Math.min(21, unit * 0.021)));
  const wmSize = Math.round(Math.max(13, Math.min(18, unit * 0.0185)));
  const watermark = meta.watermark ?? "bolognawifimap.valorous.dev";

  ctx.font = `600 ${wmSize}px ${uiFont}`;
  const wmWidth = ctx.measureText(watermark).width;
  const isNarrow = outW < 820;

  // Compute weather/AQI pill dimensions if present
  const hasTemp = Boolean(meta.weatherTemp);
  const hasAqi = meta.aqiValue !== null && meta.aqiValue >= 0;
  const hasWeatherBadge = hasTemp || hasAqi;
  const badgeFontSize = Math.round(metaSize * 0.92);
  let weatherBadgeW = 0;
  const weatherBadgeH = Math.round(badgeFontSize * 1.72);
  const weatherPadX = Math.round(badgeFontSize * 0.68);
  const dotSize = Math.round(badgeFontSize * 0.56);
  const badgeGap = Math.round(badgeFontSize * 0.48);

  if (hasWeatherBadge) {
    ctx.font = `700 ${badgeFontSize}px ${uiFont}`;
    let innerW = 0;
    if (hasTemp && meta.weatherTemp) {
      innerW += ctx.measureText(meta.weatherTemp).width;
    }
    if (hasTemp && hasAqi) {
      innerW += badgeGap * 1.3;
    }
    if (hasAqi) {
      innerW += dotSize + Math.round(badgeGap * 0.6) + ctx.measureText(`AQI ${meta.aqiValue}`).width;
    }
    weatherBadgeW = Math.round(innerW + weatherPadX * 2);
  }

  // Stack lines from bottom up so layout adapts cleanly whether KPI / dateTime / weather exist
  let cursorY = outH - pad;

  // Watermark placement: bottom-right baseline on wide cards, or tidy bottom-left sub-row on narrow portrait if crowded
  const metaRowHeight = Math.max(metaSize * 1.35, hasWeatherBadge ? weatherBadgeH : 0);
  const showMetaRow = Boolean(meta.dateTimeLine) || hasWeatherBadge;
  const rightReserved = isNarrow ? 0 : Math.round(wmWidth + pad * 0.85);
  const maxTextW = outW - pad * 2 - rightReserved;

  if (isNarrow) {
    // Draw watermark subtly at very bottom-right
    ctx.font = `600 ${wmSize}px ${uiFont}`;
    ctx.fillStyle = "rgba(255, 255, 255, 0.66)";
    ctx.textBaseline = "bottom";
    ctx.textAlign = "right";
    ctx.fillText(watermark, outW - pad, cursorY);
    cursorY -= Math.round(wmSize * 1.55);
  } else {
    ctx.font = `600 ${wmSize}px ${uiFont}`;
    ctx.fillStyle = "rgba(255, 255, 255, 0.72)";
    ctx.textBaseline = "bottom";
    ctx.textAlign = "right";
    ctx.fillText(watermark, outW - pad, cursorY - 2);
  }

  // Meta row (date/time + weather/AQI frosted chip)
  if (showMetaRow) {
    const rowCenterY = cursorY - metaRowHeight / 2;
    let xPtr = pad;

    if (meta.dateTimeLine) {
      ctx.font = `600 ${metaSize}px ${uiFont}`;
      const availForDate = Math.max(120, maxTextW - (hasWeatherBadge ? weatherBadgeW + badgeGap * 1.4 : 0));
      const dateStr = truncateText(ctx, meta.dateTimeLine, availForDate);
      ctx.fillStyle = "rgba(241, 245, 249, 0.84)";
      ctx.textBaseline = "middle";
      ctx.textAlign = "left";
      ctx.fillText(dateStr, xPtr, rowCenterY);
      xPtr += ctx.measureText(dateStr).width + Math.round(badgeGap * 1.35);
    }

    if (hasWeatherBadge && xPtr + weatherBadgeW <= outW - pad) {
      const by = rowCenterY - weatherBadgeH / 2;
      roundRectPath(ctx, xPtr, by, weatherBadgeW, weatherBadgeH, weatherBadgeH / 2);
      ctx.fillStyle = "rgba(255, 255, 255, 0.14)";
      ctx.fill();
      ctx.strokeStyle = "rgba(255, 255, 255, 0.22)";
      ctx.lineWidth = Math.max(1, unit * 0.0012);
      ctx.stroke();

      let bx = xPtr + weatherPadX;
      ctx.font = `700 ${badgeFontSize}px ${uiFont}`;
      ctx.textBaseline = "middle";
      ctx.textAlign = "left";

      if (hasTemp && meta.weatherTemp) {
        ctx.fillStyle = "#FFFFFF";
        ctx.fillText(meta.weatherTemp, bx, rowCenterY + 0.5);
        bx += ctx.measureText(meta.weatherTemp).width;
      }

      if (hasTemp && hasAqi) {
        bx += Math.round(badgeGap * 0.65);
        ctx.fillStyle = "rgba(255, 255, 255, 0.35)";
        ctx.fillRect(bx, rowCenterY - badgeFontSize * 0.42, Math.max(1, unit * 0.0015), badgeFontSize * 0.84);
        bx += Math.round(badgeGap * 0.65);
      }

      if (hasAqi) {
        ctx.beginPath();
        ctx.arc(bx + dotSize / 2, rowCenterY, dotSize / 2, 0, Math.PI * 2);
        ctx.fillStyle = meta.aqiColorHex ?? "#22C55E";
        ctx.fill();
        bx += dotSize + Math.round(badgeGap * 0.6);

        ctx.fillStyle = "#F8FAFC";
        ctx.fillText(`AQI ${meta.aqiValue}`, bx, rowCenterY + 0.5);
      }
    }

    cursorY -= Math.round(metaRowHeight + Math.max(8, unit * 0.01));
  }

  // Optional KPI line
  if (meta.kpiLine) {
    ctx.font = `700 ${kpiSize}px ${uiFont}`;
    const kpiStr = truncateText(ctx, meta.kpiLine, maxTextW);
    ctx.fillStyle = accent.soft;
    ctx.textBaseline = "bottom";
    ctx.textAlign = "left";
    ctx.fillText(kpiStr, pad, cursorY);
    cursorY -= Math.round(kpiSize * 1.32);
  }

  // Main editorial headline
  if (meta.headline) {
    ctx.font = `800 ${headlineSize}px ${displayFont}`;
    const headStr = truncateText(ctx, meta.headline, maxTextW);
    ctx.fillStyle = "#FFFFFF";
    ctx.textBaseline = "bottom";
    ctx.textAlign = "left";
    ctx.save();
    ctx.shadowColor = "rgba(0, 0, 0, 0.38)";
    ctx.shadowBlur = 10;
    ctx.shadowOffsetY = 2;
    ctx.fillText(headStr, pad, cursorY);
    ctx.restore();
  }

  // 6. Subtle inset magazine hairline border
  ctx.strokeStyle = "rgba(255, 255, 255, 0.14)";
  ctx.lineWidth = Math.max(1, unit * 0.0015);
  ctx.strokeRect(0.5, 0.5, outW - 1, outH - 1);
}

/**
 * Composite a clean map canvas into an editorial, social-ready PNG snapshot card
 * with floating Two Towers brand pill, active view chip, selected KPI / date-time bar,
 * optional weather/AQI badge, and subtle watermark.
 */
export async function renderEnhancedSnapshot(
  mapCanvas: HTMLCanvasElement,
  meta: SnapshotMeta
): Promise<RenderedSnapshot> {
  const dims = computeCardDimensions(mapCanvas.width, mapCanvas.height, 1520, 1040);
  const canvas = document.createElement("canvas");
  canvas.width = dims.outW;
  canvas.height = dims.outH;
  const ctx = canvas.getContext("2d");
  if (!ctx) {
    throw new Error("Could not initialize 2D canvas context");
  }

  drawSnapshotCard(ctx, mapCanvas, dims, meta);

  const blob = await new Promise<Blob>((resolve, reject) => {
    canvas.toBlob(
      (b) => (b ? resolve(b) : reject(new Error("Canvas PNG encoding failed"))),
      "image/png"
    );
  });

  return {
    dataUrl: canvas.toDataURL("image/png"),
    blob,
    width: dims.outW,
    height: dims.outH,
  };
}

export function buildSnapshotFilename(view: ViewType, date: string): string {
  const cleanView = view.toLowerCase();
  const cleanDate = date.replace(/[^0-9-]/g, "") || "bologna";
  return `bologna-wifi-map-${cleanView}-${cleanDate}.png`;
}

export function buildTimelapseFilename(view: ViewType, date: string, ext: "mp4" | "webm"): string {
  const cleanView = view.toLowerCase();
  const cleanDate = date.replace(/[^0-9-]/g, "") || "bologna";
  return `bologna-wifi-map-timelapse-${cleanView}-${cleanDate}.${ext}`;
}
