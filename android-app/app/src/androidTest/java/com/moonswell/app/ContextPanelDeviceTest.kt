package com.moonswell.app

import android.graphics.Rect
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.moonswell.app.computer.ComputerProfile
import com.moonswell.app.computer.LoginKind
import com.moonswell.app.computer.ModelDescriptor
import com.moonswell.app.data.*
import com.moonswell.app.ui.screens.ContextPanel
import com.moonswell.app.ui.screens.ChatViewport
import com.moonswell.app.ui.screens.ChatPart
import com.moonswell.app.ui.theme.LocalMoonswellMotion
import com.moonswell.app.ui.theme.MoonswellMotion
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Uses only the Android accessibility tree in an empty activity. No bridge or account is involved. */
@RunWith(AndroidJUnit4::class)
class ContextPanelDeviceTest {
    private val runner = InstrumentationRegistry.getInstrumentation()
    private val local = ChatSession("local")
    private val computer = local.copy(id = "remote", remoteDeviceId = "desktop")
    private val model = ModelDescriptor("demo", "Demo", emptyList(), null, false, false, 200_000)
    private val profile = ComputerProfile("test", LoginKind.CHATGPT, "demo", listOf(model),
        model.id, false, false, 73, 10)
    private val states = listOf(
        ContextBreakdown(historyTokens = 0) to "0%",
        ContextBreakdown(historyTokens = 15_360) to "12%",
        ContextBreakdown(historyTokens = 126_720) to "99%",
        ContextBreakdown(historyTokens = 160_000) to "125%",
        ContextBreakdown(historyTokens = 15_360, contextWindow = 0) to "≈15.4k",
    )
    private var index by mutableIntStateOf(0)
    private var open by mutableStateOf(false)
    private val remote get() = index >= states.size

    private fun nodes(root: AccessibilityNodeInfo?): List<AccessibilityNodeInfo> = buildList {
        if (root == null || root.packageName != runner.targetContext.packageName) return@buildList
        add(root)
        for (i in 0 until root.childCount) addAll(nodes(root.getChild(i)))
    }
    private fun labels(items: List<AccessibilityNodeInfo>) = items.flatMap {
        listOfNotNull(it.text, it.contentDescription, it.stateDescription).map(CharSequence::toString)
    }
    private fun waitFor(check: (List<AccessibilityNodeInfo>) -> Boolean): List<AccessibilityNodeInfo> {
        val deadline = SystemClock.elapsedRealtime() + 5500
        var current: List<AccessibilityNodeInfo>
        do {
            runner.waitForIdleSync()
            current = nodes(runner.testWindowRoot())
            if (check(current)) return current
            SystemClock.sleep(50)
        } while (SystemClock.elapsedRealtime() < deadline)
        error("Expected context state $index, expanded=$open, observed ${labels(current)}")
    }

    @Test fun attachmentAndTaskKeepTheirBoundsWhenTheKeyboardReducesTheViewport() {
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            val heights = listOf(456, 357, 229, 456)
            var step by mutableIntStateOf(0)
            val placed = heights.map { CountDownLatch(1) }
            val bounds = heights.map { mutableMapOf<ChatPart, IntRange>() }
            var px = 0f
            scenario.onActivity { activity ->
                px = activity.resources.displayMetrics.density
                activity.setContent {
                    MaterialTheme {
                        CompositionLocalProvider(
                            LocalDensity provides Density(px, 2f),
                            LocalMoonswellMotion provides MoonswellMotion.from(MotionStyle.REDUCED),
                        ) {
                            val i = step
                            fun slot(part: ChatPart) = Modifier.layoutId(part).fillMaxWidth().onGloballyPositioned {
                                val top = it.positionInParent().y.roundToInt()
                                bounds[i][part] = top until top + it.size.height
                                if (part == ChatPart.INPUT) placed[i].countDown()
                            }
                            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                                ChatViewport(Modifier.width(320.dp).height(heights[i].dp)) {
                                    Box(Modifier.fillMaxWidth().height(72.dp))
                                    ContextPanel(
                                        breakdown = ContextBreakdown(historyTokens = 12), session = local,
                                        card = null, profile = null, model = null, connected = false, live = null,
                                        opacity = 1f, expanded = true, detailLimit = 223.dp, onExpand = {},
                                        onClose = {}, onManage = {}, canCompact = false, onCompact = {},
                                        modifier = slot(ChatPart.CONTEXT),
                                    )
                                    Box(slot(ChatPart.TASK).height(48.dp))
                                    Box(slot(ChatPart.HISTORY))
                                    Box(slot(ChatPart.INPUT).height(168.dp))
                                }
                            }
                        }
                    }
                }
            }
            fun dp(size: Int) = (size * px).roundToInt()
            heights.forEachIndexed { i, height ->
                scenario.onActivity { step = i }
                assertTrue("layout $i", placed[i].await(6, TimeUnit.SECONDS))
                scenario.onActivity {
                    val input = bounds[i].getValue(ChatPart.INPUT)
                    val task = bounds[i].getValue(ChatPart.TASK)
                    assertEquals(dp(height) - 1, input.last)
                    assertEquals(dp(168), input.count())
                    assertEquals(dp(48), task.count())
                    assertTrue(task.last < input.first)
                    if (height == 456) {
                        val panel = bounds[i].getValue(ChatPart.CONTEXT)
                        assertTrue(panel.count() >= dp(116))
                        assertTrue(panel.last < task.first)
                    }
                }
            }
        }
    }

    @Test fun headerStaysInItsWindowAndUsesLocalEstimatesOrOnlyVerifiedRemoteData() {
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            lateinit var folded: String
            lateinit var expanded: String
            lateinit var overflow: String
            lateinit var quota: String
            lateinit var offline: String
            lateinit var manage: String
            scenario.onActivity { activity ->
                folded = activity.getString(R.string.ui_collapsed)
                expanded = activity.getString(R.string.ui_expanded)
                overflow = activity.getString(R.string.ctx_full)
                quota = activity.getString(R.string.computer_quota_left, 73)
                offline = activity.getString(R.string.computer_offline)
                manage = activity.getString(R.string.computer_manage)
                activity.setContent {
                    MaterialTheme {
                        CompositionLocalProvider(LocalMoonswellMotion provides MoonswellMotion.from(MotionStyle.REDUCED)) {
                            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                                ContextPanel(
                                    breakdown = states.getOrNull(index)?.first,
                                    session = if (remote) computer else local, card = null,
                                    profile = if (remote) profile else null, model = if (remote) model else null,
                                    connected = index == states.size,
                                    connectionNoticeVisible = index == states.size + 2,
                                    live = if (remote) TurnUsageStats(inputTokens = 230, outputTokens = 21,
                                        subscription = true) else null,
                                    opacity = 1f, expanded = open, detailLimit = 370.dp,
                                    onExpand = { open = true }, onClose = { open = false }, onManage = {},
                                    canCompact = false, onCompact = {},
                                )
                                Text("fixture-body-$index")
                            }
                        }
                    }
                }
            }
            fun button(items: List<AccessibilityNodeInfo>, state: String) =
                items.firstOrNull { it.isClickable && it.stateDescription?.toString() == state }
            for (i in 0..states.size + 2) {
                scenario.onActivity { index = i }
                val expected = states.getOrNull(i)?.second ?: "Codex"
                // Android can publish the fixture body and the Compose header in separate
                // accessibility updates. Wait for the current header before interacting.
                val before = waitFor { nodes ->
                    val text = labels(nodes)
                    "fixture-body-$i" in text && text.any { it.contains(expected) } && button(nodes, folded) != null
                }
                val header = requireNotNull(button(before, folded))
                val anchor = Rect().also(header::getBoundsInScreen)
                assertTrue(header.performAction(AccessibilityNodeInfo.ACTION_CLICK))
                val details = waitFor { elements ->
                    val text = labels(elements)
                    button(elements, expanded) != null && "fixture-body-$i" in text &&
                        text.any { it.contains(if (i < states.size) "Tokens" else "251") }
                }
                val current = requireNotNull(button(details, expanded))
                assertEquals(header.windowId, current.windowId)
                assertEquals(anchor.top, Rect().also(current::getBoundsInScreen).top)
                val text = labels(details)
                if (i < states.size) {
                    assertEquals(i == 3, overflow in text)
                    assertEquals(i != 4, text.any { it.contains("/ 128.0k") })
                    assertFalse(text.any { it.contains("Codex") })
                } else {
                    assertTrue(text.any { it.contains("251") })
                    assertFalse(text.any { it.contains("≈") })
                    assertEquals(i == states.size, quota in text)
                    assertEquals(i == states.size + 1, text.any { it.contains(offline) })
                    assertEquals(i != states.size + 2, text.any { it.contains(manage) })
                }
                scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
                waitFor { button(it, folded) != null }
            }
        }
    }
}
