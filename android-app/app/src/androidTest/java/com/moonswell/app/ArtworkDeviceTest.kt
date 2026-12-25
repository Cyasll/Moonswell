package com.moonswell.app

import android.content.res.Configuration
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.test.core.app.ActivityScenario
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.moonswell.app.data.ArtworkStyle
import com.moonswell.app.data.AppLanguage
import com.moonswell.app.data.ThinkingThumbStyle
import com.moonswell.app.data.VisualBrandingConfig
import com.moonswell.app.system.*
import com.moonswell.app.ui.components.LevelArtwork
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Draw the real Phone Use views in isolation. No accessibility service or model is needed. */
@RunWith(AndroidJUnit4::class)
class ArtworkDeviceTest {
    private val runner = InstrumentationRegistry.getInstrumentation()
    private val styles = ArtworkStyle.entries

    private fun themed(language: String = "en", scale: Float = 1f, width: Int = 360): ContextThemeWrapper {
        val config = Configuration(runner.targetContext.resources.configuration).apply {
            densityDpi = 160
            screenWidthDp = width
            fontScale = scale
            setLocale(Locale.forLanguageTag(language))
        }
        val base = runner.targetContext.createConfigurationContext(config)
        return ContextThemeWrapper(base, android.R.style.Theme_Material_Light_NoActionBar)
    }

    private fun main(body: () -> Unit) {
        var result: Result<Unit>? = null
        runner.runOnMainSync { result = runCatching(body) }
        checkNotNull(result).getOrThrow()
    }

    private inline fun <T> bitmap(width: Int, height: Int, block: (Bitmap) -> T): T {
        val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        return try { block(image) } finally { image.recycle() }
    }

    private fun View.size(w: Int, h: Int) {
        measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        layout(0, 0, measuredWidth, measuredHeight)
    }

    private fun Bitmap.signature(x: Int = 0, y: Int = 0, w: Int = width, h: Int = height): Int {
        val pixels = IntArray(w * h)
        getPixels(pixels, 0, w, x, y, w, h)
        assertTrue("Region was blank", pixels.any { it != 0 })
        return pixels.contentHashCode()
    }

    @Test fun everyPointerAndCapsuleCombinationSharesOneContinuousGradient() = main {
        val ctx = themed()
        val samples = List(2) { mutableMapOf<ArtworkStyle, Int>() }
        val rims = mutableSetOf<Int>()
        val combinations = mutableSetOf<List<Int>>()
        for (cursor in styles) for (capsule in styles) {
            val config = VisualBrandingConfig(cursorArt = cursor, capsuleArt = capsule)
            val stage = PhoneStage(ctx)
            stage.configure(config, reduceMotion = true)
            stage.size(360, 620)
            stage.corners(floatArrayOf(21f, 34f, 33f, 20f))
            stage.tap(180f, 410f)
            val (pointer, rim) = bitmap(360, 620) {
                stage.draw(Canvas(it))
                it.signature(120, 348, 120, 120) to it.signature(0, 30, 14, 550)
            }
            val pill = PhoneCapsule(ctx)
            pill.display(CapsuleState(PhonePhase.ACTIVE, "Working", step = 4), capsule, true, true)
            pill.size(244, 60)
            val header = bitmap(pill.width, pill.height) {
                pill.draw(Canvas(it))
                it.signature()
            }
            rims.add(rim)
            val parts = listOf(pointer, header)
            listOf(cursor, capsule).forEachIndexed { i, style ->
                assertEquals("A mixed set changed $style", samples[i].getOrPut(style) { parts[i] }, parts[i])
            }
            combinations.add(parts)
        }
        assertEquals(16, combinations.size)
        assertEquals(1, rims.size)
        samples.forEach { assertEquals(4, it.values.toSet().size) }
    }

    private fun View.descendants(): List<View> =
        if (this is ViewGroup) listOf(this) + (0 until childCount).flatMap { getChildAt(it).descendants() }
        else listOf(this)

    @Test fun finishedCapsuleDoesNotOfferStopOrAnEmptyDisclosure() = main {
        val ctx = themed()
        for (style in styles) {
            val pill = PhoneCapsule(ctx)
            var calls = 0
            pill.act = { _, _ -> calls++ }
            pill.display(CapsuleState(PhonePhase.ACTIVE, "Reading"), style, true)
            val stop = pill.descendants().single { it.contentDescription == ctx.getString(R.string.task_stop) }
            val title = pill.descendants().single { it.contentDescription?.startsWith("Reading") == true }
            assertTrue(title.isClickable)
            title.performClick()
            assertEquals(ctx.getString(R.string.ui_expanded), title.stateDescription)
            pill.display(CapsuleState(PhonePhase.FEEDBACK, "Granted"), style, true)
            assertTrue(stop.isEnabled)
            assertFalse(title.isClickable)
            assertNull(title.stateDescription)
            pill.display(CapsuleState(PhonePhase.DONE, "Finished"), style, true)
            assertEquals("Finished", title.contentDescription)
            assertFalse(title.isClickable)
            assertEquals(View.GONE, stop.visibility)
            stop.performClick()
            assertEquals(0, calls)
            pill.display(CapsuleState(PhonePhase.ACTIVE, "Reading"), style, true)
            assertTrue(title.isClickable)
            assertEquals(ctx.getString(R.string.ui_collapsed), title.stateDescription)
            assertEquals(View.VISIBLE, stop.visibility)
            stop.performClick()
            assertEquals(1, calls)
        }
    }

    @Test fun reviewButtonsKeepTheirTargetsAndStopWhileChangingStyle() = main {
        for (language in listOf("zh-CN", "en", "ja", "ko")) for (scale in listOf(1f, 2f)) {
            val ctx = themed(language, scale, 320)
            val pill = PhoneCapsule(ctx).apply { maxBody = ctx.px(126) }
            val expected = setOf(R.string.tool_approve_once, R.string.tool_approve_session, R.string.tool_deny)
                .mapTo(mutableSetOf()) { ctx.getString(it) }
            val actions = mutableListOf<CapsuleCommand>()
            pill.act = { command, _ -> actions.add(command) }
            val state = CapsuleState(PhonePhase.REVIEW, ctx.getString(R.string.phone_invite),
                description = ctx.getString(R.string.phone_invite_desc).repeat(2), approval = "fixture")
            for (style in styles) {
                pill.display(state, style, true)
                pill.size(ctx.px(282), ctx.px(180))
                val views = pill.descendants()
                val buttons = views.filterIsInstance<Button>()
                assertEquals(expected, buttons.mapTo(mutableSetOf()) { it.text.toString() })
                val stop = views.single { it.contentDescription == ctx.getString(R.string.task_stop) }
                (buttons + stop).forEach { view ->
                    assertTrue(view.height >= ctx.px(48) && view.width >= ctx.px(48))
                }
                assertTrue(stop.isClickable)
                assertTrue(stop.bottom <= pill.height)
                buttons.forEach { it.performClick() }
            }
            assertTrue("Detached previews must not approve anything", actions.isEmpty())
        }
    }

    @Test fun onePendingApprovalRelabelsWithoutChangingTheDecision() = main {
        val base = themed("en")
        val pill = PhoneCapsule(base)
        val sample = CapsuleState(PhonePhase.REVIEW, "Sample", approval = "fixed")
        val commands = mutableListOf<CapsuleCommand>()
        pill.act = { command, _ -> commands.add(command) }
        val ids = listOf(R.string.tool_approve_once, R.string.tool_approve_session, R.string.tool_deny)
        for (language in listOf(AppLanguage.ZH_CN, AppLanguage.EN, AppLanguage.JA, AppLanguage.KO, AppLanguage.ZH_CN)) {
            val labels = taskResourcesFor(base, language)
            val expected = themed(language.bcp47Tag).resources
            pill.display(sample, ArtworkStyle.MOONSWELL, true, labels = labels)
            val views = pill.descendants()
            assertEquals(ids.map { expected.getString(it) }, views.filterIsInstance<Button>().map { it.text.toString() })
            assertEquals(1, views.count { it.contentDescription == expected.getString(R.string.task_stop) })
            assertTrue(views.filterIsInstance<Button>().all { it.isEnabled })
            assertTrue(commands.isEmpty())
        }
        assertSame(base.resources, taskResourcesFor(base, null))
        val appLocale = if (android.os.Build.VERSION.SDK_INT >= 33) {
            base.getSystemService(android.app.LocaleManager::class.java)?.applicationLocales?.get(0)
        } else null
        val systemLocale = appLocale ?: android.content.res.Resources.getSystem().configuration.locales[0]
        assertEquals(systemLocale.language,
            taskResourcesFor(base, AppLanguage.SYSTEM).configuration.locales[0].language)
    }

    @Test fun animatedReviewAttachedAfterCreationFinishesRevealAndOnlyActsOnce() {
        val commands = mutableListOf<CapsuleCommand>()
        lateinit var pill: PhoneCapsule
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { host ->
                pill = PhoneCapsule(host).apply {
                    act = { action, _ -> commands.add(action) }
                    display(CapsuleState(PhonePhase.REVIEW, "Offline sample", approval = "demo"),
                        ArtworkStyle.MOONSWELL, false, true)
                }
                host.setContentView(pill)
            }
            runner.waitForIdleSync()
            val timeout = SystemClock.elapsedRealtime() + 5000L
            var ready = false
            while (!ready && SystemClock.elapsedRealtime() < timeout) {
                SystemClock.sleep(60)
                scenario.onActivity {
                    val actions = pill.descendants().filterIsInstance<Button>()
                    ready = actions.size == 3 && actions.all { it.isEnabled }
                }
            }
            assertTrue(ready)
            SystemClock.sleep(250)
            scenario.onActivity {
                val actions = pill.descendants().filterIsInstance<Button>()
                actions.first().performClick()
                actions.last().performClick()
                assertEquals(listOf(CapsuleCommand.ONCE), commands)
            }
        }
    }

    @Test fun attachedReviewKeepsOneDecisionPerIdEvenWhenRestyledOrShownAgain() {
        val decisions = mutableListOf<Pair<CapsuleCommand, String?>>()
        val review = CapsuleState(PhonePhase.REVIEW, "Offline sample", approval = "first")
        lateinit var pill: PhoneCapsule
        fun buttons() = pill.descendants().filterIsInstance<Button>()
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { host ->
                pill = PhoneCapsule(host).apply {
                    act = { command, id -> decisions.add(command to id) }
                    display(review, ArtworkStyle.MOONSWELL, true)
                }
                host.setContentView(pill)
            }
            runner.waitForIdleSync()
            SystemClock.sleep(300)
            scenario.onActivity {
                assertTrue(pill.isAttachedToWindow)
                val original = buttons().first()
                pill.display(review, ArtworkStyle.ORBIT, true)
                original.performClick()
                assertTrue(decisions.isEmpty())
                val pending = buttons()
                assertEquals(3, pending.size)
                pending[1].performClick()
                assertTrue(pending.none { it.isEnabled })
                pending.first().performClick()
                pending.last().performClick()
                pill.display(review, ArtworkStyle.ECLIPSE, true, appear = true)
                assertTrue(buttons().none { it.isEnabled })
                for (language in listOf(AppLanguage.ZH_CN, AppLanguage.JA, AppLanguage.KO, AppLanguage.EN)) {
                    pill.display(review, ArtworkStyle.ECLIPSE, true, labels = taskResourcesFor(it, language))
                    assertTrue(buttons().none { it.isEnabled })
                }
                buttons().last().performClick()
                assertEquals(listOf(CapsuleCommand.CHAT_GRANT to "first"), decisions)
                pill.display(review.copy(approval = "second", allowInChat = false), ArtworkStyle.EXPRESSIVE, true)
                assertEquals(2, buttons().size)
                assertTrue(buttons().all { it.isEnabled })
                pending.first().performClick()
            }
            SystemClock.sleep(300)
            scenario.onActivity {
                buttons().last().performClick()
                assertEquals(listOf(CapsuleCommand.CHAT_GRANT to "first", CapsuleCommand.DENY to "second"), decisions)
                val stop = pill.descendants().single { v -> v.contentDescription == it.getString(R.string.task_stop) }
                assertTrue(stop.isEnabled)
                stop.performClick()
                assertEquals(CapsuleCommand.STOP to "second", decisions.last())
                val inChat = CapsuleState(PhonePhase.WAITING, it.getString(R.string.phone_waiting),
                    description = it.getString(R.string.stream_awaiting_approval), approval = "third", expanded = true)
                pill.display(inChat, ArtworkStyle.MOONSWELL, true)
                val opener = buttons().single()
                assertEquals(it.getString(R.string.phone_open_chat), opener.text.toString())
                opener.performClick()
                assertEquals(CapsuleCommand.CHAT to "third", decisions.last())
                assertTrue(buttons().isEmpty())
                assertTrue(stop.isShown && stop.isEnabled)
                val countAfterOpen = decisions.size
                opener.performClick()
                assertEquals(countAfterOpen, decisions.size)
                pill.display(inChat.copy(approval = "fourth"), ArtworkStyle.ECLIPSE, true)
                opener.performClick()
                assertEquals(CapsuleCommand.CHAT to "third", decisions.last())
                buttons().single().performClick()
                assertEquals(CapsuleCommand.CHAT to "fourth", decisions.last())
                for (phase in listOf(PhonePhase.ACTIVE, PhonePhase.PAUSED, PhonePhase.HANDOFF)) {
                    pill.display(CapsuleState(phase, "Offline", expanded = true), ArtworkStyle.ORBIT, true)
                    buttons().last().performClick()
                    assertEquals(CapsuleCommand.CHAT to null, decisions.last())
                    assertEquals(phase == PhonePhase.HANDOFF, buttons().isNotEmpty())
                    assertTrue(stop.isShown && stop.isEnabled)
                }
            }
        }
    }

    @Test fun bothThemesAndAllSliderCountsRenderDistinctStylesAndStops() = main {
        for (dark in listOf(false, true)) for (height in listOf(50, 96)) for (count in listOf(3, 5, 6, 8)) {
            val art = LevelArtwork()
            val images = mutableSetOf<Int>()
            for (style in styles) for (stop in 0 until count) {
                val position = stop.toFloat() / (count - 1)
                val signature = bitmap(254, height) {
                    art.draw(Canvas(it), it.width.toFloat(), height.toFloat(), 1f, style,
                        ThinkingThumbStyle.LUNAR_PHASE, count, position, 0f, 0f, position, dark)
                    it.signature()
                }
                images.add(signature)
            }
            assertEquals("Duplicated slider frame", count * styles.size, images.size)
        }
    }
}
