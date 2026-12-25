package com.moonswell.app

import com.moonswell.app.data.VisualBrandingConfig
import com.moonswell.app.system.PersonalizationStorage
import java.io.File
import java.io.IOException
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PersonalizationStorageTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test fun aPartialImportNeverDamagesTheCurrentlySelectedFile() {
        val dir = temporary.newFolder("fonts")
        val old = File(dir, "user_font.ttf").apply { writeText("old font") }
        assertThrows(IOException::class.java) {
            PersonalizationStorage.stageAsset(dir, "user_font", "ttf") {
                it.writeText("partial")
                throw IOException("Interrupted")
            }
        }
        assertEquals(listOf(old), dir.listFiles()?.toList())
        assertEquals("old font", old.readText())
        val fresh = PersonalizationStorage.stageAsset(dir, "user_font", "ttf") { it.writeText("new font") }
        val original = VisualBrandingConfig(customFontPath = old.path)
        val committed = original.copy(customFontPath = fresh.path)
        assertTrue(old.exists())
        PersonalizationStorage.releaseReplaced(temporary.root, original, committed)
        assertFalse(old.exists())
        assertEquals("new font", fresh.readText())
        PersonalizationStorage.releaseReplaced(temporary.root, committed, committed)
        assertTrue(fresh.exists())
        PersonalizationStorage.releaseReplaced(temporary.root, committed, VisualBrandingConfig())
        assertFalse(fresh.exists())
    }

    @Test fun cleanupIsLimitedToRecognizedAppCopies() {
        val dir = temporary.newFolder("wallpapers")
        val wallpaper = PersonalizationStorage.stageAsset(dir, "backdrop", "jpg") { it.writeText("test") }
        val other = File(dir, "photo.jpg").apply { writeText("keep") }
        val unexpected = temporary.newFile("phone_cursor.png")
        val cursor = PersonalizationStorage.stageAsset(temporary.newFolder("cursors"), "phone_cursor", "png") {
            it.writeText("new")
        }
        val before = VisualBrandingConfig(wallpaperPath = wallpaper.path, customCursorPath = unexpected.path)
        val after = VisualBrandingConfig(wallpaperPath = other.path, customCursorPath = cursor.path)
        PersonalizationStorage.releaseReplaced(temporary.root, before, after)
        assertFalse(wallpaper.exists())
        assertTrue(cursor.exists())
        PersonalizationStorage.releaseReplaced(temporary.root, after, VisualBrandingConfig())
        assertFalse(cursor.exists())
        assertTrue(unexpected.exists())
        assertEquals("keep", other.readText())
    }
}
