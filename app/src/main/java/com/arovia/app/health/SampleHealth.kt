package com.arovia.app.health

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * DEMO DATA ONLY. Deterministic, clearly labelled in the UI as "Sample data".
 * Used when the user turns on demo mode so they can explore charts without a smartwatch.
 */
object SampleHealth {
    const val SOURCE = "Sample data"

    fun load(from: LocalDate, to: LocalDate, weightKg: Float?, heightCm: Float?): HealthBundle {
        val days = generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.toList()
        val now = LocalDateTime.now()
        val today = LocalDate.now()

        val steps = ArrayList<DayValue>(); val kcal = ArrayList<DayValue>(); val dist = ArrayList<DayValue>()
        val actMin = ArrayList<DayValue>(); val hyd = ArrayList<DayValue>()
        val hrHourly = ArrayList<TimedValue>(); val hrDaily = ArrayList<HrDay>()
        val sleep = ArrayList<SleepNight>(); val spo2 = ArrayList<TimedValue>(); val workouts = ArrayList<Workout>()

        for (d in days) {
            if (d.isAfter(today)) { steps += DayValue(d, null); kcal += DayValue(d, null); dist += DayValue(d, null); actMin += DayValue(d, null); hyd += DayValue(d, null); hrDaily += HrDay(d, null, null, null, null); continue }
            val r = Random(d.toEpochDay())
            val frac = if (d == today) (now.hour * 60 + now.minute) / 1440.0 else 1.0
            val st = ((4500 + r.nextInt(7500)) * frac).roundToInt()
            steps += DayValue(d, st.toDouble())
            kcal += DayValue(d, (st * 0.045 + r.nextInt(60)).roundToInt().toDouble())
            dist += DayValue(d, st * 0.00075)
            val mins = (st / 180.0).roundToInt()
            actMin += DayValue(d, mins.toDouble())
            hyd += DayValue(d, null)

            // heart rate hourly
            val avgs = ArrayList<Int>()
            val lastHour = if (d == today) now.hour else 23
            for (h in 0..lastHour) {
                val circ = 66 + 10 * sin((h - 6) / 24.0 * 2 * Math.PI)
                val bump = if (h == 18 && r.nextInt(3) == 0) 28 else 0
                val v = (circ + bump + r.nextInt(-4, 5)).roundToInt()
                hrHourly += TimedValue(d.atTime(h, 0), v.toDouble(), SOURCE)
                avgs += v
            }
            hrDaily += HrDay(d, avgs.min() - 6, avgs.average().roundToInt(), avgs.max() + 14, 58 + r.nextInt(6))

            // sleep session ending this morning
            if (d != today || now.hour >= 8) {
                val dur = 340 + r.nextInt(150)
                val bed = d.minusDays(1).atTime(LocalTime.of(22, 20)).plusMinutes(r.nextInt(-30, 80).toLong())
                val segs = ArrayList<SleepSeg>()
                var t = 0
                var cycle = 0
                while (t < dur) {
                    val pattern = listOf(
                        SleepStage.LIGHT to 30, SleepStage.DEEP to (30 - cycle * 6).coerceAtLeast(8),
                        SleepStage.LIGHT to 20, SleepStage.REM to (8 + cycle * 7), SleepStage.AWAKE to if (r.nextInt(3) == 0) 4 else 0,
                    )
                    for ((stg, len) in pattern) { if (len <= 0 || t >= dur) continue; val l = minOf(len, dur - t); segs += SleepSeg(t, l, stg); t += l }
                    cycle++
                }
                val deep = segs.filter { it.stage == SleepStage.DEEP }.sumOf { it.durMin }
                val light = segs.filter { it.stage == SleepStage.LIGHT }.sumOf { it.durMin }
                val rem = segs.filter { it.stage == SleepStage.REM }.sumOf { it.durMin }
                val awake = segs.filter { it.stage == SleepStage.AWAKE }.sumOf { it.durMin }
                sleep += SleepNight(d, bed, bed.plusMinutes(dur.toLong()), deep + light + rem, deep, light, rem, awake, segs, true, SOURCE)
                spo2 += TimedValue(bed.plusMinutes(120), (95 + r.nextInt(4)).toDouble(), SOURCE)
            }
            if (d != today) spo2 += TimedValue(d.atTime(14, 10), (96 + r.nextInt(3)).toDouble(), SOURCE)
            if (r.nextInt(3) == 0 && d != today) workouts += Workout(listOf("Walking", "Running", "Cycling", "Yoga")[r.nextInt(4)], d.atTime(18, 15), 20 + r.nextInt(40), SOURCE)
        }

        val base = (weightKg ?: 70f).toDouble()
        val weight = (0..8).map { i ->
            val d = today.minusDays((i * 3).toLong())
            TimedValue(d.atTime(7, 30), base + Random(d.toEpochDay()).nextDouble(-0.6, 0.6) - i * 0.05, SOURCE)
        }.reversed()

        val extras = listOf(
            ExtraMetric("hrv", "Heart rate variability", "46", "ms (RMSSD)", now.minusHours(9), SOURCE),
            ExtraMetric("vo2", "VO₂ max", "38.5", "mL/kg/min", now.minusDays(2), SOURCE),
        )
        val latestHr = hrHourly.lastOrNull()
        return HealthBundle(
            from = from, to = to, isSample = true, granted = HType.values().toSet(),
            steps = steps, distanceKm = dist, activeKcal = kcal, activeMin = actMin, hydrationMl = hyd,
            hrHourly = hrHourly, hrDaily = hrDaily, hrLatest = latestHr,
            sleep = sleep, spo2 = spo2, weight = weight, heightCm = (heightCm ?: 170f).toDouble(),
            bodyFat = null, bodyTemp = null, workouts = workouts, extras = extras,
            sources = setOf(SOURCE), loadedAt = Instant.now(),
        )
    }
}
