package com.moonswell.app

import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import androidx.core.view.doOnPreDraw
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.moonswell.app.data.MotionStyle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.moonswell.app.data.AppSettingsRepository
import com.moonswell.app.data.ModelPricingRepository
import com.moonswell.app.data.VaultRepository
import com.moonswell.app.harness.AgentExecutionManager
import com.moonswell.app.system.AppIconManager
import com.moonswell.app.system.AppNotificationManager

class MainActivity : ComponentActivity() {

    private lateinit var repository: AppSettingsRepository
    private lateinit var vault: VaultRepository
    private lateinit var pricingRepo: ModelPricingRepository
    private var approvalReviewId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val appCtx = applicationContext
        repository = AppSettingsRepository(appCtx)
        vault = VaultRepository.get(appCtx)
        pricingRepo = ModelPricingRepository.get(appCtx)
        com.moonswell.app.data.UsageLedger.get(appCtx).start()
        AppNotificationManager.ensureChannels(appCtx)
        if (BuildConfig.COMPUTER_PREVIEW) lifecycleScope.launch {
            val computers = com.moonswell.app.computer.ComputerDirectory.get(appCtx)
            repeatOnLifecycle(Lifecycle.State.STARTED) { computers.whileVisible() }
        }
        applyEdgeToEdge(isDarkTheme = true)
        handleApprovalReview(intent)
        lifecycleScope.launch {
            AppIconManager.restoreLauncherIcon(appCtx, repository.state.first().visual.appIcon)
        }

        setContent {
            MoonswellApp(
                repository = repository,
                vault = vault,
                pricingRepo = pricingRepo,
                onSystemBarDarkThemeChanged = { dark -> applyEdgeToEdge(dark) },
                approvalReviewId = approvalReviewId,
                onApprovalReviewOpened = { approvalReviewId = null },
            )
        }
        if (savedInstanceState == null && intent.action == Intent.ACTION_MAIN && isTaskRoot) {
            installLaunchTransition()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleApprovalReview(intent)
    }

    private fun handleApprovalReview(intent: Intent) {
        val requestedId = intent.getStringExtra(EXTRA_APPROVAL_ID) ?: return
        val runtime = AgentExecutionManager.state.value
        val sessionId = runtime.sessionId ?: return
        if (runtime.pendingApproval?.id == requestedId) {
            vault.selectSession(sessionId)
            approvalReviewId = requestedId
        }
    }

    private fun installLaunchTransition() {
        // Compose paints the first frame before either platform's launch surface fades.
        var reduceMotion = true
        lifecycleScope.launch {
            reduceMotion = repository.state.first().theme.motionStyle == MotionStyle.REDUCED
        }
        fun exit(surface: View, mark: View?, remove: () -> Unit) {
            if (reduceMotion || !ValueAnimator.areAnimatorsEnabled()) {
                remove()
                return
            }
            val easing = DecelerateInterpolator()
            mark?.animate()?.scaleX(1.07f)?.scaleY(1.07f)?.setDuration(320L)?.setInterpolator(easing)
            surface.animate().alpha(0f).setDuration(320L).setInterpolator(easing).withEndAction(remove)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            splashScreen.setOnExitAnimationListener { splash -> exit(splash, splash.iconView) { splash.remove() } }
        } else {
            val content = findViewById<ViewGroup>(android.R.id.content)
            val cover = View(this).apply {
                setBackgroundResource(R.drawable.moonswell_starting_window)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            }
            content.addView(cover, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            content.doOnPreDraw {
                window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                exit(cover, null) { content.removeView(cover) }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        AgentExecutionManager.onAppVisibilityChanged(applicationContext, true)
    }

    override fun onStop() {
        if (!isChangingConfigurations) {
            AgentExecutionManager.onAppVisibilityChanged(applicationContext, false)
        }
        super.onStop()
    }

    companion object {
        private const val EXTRA_APPROVAL_ID = "com.moonswell.app.extra.APPROVAL_ID"

        fun reviewApprovalIntent(context: Context, approvalId: String) =
            Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra(EXTRA_APPROVAL_ID, approvalId)
            }
    }

    private fun applyEdgeToEdge(isDarkTheme: Boolean) {
        val barStyle = if (isDarkTheme) {
            SystemBarStyle.dark(Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        }
        enableEdgeToEdge(
            statusBarStyle = barStyle,
            navigationBarStyle = barStyle,
        )
    }
}
