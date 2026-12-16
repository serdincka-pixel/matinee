package com.tcltv.sahne.data

import org.junit.Assert.assertEquals
import org.junit.Test

class AppCustomizationTest {

    @Test
    fun foldersRoundTripThroughJson() {
        val folders = listOf(Folder("a1", "News", listOf("com.example.one", "com.example.two")))
        assertEquals(folders, CustomizationJson.decodeFolders(CustomizationJson.encodeFolders(folders)))
    }

    @Test
    fun rowsRoundTripThroughJson() {
        val rows = listOf(AppRow("r1", "Sports", listOf("com.example.one", "folder:a1")))
        assertEquals(rows, CustomizationJson.decodeRows(CustomizationJson.encodeRows(rows)))
    }

    @Test
    fun malformedFolderEntriesAreSkippedWithoutLosingTheRest() {
        val json = """[{"id":"a1","name":"News","apps":["com.example.one",null,42,"",{"x":1},"com.example.two"]},{"id":"a2","name":"Games","apps":["com.example.three"]}]"""
        val folders = CustomizationJson.decodeFolders(json)
        assertEquals(2, folders.size)
        assertEquals(listOf("com.example.one", "com.example.two"), folders[0].apps)
        assertEquals(listOf("com.example.three"), folders[1].apps)
    }

    @Test
    fun malformedRowEntriesAreSkippedWithoutLosingTheRest() {
        val json = """[{"id":"r1","name":"Sports","apps":[null,"com.example.one",7]}]"""
        val rows = CustomizationJson.decodeRows(json)
        assertEquals(listOf(AppRow("r1", "Sports", listOf("com.example.one"))), rows)
    }

    @Test
    fun overridesRoundTripAndDefaultsAreDropped() {
        val overrides = mapOf(
            "com.example.one" to AppOverride(label = "One", icon = "icon_one.img", locked = true),
            "com.example.two" to AppOverride(),
        )
        assertEquals(
            mapOf("com.example.one" to AppOverride("One", "icon_one.img", true)),
            CustomizationJson.decodeOverrides(CustomizationJson.encodeOverrides(overrides)),
        )
    }
}
