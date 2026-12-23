package com.legomanager.app

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.legomanager.app.data.LegoRepository
import com.legomanager.app.ui.StartCatalogGate
import com.legomanager.app.ui.detail.SetDetailScreen
import com.legomanager.app.ui.home.HomeScreen

@Composable
fun LegoManagerApp(repository: LegoRepository) {
    StartCatalogGate(repository) {
        val navController = rememberNavController()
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
private const val ARG_SET_NUM = "setNum"
private const val ROUTE_SET_DETAIL = "set/{$ARG_SET_NUM}"
