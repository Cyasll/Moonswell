package com.moonswell.app.ui.screens

import android.widget.FrameLayout
import android.view.Gravity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import com.moonswell.app.ui.components.allowAmbientMotion
import com.moonswell.app.ui.theme.LocalHapticsEnabled
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.moonswell.app.R
import com.moonswell.app.data.*
import com.moonswell.app.system.*
import com.moonswell.app.ui.i18n.tr
import com.moonswell.app.ui.theme.LocalMoonswellMotion
import kotlinx.coroutines.delay

/** Render the real views with a fake task. No window permission, service, or execution manager. */
@Composable
private fun PhonePreview(visual: VisualBrandingConfig, preview: Int, replay: Int) {
    var visible by remember { mutableStateOf(true) }
    val reduce = !allowAmbientMotion() || !visible
    val smooth = LocalMoonswellMotion.current.style == MotionStyle.SMOOTH
    val haptics = LocalHapticsEnabled.current
    var phase by remember(preview, replay) {
        mutableStateOf(when (preview) {
            1 -> PhonePhase.REVIEW
            2 -> PhonePhase.HANDOFF
            else -> PhonePhase.ACTIVE
        })
    }
    var result by remember { mutableIntStateOf(R.string.phone_granted) }
    val schedule = tr(R.string.phone_sample) + " · " + tr(R.string.phone_when)
    val labels = com.moonswell.app.ui.i18n.LocalLocalizedResources.current
        ?: androidx.compose.ui.platform.LocalResources.current
    val model = when (phase) {
        PhonePhase.REVIEW -> CapsuleState(phase,tr(R.string.phone_invite),3,tr(R.string.phone_invite_desc),schedule,
            "demo-$replay",total = 4)
        PhonePhase.ACTIVE -> CapsuleState(phase,tr(R.string.phone_status_read),1,schedule,total = 4)
        PhonePhase.PAUSED -> CapsuleState(phase,tr(R.string.task_paused),2,tr(R.string.phone_pause_hint),expanded = true,total = 4)
        PhonePhase.HANDOFF -> CapsuleState(phase,tr(R.string.task_takeover),3,tr(R.string.phone_handoff_resume),total = 4)
        PhonePhase.WAITING -> CapsuleState(phase,tr(R.string.phone_waiting),3,tr(R.string.stream_awaiting_approval))
        PhonePhase.DONE -> CapsuleState(phase,tr(R.string.task_stopped))
        PhonePhase.FEEDBACK -> CapsuleState(phase,tr(result))
    }
    var stage by remember { mutableStateOf<PhoneStage?>(null) }
    LaunchedEffect(phase, replay, stage) {
        when (phase) {
            PhonePhase.FEEDBACK -> { delay(1600); phase = PhonePhase.ACTIVE }
            PhonePhase.ACTIVE, PhonePhase.REVIEW -> {
                delay(if (phase == PhonePhase.REVIEW) 80L else 330L)
                stage?.let { it.tap(it.width*.66f,it.height*.76f) }
            }
            else -> Unit
        }
    }
    val frame = MaterialTheme.shapes.extraLarge
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    BoxWithConstraints(Modifier.fillMaxWidth().height(335.dp)
        .onGloballyPositioned { visible = !it.boundsInWindow().isEmpty }
        .clip(frame)
        .background(Brush.verticalGradient(listOf(Color(0xff66baf4),Color(0xffcbeeff),Color(0xffffeecc),
            Color(0xff539cc8),Color(0xff317aa3))))) {
        val bounds = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        val corners = remember(frame, density, direction, bounds) {
            val outline = frame.createOutline(bounds, direction, density)
            if (outline is Outline.Rounded) with(outline.roundRect) {
                floatArrayOf(topLeftCornerRadius.x, topRightCornerRadius.x,
                    bottomRightCornerRadius.x, bottomLeftCornerRadius.x).apply {
                    for (i in indices) this[i] /= density.density
                }
            } else FloatArray(4)
        }
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            drawCircle(Color(0xffffffe6),18.dp.toPx(),Offset(w*.22f,h*.37f))
            drawRect(Color(0xff3c92bd),Offset(0f,h*.5f))
            repeat(60) { j ->
                val x = (j*139.dp.toPx())%w
                val y = h*.51f + (j*9.2.dp.toPx())%48.dp.toPx()
                drawLine(Color(0x80fcffff),Offset(x,y),Offset(x+(j%10)*3.dp.toPx(),y),1.dp.toPx())
            }
        }
        Surface(shape = RoundedCornerShape(topStart = 26.dp,topEnd = 26.dp),
            color = Color(0xfff6f8ff), contentColor = Color(0xff162f50),
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().heightIn(min = 132.dp)) {
            Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr(R.string.phone_sample), style = MaterialTheme.typography.titleLarge)
                Text(tr(R.string.phone_when), style = MaterialTheme.typography.bodyMedium)
            }
        }
        AndroidView(modifier = Modifier.matchParentSize(), factory = { context ->
            PhoneStage(context).also { stage = it }
        }, update = {
            it.corners(corners)
            it.configure(visual, reduce)
            it.phase = phase
        })
        key(replay) {
            AndroidView(modifier = Modifier.matchParentSize(), factory = { context ->
                FrameLayout(context).apply {
                    val host = this
                    val panel = PhoneCapsule(context).also { it.smoothMotion = smooth; it.haptics = haptics }
                    panel.maxBody = context.px(238)
                    val params = FrameLayout.LayoutParams(context.px(256),-2,Gravity.TOP or Gravity.CENTER_HORIZONTAL)
                    params.topMargin = context.px(14)
                    addView(panel,params)
                    var expanded = false
                    fun resize() {
                        if (host.width == 0) return
                        val width = (host.width-context.px(16)).coerceIn(1,context.px(if (expanded) 384 else 268))
                        val limit = ((host.width - width)*.5f-context.px(6)).coerceAtLeast(0f)
                        panel.translationX = panel.translationX.coerceIn(-limit,limit)
                        if (params.width != width) {
                            params.width = width
                            panel.layoutParams = params
                        }
                    }
                    panel.onSize = { expanded = it; resize() }
                    host.addOnLayoutChangeListener { _,_,_,_,_,_,_,_,_ -> host.post { resize() } }
                    panel.drag = { panel.translationX += it;resize() }
                    panel.act = { command, _ ->
                        phase = when (command) {
                            CapsuleCommand.STOP -> PhonePhase.DONE
                            CapsuleCommand.PAUSE -> PhonePhase.PAUSED
                            CapsuleCommand.TAKE_OVER -> PhonePhase.HANDOFF
                            CapsuleCommand.RESUME -> PhonePhase.ACTIVE
                            CapsuleCommand.CHAT -> PhonePhase.REVIEW
                            else -> {
                                result = when (command) {
                                    CapsuleCommand.ONCE -> R.string.phone_granted
                                    CapsuleCommand.CHAT_GRANT -> R.string.phone_granted_chat
                                    else -> R.string.phone_refused
                                }
                                PhonePhase.FEEDBACK
                            }
                        }
                    }
                    panel.display(model,visual.capsuleArt,reduce,true,labels)
                }
            }, update = { host ->
                val panel = host.getChildAt(0) as PhoneCapsule
                panel.smoothMotion = smooth
                panel.haptics = haptics
                panel.display(model,visual.capsuleArt,reduce,labels = labels)
            })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PhoneOptions(visual: VisualBrandingConfig, update: UpdateArt) {
    var preview by remember { mutableIntStateOf(0) }
    var replay by remember { mutableIntStateOf(0) }
    val cursor = visual.cursorArt.takeIf { visual.phoneCursorStyle == PhoneCursorStyle.MOONSWELL_DROPLET }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(tr(R.string.phone_demo),style = MaterialTheme.typography.bodyMedium,color = MaterialTheme.colorScheme.onSurfaceVariant)
        PhonePreview(visual,preview,replay)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(R.string.phone_previewtap,R.string.phone_previewask,R.string.task_takeover).forEachIndexed { i,id ->
                FilledTonalButton(shape = MaterialTheme.shapes.medium, onClick = { preview = i; replay++ }, contentPadding = PaddingValues(horizontal = 12.dp)) {
                    Text(tr(id))
                }
            }
        }
        Text(tr(R.string.phone_sets),style = MaterialTheme.typography.titleSmall)
        ArtOptions(cursor?.takeIf { it == visual.capsuleArt }) { style ->
            update { it.withPhoneStyle(style) }
        }
        HorizontalDivider()
        Text(tr(R.string.phone_cursor),style = MaterialTheme.typography.labelLarge)
        ArtOptions(cursor) { style -> update { it.withPointer(style) } }
        Text(tr(R.string.phone_pill),style = MaterialTheme.typography.labelLarge)
        ArtOptions(visual.capsuleArt) { style -> update { it.copy(capsuleArt = style) } }
        TextButton(onClick = { update { it.withPhoneStyle(ArtworkStyle.MOONSWELL) } }) { Text(tr(R.string.phone_reset)) }
    }
}
