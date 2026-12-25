package com.moonswell.app.data

import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import org.junit.Assert.*
import org.junit.Test

class ArtOptionsTest {
    @Test fun malformedPreferenceFallsBackIndividuallyAndTheNextReadIsStable() {
        val prefs = preferencesOf(
            stringPreferencesKey("font_scale") to "wrong type",
            floatPreferencesKey("custom_cursor_hotspot_x") to Float.NaN,
            floatPreferencesKey("custom_cursor_hotspot_y") to .72f,
            stringPreferencesKey("custom_cursor_path") to "existing",
            stringPreferencesKey("thinking_art") to "orbit",
            stringPreferencesKey("phone_capsule_art") to "eclipse",
            stringPreferencesKey("phone_pointer_art") to "obsolete",
        )
        val read = AppSettingsRepository.readVisual(prefs)
        assertEquals(1f, read.fontScale)
        assertEquals(.5f, read.customCursorHotspotX)
        assertEquals(.72f, read.customCursorHotspotY)
        assertEquals("existing", read.customCursorPath)
        assertEquals(ArtworkStyle.ORBIT, read.thinkingStyle)
        assertEquals(ArtworkStyle.ECLIPSE, read.capsuleArt)
        assertEquals(ArtworkStyle.MOONSWELL, read.cursorArt)
        assertEquals(read, AppSettingsRepository.readVisual(prefs))
    }

    @Test fun allLegacyBordersMapToOneRimWithoutLosingTheOtherPreferences() {
        val migrated = mutableSetOf<VisualBrandingConfig>()
        for (pointer in ArtworkStyle.entries) for (border in ArtworkStyle.entries) for (pill in ArtworkStyle.entries) {
            val prefs = preferencesOf(
                stringPreferencesKey("phone_pointer_art") to pointer.id,
                stringPreferencesKey("phone_capsule_art") to pill.id,
                stringPreferencesKey("phone_border_art") to border.id,
                stringPreferencesKey("thinking_art") to "orbit",
                stringPreferencesKey("thinking_thumb_style") to "solid_orb",
                stringPreferencesKey("custom_cursor_path") to "asset",
                floatPreferencesKey("custom_cursor_hotspot_y") to .25f,
            )
            val value = AppSettingsRepository.readVisual(prefs)
            assertEquals(value, AppSettingsRepository.readVisual(prefs))
            assertEquals(pointer, value.cursorArt)
            assertEquals(pill, value.capsuleArt)
            assertEquals(ArtworkStyle.ORBIT, value.thinkingStyle)
            assertEquals(ThinkingThumbStyle.SOLID_ORB, value.thinkingThumbStyle)
            assertEquals("asset", value.customCursorPath)
            assertEquals(.25f, value.customCursorHotspotY)
            migrated += value
        }
        assertEquals(16, migrated.size)
        val custom = AppSettingsRepository.readVisual(preferencesOf(
            stringPreferencesKey("phone_cursor_style") to "custom_icon",
            stringPreferencesKey("phone_pointer_art") to "damaged",
            stringPreferencesKey("phone_border_art") to "damaged",
            stringPreferencesKey("phone_capsule_art") to "eclipse",
        ))
        assertEquals(PhoneCursorStyle.CUSTOM_ICON, custom.phoneCursorStyle)
        assertEquals(ArtworkStyle.MOONSWELL, custom.cursorArt)
        assertEquals(ArtworkStyle.ECLIPSE, custom.capsuleArt)
    }

    @Test fun presetsPreserveCustomAssetsAndIndependentSlider() {
        val initial = VisualBrandingConfig(thinkingStyle = ArtworkStyle.ECLIPSE, thinkingThumbStyle = ThinkingThumbStyle.SOLID_ORB,
            phoneCursorStyle = PhoneCursorStyle.CUSTOM_ICON, customCursorPath = "asset", customCursorHotspotX = .78f)
        val combinations = mutableSetOf<VisualBrandingConfig>()
        for (a in ArtworkStyle.entries) for (c in ArtworkStyle.entries) {
            val value = initial.withPhoneStyle(c).withPointer(a)
            assertEquals(a, value.cursorArt)
            assertEquals(c, value.capsuleArt)
            assertEquals(initial.thinkingStyle, value.thinkingStyle)
            assertEquals(initial.thinkingThumbStyle, value.thinkingThumbStyle)
            assertEquals("asset",value.customCursorPath)
            assertEquals(initial.customCursorHotspotX,value.customCursorHotspotX)
            assertEquals(c, ArtworkStyle.fromId(c.id))
            combinations.add(value)
        }
        assertEquals(16, combinations.size)
        assertEquals(ArtworkStyle.MOONSWELL, ArtworkStyle.fromId(null))
        assertEquals(ArtworkStyle.MOONSWELL, ArtworkStyle.fromId("unknown"))
    }
}
