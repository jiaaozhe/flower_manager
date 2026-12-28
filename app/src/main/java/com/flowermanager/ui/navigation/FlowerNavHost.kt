package com.flowermanager.ui.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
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
import com.flowermanager.ui.screens.settings.SettingsScreen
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

private const val DETAIL_ANIM_MS = 180

@Composable
fun FlowerNavHost(container: AppContainer) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val snapshot by container.repository.snapshot.collectAsState()
    val availableUpdate by container.updateManager.availableUpdate.collectAsState()

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val isTopLevel = currentRoute in setOf(
        Routes.DASHBOARD,
        Routes.GALLERY,
        Routes.FERTILIZERS,
        Routes.SETTINGS,
    )
    val showFab = currentRoute == Routes.DASHBOARD || currentRoute == Routes.GALLERY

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
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (isTopLevel) {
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
        },
        floatingActionButton = {
            if (showFab) {
                FloatingActionButton(
                    onClick = { navController.navigate(Routes.PLANT_NEW) },
                    containerColor = GardenColors.Primary,
                    contentColor = GardenColors.OnPrimary,
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = "添加植物")
                }
            }
        },
    ) { innerPadding ->
        // 顶部 Tab 零延迟瞬切，彻底替代 Navigation Compose 默认 700ms 拖沓淡入淡出
        NavHost(
            navController = navController,
            startDestination = Routes.DASHBOARD,
            enterTransition = { EnterTransition.None },
            exitTransition = { ExitTransition.None },
            popEnterTransition = { EnterTransition.None },
            popExitTransition = { ExitTransition.None },
            modifier = Modifier.padding(innerPadding),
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
                    onMessage = showMessage,
                )
            }

            composable(
                route = Routes.PLANT_NEW,
                enterTransition = { slideInHorizontally(tween(DETAIL_ANIM_MS)) { it / 5 } + fadeIn(tween(DETAIL_ANIM_MS)) },
                exitTransition = { fadeOut(tween(120)) },
                popEnterTransition = { EnterTransition.None },
                popExitTransition = { slideOutHorizontally(tween(DETAIL_ANIM_MS)) { it / 5 } + fadeOut(tween(DETAIL_ANIM_MS)) },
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
                enterTransition = { slideInHorizontally(tween(DETAIL_ANIM_MS)) { it / 5 } + fadeIn(tween(DETAIL_ANIM_MS)) },
                exitTransition = { fadeOut(tween(120)) },
                popEnterTransition = { EnterTransition.None },
                popExitTransition = { slideOutHorizontally(tween(DETAIL_ANIM_MS)) { it / 5 } + fadeOut(tween(DETAIL_ANIM_MS)) },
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
                enterTransition = { slideInHorizontally(tween(DETAIL_ANIM_MS)) { it / 5 } + fadeIn(tween(DETAIL_ANIM_MS)) },
                exitTransition = { fadeOut(tween(120)) },
                popEnterTransition = { EnterTransition.None },
                popExitTransition = { slideOutHorizontally(tween(DETAIL_ANIM_MS)) { it / 5 } + fadeOut(tween(DETAIL_ANIM_MS)) },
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
