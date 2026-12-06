package dev.sakwala.twilight.apps

import java.text.Collator
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppCatalogTest {
    private val collator: Comparator<Any> = Collator.getInstance(Locale.US)
    private val self = "dev.sakwala.twilight"

    private fun e(pkg: String, label: String, tv: Boolean, cls: String = ".Main") =
        AppEntry(pkg, cls, label, tv)

    @Test
    fun leanbackWinsOverLauncherForSamePackage() {
        val tv = listOf(e("com.spotify.tv.android", "Spotify", true, ".TvActivity"))
        val phone = listOf(e("com.spotify.tv.android", "Spotify", false, ".PhoneActivity"))
        val out = AppCatalog.merge(tv, phone, self, collator)
        assertEquals(1, out.size)
        assertEquals(".TvActivity", out[0].activityClassName)
        assertTrue(out[0].isTvApp)
    }

    @Test
    fun launcherOnlyAppsAreKeptAsNonTv() {
        val out = AppCatalog.merge(emptyList(), listOf(e("com.android.chrome", "Chrome", false)), self, collator)
        assertEquals(1, out.size)
        assertFalse(out[0].isTvApp)
    }

    @Test
    fun dropsTwilightItself() {
        val tv = listOf(e(self, "Twilight", true), e("com.a", "A", true))
        val out = AppCatalog.merge(tv, listOf(e(self, "Twilight", false)), self, collator)
        assertEquals(listOf("com.a"), out.map { it.packageName })
    }

    @Test
    fun sortsByLabelIgnoringCaseAndAccents() {
        val tv = listOf(
            e("p.z", "zeasn", true),
            e("p.b", "Browser", true),
            e("p.e", "Écran", true),
            e("p.a", "apple TV", true),
        )
        val out = AppCatalog.merge(tv, emptyList(), self, collator)
        assertEquals(listOf("p.a", "p.b", "p.e", "p.z"), out.map { it.packageName })
    }

    @Test
    fun equalLabelsFallBackToPackageName() {
        val tv = listOf(e("p.b", "Same", true), e("p.a", "Same", true))
        val out = AppCatalog.merge(tv, emptyList(), self, collator)
        assertEquals(listOf("p.a", "p.b"), out.map { it.packageName })
    }
}
