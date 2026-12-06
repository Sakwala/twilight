package dev.sakwala.twilight.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NetworkLabelTest {
    @Test fun stripsQuotes() = assertEquals("Home 5G", NetworkLabel.cleanSsid("\"Home 5G\""))
    @Test fun keepsUnquoted() = assertEquals("Home", NetworkLabel.cleanSsid("Home"))
    @Test fun keepsInnerQuotes() = assertEquals("a\"b", NetworkLabel.cleanSsid("\"a\"b\""))
    @Test fun nullForNull() = assertNull(NetworkLabel.cleanSsid(null))
    @Test fun nullForEmpty() {
        assertNull(NetworkLabel.cleanSsid(""))
        assertNull(NetworkLabel.cleanSsid("\"\""))
        assertNull(NetworkLabel.cleanSsid("  "))
    }
    @Test fun nullForUnknown() {
        assertNull(NetworkLabel.cleanSsid("<unknown ssid>"))
        assertNull(NetworkLabel.cleanSsid("\"<unknown ssid>\""))
    }
}
