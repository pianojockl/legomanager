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
import com.legomanager.app.ui.detail.SetDetailScreen
import com.legomanager.app.ui.home.HomeScreen
import com.legomanager.app.ui.missing.MissingPartsScreen
import com.legomanager.app.ui.missing.MissingViewModel
import com.legomanager.app.ui.missing.MissingViewModelFactory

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
        val navigateMissing = {
            navController.navigate(ROUTE_MISSING) {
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
                    onNavigateMissing = navigateMissing,
                )
            }
            composable(ROUTE_MISSING) {
                MissingPartsScreen(
                    viewModel = missingViewModel,
                    onNavigateSets = navigateHome,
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
                )
            }
        }
    }
}

private const val ROUTE_HOME = "home"
private const val ROUTE_MISSING = "missing"
private const val ARG_SET_NUM = "setNum"
private const val ROUTE_SET_DETAIL = "set/{$ARG_SET_NUM}"
