package com.moonswell.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.moonswell.app.ui.components.wallpaperScrim
import org.junit.Assert.assertTrue
import org.junit.Test

class BackdropContrastTest {
    @Test fun weakestAndStrongestSettingsKeepBareCaptionsLegible() {
        for ((surface, label) in listOf(
            Color.White to lerp(Color(0xff5d5d5d), Color(0xff0d0d0d), .6f),
            Color(0xff212121) to lerp(Color(0xffb4b4b4), Color(0xffececec), .6f),
            Color.Black to Color(0xffdddddd),
            Color(0xfff5f4ee) to Color(0xff32302e),
        )) {
            var previous = 0f
            for (amount in listOf(.15f, .3f, .56f, .7f, .9f)) {
                val opacity = wallpaperScrim(surface, label, amount)
                assertTrue("Changing the preference must still change the result", opacity > previous && opacity < 1f)
                previous = opacity
                for (photo in listOf(Color.Black, Color.White, Color.Blue, Color.Green)) {
                    val bg = surface.copy(alpha = opacity).compositeOver(photo).luminance()
                    val ink = label.luminance()
                    val ratio = (maxOf(ink, bg) + .05f) / (minOf(ink, bg) + .05f)
                    assertTrue("Caption ratio $ratio", ratio >= 4.5f)
                }
            }
        }
    }
}
