package dev.sakwala.twilight.ambient

import org.junit.Assert.assertEquals
import org.junit.Test

class PhotoPermissionTest {
    @Test
    fun mediaImagesFromAndroid13() {
        assertEquals("android.permission.READ_MEDIA_IMAGES", PhotoPermission.forSdk(33))
        assertEquals("android.permission.READ_MEDIA_IMAGES", PhotoPermission.forSdk(34))
    }

    @Test
    fun externalStorageBeforeAndroid13() {
        assertEquals("android.permission.READ_EXTERNAL_STORAGE", PhotoPermission.forSdk(32))
        assertEquals("android.permission.READ_EXTERNAL_STORAGE", PhotoPermission.forSdk(26))
    }
}
