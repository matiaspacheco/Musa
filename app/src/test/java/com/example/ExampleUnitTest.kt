package com.example

import com.example.core.utils.FormatUtils
import org.junit.Assert.assertEquals
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun formatDuration_formatsMinutesAndHours() {
        assertEquals("0:45", FormatUtils.formatDuration(45_000L))
        assertEquals("2:30", FormatUtils.formatDuration(150_000L))
        assertEquals("1:01:05", FormatUtils.formatDuration(3_665_000L))
    }

    @Test
    fun formatBytes_formatsReadableUnits() {
        assertEquals("512 B", FormatUtils.formatBytes(512L))
        assertEquals("2.0 MB", FormatUtils.formatBytes(2L * 1024L * 1024L))
    }
}
