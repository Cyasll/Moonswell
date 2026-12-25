package com.moonswell.app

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
import androidx.compose.foundation.layout.fillMaxSize
import com.moonswell.app.ui.components.behindIme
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
import com.moonswell.app.security.ReleasePrivacy
import com.moonswell.app.ui.components.PrivacyDialog
import com.moonswell.app.ui.i18n.tr
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.Lifecycle
import com.moonswell.app.update.UpdateManager
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.moonswell.app.data.AppPreferencesState
import com.moonswell.app.data.AppSettingsRepository
import com.moonswell.app.data.DockTabId
import com.moonswell.app.data.ModelPricingRepository
import com.moonswell.app.data.MotionStyle
import com.moonswell.app.ui.theme.MotionTiming
import com.moonswell.app.data.VaultRepository
import com.moonswell.app.data.setEditBehavior
import com.moonswell.app.data.WorkspaceDocsRepository
import com.moonswell.app.harness.DirectApiHarnessBackend
import com.moonswell.app.ui.components.AppBackdropLayer
import com.moonswell.app.ui.components.FloatingNavDock
import com.moonswell.app.ui.components.LocalAppWindow
import com.moonswell.app.ui.components.WindowLayout
import com.moonswell.app.ui.components.NavDockDestination
import com.moonswell.app.ui.i18n.AppLocaleManager
import com.moonswell.app.ui.i18n.LocalAppLanguage
import com.moonswell.app.ui.i18n.LocalLocalizedResources
import com.moonswell.app.ui.i18n.localizedLabel
import com.moonswell.app.ui.screens.ApiKeysScreen
import com.moonswell.app.ui.screens.ChatWorkspaceScreen
import com.moonswell.app.ui.screens.LanguageSettingsScreen
import com.moonswell.app.ui.screens.AppearanceGroup
import com.moonswell.app.ui.screens.AppearanceScreen
import com.moonswell.app.ui.screens.ChatBehaviorScreen
import com.moonswell.app.ui.screens.PluginsScreen
import com.moonswell.app.ui.screens.PrivacySettingsScreen
import com.moonswell.app.ui.screens.SettingsHubScreen
import com.moonswell.app.ui.screens.UsageStatsScreen
import com.moonswell.app.ui.theme.MoonswellTheme
import com.moonswell.app.ui.theme.resolveDarkTheme
import kotlinx.coroutines.launch

private object Routes {
    const val WORKSPACE = "workspace"
    const val STATS = "stats"
    const val PLUGINS = "plugins"
    const val KEYS = "keys"
    const val SETTINGS = "settings"

    const val SETTINGS_PRIVACY = "settings/privacy"
    const val SETTINGS_APPEARANCE = "settings/appearance"
    const val SETTINGS_CHAT = "settings/chat"
    const val SETTINGS_THEME = "settings/theme"
    const val SETTINGS_VISUAL = "settings/visual"
    const val SETTINGS_LAYOUT = "settings/layout"
    const val SETTINGS_LANGUAGE = "settings/language"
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
fun MoonswellApp(
    repository: AppSettingsRepository,
    vault: VaultRepository,
    pricingRepo: ModelPricingRepository,
    onSystemBarDarkThemeChanged: (Boolean) -> Unit,
    approvalReviewId: String?,
    onApprovalReviewOpened: () -> Unit,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val prefs by repository.state.collectAsStateWithLifecycle(initialValue = AppPreferencesState())
    val vaultSnapshot by vault.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    val docsRepo = remember(context) {
        WorkspaceDocsRepository(context.applicationContext)
    }
    val harness = remember(context, vault, pricingRepo, docsRepo) {
        DirectApiHarnessBackend(context.applicationContext, vault, pricingRepo, docsRepo)
    }

    androidx.compose.runtime.LaunchedEffect(prefs.workspace.appLanguage) {
        com.moonswell.app.system.AgentForegroundService.refreshPhoneStatus()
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

    val boundSessionProvider = if (vaultSnapshot.activeSession?.remoteDeviceId != null)
        com.moonswell.app.data.ProviderType.OPENAI else vaultSnapshot.resolveSessionCard(vaultSnapshot.activeSession)?.provider
    val reducedMotion = prefs.theme.motionStyle == MotionStyle.REDUCED
    val tabDur = MotionTiming.page(prefs.theme.motionStyle)
    val pushDur = tabDur
    val popDur = if (reducedMotion) MotionTiming.QUIET else 280

    CompositionLocalProvider(
        LocalAppLanguage provides prefs.workspace.appLanguage,
        LocalLocalizedResources provides localizedResources,
    ) {
        MoonswellTheme(
            config = prefs.theme,
            visual = prefs.visual,
            activeProvider = boundSessionProvider,
        ) {
            val navController = rememberNavController()
            val backStackEntry by navController.currentBackStackEntryAsState()
            val currentRoute = backStackEntry?.destination?.route ?: Routes.WORKSPACE
            var drawerVisible by remember { mutableStateOf(false) }
            val showDock = currentRoute in topLevelRoutes && !(drawerVisible && currentRoute == Routes.WORKSPACE)
            val scheme = MaterialTheme.colorScheme

            val updates = remember { UpdateManager.get(context) }
            val release by updates.state.collectAsStateWithLifecycle()
            val badge = release.notify
            val dockDestinations = prefs.layout.visibleDockTabs.map {
                val destination = it.toLocalizedDestination()
                if (it == DockTabId.SETTINGS && badge) destination.copy(badge = tr(R.string.update_badge)) else destination
            }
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
            val owner = LocalLifecycleOwner.current
            LaunchedEffect(updates, owner, welcome) {
                if (!welcome) owner.repeatOnLifecycle(Lifecycle.State.STARTED) { updates.whileVisible() }
            }
            if (welcome) {
                fun finishWelcome() {
                    ReleasePrivacy.sawWelcome(context)
                    welcome = false
                }
                PrivacyDialog(
                    title = tr(R.string.release_welcome_title),
                    detail = tr(if (BuildConfig.COMPUTER_PREVIEW) R.string.preview_welcome else R.string.release_welcome_body),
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

                    WindowLayout(
                        onChat = currentRoute == Routes.WORKSPACE,
                        navigation = currentRoute in topLevelRoutes,
                        destinations = dockDestinations, selected = currentRoute,
                        onSelect = { navigateTopLevel(it.route) },
                    ) {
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
                                    reducedMotion || dir == 0 -> fadeOut(tween(minOf(tabDur, MotionTiming.CHANGE)))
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
                                fadeIn(tween(minOf(popDur, 200)))
                            }
                        },
                        popExitTransition = {
                            fadeOut(tween(minOf(popDur, 160)))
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
                                onDrawerVisibility = { drawerVisible = it },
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
                                onOpenAppearance = { navController.navigate(Routes.SETTINGS_LAYOUT) { launchSingleTop = true } },
                                onUpdateWorkspace = { transform -> scope.launch { repository.updateWorkspace(transform) } },
                                onNavigateKeys = { navigateTopLevel(Routes.KEYS) },
                            )
                        }

                        composable(Routes.STATS) {
                            UsageStatsScreen(
                                vaultSnapshot = vaultSnapshot,
                                isDarkTheme = isDarkTheme,
                                onStartChat = { navigateTopLevel(Routes.WORKSPACE) },
                                onPricing = { navigateTopLevel(Routes.KEYS) },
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
                                onOpenChat = { navigateTopLevel(Routes.WORKSPACE) },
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
                                onOpenAppearance = { navController.navigate(Routes.SETTINGS_APPEARANCE) { launchSingleTop = true } },
                                onOpenChatBehavior = { navController.navigate(Routes.SETTINGS_CHAT) { launchSingleTop = true } },
                                onOpenLanguageSettings = { navController.navigate(Routes.SETTINGS_LANGUAGE) },
                                onOpenStats = { navigateTopLevel(Routes.STATS) },
                                onOpenKeys = { navigateTopLevel(Routes.KEYS) },
                                onOpenPlugins = { navigateTopLevel(Routes.PLUGINS) },
                            )
                        }

                    composable(
                        route = Routes.SETTINGS_PRIVACY,
                        enterTransition = { subPageEnter() },
                        popExitTransition = { subPagePopExit() },
                    ) {
                        PrivacySettingsScreen(onBack = { navController.popBackStack() })
                    }

                    // Existing routes still resolve to the same preferences after process restoration.
                    mapOf(
                        Routes.SETTINGS_APPEARANCE to null,
                        Routes.SETTINGS_THEME to AppearanceGroup.COLORS,
                        Routes.SETTINGS_VISUAL to AppearanceGroup.TYPE,
                        Routes.SETTINGS_LAYOUT to AppearanceGroup.CHAT,
                    ).forEach { (destination, group) ->
                        composable(
                            route = destination,
                            enterTransition = { subPageEnter() },
                            popExitTransition = { subPagePopExit() },
                        ) {
                            AppearanceScreen(
                                prefs = prefs, isDark = isDarkTheme, initial = group,
                                onTheme = { update -> scope.launch { repository.updateTheme(update) } },
                                onVisual = { update ->
                                    scope.launch {
                                        try {
                                            repository.updateVisual(update)
                                        } catch (_: java.io.IOException) {
                                            android.widget.Toast.makeText(context,
                                                localizedResources.getString(R.string.appearance_save_failed),
                                                android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                onLayout = { update -> scope.launch { repository.updateLayout(update) } },
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }
                    composable(
                        route = Routes.SETTINGS_CHAT,
                        enterTransition = { subPageEnter() },
                        popExitTransition = { subPagePopExit() },
                    ) {
                        ChatBehaviorScreen(
                            edit = vaultSnapshot.editBehavior, mode = prefs.layout.defaultPermissionTemplate,
                            onEdit = { vault.setEditBehavior(it) },
                            onMode = { choice ->
                                scope.launch {
                                    val next = repository.updateLayout { it.copy(defaultPermissionTemplate = choice) }
                                    vault.syncEmptySessionsPermission(next.defaultPermissionTemplate)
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
                }

                AnimatedVisibility(
                    visible = showDock && !LocalAppWindow.current.rail,
                    modifier = Modifier.align(Alignment.BottomCenter).behindIme(),
                    enter = if (reducedMotion) fadeIn(tween(90)) else slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(180)),
                    exit = if (reducedMotion) fadeOut(tween(90)) else slideOutVertically(tween(180, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(130)),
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
}
