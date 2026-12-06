package dev.sakwala.thira

import org.junit.Assert.assertEquals
import org.junit.Test

class AppIdTest {
    @Test
    fun applicationIdIsStable() {
        assertEquals("dev.sakwala.thira", APPLICATION_ID)
    }
}
