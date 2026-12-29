package com.flowermanager.ui.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.LocalFlorist
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.LocalFlorist
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.flowermanager.AppContainer
import com.flowermanager.ui.screens.dashboard.DashboardScreen
import com.flowermanager.ui.screens.detail.PlantDetailScreen
import com.flowermanager.ui.screens.fertilizers.FertilizersScreen
import com.flowermanager.ui.screens.form.PlantFormScreen
import com.flowermanager.ui.screens.gallery.GalleryScreen
import com.flowermanager.ui.screens.settings.PhotoStagesScreen
import com.flowermanager.ui.screens.settings.ReminderSettingsScreen
import com.flowermanager.ui.screens.settings.SettingsScreen
import com.flowermanager.ui.screens.settings.WebDavBackupScreen
import com.flowermanager.ui.screens.settings.WebDavConfigScreen
import com.flowermanager.ui.theme.GardenColors
import kotlinx.coroutines.launch

private object Routes {
    const val DASHBOARD = "dashboard"
    const val GALLERY = "gallery"
    const val FERTILIZERS = "fertilizers"
    const val SETTINGS = "settings"

    const val PLANT_NEW = "plants/new"
    const val PLANT_DETAIL = "plants/{plantId}"
    const val PLANT_EDIT = "plants/{plantId}/edit"

    const val SETTINGS_WEBDAV = "settings/webdav"
    const val SETTINGS_WEBDAV_CONFIG = "settings/webdav/config"
    const val SETTINGS_REMINDER = "settings/reminder"
    const val SETTINGS_STAGES = "settings/stages"

    fun detail(plantId: Long) = "plants/$plantId"
    fun edit(plantId: Long) = "plants/$plantId/edit"
}

private data class TopTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
)

private val TOP_TABS = listOf(
    TopTab(Routes.DASHBOARD, "概览", Icons.Outlined.Dashboard, Icons.Filled.Dashboard),
    TopTab(Routes.GALLERY, "植物", Icons.Outlined.LocalFlorist, Icons.Filled.LocalFlorist),
    TopTab(Routes.FERTILIZERS, "肥料", Icons.Outlined.Science, Icons.Filled.Science),
    TopTab(Routes.SETTINGS, "设置", Icons.Outlined.Settings, Icons.Filled.Settings),
)

private val TOP_LEVEL_ROUTES = setOf(
    Routes.DASHBOARD,
    Routes.GALLERY,
    Routes.FERTILIZERS,
    Routes.SETTINGS,
)

private const val PUSH_MS = 260
private const val POP_MS = 240

private fun pushEnter(): EnterTransition =
    slideInHorizontally(tween(PUSH_MS, easing = FastOutSlowInEasing)) { it }

private fun pushExit(): ExitTransition =
    slideOutHorizontally(tween(PUSH_MS, easing = FastOutSlowInEasing)) { -it / 4 } +
        fadeOut(tween(PUSH_MS), targetAlpha = 0.88f)

private fun popEnter(): EnterTransition =
    slideInHorizontally(tween(POP_MS, easing = FastOutSlowInEasing)) { -it / 4 } +
        fadeIn(tween(POP_MS), initialAlpha = 0.88f)

private fun popExit(): ExitTransition =
    slideOutHorizontally(tween(POP_MS, easing = FastOutSlowInEasing)) { it }

private fun modalEnter(): EnterTransition =
    slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it / 3 } +
        fadeIn(tween(220))

private fun modalExit(): ExitTransition =
    slideOutVertically(tween(220, easing = FastOutSlowInEasing)) { it / 3 } +
        fadeOut(tween(180))

@Composable
fun FlowerNavHost(container: AppContainer) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val snapshot by container.repository.snapshot.collectAsState()
    val availableUpdate by container.updateManager.availableUpdate.collectAsState()

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val isTopLevel = currentRoute in TOP_LEVEL_ROUTES

    val showMessage: (String) -> Unit = remember(snackbarHostState, scope) {
        { msg ->
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(msg)
            }
        }
    }

    Scaffold(
        containerColor = GardenColors.Background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = if (isTopLevel) Modifier else Modifier.navigationBarsPadding(),
            )
        },
        bottomBar = {
            if (isTopLevel) {
                NativeBottomTabBar(
                    tabs = TOP_TABS,
                    currentRoute = currentRoute,
                    showSettingsBadge = availableUpdate != null,
                    onSelect = { tab ->
                        if (currentRoute != tab.route) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            navController.navigate(tab.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    },
                )
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.DASHBOARD,
            enterTransition = {
                if (targetState.destination.route in TOP_LEVEL_ROUTES &&
                    initialState.destination.route in TOP_LEVEL_ROUTES
                ) {
                    EnterTransition.None
                } else {
                    pushEnter()
                }
            },
            exitTransition = {
                if (targetState.destination.route in TOP_LEVEL_ROUTES &&
                    initialState.destination.route in TOP_LEVEL_ROUTES
                ) {
                    ExitTransition.None
                } else {
                    pushExit()
                }
            },
            popEnterTransition = {
                if (targetState.destination.route in TOP_LEVEL_ROUTES &&
                    initialState.destination.route in TOP_LEVEL_ROUTES
                ) {
                    EnterTransition.None
                } else {
                    popEnter()
                }
            },
            popExitTransition = {
                if (targetState.destination.route in TOP_LEVEL_ROUTES &&
                    initialState.destination.route in TOP_LEVEL_ROUTES
                ) {
                    ExitTransition.None
                } else {
                    popExit()
                }
            },
            modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding()),
        ) {
            composable(Routes.DASHBOARD) {
                DashboardScreen(
                    container = container,
                    snapshot = snapshot,
                    onOpenPlant = { id -> navController.navigate(Routes.detail(id)) },
                    onAddPlant = { navController.navigate(Routes.PLANT_NEW) },
                    onMessage = showMessage,
                )
            }

            composable(Routes.GALLERY) {
                GalleryScreen(
                    container = container,
                    snapshot = snapshot,
                    onOpenPlant = { id -> navController.navigate(Routes.detail(id)) },
                    onAddPlant = { navController.navigate(Routes.PLANT_NEW) },
                    onMessage = showMessage,
                )
            }

            composable(Routes.FERTILIZERS) {
                FertilizersScreen(
                    container = container,
                    snapshot = snapshot,
                    onMessage = showMessage,
                )
            }

            composable(Routes.SETTINGS) {
                SettingsScreen(
                    container = container,
                    snapshot = snapshot,
                    onOpenWebDav = { navController.navigate(Routes.SETTINGS_WEBDAV) },
                    onOpenReminder = { navController.navigate(Routes.SETTINGS_REMINDER) },
                    onOpenPhotoStages = { navController.navigate(Routes.SETTINGS_STAGES) },
                    onMessage = showMessage,
                )
            }

            // Settings sub-pages (Level 2 & Level 3)
            composable(Routes.SETTINGS_WEBDAV) {
                WebDavBackupScreen(
                    container = container,
                    onBack = { navController.popBackStack() },
                    onOpenConfig = { navController.navigate(Routes.SETTINGS_WEBDAV_CONFIG) },
                    onMessage = showMessage,
                )
            }

            composable(Routes.SETTINGS_WEBDAV_CONFIG) {
                WebDavConfigScreen(
                    container = container,
                    onBack = { navController.popBackStack() },
                    onMessage = showMessage,
                )
            }

            composable(Routes.SETTINGS_REMINDER) {
                ReminderSettingsScreen(
                    container = container,
                    snapshot = snapshot,
                    onBack = { navController.popBackStack() },
                    onMessage = showMessage,
                )
            }

            composable(Routes.SETTINGS_STAGES) {
                PhotoStagesScreen(
                    container = container,
                    snapshot = snapshot,
                    onBack = { navController.popBackStack() },
                    onMessage = showMessage,
                )
            }

            // Plant detail & modal-style form screens
            composable(
                route = Routes.PLANT_NEW,
                enterTransition = { modalEnter() },
                exitTransition = { ExitTransition.None },
                popEnterTransition = { EnterTransition.None },
                popExitTransition = { modalExit() },
            ) {
                PlantFormScreen(
                    container = container,
                    snapshot = snapshot,
                    editPlantId = null,
                    onCancel = { navController.popBackStack() },
                    onSaved = { createdId ->
                        navController.navigate(Routes.detail(createdId)) {
                            popUpTo(Routes.PLANT_NEW) { inclusive = true }
                        }
                    },
                    onMessage = showMessage,
                )
            }

            composable(
                route = Routes.PLANT_DETAIL,
                arguments = listOf(navArgument("plantId") { type = NavType.LongType }),
            ) { entry ->
                val plantId = entry.arguments?.getLong("plantId") ?: -1L
                PlantDetailScreen(
                    container = container,
                    snapshot = snapshot,
                    plantId = plantId,
                    onBack = { navController.popBackStack() },
                    onEdit = { id -> navController.navigate(Routes.edit(id)) },
                    onDeleted = { navController.popBackStack() },
                    onMessage = showMessage,
                )
            }

            composable(
                route = Routes.PLANT_EDIT,
                arguments = listOf(navArgument("plantId") { type = NavType.LongType }),
                enterTransition = { modalEnter() },
                exitTransition = { ExitTransition.None },
                popEnterTransition = { EnterTransition.None },
                popExitTransition = { modalExit() },
            ) { entry ->
                val plantId = entry.arguments?.getLong("plantId") ?: -1L
                PlantFormScreen(
                    container = container,
                    snapshot = snapshot,
                    editPlantId = plantId,
                    onCancel = { navController.popBackStack() },
                    onSaved = { navController.popBackStack() },
                    onMessage = showMessage,
                )
            }
        }
    }
}

/**
 * 紧凑克制的原生 iOS / HyperOS 风格底部栏（56dp 内容高度 + 底部手势栏自然融合，无笨重药丸底框）。
 */
@Composable
private fun NativeBottomTabBar(
    tabs: List<TopTab>,
    currentRoute: String?,
    showSettingsBadge: Boolean,
    onSelect: (TopTab) -> Unit,
) {
    Surface(
        color = GardenColors.Surface,
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
        ) {
            HorizontalDivider(thickness = 0.5.dp, color = GardenColors.Border)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEach { tab ->
                    val selected = currentRoute == tab.route
                    val tint = if (selected) GardenColors.Primary else GardenColors.TextMuted
                    val interaction = remember { MutableInteractionSource() }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp)
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                                onClick = { onSelect(tab) },
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            val iconVector = if (selected) tab.selectedIcon else tab.icon
                            if (tab.route == Routes.SETTINGS && showSettingsBadge) {
                                BadgedBox(
                                    badge = { Badge(containerColor = GardenColors.Primary) },
                                ) {
                                    Icon(
                                        imageVector = iconVector,
                                        contentDescription = tab.label,
                                        tint = tint,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            } else {
                                Icon(
                                    imageVector = iconVector,
                                    contentDescription = tab.label,
                                    tint = tint,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = tint,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
            }
        }
    }
}
