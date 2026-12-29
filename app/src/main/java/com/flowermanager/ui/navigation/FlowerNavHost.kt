package com.flowermanager.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.LocalFlorist
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.flowermanager.AppContainer
import com.flowermanager.ui.components.GardenMotion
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
)

private val TOP_TABS = listOf(
    TopTab(Routes.DASHBOARD, "概览", Icons.Outlined.Dashboard),
    TopTab(Routes.GALLERY, "植物", Icons.Outlined.LocalFlorist),
    TopTab(Routes.FERTILIZERS, "肥料", Icons.Outlined.Science),
    TopTab(Routes.SETTINGS, "设置", Icons.Outlined.Settings),
)

private val TOP_LEVEL_ROUTES = setOf(
    Routes.DASHBOARD,
    Routes.GALLERY,
    Routes.FERTILIZERS,
    Routes.SETTINGS,
)

private fun tabEnter(): EnterTransition =
    fadeIn(tween(GardenMotion.TAB_FADE_MS, easing = GardenMotion.SoftDecelerate))

private fun tabExit(): ExitTransition =
    fadeOut(tween(130, easing = GardenMotion.SoftStandard))

private fun pushEnter(): EnterTransition =
    slideInHorizontally(tween(GardenMotion.PAGE_ENTER_MS, easing = GardenMotion.SoftDecelerate)) { it / 8 } +
        fadeIn(tween(GardenMotion.PAGE_ENTER_MS, easing = GardenMotion.SoftDecelerate))

private fun pushExit(): ExitTransition =
    slideOutHorizontally(tween(GardenMotion.PAGE_EXIT_MS, easing = GardenMotion.SoftStandard)) { -it / 16 } +
        fadeOut(tween(GardenMotion.PAGE_EXIT_MS, easing = GardenMotion.SoftStandard))

private fun popEnter(): EnterTransition =
    slideInHorizontally(tween(GardenMotion.PAGE_ENTER_MS, easing = GardenMotion.SoftDecelerate)) { -it / 16 } +
        fadeIn(tween(GardenMotion.PAGE_ENTER_MS, easing = GardenMotion.SoftDecelerate))

private fun popExit(): ExitTransition =
    slideOutHorizontally(tween(GardenMotion.PAGE_EXIT_MS, easing = GardenMotion.SoftStandard)) { it / 8 } +
        fadeOut(tween(GardenMotion.PAGE_EXIT_MS, easing = GardenMotion.SoftStandard))

private fun modalEnter(): EnterTransition =
    slideInVertically(tween(GardenMotion.PAGE_ENTER_MS, easing = GardenMotion.SoftDecelerate)) { it / 14 } +
        fadeIn(tween(GardenMotion.PAGE_ENTER_MS, easing = GardenMotion.SoftDecelerate))

private fun modalExit(): ExitTransition =
    slideOutVertically(tween(GardenMotion.PAGE_EXIT_MS, easing = GardenMotion.SoftStandard)) { it / 16 } +
        fadeOut(tween(GardenMotion.PAGE_EXIT_MS, easing = GardenMotion.SoftStandard))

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

    var galleryBatchMode by remember { mutableStateOf(false) }
    LaunchedEffect(currentRoute) {
        if (currentRoute != Routes.GALLERY && galleryBatchMode) {
            galleryBatchMode = false
        }
    }

    val showFab = currentRoute == Routes.DASHBOARD ||
        (currentRoute == Routes.GALLERY && !galleryBatchMode)

    val snackbarBottomPadding by animateDpAsState(
        targetValue = if (isTopLevel) 84.dp else 12.dp,
        animationSpec = tween(220, easing = GardenMotion.SoftDecelerate),
        label = "snackbarBottom",
    )

    val showMessage: (String) -> Unit = remember(snackbarHostState, scope) {
        { msg ->
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(msg)
            }
        }
    }

    // 全屏容器承载 NavHost，底栏与 FAB 柔和浮层显隐，切页时彻底消除视口高度跳变
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(GardenColors.Background),
    ) {
        NavHost(
            navController = navController,
            startDestination = Routes.DASHBOARD,
            enterTransition = {
                if (targetState.destination.route in TOP_LEVEL_ROUTES &&
                    initialState.destination.route in TOP_LEVEL_ROUTES
                ) {
                    tabEnter()
                } else {
                    pushEnter()
                }
            },
            exitTransition = {
                if (targetState.destination.route in TOP_LEVEL_ROUTES &&
                    initialState.destination.route in TOP_LEVEL_ROUTES
                ) {
                    tabExit()
                } else {
                    pushExit()
                }
            },
            popEnterTransition = {
                if (targetState.destination.route in TOP_LEVEL_ROUTES &&
                    initialState.destination.route in TOP_LEVEL_ROUTES
                ) {
                    tabEnter()
                } else {
                    popEnter()
                }
            },
            popExitTransition = {
                if (targetState.destination.route in TOP_LEVEL_ROUTES &&
                    initialState.destination.route in TOP_LEVEL_ROUTES
                ) {
                    tabExit()
                } else {
                    popExit()
                }
            },
            modifier = Modifier.fillMaxSize(),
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
                    onBatchModeChange = { galleryBatchMode = it },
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
                exitTransition = { fadeOut(tween(180)) },
                popEnterTransition = { fadeIn(tween(200)) },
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
                exitTransition = { fadeOut(tween(180)) },
                popEnterTransition = { fadeIn(tween(200)) },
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

        // Bottom Navigation Bar (v0.1 style, soft slide/fade so sub-page transitions never jump)
        AnimatedVisibility(
            visible = isTopLevel,
            enter = fadeIn(tween(220, easing = GardenMotion.SoftDecelerate)) +
                slideInVertically(tween(240, easing = GardenMotion.SoftDecelerate)) { it / 2 },
            exit = fadeOut(tween(170, easing = GardenMotion.SoftStandard)) +
                slideOutVertically(tween(190, easing = GardenMotion.SoftStandard)) { it / 2 },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column {
                HorizontalDivider(thickness = 0.5.dp, color = GardenColors.Border)
                NavigationBar(
                    containerColor = GardenColors.Surface,
                    contentColor = GardenColors.TextPrimary,
                    tonalElevation = 0.dp,
                ) {
                    TOP_TABS.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (!selected) {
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
                            icon = {
                                if (tab.route == Routes.SETTINGS && availableUpdate != null) {
                                    BadgedBox(
                                        badge = { Badge(containerColor = GardenColors.Primary) },
                                    ) {
                                        Icon(tab.icon, contentDescription = tab.label)
                                    }
                                } else {
                                    Icon(tab.icon, contentDescription = tab.label)
                                }
                            },
                            label = { Text(tab.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = GardenColors.Primary,
                                selectedTextColor = GardenColors.Primary,
                                indicatorColor = GardenColors.PrimarySoft,
                                unselectedIconColor = GardenColors.TextMuted,
                                unselectedTextColor = GardenColors.TextMuted,
                            ),
                        )
                    }
                }
            }
        }

        // Forest-green FAB (v0.1 style, gently fades/scales instead of snapping)
        AnimatedVisibility(
            visible = showFab,
            enter = fadeIn(tween(200, easing = GardenMotion.SoftDecelerate)) +
                scaleIn(tween(220, easing = GardenMotion.SoftDecelerate), initialScale = 0.9f),
            exit = fadeOut(tween(150, easing = GardenMotion.SoftStandard)) +
                scaleOut(tween(150, easing = GardenMotion.SoftStandard), targetScale = 0.9f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 16.dp, bottom = 96.dp),
        ) {
            FloatingActionButton(
                onClick = { navController.navigate(Routes.PLANT_NEW) },
                containerColor = GardenColors.Primary,
                contentColor = GardenColors.OnPrimary,
            ) {
                Icon(Icons.Outlined.Add, contentDescription = "添加植物")
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = snackbarBottomPadding),
        )
    }
}
