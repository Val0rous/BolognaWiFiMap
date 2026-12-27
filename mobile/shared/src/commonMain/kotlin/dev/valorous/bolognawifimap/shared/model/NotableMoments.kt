package dev.valorous.bolognawifimap.shared.model

import kotlin.math.roundToInt

enum class MomentCategory {
    Trophy,
    Rain,
    Sun,
    Film,
    Festive,
    Lockdown,
}

data class NotableMoment(
    val id: String,
    val date: String,
    val hour: Int,
    val view: ViewType,
    val category: MomentCategory,
    val titleEn: String,
    val titleIt: String,
    val descEn: String,
    val descIt: String,
) {
    fun title(locale: AppLocale): String = if (locale == AppLocale.It) titleIt else titleEn
    fun summary(locale: AppLocale): String = if (locale == AppLocale.It) descIt else descEn
}

/**
 * Data-verified iconic Bologna moments spanning the 2021-2026 archive.
 * Exact parity with `src/frontend/utils/notableMoments.ts`.
 */
object NotableMoments {
    val all: List<NotableMoment> = listOf(
        NotableMoment(
            id = "immacolata-2026",
            date = "2026-12-05",
            hour = 17,
            view = ViewType.Movements,
            category = MomentCategory.Festive,
            titleEn = "Immacolata Weekend Rush",
            titleIt = "Corsa pre-Immacolata",
            descEn = "Crisp winter Saturday as holiday crowds surge across Bologna's porticoes.",
            descIt = "Sabato d'inverno con flussi da record sotto i portici in festa.",
        ),
        NotableMoment(
            id = "ferragosto-2026",
            date = "2026-08-15",
            hour = 15,
            view = ViewType.Crowding,
            category = MomentCategory.Sun,
            titleEn = "Ferragosto Heatwave Quiet",
            titleIt = "Ferragosto silenzioso",
            descEn = "A 34 °C mid-August afternoon when the historic center nearly empties out.",
            descIt = "Pomeriggio d'agosto a 34 °C con il centro storico quasi deserto.",
        ),
        NotableMoment(
            id = "san-petronio-2025",
            date = "2025-10-04",
            hour = 16,
            view = ViewType.Attendance,
            category = MomentCategory.Festive,
            titleEn = "San Petronio Patron Day",
            titleIt = "Festa di San Petronio",
            descEn = "Sunny autumn holiday dedicated to Bologna's patron saint.",
            descIt = "Pomeriggio di sole in centro per il santo patrono di Bologna.",
        ),
        NotableMoment(
            id = "cinema-ritrovato-2025",
            date = "2025-06-21",
            hour = 21,
            view = ViewType.Crowding,
            category = MomentCategory.Film,
            titleEn = "Cinema Ritrovato Solstice",
            titleIt = "Cinema Ritrovato al solstizio",
            descEn = "Warm 23 °C open-air screening night filling Piazza Maggiore.",
            descIt = "Serata estiva a 23 °C con il cinema all'aperto in Piazza Maggiore.",
        ),
        NotableMoment(
            id = "coppa-italia-parade-2025",
            date = "2025-05-25",
            hour = 17,
            view = ViewType.Attendance,
            category = MomentCategory.Trophy,
            titleEn = "Coppa Italia Trophy Parade",
            titleIt = "Parata della Coppa Italia",
            descEn = "Rossoblù supporters line the center for the open-top bus celebration.",
            descIt = "I tifosi rossoblù invadono il centro per la sfilata del trofeo.",
        ),
        NotableMoment(
            id = "coppa-italia-win-2025",
            date = "2025-05-14",
            hour = 22,
            view = ViewType.Crowding,
            category = MomentCategory.Trophy,
            titleEn = "Coppa Italia Victory Night",
            titleIt = "Notte della Coppa Italia",
            descEn = "Late-night crowd surge as Bologna celebrates its first trophy in 51 years.",
            descIt = "Esplosione di presenze a tarda sera per il primo trofeo dopo 51 anni.",
        ),
        NotableMoment(
            id = "christmas-rush-2024",
            date = "2024-12-21",
            hour = 18,
            view = ViewType.Movements,
            category = MomentCategory.Festive,
            titleEn = "Pre-Christmas Saturday Peak",
            titleIt = "Picco natalizio in centro",
            descEn = "One of the busiest mobility evenings on record during holiday shopping.",
            descIt = "Una delle sere con più spostamenti di sempre per lo shopping.",
        ),
        NotableMoment(
            id = "bologna-flood-2024",
            date = "2024-10-19",
            hour = 12,
            view = ViewType.Crowding,
            category = MomentCategory.Rain,
            titleEn = "October 2024 Cloudburst",
            titleIt = "Alluvione di ottobre 2024",
            descEn = "Nearly 60 mm of torrential rain empties the streets by dusk.",
            descIt = "Quasi 60 mm di pioggia intensa svuotano le strade fino a sera.",
        ),
        NotableMoment(
            id = "champions-parade-2024",
            date = "2024-05-22",
            hour = 19,
            view = ViewType.Crowding,
            category = MomentCategory.Trophy,
            titleEn = "Champions League Parade",
            titleIt = "Festa Champions League",
            descEn = "All-time crowding record as Bologna celebrates its return to Europe.",
            descIt = "Record assoluto di affollamento per lo storico ritorno in Europa.",
        ),
        NotableMoment(
            id = "emilia-flood-2023",
            date = "2023-05-16",
            hour = 16,
            view = ViewType.Movements,
            category = MomentCategory.Rain,
            titleEn = "Emilia-Romagna Flood Alert",
            titleIt = "Allerta alluvione 2023",
            descEn = "Red weather alert and 58 mm of rain cut city movement by over 70%.",
            descIt = "Allerta rossa e 58 mm di pioggia riducono gli spostamenti di oltre il 70%.",
        ),
        NotableMoment(
            id = "red-zone-2021",
            date = "2021-03-15",
            hour = 16,
            view = ViewType.Crowding,
            category = MomentCategory.Lockdown,
            titleEn = "Spring 2021 Red Zone",
            titleIt = "Zona rossa primavera 2021",
            descEn = "Pandemic-era stillness across Bologna's usually lively historic center.",
            descIt = "Il silenzio delle restrizioni nel centro storico di Bologna.",
        ),
    )

    fun isAvailable(moment: NotableMoment, metadata: DateRangeMetadata?): Boolean {
        val bounds = when (moment.view) {
            ViewType.Movements, ViewType.Medians -> metadata?.movements
            else -> metadata?.crowdingAttendance
        }
        val minD = bounds?.minDate ?: return false
        val maxD = bounds.maxDate
        if (moment.date < minD) return false
        if (maxD != null && moment.date > maxD) return false
        return true
    }
}

enum class TimelapseRangeMode {
    FullDay,
    Interval,
}

data class TimelapseFrameSpec(
    val hour: Int,
    val minute: Int,
    val repeatFrames: Int,
)

data class TimelapsePlan(
    val fps: Int,
    val startHour: Int,
    val endHour: Int,
    val steps: List<TimelapseFrameSpec>,
) {
    val totalEncodedFrames: Int get() = steps.sumOf { it.repeatFrames }

    companion object {
        const val STANDARD_FPS = 24

        /**
         * Build a deterministic 24 fps frame schedule shared by Android (MediaCodec/MediaMuxer)
         * and iOS (AVAssetWriter).
         * - Raw hourly mode captures only discrete integer hours (`startHour:00..endHour:00`) and
         *   holds each frame cleanly for legible hourly transitions.
         * - Interpolated mode captures smooth intermediate minutes (`startHour:00..endHour:00`).
         */
        fun build(
            mode: TimelapseRangeMode,
            customStartHour: Int,
            customEndHour: Int,
            interpolated: Boolean,
        ): TimelapsePlan {
            val rawStart = if (mode == TimelapseRangeMode.FullDay) 0 else customStartHour.coerceIn(0, 22)
            val rawEnd = if (mode == TimelapseRangeMode.FullDay) 23 else customEndHour.coerceIn(rawStart + 1, 23)
            val spanHours = (rawEnd - rawStart).coerceAtLeast(1)

            val steps = ArrayList<TimelapseFrameSpec>()
            if (!interpolated) {
                val count = spanHours + 1
                val perHour = (STANDARD_FPS * 8 / count).coerceIn(8, 18)
                for (h in rawStart..rawEnd) {
                    val hold = if (h == rawEnd) perHour + 8 else perHour
                    steps.add(TimelapseFrameSpec(hour = h, minute = 0, repeatFrames = hold))
                }
            } else {
                val intervals = (spanHours * 4).coerceIn(36, 92)
                val repeat = if (intervals <= 56) 3 else 2
                val startMin = rawStart * 60
                val totalMin = spanHours * 60
                for (i in 0..intervals) {
                    val mTotal = startMin + ((i.toDouble() / intervals.toDouble()) * totalMin).roundToInt()
                    val h = (mTotal / 60).coerceIn(0, 23)
                    val m = if (i == intervals) 0 else (mTotal % 60).coerceIn(0, 59)
                    val extra = when (i) {
                        0 -> 10
                        intervals -> 16
                        else -> 0
                    }
                    steps.add(TimelapseFrameSpec(hour = h, minute = m, repeatFrames = repeat + extra))
                }
            }
            return TimelapsePlan(
                fps = STANDARD_FPS,
                startHour = rawStart,
                endHour = rawEnd,
                steps = steps,
            )
        }
    }
}
