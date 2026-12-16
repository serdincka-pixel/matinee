package com.tcltv.sahne.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackupFormatTest {

    private val entries = mapOf<String, Any>(
        "use_24_hour" to false,
        "profile_color" to 3,
        "weather_latitude" to 41.0138,
        "app_order" to "android,com.example.one",
        "hidden_apps" to setOf("com.example.two", "com.example.one"),
        "glass_effects" to true,
    )

    @Test
    fun settingsRoundTripWithTheirValueTypes() {
        val text = BackupFormat.encode("com.yigitcan.matinee", "1.6.27", "TURKISH", 42L, entries)
        val decoded = BackupFormat.decode(text, "com.yigitcan.matinee")!!

        assertEquals("TURKISH", decoded.language)
        assertEquals(entries, decoded.entries)
        assertEquals(setOf("com.example.one", "com.example.two"), decoded.entries["hidden_apps"])
    }

    @Test
    fun malformedOrForeignFilesAreRejected() {
        assertNull(BackupFormat.decode("not json", "com.yigitcan.matinee"))
        assertNull(BackupFormat.decode("""{"format":1,"app":"com.yigitcan.matinee"}""", "com.yigitcan.matinee"))
        val text = BackupFormat.encode("com.other.app", "1.0", "SYSTEM", 1L, entries)
        assertNull(BackupFormat.decode(text, "com.yigitcan.matinee"))
    }
}
