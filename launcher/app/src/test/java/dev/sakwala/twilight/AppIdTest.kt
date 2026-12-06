package dev.sakwala.twilight

import org.junit.Assert.assertEquals
import org.junit.Test

class AppIdTest {
    @Test
    fun applicationIdIsStable() {
        assertEquals("dev.sakwala.twilight", APPLICATION_ID)
    }
}
