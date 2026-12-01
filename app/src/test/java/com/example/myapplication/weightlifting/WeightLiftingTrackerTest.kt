package com.example.myapplication.weightlifting

import org.junit.Assert.assertEquals
import org.junit.Test

class WeightLiftingTrackerTest {

    @Test
    fun exerciseDayEntry_totalSets_calculationIsCorrect() {
        val entry = ExerciseDayEntry(
            date = "2026-03-30",
            pushups = 25,
            situps = 30,
            squats = 40,
            curls = 15
        )

        assertEquals(110, entry.totalSets)
    }

    @Test
    fun exerciseDayEntry_defaultValuesZero() {
        val entry = ExerciseDayEntry(date = "2026-03-30")

        assertEquals(0, entry.pushups)
        assertEquals(0, entry.situps)
        assertEquals(0, entry.squats)
        assertEquals(0, entry.curls)
        assertEquals(0, entry.totalSets)
    }

    @Test
    fun exerciseDayEntry_totalSets_withSingleExercise() {
        val entry = ExerciseDayEntry(date = "2026-03-30", squats = 50)

        assertEquals(0, entry.pushups)
        assertEquals(0, entry.situps)
        assertEquals(50, entry.squats)
        assertEquals(0, entry.curls)
        assertEquals(50, entry.totalSets)
    }

    @Test
    fun exerciseDayEntry_copy_modifiesSpecificCounts() {
        val entry = ExerciseDayEntry(date = "2026-03-30", pushups = 10, situps = 20)
        val updated = entry.copy(pushups = 15)

        assertEquals("2026-03-30", updated.date)
        assertEquals(15, updated.pushups)
        assertEquals(20, updated.situps)
        assertEquals(35, updated.totalSets)
    }

    @Test
    fun exportLatestDaysCsv_formatsEntriesAsCsvLines() {
        val entries = listOf(
            ExerciseDayEntry("2026-03-30", pushups = 25, situps = 30, squats = 40, curls = 15),
            ExerciseDayEntry("2026-03-29", pushups = 10, situps = 0, squats = 20, curls = 5)
        )

        val csv = exportLatestDaysCsv(entries)
        val expected = "2026-03-30,25,30,40,15\n2026-03-29,10,0,20,5"

        assertEquals(expected, csv)
    }

    @Test
    fun exportLatestDaysCsv_limitsTo10LatestActiveDaysAndIgnoresInactive() {
        // Create 15 entries (12 with activities, 3 inactive)
        val entries = (1..15).map { day ->
            val dayStr = String.format("2026-03-%02d", day)
            if (day % 5 == 0) {
                ExerciseDayEntry(dayStr, 0, 0, 0, 0) // inactive
            } else {
                ExerciseDayEntry(dayStr, pushups = day, situps = day, squats = day, curls = day)
            }
        }

        val csv = exportLatestDaysCsv(entries, maxDays = 10)
        val lines = csv.lines()

        assertEquals(10, lines.size)
        // Latest active day should be day 14 (since day 15 is inactive)
        assertEquals("2026-03-14,14,14,14,14", lines[0])
        // 10th latest active day should be day 3
        assertEquals("2026-03-03,3,3,3,3", lines[9])
    }

    @Test
    fun exportLatestDaysCsv_sortsUnsortedEntriesByDateDescending() {
        val entries = listOf(
            ExerciseDayEntry("2026-03-25", pushups = 10),
            ExerciseDayEntry("2026-03-30", pushups = 20),
            ExerciseDayEntry("2026-03-28", pushups = 15)
        )

        val csv = exportLatestDaysCsv(entries)
        val lines = csv.lines()

        assertEquals(3, lines.size)
        assertEquals("2026-03-30,20,0,0,0", lines[0])
        assertEquals("2026-03-28,15,0,0,0", lines[1])
        assertEquals("2026-03-25,10,0,0,0", lines[2])
    }

    @Test
    fun exportLatestDaysCsv_respectsCustomMaxDays() {
        val entries = listOf(
            ExerciseDayEntry("2026-03-30", pushups = 10),
            ExerciseDayEntry("2026-03-29", pushups = 10),
            ExerciseDayEntry("2026-03-28", pushups = 10),
            ExerciseDayEntry("2026-03-27", pushups = 10)
        )

        val csv = exportLatestDaysCsv(entries, maxDays = 2)
        val lines = csv.lines()

        assertEquals(2, lines.size)
        assertEquals("2026-03-30,10,0,0,0", lines[0])
        assertEquals("2026-03-29,10,0,0,0", lines[1])
    }

    @Test
    fun exportLatestDaysCsv_includesEntriesWithAnySingleExerciseCountGreaterThanZero() {
        val entries = listOf(
            ExerciseDayEntry("2026-03-30", curls = 5),
            ExerciseDayEntry("2026-03-29", pushups = 0, situps = 0, squats = 0, curls = 0)
        )

        val csv = exportLatestDaysCsv(entries)
        val lines = csv.lines()

        assertEquals(1, lines.size)
        assertEquals("2026-03-30,0,0,0,5", lines[0])
    }

    @Test
    fun exportLatestDaysCsv_emptyList_returnsFallbackMessage() {
        val csv = exportLatestDaysCsv(emptyList())
        assertEquals("No exercise entries to export.", csv)
    }

    @Test
    fun exportLatestDaysCsv_allZeroEntries_returnsFallbackMessage() {
        val entries = listOf(
            ExerciseDayEntry("2026-03-30", 0, 0, 0, 0),
            ExerciseDayEntry("2026-03-29", 0, 0, 0, 0)
        )

        val csv = exportLatestDaysCsv(entries)
        assertEquals("No exercise entries to export.", csv)
    }
}
