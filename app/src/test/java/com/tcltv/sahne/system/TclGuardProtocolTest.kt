package com.tcltv.sahne.system

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TclGuardProtocolTest {

    @Test
    fun parsesLiveKillWhitelistAndIgnoresModifyEcho() {
        val dump = """
            =================== StrategyConfigInfo Begin ===================
            KillWhiteList
            KillWhiteList:          com.google.android.apps.mediashell
            KillWhiteList:          com.spotify.tv.android
            mKillWhiteList:         com.example.ignored
        """.trimIndent()

        assertEquals(
            linkedSetOf("com.google.android.apps.mediashell", "com.spotify.tv.android"),
            TclGuardProtocol.parseKillWhitelist(dump),
        )
    }

    @Test
    fun parsesSingleConfigRow() {
        val row = "Row: 0 project_id=TGuardMemoryManager, " +
            """config_content=[{"name":"KillWhiteList","value":["com.spotify.tv.android"]}]"""

        val json = TclGuardProtocol.parseConfigRow(row)
        assertNotNull(json)
        assertEquals(setOf("com.spotify.tv.android"), TclGuardProtocol.configPackages(json!!, "KillWhiteList"))
        assertNull(TclGuardProtocol.parseConfigRow("No result found."))
        assertNull(TclGuardProtocol.parseConfigRow("Row: 0 project_id=X, config_content=[{}]\nRow: 1 project_id=X, config_content=[{}]"))
        assertNull(TclGuardProtocol.parseConfigRow("Row: 0 project_id=X, config_content=not-json"))
    }

    @Test
    fun addsPackagesWithoutTouchingOtherEntries() {
        val original = JSONArray(
            """[{"name":"ReclaimWhiteList","value":["com.keep.me"]},""" +
                """{"name":"KillWhiteList","value":["com.spotify.tv.android"]}]""",
        )

        val updated = TclGuardProtocol.addConfigPackages(
            original,
            "KillWhiteList",
            listOf("com.spotify.tv.android", "com.yigitcan.matinee.dev"),
            requireEntry = false,
        )
        assertNotNull(updated)
        assertEquals(
            listOf("com.spotify.tv.android", "com.yigitcan.matinee.dev"),
            TclGuardProtocol.configPackages(updated!!, "KillWhiteList")!!.toList(),
        )
        assertEquals(listOf("com.keep.me"), TclGuardProtocol.configPackages(updated, "ReclaimWhiteList")!!.toList())
        // The input row is left as read so a failed write can be retried safely.
        assertEquals(listOf("com.spotify.tv.android"), TclGuardProtocol.configPackages(original, "KillWhiteList")!!.toList())
    }

    @Test
    fun createsKillWhiteListOnlyWhenAllowed() {
        val empty = JSONArray("[]")
        assertNull(TclGuardProtocol.addConfigPackages(empty, "backgroundProcessIgnoreList", listOf("com.spotify.tv.android"), requireEntry = true))

        val created = TclGuardProtocol.addConfigPackages(empty, "KillWhiteList", listOf("com.spotify.tv.android"), requireEntry = false)
        assertNotNull(created)
        assertEquals(listOf("com.spotify.tv.android"), TclGuardProtocol.configPackages(created!!, "KillWhiteList")!!.toList())
    }

    @Test
    fun buildsQuotedContentCommands() {
        val json = """[{"name":"KillWhiteList","value":["com.spotify.tv.android"]}]"""
        val update = TclGuardProtocol.updateCommand("com.tcl.config.ConfigProvider", "TGuardMemoryManager", json)
        assertTrue(update.contains("content update --uri content://com.tcl.config.ConfigProvider/TGuardMemoryManager"))
        assertTrue(update.contains("config_content:s:'$json'"))

        val insert = TclGuardProtocol.insertCommand("com.tcl.config.ConfigProvider", "TGuardMemoryManager", json)
        assertTrue(insert.contains("content insert --uri content://com.tcl.config.ConfigProvider/TGuardMemoryManager"))
        assertTrue(insert.contains("project_id:s:TGuardMemoryManager"))
        assertTrue(insert.contains("config_content:s:'$json'"))

        assertTrue(TclGuardProtocol.addCommand(listOf("com.a.b", "com.c.d")).endsWith("--ma mKillWhiteList com.a.b,com.c.d"))
        assertTrue(TclGuardProtocol.replaceCommand(listOf("com.a.b", "com.c.d")).endsWith("mKillWhiteList com.a.b,com.c.d"))
        assertFalse(TclGuardProtocol.isValidPackageName("bad package"))
    }
}
