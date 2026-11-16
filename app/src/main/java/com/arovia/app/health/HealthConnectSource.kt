package com.arovia.app.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.aggregate.AggregateMetric
import androidx.health.connect.client.aggregate.AggregationResult
import androidx.health.connect.client.aggregate.AggregationResultGroupedByPeriod
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.BloodGlucoseRecord
import androidx.health.connect.client.records.BloodPressureRecord
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.BodyTemperatureRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.records.HeightRecord
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.RespiratoryRateRecord
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.Vo2MaxRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.AggregateGroupByDurationRequest
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import kotlinx.coroutines.CancellationException
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Period
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.reflect.KClass
import kotlin.math.roundToInt

/**
 * Reads real data from Health Connect (read-only). Every read is wrapped so that a missing
 * permission or an unsupported metric simply yields "no data" instead of crashing.
 * Arovia never writes to Health Connect and never invents readings.
 */
class HealthConnectSource(private val ctx: Context) {

    companion object {
        const val PROVIDER_PACKAGE = "com.google.android.apps.healthdata"

        val RECORD_TYPES: Map<HType, KClass<out Record>> = linkedMapOf(
            HType.STEPS to StepsRecord::class,
            HType.HEART to HeartRateRecord::class,
            HType.RESTING_HR to RestingHeartRateRecord::class,
            HType.HRV to HeartRateVariabilityRmssdRecord::class,
            HType.SLEEP to SleepSessionRecord::class,
            HType.SPO2 to OxygenSaturationRecord::class,
            HType.CALORIES to ActiveCaloriesBurnedRecord::class,
            HType.DISTANCE to DistanceRecord::class,
            HType.WEIGHT to WeightRecord::class,
            HType.HEIGHT to HeightRecord::class,
            HType.HYDRATION to HydrationRecord::class,
            HType.EXERCISE to ExerciseSessionRecord::class,
            HType.BODY_FAT to BodyFatRecord::class,
            HType.TEMP to BodyTemperatureRecord::class,
            HType.BP to BloodPressureRecord::class,
            HType.GLUCOSE to BloodGlucoseRecord::class,
            HType.RESP to RespiratoryRateRecord::class,
            HType.VO2 to Vo2MaxRecord::class,
        )

        val ALL_PERMISSIONS: Set<String> = RECORD_TYPES.values.map { HealthPermission.getReadPermission(it) }.toSet()
    }

    private val zone: ZoneId get() = ZoneId.systemDefault()
    private val client: HealthConnectClient by lazy { HealthConnectClient.getOrCreate(ctx) }

    fun status(): HcStatus = when (HealthConnectClient.getSdkStatus(ctx)) {
        HealthConnectClient.SDK_AVAILABLE -> HcStatus.AVAILABLE
        HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HcStatus.NEEDS_INSTALL_OR_UPDATE
        else -> HcStatus.UNSUPPORTED
    }

    suspend fun granted(): Set<HType> {
        val g = safe(emptySet<String>()) { client.permissionController.getGrantedPermissions() }
        return RECORD_TYPES.filter { (_, cls) -> HealthPermission.getReadPermission(cls) in g }.keys
    }

    private suspend fun <T> safe(default: T, block: suspend () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        default
    }

    private fun local(i: Instant): LocalDateTime = LocalDateTime.ofInstant(i, zone)
    private fun src(r: Record): String = SourceNames.pretty(r.metadata.dataOrigin.packageName)

    private suspend fun <T : Record> readAll(type: KClass<T>, from: Instant, to: Instant, asc: Boolean = true, page: Int = 2000): List<T> =
        safe(emptyList()) {
            client.readRecords(
                ReadRecordsRequest(type, TimeRangeFilter.between(from, to), ascendingOrder = asc, pageSize = page)
            ).records
        }

    private suspend fun <T : Record> latest(type: KClass<T>, days: Long = 120): T? {
        val now = Instant.now()
        return readAll(type, now.minus(days, ChronoUnit.DAYS), now.plusSeconds(3600), asc = false, page = 1).firstOrNull()
    }

    suspend fun load(from: LocalDate, to: LocalDate): HealthBundle {
        val g = granted()
        val days = generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.toList()
        val startI = from.atStartOfDay(zone).toInstant()
        val endI = to.plusDays(1).atStartOfDay(zone).toInstant()
        val sources = LinkedHashSet<String>()

        // ---- daily aggregates (steps, calories, distance, hydration, workout minutes)
        val metrics = LinkedHashSet<AggregateMetric<Any>>()
        if (HType.STEPS in g) metrics.add(StepsRecord.COUNT_TOTAL)
        if (HType.CALORIES in g) metrics.add(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)
        if (HType.DISTANCE in g) metrics.add(DistanceRecord.DISTANCE_TOTAL)
        if (HType.HYDRATION in g) metrics.add(HydrationRecord.VOLUME_TOTAL)
        if (HType.EXERCISE in g) metrics.add(ExerciseSessionRecord.EXERCISE_DURATION_TOTAL)
        val grouped: List<AggregationResultGroupedByPeriod> = if (metrics.isEmpty()) emptyList() else safe(emptyList()) {
            client.aggregateGroupByPeriod(
                AggregateGroupByPeriodRequest(
                    metrics = metrics,
                    timeRangeFilter = TimeRangeFilter.between(from.atStartOfDay(), to.plusDays(1).atStartOfDay()),
                    timeRangeSlicer = Period.ofDays(1),
                )
            )
        }
        val byDay = grouped.associateBy { it.startTime.toLocalDate() }
        fun series(enabled: Boolean, f: (AggregationResult) -> Double?): List<DayValue> =
            if (!enabled) emptyList() else days.map { d -> DayValue(d, byDay[d]?.result?.let(f)) }
        val steps = series(HType.STEPS in g) { it[StepsRecord.COUNT_TOTAL]?.toDouble() }
        val kcal = series(HType.CALORIES in g) { it[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories }
        val dist = series(HType.DISTANCE in g) { it[DistanceRecord.DISTANCE_TOTAL]?.inMeters?.div(1000.0) }
        val hyd = series(HType.HYDRATION in g) { it[HydrationRecord.VOLUME_TOTAL]?.inMilliliters }
        val actMin = series(HType.EXERCISE in g) { it[ExerciseSessionRecord.EXERCISE_DURATION_TOTAL]?.toMinutes()?.toDouble() }
        grouped.forEach { gr -> gr.result.dataOrigins.forEach { sources += SourceNames.pretty(it.packageName) } }

        // ---- heart rate: hourly aggregates give us avg/min/max without paging thousands of samples
        var hrHourly = emptyList<TimedValue>()
        var hrDaily = emptyList<HrDay>()
        var hrLatest: TimedValue? = null
        val resting = HashMap<LocalDate, Int>()
        if (HType.HEART in g) {
            val groups = safe(emptyList()) {
                client.aggregateGroupByDuration(
                    AggregateGroupByDurationRequest(
                        metrics = setOf(HeartRateRecord.BPM_AVG, HeartRateRecord.BPM_MIN, HeartRateRecord.BPM_MAX),
                        timeRangeFilter = TimeRangeFilter.between(startI, endI),
                        timeRangeSlicer = Duration.ofHours(1),
                    )
                )
            }
            val hourly = ArrayList<TimedValue>()
            val perDay = HashMap<LocalDate, MutableList<Triple<Long, Long, Long>>>()
            for (gr in groups) {
                val avg = gr.result[HeartRateRecord.BPM_AVG] ?: continue
                val mn = gr.result[HeartRateRecord.BPM_MIN] ?: avg
                val mx = gr.result[HeartRateRecord.BPM_MAX] ?: avg
                val t = local(gr.startTime)
                hourly += TimedValue(t, avg.toDouble())
                perDay.getOrPut(t.toLocalDate()) { ArrayList() }.add(Triple(avg, mn, mx))
                gr.result.dataOrigins.forEach { sources += SourceNames.pretty(it.packageName) }
            }
            hrHourly = hourly
            if (HType.RESTING_HR in g) {
                readAll(RestingHeartRateRecord::class, startI, endI).forEach {
                    resting[local(it.time).toLocalDate()] = it.beatsPerMinute.toInt()
                    sources += src(it)
                }
            }
            hrDaily = days.map { d ->
                val l = perDay[d]
                HrDay(
                    d, l?.minOf { it.second }?.toInt(), l?.map { it.first }?.average()?.roundToInt(),
                    l?.maxOf { it.third }?.toInt(), resting[d],
                )
            }
            val rec = readAll(HeartRateRecord::class, Instant.now().minus(2, ChronoUnit.DAYS), Instant.now().plusSeconds(3600), asc = false, page = 1).firstOrNull()
            val s = rec?.samples?.maxByOrNull { it.time }
            if (rec != null && s != null) hrLatest = TimedValue(local(s.time), s.beatsPerMinute.toDouble(), src(rec))
        } else if (HType.RESTING_HR in g) {
            readAll(RestingHeartRateRecord::class, startI, endI).forEach { resting[local(it.time).toLocalDate()] = it.beatsPerMinute.toInt(); sources += src(it) }
            hrDaily = days.map { HrDay(it, null, null, null, resting[it]) }
        }

        // ---- sleep
        val sleep = if (HType.SLEEP in g) {
            readAll(SleepSessionRecord::class, startI.minus(18, ChronoUnit.HOURS), endI, page = 500)
                .map { toNight(it) }
                .filter { !it.date.isBefore(from) && !it.date.isAfter(to) }
                .also { l -> l.forEach { sources += it.source } }
        } else emptyList()

        // ---- SpO2 (dedupe identical readings from overlapping sources)
        val spo2 = if (HType.SPO2 in g) {
            readAll(OxygenSaturationRecord::class, startI, endI).map {
                TimedValue(local(it.time), it.percentage.value, src(it))
            }.distinctBy { it.time.truncatedTo(ChronoUnit.MINUTES) to it.value }.also { l -> l.forEach { sources += it.source } }
        } else emptyList()

        // ---- body metrics (120-day window so "latest" survives a short selected range)
        val now = Instant.now()
        val weight = if (HType.WEIGHT in g) {
            readAll(WeightRecord::class, now.minus(120, ChronoUnit.DAYS), now.plusSeconds(3600)).map {
                TimedValue(local(it.time), it.weight.inKilograms, src(it))
            }.distinctBy { it.time.truncatedTo(ChronoUnit.MINUTES) to it.value }
        } else emptyList()
        val height = if (HType.HEIGHT in g) latest(HeightRecord::class)?.height?.inMeters?.times(100.0) else null
        val bodyFat = if (HType.BODY_FAT in g) latest(BodyFatRecord::class)?.let { TimedValue(local(it.time), it.percentage.value, src(it)) } else null
        val bodyTemp = if (HType.TEMP in g) latest(BodyTemperatureRecord::class)?.let { TimedValue(local(it.time), it.temperature.inCelsius, src(it)) } else null

        // ---- workouts
        val workouts = if (HType.EXERCISE in g) {
            readAll(ExerciseSessionRecord::class, startI, endI, page = 500).map {
                val raw = ExerciseSessionRecord.EXERCISE_TYPE_INT_TO_STRING_MAP[it.exerciseType] ?: "workout"
                Workout(
                    raw.replace('_', ' ').replaceFirstChar { c -> c.uppercase() },
                    local(it.startTime), Duration.between(it.startTime, it.endTime).toMinutes().toInt(), src(it),
                )
            }.also { l -> l.forEach { sources += it.source } }
        } else emptyList()

        // ---- additional metrics: only included when the device actually provides them
        val extras = ArrayList<ExtraMetric>()
        if (HType.BP in g) latest(BloodPressureRecord::class)?.let {
            extras += ExtraMetric("bp", "Blood pressure", "${it.systolic.inMillimetersOfMercury.roundToInt()}/${it.diastolic.inMillimetersOfMercury.roundToInt()}", "mmHg", local(it.time), src(it))
        }
        if (HType.GLUCOSE in g) latest(BloodGlucoseRecord::class)?.let {
            extras += ExtraMetric("glucose", "Blood glucose", String.format("%.1f", it.level.inMillimolesPerLiter), "mmol/L", local(it.time), src(it))
        }
        if (HType.RESP in g) latest(RespiratoryRateRecord::class)?.let {
            extras += ExtraMetric("resp", "Respiratory rate", String.format("%.0f", it.rate), "breaths/min", local(it.time), src(it))
        }
        if (HType.VO2 in g) latest(Vo2MaxRecord::class)?.let {
            extras += ExtraMetric("vo2", "VO₂ max", String.format("%.1f", it.vo2MillilitersPerMinuteKilogram), "mL/kg/min", local(it.time), src(it))
        }
        if (HType.HRV in g) latest(HeartRateVariabilityRmssdRecord::class)?.let {
            extras += ExtraMetric("hrv", "Heart rate variability", String.format("%.0f", it.heartRateVariabilityMillis), "ms (RMSSD)", local(it.time), src(it))
        }

        return HealthBundle(
            from = from, to = to, isSample = false, granted = g,
            steps = steps, distanceKm = dist, activeKcal = kcal, activeMin = actMin, hydrationMl = hyd,
            hrHourly = hrHourly, hrDaily = hrDaily, hrLatest = hrLatest, sleep = sleep, spo2 = spo2,
            weight = weight, heightCm = height, bodyFat = bodyFat, bodyTemp = bodyTemp,
            workouts = workouts, extras = extras, sources = sources,
        )
    }

    private fun toNight(r: SleepSessionRecord): SleepNight {
        val totalMin = Duration.between(r.startTime, r.endTime).toMinutes().toInt()
        var deep = 0; var light = 0; var rem = 0; var awake = 0; var detailed = false
        val segs = ArrayList<SleepSeg>()
        for (st in r.stages) {
            val s = Duration.between(r.startTime, st.startTime).toMinutes().toInt()
            val d = Duration.between(st.startTime, st.endTime).toMinutes().toInt()
            val stage = when (st.stage) {
                SleepSessionRecord.STAGE_TYPE_AWAKE, SleepSessionRecord.STAGE_TYPE_OUT_OF_BED, SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED -> SleepStage.AWAKE
                SleepSessionRecord.STAGE_TYPE_DEEP -> SleepStage.DEEP
                SleepSessionRecord.STAGE_TYPE_REM -> SleepStage.REM
                else -> SleepStage.LIGHT
            }
            if (st.stage == SleepSessionRecord.STAGE_TYPE_DEEP || st.stage == SleepSessionRecord.STAGE_TYPE_REM || st.stage == SleepSessionRecord.STAGE_TYPE_LIGHT) detailed = true
            when (stage) {
                SleepStage.AWAKE -> awake += d
                SleepStage.DEEP -> deep += d
                SleepStage.REM -> rem += d
                SleepStage.LIGHT -> light += d
            }
            segs += SleepSeg(s, d, stage)
        }
        val asleep = if (r.stages.isEmpty()) totalMin else deep + light + rem
        return SleepNight(
            date = local(r.endTime).toLocalDate(), start = local(r.startTime), end = local(r.endTime),
            asleepMin = asleep, deepMin = deep, lightMin = light, remMin = rem, awakeMin = awake,
            segs = segs, hasStages = detailed, source = src(r),
        )
    }
}
