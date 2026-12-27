package dev.valorous.bolognawifimap.android.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.text.TextPaint
import android.text.TextUtils
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import dev.valorous.bolognawifimap.android.ui.theme.BolognaColors
import dev.valorous.bolognawifimap.shared.math.GeoMath
import dev.valorous.bolognawifimap.shared.math.SnapshotMeta
import dev.valorous.bolognawifimap.shared.model.TimelapseRangeMode
import dev.valorous.bolognawifimap.shared.model.ViewType
import dev.valorous.bolognawifimap.shared.state.BolognaUiState
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

private data class SnapshotAccent(
    val primary: Int,
    val soft: Int,
    val glow: Int,
)

private fun accentForSnapshot(view: ViewType): SnapshotAccent = when (view) {
    ViewType.Areas -> SnapshotAccent(0xFF1E88E5.toInt(), 0xFF90CAF9.toInt(), 0xFF1565C0.toInt())
    ViewType.Crowding -> SnapshotAccent(0xFFFB8C00.toInt(), 0xFFFFCC80.toInt(), 0xFFE65100.toInt())
    ViewType.Attendance -> SnapshotAccent(0xFFE53935.toInt(), 0xFFEF9A9A.toInt(), 0xFFB71C1C.toInt())
    ViewType.Movements -> SnapshotAccent(0xFF673AB7.toInt(), 0xFFCEB7FF.toInt(), 0xFF4527A0.toInt())
    ViewType.Medians -> SnapshotAccent(0xFF9C27B0.toInt(), 0xFFF0B6FA.toInt(), 0xFF6A1B9A.toInt())
}

private fun drawBrandMark(canvas: Canvas, x: Float, y: Float, size: Float, accent: SnapshotAccent) {
    canvas.save()
    val r = size * 0.28f
    val rect = RectF(x, y, x + size, y + size)
    val clipPath = Path().apply { addRoundRect(rect, r, r, Path.Direction.CW) }

    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(x, y, x + size, y + size, accent.primary, accent.glow, Shader.TileMode.CLAMP)
    }
    canvas.drawPath(clipPath, bgPaint)
    canvas.clipPath(clipPath)

    val scale = size / 512f
    canvas.translate(x, y)
    canvas.scale(scale, scale)

    // Subtle top sheen
    val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x24FFFFFF
    }
    canvas.drawOval(RectF(88f, 4f, 424f, 340f), sheenPaint)

    // 3 radiating Wi-Fi arcs above the Two Towers
    val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    val arcs = listOf(
        Triple(168f, 30f, 166f to 235),
        Triple(112f, 30f, 206f to 245),
        Triple(58f, 28f, 242f to 255),
    )
    for ((rad, lw, metaPair) in arcs) {
        val (yEnd, alpha) = metaPair
        val cy = yEnd + sqrt(max(0f, rad * rad - (rad * 0.78f) * (rad * 0.78f))) * 0.45f
        arcPaint.color = (alpha shl 24) or 0x00FFFFFF
        arcPaint.strokeWidth = lw
        canvas.drawArc(RectF(256f - rad, cy - rad, 256f + rad, cy + rad), 218f, 104f, false, arcPaint)
    }

    // Base plaza arc
    val plazaPath = Path().apply {
        moveTo(106f, 420f)
        quadTo(256f, 398f, 406f, 420f)
    }
    arcPaint.color = 0x9EFFFFFF.toInt()
    arcPaint.strokeWidth = 14f
    canvas.drawPath(plazaPath, arcPaint)

    // Torre degli Asinelli
    val towerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
    val asinelli = Path().apply {
        moveTo(210f, 252f)
        lineTo(246f, 252f)
        lineTo(254f, 406f)
        lineTo(202f, 406f)
        close()
    }
    canvas.drawPath(asinelli, towerPaint)
    canvas.drawRoundRect(RectF(206f, 240f, 250f, 255f), 4f, 4f, towerPaint)

    // Leaning Torre della Garisenda (7.5 deg)
    canvas.save()
    canvas.translate(300f, 406f)
    canvas.rotate(7.5f)
    canvas.translate(-20f, -108f)
    val garisenda = Path().apply {
        moveTo(4f, 0f)
        lineTo(40f, 0f)
        lineTo(44f, 108f)
        lineTo(0f, 108f)
        close()
    }
    towerPaint.color = 0xD6FFFFFF.toInt()
    canvas.drawPath(garisenda, towerPaint)
    towerPaint.color = 0xEBFFFFFF.toInt()
    canvas.drawRoundRect(RectF(1f, -10f, 43f, 3f), 3f, 3f, towerPaint)
    canvas.restore()

    canvas.restore()
}

/**
 * Composite a clean MapLibre Android bitmap into an editorial, social-ready PNG card
 * matching Web (`src/frontend/utils/snapshot.ts`) and iOS (`ModalsView.swift`).
 */
fun renderEnhancedSnapshot(
    base: Bitmap,
    meta: SnapshotMeta,
    view: ViewType,
    maxEdge: Float = 1520f,
    alignMultiple: Int = 2,
): Bitmap {
    val srcW = base.width.coerceAtLeast(1)
    val srcH = base.height.coerceAtLeast(1)
    val srcRatio = srcW.toFloat() / srcH.toFloat()

    var cropX = 0
    var cropY = 0
    var cropW = srcW
    var cropH = srcH
    if (srcRatio > 1.82f) {
        cropW = (srcH * 1.778f).roundToInt().coerceAtMost(srcW)
        cropX = (srcW - cropW) / 2
    } else if (srcRatio < 0.72f) {
        cropH = (srcW / 0.78f).roundToInt().coerceAtMost(srcH)
        cropY = (srcH - cropH) / 2
    }

    val minLongEdge = min(1040f, maxEdge)
    val rawLong = max(cropW, cropH).toFloat()
    val scaleFactor = when {
        rawLong > maxEdge -> maxEdge / rawLong
        rawLong < minLongEdge -> minLongEdge / rawLong
        else -> 1f
    }

    val align = alignMultiple.coerceAtLeast(2)
    val rawOutW = max(640, (cropW * scaleFactor).roundToInt())
    val rawOutH = max(540, (cropH * scaleFactor).roundToInt())
    val outW = ((rawOutW + align / 2) / align) * align
    val outH = ((rawOutH + align / 2) / align) * align

    val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    // 1. Full-bleed crisp map base
    canvas.drawBitmap(
        base,
        Rect(cropX, cropY, cropX + cropW, cropY + cropH),
        Rect(0, 0, outW, outH),
        bmpPaint,
    )

    val unit = min(outW, outH).toFloat()
    val pad = max(24f, unit * 0.036f)
    val accent = accentForSnapshot(view)
    val boldType = Typeface.create("sans-serif", Typeface.BOLD)
    val mediumType = Typeface.create("sans-serif-medium", Typeface.NORMAL)

    // 2. Subtle top vignette
    val topH = outH * 0.20f
    val topScrim = Paint().apply {
        shader = LinearGradient(0f, 0f, 0f, topH, 0x6B080C14, 0x00080C14, Shader.TileMode.CLAMP)
    }
    canvas.drawRect(0f, 0f, outW.toFloat(), topH, topScrim)

    // 3. Multi-stop bottom editorial scrim
    val scrimTop = outH * 0.56f
    val botScrim = Paint().apply {
        shader = LinearGradient(
            0f, scrimTop, 0f, outH.toFloat(),
            intArrayOf(0x00080C14, 0x75080C14, 0xC7080C14.toInt(), 0xE6080C14.toInt()),
            floatArrayOf(0f, 0.42f, 0.76f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    canvas.drawRect(0f, scrimTop, outW.toFloat(), outH.toFloat(), botScrim)

    // 4. Top-left floating frosted brand pill
    val brandFontSize = (unit * 0.025f).coerceIn(18f, 25f)
    val chipFontSize = (unit * 0.019f).coerceIn(13.5f, 18.5f)
    val markSize = brandFontSize * 1.48f
    val pillH = markSize + max(14f, unit * 0.018f)
    val pillPadX = pillH * 0.24f
    val innerGap = brandFontSize * 0.52f

    val brandPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = boldType
        textSize = brandFontSize
        color = 0xFFF8FAFC.toInt()
    }
    val brandText = "Bologna Wi-Fi Map"
    val brandW = brandPaint.measureText(brandText)

    val chipPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = boldType
        textSize = chipFontSize
        color = 0xFFFFFFFF.toInt()
    }
    val chipPadX = chipFontSize * 0.72f
    val chipH = chipFontSize * 1.72f
    val chipW = chipPaint.measureText(meta.viewLabel) + chipPadX * 2f

    val pillW = min(
        outW - pad * 2f,
        pillPadX + markSize + innerGap + brandW + innerGap + chipW + pillPadX * 0.9f,
    )
    val pillRect = RectF(pad, pad, pad + pillW, pad + pillH)

    val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xCC0E121A.toInt()
        setShadowLayer(unit * 0.02f, 0f, unit * 0.006f, 0x58000000)
    }
    canvas.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, pillBgPaint)

    val pillStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = max(1f, unit * 0.0014f)
        color = 0x38FFFFFF
    }
    canvas.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, pillStrokePaint)

    val markX = pad + pillPadX
    val markY = pad + (pillH - markSize) / 2f
    drawBrandMark(canvas, markX, markY, markSize, accent)

    val brandX = markX + markSize + innerGap
    val brandFm = brandPaint.fontMetrics
    val brandBaseline = pad + pillH / 2f - (brandFm.ascent + brandFm.descent) / 2f
    canvas.drawText(brandText, brandX, brandBaseline, brandPaint)

    val chipX = brandX + brandW + innerGap
    val chipY = pad + (pillH - chipH) / 2f
    if (chipX + chipW <= pad + pillW - pillPadX * 0.5f) {
        val chipBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent.primary }
        canvas.drawRoundRect(RectF(chipX, chipY, chipX + chipW, chipY + chipH), chipH / 2f, chipH / 2f, chipBg)
        val chipFm = chipPaint.fontMetrics
        val chipBaseline = chipY + chipH / 2f - (chipFm.ascent + chipFm.descent) / 2f
        val chipTextW = chipPaint.measureText(meta.viewLabel)
        canvas.drawText(meta.viewLabel, chipX + (chipW - chipTextW) / 2f, chipBaseline, chipPaint)
    }

    // 5. Bottom editorial info bar
    val headlineSize = (unit * 0.041f).coerceIn(25f, 42f)
    val kpiSize = (unit * 0.025f).coerceIn(16f, 26f)
    val metaSize = (unit * 0.021f).coerceIn(14f, 21f)
    val wmSize = (unit * 0.0185f).coerceIn(13f, 18.5f)

    val wmPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = mediumType
        textSize = wmSize
        color = 0xB8FFFFFF.toInt()
        textAlign = Paint.Align.RIGHT
    }
    val wmWidth = wmPaint.measureText(meta.watermark)
    val isNarrow = outW < 820

    val weatherTemp = meta.weatherTemp
    val hasTemp = !weatherTemp.isNullOrEmpty()
    val hasAqi = meta.aqiValue >= 0
    val hasWeatherBadge = hasTemp || hasAqi
    val badgeFontSize = metaSize * 0.92f
    val badgePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = boldType
        textSize = badgeFontSize
        color = 0xFFFFFFFF.toInt()
    }
    val weatherBadgeH = badgeFontSize * 1.72f
    val weatherPadX = badgeFontSize * 0.68f
    val dotSize = badgeFontSize * 0.56f
    val badgeGap = badgeFontSize * 0.48f

    var weatherBadgeW = 0f
    if (hasWeatherBadge) {
        var innerW = 0f
        if (hasTemp && weatherTemp != null) innerW += badgePaint.measureText(weatherTemp)
        if (hasTemp && hasAqi) innerW += badgeGap * 1.3f
        if (hasAqi) innerW += dotSize + badgeGap * 0.6f + badgePaint.measureText("AQI ${meta.aqiValue}")
        weatherBadgeW = innerW + weatherPadX * 2f
    }

    var cursorY = outH - pad
    val metaRowHeight = max(metaSize * 1.35f, if (hasWeatherBadge) weatherBadgeH else 0f)
    val showMetaRow = meta.dateTimeLine.isNotEmpty() || hasWeatherBadge
    val rightReserved = if (isNarrow) 0f else (wmWidth + pad * 0.85f)
    val maxTextW = (outW - pad * 2f - rightReserved).coerceAtLeast(180f)

    if (isNarrow) {
        wmPaint.color = 0xA8FFFFFF.toInt()
        canvas.drawText(meta.watermark, outW - pad, cursorY, wmPaint)
        cursorY -= wmSize * 1.55f
    } else {
        canvas.drawText(meta.watermark, outW - pad, cursorY - 2f, wmPaint)
    }

    // Meta row (date/time + optional Weather/AQI badge)
    if (showMetaRow) {
        val rowCenterY = cursorY - metaRowHeight / 2f
        var xPtr = pad

        if (meta.dateTimeLine.isNotEmpty()) {
            val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = mediumType
                textSize = metaSize
                color = 0xD6F1F5F9.toInt()
            }
            val avail = max(120f, maxTextW - (if (hasWeatherBadge) weatherBadgeW + badgeGap * 1.4f else 0f))
            val dateStr = TextUtils.ellipsize(meta.dateTimeLine, metaPaint, avail, TextUtils.TruncateAt.END).toString()
            val fm = metaPaint.fontMetrics
            canvas.drawText(dateStr, xPtr, rowCenterY - (fm.ascent + fm.descent) / 2f, metaPaint)
            xPtr += metaPaint.measureText(dateStr) + badgeGap * 1.35f
        }

        if (hasWeatherBadge && xPtr + weatherBadgeW <= outW - pad) {
            val by = rowCenterY - weatherBadgeH / 2f
            val badgeRect = RectF(xPtr, by, xPtr + weatherBadgeW, by + weatherBadgeH)
            val bFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x24FFFFFF }
            val bStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(1f, unit * 0.0012f)
                color = 0x38FFFFFF
            }
            canvas.drawRoundRect(badgeRect, weatherBadgeH / 2f, weatherBadgeH / 2f, bFill)
            canvas.drawRoundRect(badgeRect, weatherBadgeH / 2f, weatherBadgeH / 2f, bStroke)

            var bx = xPtr + weatherPadX
            val bFm = badgePaint.fontMetrics
            val bBaseline = rowCenterY - (bFm.ascent + bFm.descent) / 2f

            if (hasTemp && weatherTemp != null) {
                badgePaint.color = 0xFFFFFFFF.toInt()
                canvas.drawText(weatherTemp, bx, bBaseline, badgePaint)
                bx += badgePaint.measureText(weatherTemp)
            }
            if (hasTemp && hasAqi) {
                bx += badgeGap * 0.65f
                val sepPaint = Paint().apply { color = 0x59FFFFFF }
                val sepW = max(1f, unit * 0.0015f)
                canvas.drawRect(bx, rowCenterY - badgeFontSize * 0.42f, bx + sepW, rowCenterY + badgeFontSize * 0.42f, sepPaint)
                bx += badgeGap * 0.65f
            }
            if (hasAqi) {
                val dotColor = if (meta.aqiColorHex != 0L) (0xFF000000L or meta.aqiColorHex).toInt() else 0xFF22C55E.toInt()
                val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = dotColor }
                canvas.drawCircle(bx + dotSize / 2f, rowCenterY, dotSize / 2f, dotPaint)
                bx += dotSize + badgeGap * 0.6f

                badgePaint.color = 0xFFF8FAFC.toInt()
                canvas.drawText("AQI ${meta.aqiValue}", bx, bBaseline, badgePaint)
            }
        }

        cursorY -= metaRowHeight + max(8f, unit * 0.01f)
    }

    // Optional KPI line
    val kpiText = meta.kpiLine
    if (!kpiText.isNullOrEmpty()) {
        val kpiPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = boldType
            textSize = kpiSize
            color = accent.soft
        }
        val kpiStr = TextUtils.ellipsize(kpiText, kpiPaint, maxTextW, TextUtils.TruncateAt.END).toString()
        canvas.drawText(kpiStr, pad, cursorY, kpiPaint)
        cursorY -= kpiSize * 1.32f
    }

    // Main editorial headline
    if (meta.headline.isNotEmpty()) {
        val headPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = boldType
            textSize = headlineSize
            color = 0xFFFFFFFF.toInt()
            setShadowLayer(10f, 0f, 2f, 0x60000000)
        }
        val headStr = TextUtils.ellipsize(meta.headline, headPaint, maxTextW, TextUtils.TruncateAt.END).toString()
        canvas.drawText(headStr, pad, cursorY, headPaint)
    }

    // 6. Subtle inset magazine hairline border
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = max(1f, unit * 0.0015f)
        color = 0x24FFFFFF
    }
    canvas.drawRect(0.5f, 0.5f, outW - 0.5f, outH - 0.5f, borderPaint)

    return out
}

private fun writeSnapshotToCacheUri(context: Context, bitmap: Bitmap): Uri? = runCatching {
    val dir = File(context.cacheDir, "shared_snapshots").apply { mkdirs() }
    val outFile = File(dir, "bologna_wifi_map.png")
    FileOutputStream(outFile).use { fos ->
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
        fos.flush()
    }
    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
}.getOrNull()

@Composable
fun ShareModal(
    state: BolognaUiState,
    meta: SnapshotMeta,
    snapshotBitmap: Bitmap?,
    isRendering: Boolean,
    showPlaceLabels: Boolean,
    onTogglePlaceLabels: (Boolean) -> Unit,
    onStartTimelapse: (TimelapseRangeMode, Int, Int) -> Unit,
    isDark: Boolean,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val s = state.strings
    val accent = BolognaColors.accentFor(state.view, isDark)
    val accentContainer = BolognaColors.containerFor(state.view, isDark)
    val onAccentContainer = BolognaColors.onContainerFor(state.view, isDark)
    var timelapseMode by remember { mutableStateOf(TimelapseRangeMode.FullDay) }
    var startHour by remember { mutableIntStateOf(8) }
    var endHour by remember { mutableIntStateOf(22) }
    val isAreasView = state.view == ViewType.Areas

    fun shareImage() {
        val bmp = snapshotBitmap ?: return
        val uri = writeSnapshotToCacheUri(context, bmp) ?: return
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, meta.shareTitle)
            putExtra(Intent.EXTRA_TEXT, meta.url)
            clipData = ClipData.newUri(context.contentResolver, meta.shareTitle, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(sendIntent, s.shareImageLabel))
        onDismiss()
    }

    fun shareLink() {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, meta.shareTitle)
            putExtra(Intent.EXTRA_TEXT, meta.url)
        }
        context.startActivity(Intent.createChooser(sendIntent, s.shareLinkLabel))
        onDismiss()
    }

    fun copyLink() {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(meta.shareTitle, meta.url))
        Toast.makeText(context, s.shareCopied, Toast.LENGTH_SHORT).show()
        onDismiss()
    }

    M3eSheetDialog(
        onDismiss = onDismiss,
        fixedSheetHeight = false,
        header = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = s.shareModalTitle,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = meta.shareTitle,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = s.close,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        },
        body = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(top = 2.dp, bottom = 18.dp),
            ) {
                // Enhanced map snapshot preview
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 190.dp, max = 330.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFF0C1018))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp)),
                ) {
                    if (snapshotBitmap != null) {
                        Image(
                            bitmap = snapshotBitmap.asImageBitmap(),
                            contentDescription = meta.shareTitle,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 330.dp)
                                .alpha(if (isRendering) 0.65f else 1f),
                        )
                        if (isRendering) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(10.dp)
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xC70E121A))
                                    .border(1.dp, Color(0x38FFFFFF), CircleShape),
                            ) {
                                CircularProgressIndicator(
                                    color = accent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(vertical = 44.dp),
                        ) {
                            CircularProgressIndicator(
                                color = accent,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(26.dp),
                            )
                            Text(
                                text = s.shareRendering,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xCCF1F5F9),
                            )
                        }
                    }
                }

                // Temporary place labels toggle for this snapshot
                val toggleShape = RoundedCornerShape(16.dp)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(toggleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, toggleShape)
                        .clickable { onTogglePlaceLabels(!showPlaceLabels) }
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Place,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = s.shareShowPlaceLabels,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Switch(
                        checked = showPlaceLabels,
                        onCheckedChange = onTogglePlaceLabels,
                    )
                }

                // Primary action: Share enhanced snapshot PNG
                Button(
                    onClick = ::shareImage,
                    enabled = snapshotBitmap != null && !isRendering,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Image,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = s.shareImageLabel,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }

                // Secondary actions: Share Link & Copy Link
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    FilledTonalButton(
                        onClick = ::shareLink,
                        shape = CircleShape,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = accentContainer,
                            contentColor = onAccentContainer,
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp),
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = s.shareLinkLabel,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    OutlinedButton(
                        onClick = ::copyLink,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = s.shareCopyLinkLabel,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // Timelapse video exporter card
                val tlCardShape = RoundedCornerShape(18.dp)
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(tlCardShape)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, tlCardShape)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Movie,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = s.shareTimelapseTitle,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        if (!isAreasView) {
                            val fromLabel = GeoMath.formatHourClockAmPm(
                                if (timelapseMode == TimelapseRangeMode.FullDay) 0 else startHour,
                                state.use24HourTime,
                            )
                            val toLabel = GeoMath.formatHourClockAmPm(
                                if (timelapseMode == TimelapseRangeMode.FullDay) 23 else endHour,
                                state.use24HourTime,
                            )
                            Text(
                                text = "$fromLabel - $toLabel",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = onAccentContainer,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(accentContainer)
                                    .padding(horizontal = 9.dp, vertical = 3.dp),
                            )
                        }
                    }

                    if (isAreasView) {
                        Text(
                            text = s.shareTimelapseAreasHint,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        // Full day | Interval segmented toggle
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                                .padding(3.dp),
                        ) {
                            listOf(
                                TimelapseRangeMode.FullDay to s.shareTimelapseFullDay,
                                TimelapseRangeMode.Interval to s.shareTimelapseInterval,
                            ).forEach { (m, lbl) ->
                                val active = m == timelapseMode
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(CircleShape)
                                        .background(if (active) accent else Color.Transparent)
                                        .clickable { timelapseMode = m }
                                        .padding(vertical = 7.dp),
                                ) {
                                    Text(
                                        text = lbl,
                                        fontSize = 12.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                                        color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        if (timelapseMode == TimelapseRangeMode.Interval) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                TimelapseHourStepper(
                                    label = s.shareTimelapseFrom,
                                    valueLabel = GeoMath.formatHourClockAmPm(startHour, state.use24HourTime),
                                    canDecrement = startHour > 0,
                                    canIncrement = startHour < 22,
                                    onDecrement = {
                                        startHour = (startHour - 1).coerceAtLeast(0)
                                    },
                                    onIncrement = {
                                        val next = (startHour + 1).coerceAtMost(22)
                                        startHour = next
                                        if (endHour <= next) endHour = (next + 1).coerceAtMost(23)
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                                TimelapseHourStepper(
                                    label = s.shareTimelapseTo,
                                    valueLabel = GeoMath.formatHourClockAmPm(endHour, state.use24HourTime),
                                    canDecrement = endHour > 1,
                                    canIncrement = endHour < 23,
                                    onDecrement = {
                                        val next = (endHour - 1).coerceAtLeast(1)
                                        endHour = next
                                        if (startHour >= next) startHour = (next - 1).coerceAtLeast(0)
                                    },
                                    onIncrement = {
                                        endHour = (endHour + 1).coerceAtMost(23)
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }

                        FilledTonalButton(
                            onClick = {
                                onStartTimelapse(
                                    timelapseMode,
                                    if (timelapseMode == TimelapseRangeMode.FullDay) 0 else startHour,
                                    if (timelapseMode == TimelapseRangeMode.FullDay) 23 else endHour,
                                )
                            },
                            enabled = !isRendering,
                            shape = CircleShape,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = accentContainer,
                                contentColor = onAccentContainer,
                            ),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = s.shareShareTimelapse,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                // Canonical URL readout pill
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                        .padding(horizontal = 13.dp, vertical = 9.dp),
                ) {
                    Text(
                        text = meta.url.removePrefix("https://").removePrefix("http://"),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
    )
}

@Composable
private fun TimelapseHourStepper(
    label: String,
    valueLabel: String,
    canDecrement: Boolean,
    canIncrement: Boolean,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(
            text = label.uppercase(),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.4.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(28.dp)
                    .alpha(if (canDecrement) 1f else 0.35f)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    .clickable(enabled = canDecrement, onClick = onDecrement),
            ) {
                Icon(Icons.Rounded.Remove, contentDescription = "-1h", modifier = Modifier.size(16.dp))
            }
            Text(
                text = valueLabel,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(28.dp)
                    .alpha(if (canIncrement) 1f else 0.35f)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    .clickable(enabled = canIncrement, onClick = onIncrement),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "+1h", modifier = Modifier.size(16.dp))
            }
        }
    }
}
