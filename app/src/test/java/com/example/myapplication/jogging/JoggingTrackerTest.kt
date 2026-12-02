package com.example.myapplication.jogging

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class JoggingTrackerTest {

    @Before
    fun setUp() {
        JoggingTrackerManager.updateState { JoggingTrackerManager.JoggingState() }
    }

    @Test
    fun joggingSession_uniqueIdGeneration() {
        val session1 = JoggingSession(
            startTimeMs = 1000L,
            endTimeMs = 2000L,
            durationMs = 1000L,
            distanceMeters = 500f,
            finishReason = "Completed"
        )
        val session2 = JoggingSession(
            startTimeMs = 1000L,
            endTimeMs = 2000L,
            durationMs = 1000L,
            distanceMeters = 500f,
            finishReason = "Completed"
        )

        assertNotEquals(session1.id, session2.id)
    }

    @Test
    fun joggingSession_filterById() {
        val session1 = JoggingSession(
            id = "test-session-1",
            startTimeMs = 1000L,
            endTimeMs = 2000L,
            durationMs = 1000L,
            distanceMeters = 500f,
            finishReason = "Completed"
        )
        val session2 = JoggingSession(
            id = "test-session-2",
            startTimeMs = 3000L,
            endTimeMs = 5000L,
            durationMs = 2000L,
            distanceMeters = 1200f,
            finishReason = "Completed"
        )

        val list = listOf(session1, session2)
        val filtered = list.filterNot { it.id == "test-session-1" }

        assertEquals(1, filtered.size)
        assertEquals("test-session-2", filtered[0].id)
    }

    @Test
    fun joggingSession_copy_preservesAndModifiesFields() {
        val original = JoggingSession(
            id = "test-id-copy",
            startTimeMs = 1000L,
            endTimeMs = 2000L,
            durationMs = 1000L,
            distanceMeters = 500f,
            elevationGainMeters = 10f,
            finishReason = "Completed"
        )
        val copied = original.copy(distanceMeters = 1000f, finishReason = "User Stopped")

        assertEquals("test-id-copy", copied.id)
        assertEquals(1000L, copied.startTimeMs)
        assertEquals(2000L, copied.endTimeMs)
        assertEquals(1000L, copied.durationMs)
        assertEquals(1000f, copied.distanceMeters, 0.001f)
        assertEquals(10f, copied.elevationGainMeters, 0.001f)
        assertEquals("User Stopped", copied.finishReason)
    }

    @Test
    fun formatDuration_zeroMilliseconds_returnsZeroTime() {
        assertEquals("00:00:00", formatDuration(0L))
    }

    @Test
    fun formatDuration_subMinute_formatsSeconds() {
        assertEquals("00:00:45", formatDuration(45000L))
    }

    @Test
    fun formatDuration_multiMinute_formatsMinutesAndSeconds() {
        assertEquals("00:12:34", formatDuration(754000L))
    }

    @Test
    fun formatDuration_multiHour_formatsHoursMinutesSeconds() {
        assertEquals("02:15:30", formatDuration(8130000L))
    }

    @Test
    fun formatDistance_underOneKilometer_returnsMeters() {
        assertEquals("0 m", formatDistance(0f))
        assertEquals("500 m", formatDistance(500f))
        assertEquals("999 m", formatDistance(999f))
    }

    @Test
    fun formatDistance_exactOneKilometer_returnsKm() {
        assertEquals("1.00 km", formatDistance(1000f))
    }

    @Test
    fun formatDistance_overOneKilometer_returnsKmWithTwoDecimals() {
        assertEquals("5.43 km", formatDistance(5430f))
    }

    @Test
    fun formatPace_shortDistance_returnsDashPlaceholder() {
        assertEquals("--:-- /km", formatPace(20f, 10000L))
        assertEquals("--:-- /km", formatPace(0f, 10000L))
    }

    @Test
    fun formatPace_shortDuration_returnsDashPlaceholder() {
        assertEquals("--:-- /km", formatPace(100f, 4999L))
    }

    @Test
    fun formatPace_excessiveDuration_returnsDashPlaceholder() {
        // 50 meters in 3600000 ms = 1200 minutes/km > 99 minutes/km limit
        assertEquals("--:-- /km", formatPace(50f, 3600000L))
    }

    @Test
    fun formatPace_validRun_calculatesCorrectPace() {
        // 5000m (5km) in 25 min (1500000ms) = 5'00" /km
        assertEquals("5'00\" /km", formatPace(5000f, 1500000L))
        // 1000m (1km) in 5 min 30 sec (330000ms) = 5'30" /km
        assertEquals("5'30\" /km", formatPace(1000f, 330000L))
    }

    @Test
    fun formatSpeed_shortDuration_returnsZeroKmH() {
        assertEquals("0.0 km/h", formatSpeed(500f, 999L))
    }

    @Test
    fun formatSpeed_validRun_calculatesCorrectSpeed() {
        // 10000m in 1 hr (3600000ms) = 10.0 km/h
        assertEquals("10.0 km/h", formatSpeed(10000f, 3600000L))
        // 5000m in 15 min (900000ms) = 20.0 km/h
        assertEquals("20.0 km/h", formatSpeed(5000f, 900000L))
    }

    @Test
    fun formatElevation_roundsToNearestMeterWithPlusSign() {
        assertEquals("+0 m", formatElevation(0f))
        assertEquals("+16 m", formatElevation(15.6f))
        assertEquals("+10 m", formatElevation(10.2f))
    }

    @Test
    fun formatDate_correctFormat() {
        val timestamp = 1716208496000L
        val formatted = formatDate(timestamp)
        assertTrue(formatted.contains("2024"))
    }

    @Test
    fun formatEuropeanDate_correctFormat() {
        // Timestamp for 2024-05-20 12:34:56 UTC/local
        val timestamp = 1716208496000L
        val formatted = formatEuropeanDate(timestamp)
        // Format should match dd/MM/yyyy HH:mm:ss
        val regex = Regex("""\d{2}/\d{2}/\d{4} \d{2}:\d{2}:\d{2}""")
        assertTrue("Date should match European format dd/MM/yyyy HH:mm:ss", regex.matches(formatted))
    }

    @Test
    fun exportSessionToLine_containsAllFieldsAndEuropeanDate() {
        val session = JoggingSession(
            id = "export-session-123",
            startTimeMs = 1716208496000L,
            endTimeMs = 1716212096000L,
            durationMs = 3600000L, // 1 hour
            distanceMeters = 10000f, // 10 km
            elevationGainMeters = 150f,
            finishReason = "Completed"
        )

        val exportedLine = exportSessionToLine(session)

        // Check single line (no unescaped newlines)
        assertEquals(1, exportedLine.lines().size)

        // Check European date format presence
        assertTrue(exportedLine.contains("Date: "))
        assertTrue(exportedLine.contains("Run Time: 01:00:00"))
        assertTrue(exportedLine.contains("Distance: 10.00 km"))
        assertTrue(exportedLine.contains("Elevation Gain: +150 m"))
        assertTrue(exportedLine.contains("Pace: "))
        assertTrue(exportedLine.contains("Speed: 10.0 km/h"))
        assertTrue(exportedLine.contains("Reason: Completed"))
        assertTrue(exportedLine.contains("ID: export-session-123"))
        assertTrue(exportedLine.contains("StartMs: 1716208496000"))
        assertTrue(exportedLine.contains("EndMs: 1716212096000"))
        assertTrue(exportedLine.contains("DurationMs: 3600000"))
        assertTrue(exportedLine.contains("DistanceMeters: 10000.0"))
        assertTrue(exportedLine.contains("ElevationMeters: 150.0"))
    }

    @Test
    fun exportSessionToLine_replacesNewlinesInReasonWithSpaces() {
        val session = JoggingSession(
            id = "session-multiline-reason",
            startTimeMs = 1000000000000L,
            endTimeMs = 1000001000000L,
            durationMs = 1000000L,
            distanceMeters = 2000f,
            elevationGainMeters = 20f,
            finishReason = "Reason Line 1\nReason Line 2\n"
        )

        val exportedLine = exportSessionToLine(session)

        assertEquals(1, exportedLine.lines().size)
        assertTrue(exportedLine.contains("Reason: Reason Line 1 Reason Line 2"))
    }

    @Test
    fun exportSessions_oneEntryPerLine() {
        val session1 = JoggingSession(
            id = "session-1",
            startTimeMs = 1000000000000L,
            endTimeMs = 1000001000000L,
            durationMs = 1000000L,
            distanceMeters = 2000f,
            elevationGainMeters = 20f,
            finishReason = "User Stopped"
        )
        val session2 = JoggingSession(
            id = "session-2",
            startTimeMs = 1000002000000L,
            endTimeMs = 1000005000000L,
            durationMs = 3000000L,
            distanceMeters = 5000f,
            elevationGainMeters = 50f,
            finishReason = "Completed"
        )

        val exportedText = exportSessions(listOf(session1, session2))
        val lines = exportedText.lines()

        assertEquals(2, lines.size)
        assertTrue(lines[0].contains("ID: session-1"))
        assertTrue(lines[1].contains("ID: session-2"))
    }

    @Test
    fun exportSessions_emptyList() {
        val exportedText = exportSessions(emptyList())
        assertEquals("No jogging sessions to export.", exportedText)
    }

    @Test
    fun joggingTrackerManager_initialState_isDefault() {
        val state = JoggingTrackerManager.state.value
        assertEquals(false, state.isTracking)
        assertEquals(0L, state.startTimeMs)
        assertEquals(0L, state.elapsedTimeMs)
        assertEquals(0f, state.distanceMeters, 0.001f)
        assertEquals(0f, state.elevationGainMeters, 0.001f)
        assertNull(state.finishReason)
    }

    @Test
    fun joggingTrackerManager_updateState_modifiesStateCorrectly() {
        JoggingTrackerManager.updateState { currentState ->
            currentState.copy(
                isTracking = true,
                startTimeMs = 1000L,
                elapsedTimeMs = 60000L,
                distanceMeters = 250f,
                elevationGainMeters = 15f,
                finishReason = "In Progress"
            )
        }

        val updatedState = JoggingTrackerManager.state.value
        assertEquals(true, updatedState.isTracking)
        assertEquals(1000L, updatedState.startTimeMs)
        assertEquals(60000L, updatedState.elapsedTimeMs)
        assertEquals(250f, updatedState.distanceMeters, 0.001f)
        assertEquals(15f, updatedState.elevationGainMeters, 0.001f)
        assertEquals("In Progress", updatedState.finishReason)
    }

    // GPS & Mobile Network Unavailability / Signal Handling Tests

    @Test
    fun shouldAcceptLocationAccuracy_highAccuracy_returnsTrue() {
        assertTrue(shouldAcceptLocationAccuracy(hasAccuracy = true, accuracy = 10f))
    }

    @Test
    fun shouldAcceptLocationAccuracy_exactThreshold_returnsTrue() {
        assertTrue(shouldAcceptLocationAccuracy(hasAccuracy = true, accuracy = 50f))
    }

    @Test
    fun shouldAcceptLocationAccuracy_degradedGpsOrCellularTriangulation_returnsFalse() {
        // When GPS signal is lost or degraded (e.g. accuracy > 50m due to poor cellular/GPS fix), update is rejected
        assertFalse(shouldAcceptLocationAccuracy(hasAccuracy = true, accuracy = 80f))
    }

    @Test
    fun shouldAcceptLocationAccuracy_noAccuracyReported_returnsTrue() {
        assertTrue(shouldAcceptLocationAccuracy(hasAccuracy = false, accuracy = 0f))
    }

    @Test
    fun isValidDistanceDelta_normalRunDistance_returnsTrue() {
        assertTrue(isValidDistanceDelta(5f))
    }

    @Test
    fun isValidDistanceDelta_stationaryGpsJitter_returnsFalse() {
        // Ignores micro GPS drift/jitter (< 0.5m) when user is standing still
        assertFalse(isValidDistanceDelta(0.2f))
    }

    @Test
    fun isValidDistanceDelta_unrealisticGpsJumpDueToSignalLoss_returnsFalse() {
        // Rejects unrealistic location jumps (> 300m) caused by temporary GPS/network signal drop & re-fix
        assertFalse(isValidDistanceDelta(500f))
    }

    @Test
    fun isValidElevationDelta_validUphillGain_returnsTrue() {
        assertTrue(isValidElevationDelta(2.5))
    }

    @Test
    fun isValidElevationDelta_subHalfMeterNoise_returnsFalse() {
        assertFalse(isValidElevationDelta(0.2))
    }

    @Test
    fun isValidElevationDelta_erraticAltitudeSpike_returnsFalse() {
        // Filters out erratic altitude spikes (> 20m per update) when GPS altitude lock is degraded
        assertFalse(isValidElevationDelta(50.0))
    }

    @Test
    fun selectLocationProvider_mobileNetworkUnavailable_usesStandaloneGps() {
        // In cellular dead zones with no mobile network signal (isNetworkEnabled = false), standalone GPS hardware is selected
        val provider = selectLocationProvider(isGpsEnabled = true, isNetworkEnabled = false)
        assertEquals("gps", provider)
    }

    @Test
    fun selectLocationProvider_gpsUnavailable_usesNetworkProvider() {
        // Indoors/underground without GPS fix (isGpsEnabled = false), falls back to network provider
        val provider = selectLocationProvider(isGpsEnabled = false, isNetworkEnabled = true)
        assertEquals("network", provider)
    }

    @Test
    fun selectLocationProvider_bothProvidersEnabled_prefersGps() {
        val provider = selectLocationProvider(isGpsEnabled = true, isNetworkEnabled = true)
        assertEquals("gps", provider)
    }

    @Test
    fun selectLocationProvider_bothProvidersUnavailable_returnsNull() {
        // Total signal/provider loss (both GPS and Mobile network disabled or unavailable)
        val provider = selectLocationProvider(isGpsEnabled = false, isNetworkEnabled = false)
        assertNull(provider)
    }
}
