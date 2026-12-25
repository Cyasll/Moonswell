package com.moonswell.app.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp

/** Keep the native M3 track and thumb. Its measured height also defines the accessible range. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ValueSlider(
    label: String,
    display: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    change: (Float) -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    Slider(
        value = value.coerceIn(range), onValueChange = change, valueRange = range, steps = steps,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = label; stateDescription = display },
        interactionSource = interactions,
        thumb = {
            Box(Modifier.height(48.dp), contentAlignment = Alignment.Center) {
                SliderDefaults.Thumb(interactionSource = interactions)
            }
        },
    )
}
