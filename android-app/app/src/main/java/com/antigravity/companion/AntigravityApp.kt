package com.antigravity.companion

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import com.antigravity.companion.security.ReleasePrivacy
import com.antigravity.companion.ui.components.PrivacyDialog
import com.antigravity.companion.ui.i18n.tr
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.antigravity.companion.data.AppPreferencesState
import com.antigravity.companion.data.AppSettingsRepository
import com.antigravity.companion.data.DockTabId
import com.antigravity.companion.data.ModelPricingRepository
import com.antigravity.companion.data.MotionStyle
import com.antigravity.companion.data.VaultRepository
import com.antigravity.companion.data.WorkspaceDocsRepository
import com.antigravity.companion.harness.DirectApiHarnessBackend
import com.antigravity.companion.ui.components.AppBackdropLayer
import com.antigravity.companion.ui.components.FloatingNavDock
import com.antigravity.companion.ui.components.NavDockDestination
import com.antigravity.companion.ui.i18n.AppLocaleManager
import com.antigravity.companion.ui.i18n.LocalAppLanguage
import com.antigravity.companion.ui.i18n.LocalLocalizedResources
import com.antigravity.companion.ui.i18n.localizedLabel
import com.antigravity.companion.ui.screens.AcpPreviewScreen
import com.antigravity.companion.ui.screens.ApiKeysScreen
import com.antigravity.companion.ui.screens.ChatWorkspaceScreen
import com.antigravity.companion.ui.screens.LanguageSettingsScreen
import com.antigravity.companion.ui.screens.LayoutStudioScreen
import com.antigravity.companion.ui.screens.PluginsScreen
import com.antigravity.companion.ui.screens.PrivacySettingsScreen
import com.antigravity.companion.ui.screens.SettingsHubScreen
import com.antigravity.companion.ui.screens.ThemeStudioScreen
import com.antigravity.companion.ui.screens.UsageStatsScreen
import com.antigravity.companion.ui.screens.VisualStudioScreen
import com.antigravity.companion.ui.theme.AntigravityTheme
import com.antigravity.companion.ui.theme.resolveDarkTheme
import kotlinx.coroutines.launch

private object Routes {
    const val WORKSPACE = "workspace"
    const val STATS = "stats"
    const val PLUGINS = "plugins"
    const val KEYS = "keys"
    const val SETTINGS = "settings"

    const val SETTINGS_PRIVACY = "settings/privacy"
    const val SETTINGS_THEME = "settings/theme"
    const val SETTINGS_VISUAL = "settings/visual"
    const val SETTINGS_LAYOUT = "settings/layout"
    const val SETTINGS_LANGUAGE = "settings/language"
    const val SETTINGS_ACP_PREVIEW = "settings/acp"
}

private val topLevelRoutes = setOf(
    Routes.WORKSPACE,
    Routes.STATS,
    Routes.PLUGINS,
    Routes.KEYS,
    Routes.SETTINGS,
)

@Composable
private fun DockTabId.toLocalizedDestination(): NavDockDestination = when (this) {
    DockTabId.WORKSPACE -> NavDockDestination(
        route = Routes.WORKSPACE,
        label = localizedLabel(),
        icon = Icons.Outlined.AutoAwesome,
        selectedIcon = Icons.Rounded.AutoAwesome,
    )
    DockTabId.STATS -> NavDockDestination(
        route = Routes.STATS,
        label = localizedLabel(),
        icon = Icons.Outlined.BarChart,
        selectedIcon = Icons.Rounded.BarChart,
    )
    DockTabId.PLUGINS -> NavDockDestination(
        route = Routes.PLUGINS,
        label = localizedLabel(),
        icon = Icons.Outlined.Extension,
        selectedIcon = Icons.Rounded.Extension,
    )
    DockTabId.KEYS -> NavDockDestination(
        route = Routes.KEYS,
        label = localizedLabel(),
        icon = Icons.Outlined.Key,
        selectedIcon = Icons.Rounded.Key,
    )
    DockTabId.SETTINGS -> NavDockDestination(
        route = Routes.SETTINGS,
        label = localizedLabel(),
        icon = Icons.Outlined.Tune,
        selectedIcon = Icons.Rounded.Tune,
    )
}

@Composable
fun AntigravityApp(
    repository: AppSettingsRepository,
    vault: VaultRepository,
    pricingRepo: ModelPricingRepository,
    onSystemBarDarkThemeChanged: (Boolean) -> Unit,
    approvalReviewId: String?,
    onApprovalReviewOpened: () -> Unit,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val prefs by repository.state.collectAsStateWithLifecycle(initialValue = AppPreferencesState())
    val vaultSnapshot by vault.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    val docsRepo = remember(context) {
        WorkspaceDocsRepository(context.applicationContext)
    }
    val harness = remember(context, vault, pricingRepo, docsRepo) {
        DirectApiHarnessBackend(context.applicationContext, vault, pricingRepo, docsRepo)
    }

    val localizedResources = remember(context, configuration, prefs.workspace.appLanguage) {
        AppLocaleManager.createLocalizedResources(context, prefs.workspace.appLanguage)
    }

    LaunchedEffect(vault, localizedResources) {
        vault.storageNotices.collect { message ->
            android.widget.Toast.makeText(context, localizedResources.getString(message), android.widget.Toast.LENGTH_LONG).show()
        }
    }

    val isDarkTheme = resolveDarkTheme(prefs.theme)
    DisposableEffect(isDarkTheme) {
        onSystemBarDarkThemeChanged(isDarkTheme)
        onDispose {}
    }

    val boundSessionProvider = vaultSnapshot.resolveSessionCard(vaultSnapshot.activeSession)?.provider
    val reducedMotion = prefs.theme.motionStyle == MotionStyle.REDUCED
    val tabDur = if (reducedMotion) 120 else 280
    val pushDur = if (reducedMotion) 130 else 300
    val popDur = if (reducedMotion) 120 else 260

    CompositionLocalProvider(
        LocalAppLanguage provides prefs.workspace.appLanguage,
        LocalLocalizedResources provides localizedResources,
    ) {
        AntigravityTheme(
            config = prefs.theme,
            visual = prefs.visual,
            activeProvider = boundSessionProvider,
        ) {
            val navController = rememberNavController()
            val backStackEntry by navController.currentBackStackEntryAsState()
            val currentRoute = backStackEntry?.destination?.route ?: Routes.WORKSPACE
            val isImeVisible = WindowInsets.ime.getBottom(density) > 0
            val showDock = currentRoute in topLevelRoutes && !isImeVisible
            val scheme = MaterialTheme.colorScheme

            val dockDestinations = prefs.layout.visibleDockTabs.map { it.toLocalizedDestination() }
            val tabIndexMap = remember(dockDestinations) {
                dockDestinations.mapIndexed { idx, d -> d.route to idx }.toMap()
            }

            fun tabDirection(from: String?, to: String?): Int {
                val fromIdx = tabIndexMap[from] ?: return 0
                val toIdx = tabIndexMap[to] ?: return 0
                return when {
                    toIdx > fromIdx -> 1
                    toIdx < fromIdx -> -1
                    else -> 0
                }
            }

            fun navigateTopLevel(route: String) {
                navController.navigate(route) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                }
            }

            LaunchedEffect(approvalReviewId, backStackEntry) {
                if (approvalReviewId != null && backStackEntry != null) {
                    if (currentRoute != Routes.WORKSPACE) navigateTopLevel(Routes.WORKSPACE)
                    onApprovalReviewOpened()
                }
            }

            var welcome by remember { mutableStateOf(!ReleasePrivacy.hasSeenWelcome(context)) }
            if (welcome) {
                fun finishWelcome() {
                    ReleasePrivacy.sawWelcome(context)
                    welcome = false
                }
                PrivacyDialog(
                    title = tr(R.string.release_welcome_title),
                    detail = tr(R.string.release_welcome_body),
                    confirm = tr(R.string.release_configure),
                    cancel = tr(R.string.release_browse),
                    onConfirm = { finishWelcome(); navigateTopLevel(Routes.KEYS) },
                    onDismiss = { finishWelcome() },
                )
            }

            val subPageEnter = {
                if (reducedMotion) {
                    fadeIn(tween(pushDur))
                } else {
                    slideInHorizontally(tween(pushDur, easing = FastOutSlowInEasing)) { (it * 0.24f).toInt() } +
                        scaleIn(tween(pushDur, easing = FastOutSlowInEasing), initialScale = 0.97f) +
                        fadeIn(tween(220))
                }
            }
            val subPagePopExit = {
                if (reducedMotion) {
                    fadeOut(tween(popDur))
                } else {
                    slideOutHorizontally(tween(popDur, easing = FastOutSlowInEasing)) { (it * 0.26f).toInt() } +
                        scaleOut(tween(popDur, easing = FastOutSlowInEasing), targetScale = 0.95f) +
                        fadeOut(tween(190))
                }
            }

            Surface(
                modifier = Modifier.fillMaxSize(),
                color = scheme.background,
                contentColor = scheme.onBackground,
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    AppBackdropLayer(
                        visual = prefs.visual,
                        auroraEnabled = prefs.theme.auroraBackdrop,
                        isDark = isDarkTheme,
                        isOnWorkspace = currentRoute == Routes.WORKSPACE,
                    )

                    NavHost(
                        navController = navController,
                        startDestination = Routes.WORKSPACE,
                        enterTransition = {
                            val dir = tabDirection(initialState.destination.route, targetState.destination.route)
                            when {
                                reducedMotion || dir == 0 -> fadeIn(tween(tabDur))
                                else -> slideInHorizontally(tween(tabDur, easing = FastOutSlowInEasing)) {
                                    (it * 0.08f * dir).toInt()
                                } + scaleIn(tween(tabDur, easing = FastOutSlowInEasing), initialScale = 0.98f) +
                                    fadeIn(tween(220))
                            }
                        },
                        exitTransition = {
                            val target = targetState.destination.route
                            val isSubPagePush = target != null && target !in topLevelRoutes
                            if (isSubPagePush && !reducedMotion) {
                                slideOutHorizontally(tween(pushDur, easing = FastOutSlowInEasing)) { -(it * 0.12f).toInt() } +
                                    scaleOut(tween(pushDur, easing = FastOutSlowInEasing), targetScale = 0.95f) +
                                    fadeOut(tween(210))
                            } else {
                                val dir = tabDirection(initialState.destination.route, target)
                                when {
                                    reducedMotion || dir == 0 -> fadeOut(tween(170))
                                    else -> slideOutHorizontally(tween(tabDur, easing = FastOutSlowInEasing)) {
                                        -(it * 0.08f * dir).toInt()
                                    } + fadeOut(tween(170))
                                }
                            }
                        },
                        popEnterTransition = {
                            val source = initialState.destination.route
                            val returningFromSubPage = source != null && source !in topLevelRoutes
                            if (returningFromSubPage && !reducedMotion) {
                                slideInHorizontally(tween(popDur, easing = FastOutSlowInEasing)) { -(it * 0.12f).toInt() } +
                                    scaleIn(tween(popDur, easing = FastOutSlowInEasing), initialScale = 0.95f) +
                                    fadeIn(tween(220))
                            } else {
                                fadeIn(tween(200))
                            }
                        },
                        popExitTransition = {
                            fadeOut(tween(160))
                        },
                    ) {
                        composable(Routes.WORKSPACE) {
                            ChatWorkspaceScreen(
                                prefs = prefs,
                                vaultSnapshot = vaultSnapshot,
                                vault = vault,
                                pricingRepo = pricingRepo,
                                docsRepo = docsRepo,
                                harness = harness,
                                isDarkTheme = isDarkTheme,
                                onUpdateLayout = { transform ->
                                    scope.launch {
                                        val prevPerm = prefs.layout.defaultPermissionTemplate
                                        val next = repository.updateLayout(transform)
                                        if (next.defaultPermissionTemplate != prevPerm) {
                                            vault.syncEmptySessionsPermission(next.defaultPermissionTemplate)
                                        }
                                    }
                                },
                                onUpdateVisual = { transform -> scope.launch { repository.updateVisual(transform) } },
                                onUpdateWorkspace = { transform -> scope.launch { repository.updateWorkspace(transform) } },
                                onNavigateKeys = { navigateTopLevel(Routes.KEYS) },
                            )
                        }

                        composable(Routes.STATS) {
                            UsageStatsScreen(
                                vaultSnapshot = vaultSnapshot,
                                layout = prefs.layout,
                                isDarkTheme = isDarkTheme,
                                onUpdateLayout = { transform -> scope.launch { repository.updateLayout(transform) } },
                            )
                        }

                        composable(Routes.PLUGINS) {
                            PluginsScreen(
                                vaultSnapshot = vaultSnapshot,
                                vault = vault,
                                docsRepo = docsRepo,
                            )
                        }

                        composable(Routes.KEYS) {
                            ApiKeysScreen(
                                vaultSnapshot = vaultSnapshot,
                                vault = vault,
                                pricingRepo = pricingRepo,
                            )
                        }

                        composable(Routes.SETTINGS) {
                            SettingsHubScreen(
                                prefs = prefs,
                                vaultSnapshot = vaultSnapshot,
                                onOpenPrivacy = { navController.navigate(Routes.SETTINGS_PRIVACY) { launchSingleTop = true } },
                                onOpenThemeStudio = { navController.navigate(Routes.SETTINGS_THEME) },
                                onOpenVisualStudio = { navController.navigate(Routes.SETTINGS_VISUAL) },
                                onOpenLayoutStudio = { navController.navigate(Routes.SETTINGS_LAYOUT) },
                                onOpenLanguageSettings = { navController.navigate(Routes.SETTINGS_LANGUAGE) },
                                onOpenStats = { navigateTopLevel(Routes.STATS) },
                                onOpenKeys = { navigateTopLevel(Routes.KEYS) },
                                onOpenPlugins = { navigateTopLevel(Routes.PLUGINS) },
                                onOpenAcpPreview = { navController.navigate(Routes.SETTINGS_ACP_PREVIEW) },
                            )
                        }

                    composable(
                        route = Routes.SETTINGS_PRIVACY,
                        enterTransition = { subPageEnter() },
                        popExitTransition = { subPagePopExit() },
                    ) {
                        PrivacySettingsScreen(onBack = { navController.popBackStack() })
                    }

                    composable(
                        route = Routes.SETTINGS_THEME,
                        enterTransition = { subPageEnter() },
                        popExitTransition = { subPagePopExit() },
                    ) {
                        ThemeStudioScreen(
                            themeConfig = prefs.theme,
                            isDarkTheme = isDarkTheme,
                            onUpdateTheme = { transform -> scope.launch { repository.updateTheme(transform) } },
                            onBack = { navController.popBackStack() },
                        )
                    }

                    composable(
                        route = Routes.SETTINGS_VISUAL,
                        enterTransition = { subPageEnter() },
                        popExitTransition = { subPagePopExit() },
                    ) {
                        VisualStudioScreen(
                            visual = prefs.visual,
                            onUpdateVisual = { transform -> scope.launch { repository.updateVisual(transform) } },
                            onApplyExtractedSeed = { transform ->
                                scope.launch {
                                    repository.updateTheme { cur ->
                                        transform(cur).copy(autoMatchProviderTheme = false)
                                    }
                                }
                            },
                            onBack = { navController.popBackStack() },
                        )
                    }

                    composable(
                        route = Routes.SETTINGS_LAYOUT,
                        enterTransition = { subPageEnter() },
                        popExitTransition = { subPagePopExit() },
                    ) {
                        LayoutStudioScreen(
                            layout = prefs.layout,
                            onUpdateLayout = { transform ->
                                scope.launch {
                                    val prevPerm = prefs.layout.defaultPermissionTemplate
                                    val next = repository.updateLayout(transform)
                                    if (next.defaultPermissionTemplate != prevPerm) {
                                        vault.syncEmptySessionsPermission(next.defaultPermissionTemplate)
                                    }
                                }
                            },
                            onBack = { navController.popBackStack() },
                        )
                    }

                    composable(
                        route = Routes.SETTINGS_LANGUAGE,
                        enterTransition = { subPageEnter() },
                        popExitTransition = { subPagePopExit() },
                    ) {
                        LanguageSettingsScreen(
                            selectedLanguage = prefs.workspace.appLanguage,
                            onSelectLanguage = { lang ->
                                scope.launch {
                                    repository.updateWorkspace { it.copy(appLanguage = lang) }
                                    AppLocaleManager.syncSystemAppLocales(context, lang)
                                }
                            },
                            onBack = { navController.popBackStack() },
                        )
                    }

                    composable(
                        route = Routes.SETTINGS_ACP_PREVIEW,
                        enterTransition = { subPageEnter() },
                        popExitTransition = { subPagePopExit() },
                    ) {
                        AcpPreviewScreen(
                            workspace = prefs.workspace,
                            isDarkTheme = isDarkTheme,
                            onUpdateWorkspace = { transform -> scope.launch { repository.updateWorkspace(transform) } },
                            onBack = { navController.popBackStack() },
                        )
                    }
                }

                AnimatedVisibility(
                    visible = showDock,
                    modifier = Modifier.align(Alignment.BottomCenter),
                    enter = slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(180)),
                    exit = slideOutVertically(tween(180, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(130)),
                ) {
                    FloatingNavDock(
                        destinations = dockDestinations,
                        selectedRoute = currentRoute,
                        compactIconOnly = prefs.layout.compactDockIconsOnly,
                        onSelect = { dest -> navigateTopLevel(dest.route) },
                    )
                }
            }
        }
    }
}
}
