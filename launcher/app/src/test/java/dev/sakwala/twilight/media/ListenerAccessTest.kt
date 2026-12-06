package dev.sakwala.twilight.media

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ListenerAccessTest {
    private val full = "dev.sakwala.twilight/dev.sakwala.twilight.media.MediaListener"
    private val short = "dev.sakwala.twilight/.media.MediaListener"

    @Test
    fun listedByFullOrShortName() {
        assertTrue(ListenerAccess.listed("com.other/.L:$full", full, short))
        assertTrue(ListenerAccess.listed("$short:com.other/.L", full, short))
    }

    @Test
    fun notListed() {
        assertFalse(ListenerAccess.listed(null, full, short))
        assertFalse(ListenerAccess.listed("", full, short))
        assertFalse(ListenerAccess.listed("com.other/.L", full, short))
        assertFalse(ListenerAccess.listed("$full.Extra", full, short))
    }
}
