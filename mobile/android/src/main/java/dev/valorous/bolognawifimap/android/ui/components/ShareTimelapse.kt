package dev.valorous.bolognawifimap.android.ui.components

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.view.Surface
import android.widget.Toast
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface as ComposeSurface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import dev.valorous.bolognawifimap.shared.math.GeoMath
import dev.valorous.bolognawifimap.shared.model.TimelapsePlan
import dev.valorous.bolognawifimap.shared.model.TimelapseRangeMode
import dev.valorous.bolognawifimap.shared.model.ViewType
import dev.valorous.bolognawifimap.shared.state.BolognaMapStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import java.io.File
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume

/**
 * Lightweight main-thread bridge attached to `BolognaMapView` for deterministic
 * pure-map frame captures during MP4 timelapse export.
 */
class AndroidMapCaptureController {
    private var map: MapLibreMap? = null
    private var lastPoiVisible: Boolean? = null

    fun attach(mapLibreMap: MapLibreMap, initialPoiVisible: Boolean) {
        map = mapLibreMap
        lastPoiVisible = initialPoiVisible
    }

    fun detach() {
        map = null
    }

    suspend fun applyPoiOverride(visible: Boolean) = withContext(Dispatchers.Main) {
        val m = map ?: return@withContext
        val style = m.style ?: return@withContext
        if (lastPoiVisible != visible) {
            style.getLayer("pois")?.setProperties(
                PropertyFactory.visibility(if (visible) Property.VISIBLE else Property.NONE)
            )
            lastPoiVisible = visible
            delay(if (visible) 360L else 60L)
        }
    }

    suspend fun restorePoi(defaultVisible: Boolean) = withContext(Dispatchers.Main) {
        val m = map ?: return@withContext
        if (lastPoiVisible != defaultVisible) {
            m.style?.getLayer("pois")?.setProperties(
                PropertyFactory.visibility(if (defaultVisible) Property.VISIBLE else Property.NONE)
            )
            lastPoiVisible = defaultVisible
        }
    }

    fun pushGeoJsonNow(areasGeoJson: String, movementsGeoJson: String) {
        val style = map?.style ?: return
        style.getSourceAs<org.maplibre.android.style.sources.GeoJsonSource>(
            dev.valorous.bolognawifimap.shared.math.MapStyleBuilder.AREAS_SOURCE
        )?.setGeoJson(areasGeoJson)
        style.getSourceAs<org.maplibre.android.style.sources.GeoJsonSource>(
            dev.valorous.bolognawifimap.shared.math.MapStyleBuilder.MOVEMENTS_SOURCE
        )?.setGeoJson(movementsGeoJson)
    }

    suspend fun captureRawBitmap(): Bitmap? = withContext(Dispatchers.Main) {
        val m = map ?: return@withContext null
        suspendCancellableCoroutine { cont ->
            m.snapshot { bitmap ->
                if (cont.isActive) {
                    cont.resume(bitmap)
                } else {
                    bitmap.recycle()
                }
            }
        }
    }
}

/**
 * Hardware H.264 (`video/avc`) MP4 encoder using `COLOR_FormatSurface` so Android's GPU/SurfaceFlinger
 * performs exact RGB -> YUV conversion across all OEM chipsets with deterministic 24 fps timestamps.
 */
private class AndroidMp4Encoder(
    private val outFile: File,
    width: Int,
    height: Int,
    private val fps: Int,
) {
    private val frameDurationUs: Long = 1_000_000L / fps.coerceAtLeast(1)
    private val bufferInfo = MediaCodec.BufferInfo()
    private val codec: MediaCodec
    private val inputSurface: Surface
    private val muxer: MediaMuxer
    private var trackIndex = -1
    private var muxerStarted = false
    private var emittedFrames = 0L
    private var released = false

    init {
        if (outFile.exists()) outFile.delete()
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 4_000_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0)
            }
        }
        codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        inputSurface = codec.createInputSurface()
        codec.start()
        muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    }

    fun writeFrame(bitmap: Bitmap, repeatCount: Int) {
        val count = repeatCount.coerceAtLeast(1)
        for (i in 0 until count) {
            val canvas = inputSurface.lockCanvas(null)
            try {
                canvas.drawBitmap(bitmap, 0f, 0f, null)
            } finally {
                inputSurface.unlockCanvasAndPost(canvas)
            }
            drain(endOfStream = false)
        }
    }

    fun finish() {
        if (released) return
        try {
            codec.signalEndOfInputStream()
            drain(endOfStream = true)
        } finally {
            releaseAll(deletePartial = false)
        }
    }

    fun abort() {
        releaseAll(deletePartial = true)
    }

    private fun drain(endOfStream: Boolean) {
        var eosRetries = 0
        while (true) {
            val outIndex = codec.dequeueOutputBuffer(bufferInfo, if (endOfStream) 10_000L else 0L)
            when {
                outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) break
                    eosRetries++
                    if (eosRetries > 400) break
                }

                outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    if (!muxerStarted) {
                        trackIndex = muxer.addTrack(codec.outputFormat)
                        muxer.start()
                        muxerStarted = true
                    }
                }

                outIndex >= 0 -> {
                    val encodedData = codec.getOutputBuffer(outIndex)
                    val isConfig = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                    val isEos = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                    if (encodedData != null && !isConfig && bufferInfo.size > 0 && muxerStarted) {
                        encodedData.position(bufferInfo.offset)
                        encodedData.limit(bufferInfo.offset + bufferInfo.size)
                        bufferInfo.presentationTimeUs = emittedFrames * frameDurationUs
                        emittedFrames++
                        muxer.writeSampleData(trackIndex, encodedData, bufferInfo)
                    }
                    codec.releaseOutputBuffer(outIndex, false)
                    if (isEos) break
                }
            }
        }
    }

    private fun releaseAll(deletePartial: Boolean) {
        if (released) return
        released = true
        runCatching { codec.stop() }
        runCatching { codec.release() }
        runCatching { inputSurface.release() }
        if (muxerStarted) {
            runCatching { muxer.stop() }
        }
        runCatching { muxer.release() }
        if (deletePartial) {
            runCatching { outFile.delete() }
        }
    }
}

/**
 * Deterministically capture, composite, encode (H.264 `.mp4`), and share a clean Bologna Wi-Fi Map
 * timelapse clip for the active date and view.
 */
suspend fun exportAndroidTimelapse(
    context: Context,
    store: BolognaMapStore,
    captureController: AndroidMapCaptureController,
    mode: TimelapseRangeMode,
    startHour: Int,
    endHour: Int,
    showPlaceLabels: Boolean,
    onProgress: (progress: Float, clockLabel: String, finalizing: Boolean) -> Unit,
) {
    val initialState = store.state.value
    if (initialState.view == ViewType.Areas) return

    val savedHour = initialState.hour
    val savedMinute = initialState.minute
    val defaultPoiVisible = initialState.settings.showPlaceLabels
    val activeView = initialState.view
    val use24Hour = initialState.use24HourTime
    val strings = initialState.strings

    val plan = TimelapsePlan.build(
        mode = mode,
        customStartHour = startHour,
        customEndHour = endHour,
        interpolated = initialState.interpolated,
    )

    val dir = File(context.cacheDir, "shared_snapshots").apply { mkdirs() }
    val cleanView = activeView.name.lowercase()
    val cleanDate = initialState.date.replace(Regex("[^0-9-]"), "").ifEmpty { "bologna" }
    val outFile = File(dir, "bologna-wifi-map-timelapse-$cleanView-$cleanDate.mp4")

    var encoder: AndroidMp4Encoder? = null
    try {
        captureController.applyPoiOverride(showPlaceLabels)

        val totalSteps = plan.steps.size.coerceAtLeast(1)
        for ((index, step) in plan.steps.withIndex()) {
            coroutineContext.ensureActive()

            val frameMeta = withContext(Dispatchers.Main) {
                val m = store.setTimelapseFrame(step.hour, step.minute)
                val st = store.state.value
                captureController.pushGeoJsonNow(st.areasGeoJson, st.movementsGeoJson)
                m
            }
            val clockStr = GeoMath.formatTimeAmPm(
                step.hour,
                if (initialState.interpolated) step.minute else 0,
                use24Hour,
            )
            onProgress(index.toFloat() / totalSteps.toFloat(), clockStr, false)

            // Allow MapLibre GL to push the freshly built GeoJSON frame before snapshotting
            delay(55L)
            coroutineContext.ensureActive()

            val rawBmp = captureController.captureRawBitmap()
                ?: throw IllegalStateException("Map snapshot unavailable")

            withContext(Dispatchers.Default) {
                val composed = renderEnhancedSnapshot(
                    base = rawBmp,
                    meta = frameMeta,
                    view = activeView,
                    maxEdge = 1088f,
                    alignMultiple = 16,
                )
                rawBmp.recycle()
                try {
                    val enc = encoder ?: AndroidMp4Encoder(
                        outFile = outFile,
                        width = composed.width,
                        height = composed.height,
                        fps = plan.fps,
                    ).also { encoder = it }
                    enc.writeFrame(composed, step.repeatFrames)
                } finally {
                    composed.recycle()
                }
            }

            onProgress((index + 1).toFloat() / totalSteps.toFloat(), clockStr, false)
        }

        val lastClock = GeoMath.formatTimeAmPm(plan.endHour, 0, use24Hour)
        onProgress(1f, lastClock, true)

        withContext(Dispatchers.Default) {
            encoder?.finish()
            encoder = null
        }

        val shareMeta = withContext(Dispatchers.Main) { store.buildSnapshotMeta() }
        withContext(Dispatchers.Main) {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "video/mp4"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, shareMeta.shareTitle)
                putExtra(Intent.EXTRA_TEXT, shareMeta.url)
                clipData = ClipData.newUri(context.contentResolver, shareMeta.shareTitle, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(sendIntent, strings.shareShareTimelapse))
        }
    } catch (ce: CancellationException) {
        withContext(Dispatchers.Default) { encoder?.abort() }
        throw ce
    } catch (_: Throwable) {
        withContext(Dispatchers.Default) { encoder?.abort() }
        withContext(Dispatchers.Main) {
            Toast.makeText(context, strings.shareTimelapseFailed, Toast.LENGTH_SHORT).show()
        }
    } finally {
        withContext(Dispatchers.Main) {
            captureController.restorePoi(defaultPoiVisible)
            store.restoreAfterTimelapse(savedHour, savedMinute)
        }
    }
}

/**
 * Floating M3E recording progress pill displayed at the top of the screen while encoding MP4.
 */
@Composable
fun TimelapseRecordingHud(
    label: String,
    clockLabel: String,
    cancelLabel: String,
    progress: Float,
    accent: Color,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pulse = rememberInfiniteTransition(label = "tl-rec")
    val dotAlpha by pulse.animateFloat(
        initialValue = 1f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
        label = "tl-dot",
    )

    ComposeSurface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shadowElevation = 10.dp,
        modifier = modifier
            .widthIn(min = 268.dp, max = 380.dp)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(start = 14.dp, end = 10.dp, top = 9.dp, bottom = 9.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .alpha(dotAlpha)
                    .clip(CircleShape)
                    .background(Color(0xFFEF4444)),
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.weight(1f),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = label,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = clockLabel,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress.coerceIn(0f, 1f))
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(accent),
                    )
                }
            }
            Text(
                text = cancelLabel,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(999.dp))
                    .clickable(onClick = onCancel)
                    .padding(horizontal = 11.dp, vertical = 6.dp),
            )
        }
    }
}
