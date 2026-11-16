package com.arovia.app.health

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

enum class HType(val label: String) {
    STEPS("Steps"), HEART("Heart rate"), RESTING_HR("Resting heart rate"), HRV("Heart rate variability"),
    SLEEP("Sleep"), SPO2("Oxygen saturation"), CALORIES("Active calories"), DISTANCE("Distance"),
    WEIGHT("Weight"), HEIGHT("Height"), HYDRATION("Hydration"), EXERCISE("Workouts"), BODY_FAT("Body fat"),
    TEMP("Body temperature"), BP("Blood pressure"), GLUCOSE("Blood glucose"), RESP("Respiratory rate"), VO2("VO₂ max"),
}

enum class HcStatus { AVAILABLE, NEEDS_INSTALL_OR_UPDATE, UNSUPPORTED }

enum class SleepStage { AWAKE, REM, LIGHT, DEEP }

data class TimedValue(val time: LocalDateTime, val value: Double, val source: String = "")
data class DayValue(val date: LocalDate, val value: Double?)
data class HrDay(val date: LocalDate, val min: Int?, val avg: Int?, val max: Int?, val resting: Int?)
data class SleepSeg(val startMin: Int, val durMin: Int, val stage: SleepStage)

data class SleepNight(
    val date: LocalDate,            // wake-up date
    val start: LocalDateTime,
    val end: LocalDateTime,
    val asleepMin: Int,
    val deepMin: Int,
    val lightMin: Int,
    val remMin: Int,
    val awakeMin: Int,
    val segs: List<SleepSeg>,
    val hasStages: Boolean,
    val source: String,
)

data class Workout(val type: String, val start: LocalDateTime, val minutes: Int, val source: String)

data class ExtraMetric(
    val key: String, val label: String, val value: String, val unit: String,
    val time: LocalDateTime, val source: String,
)

data class HealthBundle(
    val from: LocalDate,
    val to: LocalDate,
    val isSample: Boolean,
    val granted: Set<HType>,
    val steps: List<DayValue> = emptyList(),
    val distanceKm: List<DayValue> = emptyList(),
    val activeKcal: List<DayValue> = emptyList(),
    val activeMin: List<DayValue> = emptyList(),
    val hydrationMl: List<DayValue> = emptyList(),
    val hrHourly: List<TimedValue> = emptyList(),
    val hrDaily: List<HrDay> = emptyList(),
    val hrLatest: TimedValue? = null,
    val sleep: List<SleepNight> = emptyList(),
    val spo2: List<TimedValue> = emptyList(),
    val weight: List<TimedValue> = emptyList(),
    val heightCm: Double? = null,
    val bodyFat: TimedValue? = null,
    val bodyTemp: TimedValue? = null,
    val workouts: List<Workout> = emptyList(),
    val extras: List<ExtraMetric> = emptyList(),
    val sources: Set<String> = emptySet(),
    val loadedAt: Instant = Instant.now(),
) {
    fun stepsOn(d: LocalDate): Double? = steps.firstOrNull { it.date == d }?.value
    fun kcalOn(d: LocalDate): Double? = activeKcal.firstOrNull { it.date == d }?.value
    fun sleepFor(d: LocalDate): SleepNight? = sleep.filter { it.date == d }.maxByOrNull { it.asleepMin }

    /** Newest timestamp of any reading — used to tell the user when their watch last synced data. */
    fun newestReading(): LocalDateTime? = listOfNotNull(
        hrLatest?.time, spo2.maxByOrNull { it.time }?.time, sleep.maxByOrNull { it.end }?.end,
        weight.maxByOrNull { it.time }?.time, workouts.maxByOrNull { it.start }?.start,
    ).maxOrNull()

    val hasAnyData: Boolean
        get() = steps.any { it.value != null } || hrHourly.isNotEmpty() || sleep.isNotEmpty() || spo2.isNotEmpty() ||
            weight.isNotEmpty() || workouts.isNotEmpty() || extras.isNotEmpty() || activeKcal.any { it.value != null } || hrLatest != null
}

object SourceNames {
    private val known = mapOf(
        "com.google.android.apps.fitness" to "Google Fit",
        "com.fitbit.FitbitMobile" to "Fitbit",
        "com.samsung.android.shealth" to "Samsung Health",
        "com.sec.android.app.shealth" to "Samsung Health",
        "com.garmin.android.apps.connectmobile" to "Garmin Connect",
        "com.mi.health" to "Mi Fitness",
        "com.xiaomi.wearable" to "Mi Fitness",
        "com.huami.watch.hmwatchmanager" to "Zepp",
        "com.google.android.apps.healthdata" to "Health Connect",
        "com.google.android.wearable.app" to "Wear OS",
        "com.ouraring.oura" to "Oura",
        "com.withings.wiscale2" to "Withings",
        "com.polar.polarflow" to "Polar Flow",
        "com.noisefit" to "NoiseFit",
        "nodomain.freeyourgadget.gadgetbridge" to "Gadgetbridge",
        "com.arovia.app" to "Arovia (manual)",
    )

    fun pretty(pkg: String): String = known[pkg] ?: pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
}
