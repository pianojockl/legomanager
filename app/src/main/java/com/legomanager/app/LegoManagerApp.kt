package com.legomanager.app

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.legomanager.app.data.LegoRepository
import com.legomanager.app.ui.StartCatalogGate
import com.legomanager.app.ui.appears.AppearsInScreen
import com.legomanager.app.ui.browse.BrowseScreen
import com.legomanager.app.ui.browse.CategorySetsScreen
import com.legomanager.app.ui.detail.SetDetailScreen
import com.legomanager.app.ui.home.HomeScreen
import com.legomanager.app.ui.missing.MissingPartsScreen
import com.legomanager.app.ui.missing.MissingViewModel
import com.legomanager.app.ui.missing.MissingViewModelFactory
import com.legomanager.app.ui.scanner.MinifigScannerScreen
import com.legomanager.app.ui.settings.SettingsScreen

@Composable
fun LegoManagerApp(repository: LegoRepository) {
    StartCatalogGate(repository) {
        val navController = rememberNavController()
        val missingViewModel: MissingViewModel = viewModel(
            factory = MissingViewModelFactory(repository),
        )
        val missingState by missingViewModel.uiState.collectAsStateWithLifecycle()
        val missingCount = missingState.parts.sumOf { it.missingQty }

        val navigateHome = {
            navController.navigate(ROUTE_HOME) {
                popUpTo(ROUTE_HOME) { inclusive = false }
                launchSingleTop = true
            }
        }
        val navigateBrowse = {
            navController.navigate(ROUTE_BROWSE) {
                launchSingleTop = true
            }
        }
        val navigateMissing = {
            navController.navigate(ROUTE_MISSING) {
                launchSingleTop = true
            }
        }
        val navigateScanner = {
            navController.navigate(ROUTE_SCANNER) {
                launchSingleTop = true
            }
        }
        val navigateSettings = {
            navController.navigate(ROUTE_SETTINGS) {
                launchSingleTop = true
            }
        }

        NavHost(
            navController = navController,
            startDestination = ROUTE_HOME,
        ) {
            composable(ROUTE_HOME) {
                HomeScreen(
                    repository = repository,
                    onSetClick = { setNum ->
                        navController.navigate("set/${Uri.encode(setNum)}")
                    },
                    missingCount = missingCount,
                    onNavigateBrowse = navigateBrowse,
                    onNavigateMissing = navigateMissing,
                    onOpenSettings = navigateSettings,
                )
            }
            composable(ROUTE_BROWSE) {
                BrowseScreen(
                    repository = repository,
                    onCategoryClick = { category ->
                        navController.navigate("browse/${category.themeId}")
                    },
                    onScannerClick = navigateScanner,
                    missingCount = missingCount,
                    onNavigateHome = navigateHome,
                    onNavigateMissing = navigateMissing,
                )
            }
            composable(
                route = ROUTE_CATEGORY,
                arguments = listOf(navArgument(ARG_THEME_ID) { type = NavType.IntType }),
            ) { backStackEntry ->
                val themeId = backStackEntry.arguments?.getInt(ARG_THEME_ID) ?: 0
                CategorySetsScreen(
                    repository = repository,
                    themeId = themeId,
                    onBack = { navController.popBackStack() },
                    onSetClick = { setNum ->
                        navController.navigate("set/${Uri.encode(setNum)}")
                    },
                    missingCount = missingCount,
                    onNavigateHome = navigateHome,
                    onNavigateMissing = navigateMissing,
                )
            }
            composable(ROUTE_MISSING) {
                MissingPartsScreen(
                    viewModel = missingViewModel,
                    onNavigateSets = navigateHome,
                    onNavigateBrowse = navigateBrowse,
                    onOpenSettings = navigateSettings,
                )
            }
            composable(ROUTE_SETTINGS) {
                SettingsScreen(
                    onBack = { navController.popBackStack() },
                )
            }
            composable(ROUTE_SCANNER) {
                MinifigScannerScreen(
                    repository = repository,
                    onBack = { navController.popBackStack() },
                )
            }
            composable(
                route = ROUTE_SET_DETAIL,
                arguments = listOf(navArgument(ARG_SET_NUM) { type = NavType.StringType }),
            ) { backStackEntry ->
                val rawSetNum = backStackEntry.arguments?.getString(ARG_SET_NUM).orEmpty()
                val setNum = remember(rawSetNum) { Uri.decode(rawSetNum) }
                SetDetailScreen(
                    repository = repository,
                    setNum = setNum,
                    onBack = { navController.popBackStack() },
                    onAppearsIn = { part ->
                        navController.navigate(
                            "appears/${Uri.encode(part.partNum)}/${part.colorId}",
                        )
                    },
                )
            }
            composable(
                route = ROUTE_APPEARS,
                arguments = listOf(
                    navArgument(ARG_PART_NUM) { type = NavType.StringType },
                    navArgument(ARG_COLOR_ID) { type = NavType.IntType },
                ),
            ) { backStackEntry ->
                val rawPartNum = backStackEntry.arguments?.getString(ARG_PART_NUM).orEmpty()
                val partNum = remember(rawPartNum) { Uri.decode(rawPartNum) }
                val colorId = backStackEntry.arguments?.getInt(ARG_COLOR_ID) ?: 0
                AppearsInScreen(
                    repository = repository,
                    partNum = partNum,
                    colorId = colorId,
                    onBack = { navController.popBackStack() },
                    onSetClick = { setNum ->
                        navController.navigate("set/${Uri.encode(setNum)}")
                    },
                    onOpenBrowse = navigateBrowse,
                    onOpenSets = navigateHome,
                )
            }
        }
    }
}

private const val ROUTE_HOME = "home"
private const val ROUTE_BROWSE = "browse"
private const val ARG_THEME_ID = "themeId"
private const val ROUTE_CATEGORY = "browse/{$ARG_THEME_ID}"
private const val ROUTE_MISSING = "missing"
private const val ROUTE_SCANNER = "scanner"
private const val ROUTE_SETTINGS = "settings"
private const val ARG_SET_NUM = "setNum"
private const val ROUTE_SET_DETAIL = "set/{$ARG_SET_NUM}"
private const val ARG_PART_NUM = "partNum"
private const val ARG_COLOR_ID = "colorId"
private const val ROUTE_APPEARS = "appears/{$ARG_PART_NUM}/{$ARG_COLOR_ID}"
