package com.ward.watch.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.ward.watch.ui.dumpzone.DumpZoneScreen
import com.ward.watch.ui.dumpzone.DumpZoneViewModel
import com.ward.watch.ui.inspection.CameraXScreen
import com.ward.watch.ui.inspection.InspectionScreen
import com.ward.watch.ui.inspection.InspectionViewModel
import com.ward.watch.ui.login.LoginScreen
import com.ward.watch.ui.login.LoginViewModel
import com.ward.watch.ui.map.MapScreen
import com.ward.watch.ui.map.MapViewModel
import com.ward.watch.ui.points.CollectionPointsScreen
import com.ward.watch.ui.points.CollectionPointsViewModel

sealed class Screen(val route: String) {
    object Login : Screen("login")
    object CollectionPoints : Screen("collection_points")
    object Map : Screen("map")
    object MarkDumpZone : Screen("mark_dump_zone")
    object Inspection : Screen("inspection/{pointId}") {
        fun createRoute(pointId: String) = "inspection/$pointId"
    }
    object Camera : Screen("camera/{label}") {
        fun createRoute(label: String) = "camera/$label"
    }
}

@Composable
fun AppNavigation() {
    val navController = rememberNavController()
    val loginViewModel: LoginViewModel = hiltViewModel()
    val uiState by loginViewModel.uiState.collectAsState()

    // Reading the saved session takes a moment. Waiting avoids a flash of the login screen.
    if (!uiState.isSessionLoaded) return

    // Fixed for the life of the app. Later login and logout are handled by the effect below.
    val startDestination = rememberSaveable {
        if (uiState.isLoggedIn) Screen.CollectionPoints.route else Screen.Login.route
    }

    NavHost(navController = navController, startDestination = startDestination) {
        composable(Screen.Login.route) {
            LoginScreen(
                viewModel = loginViewModel
            )
        }
        composable(Screen.CollectionPoints.route) {
            CollectionPointsScreen(
                viewModel = hiltViewModel<CollectionPointsViewModel>(),
                onItemClick = { pointId ->
                    navController.navigate(Screen.Inspection.createRoute(pointId))
                },
                onNavigateToMap = { navController.navigate(Screen.Map.route) },
                onNavigateToMarkDumpZone = { navController.navigate(Screen.MarkDumpZone.route) },
                onLogout = { loginViewModel.logout() }
            )
        }
        composable(Screen.Map.route) {
            MapScreen(
                viewModel = hiltViewModel<MapViewModel>(),
                onStartInspection = { pointId ->
                    navController.navigate(Screen.Inspection.createRoute(pointId))
                },
                onBack = { navController.popBackStack() }
            )
        }
        composable(Screen.MarkDumpZone.route) {
            DumpZoneScreen(
                viewModel = hiltViewModel<DumpZoneViewModel>(),
                onBack = { navController.popBackStack() }
            )
        }
        composable(
            route = Screen.Inspection.route,
            arguments = listOf(navArgument("pointId") { type = NavType.StringType })
        ) {
            val inspectionViewModel: InspectionViewModel = hiltViewModel()
            InspectionScreen(
                viewModel = inspectionViewModel,
                onNavigateToCamera = { label ->
                    navController.navigate(Screen.Camera.createRoute(label))
                },
                onBack = { navController.popBackStack() }
            )
        }
        composable(
            route = Screen.Camera.route,
            arguments = listOf(
                navArgument("label") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val label = backStackEntry.arguments?.getString("label") ?: "BEFORE"

            // Same view model as the inspection screen, so the photo goes straight into the form.
            val inspectionEntry = remember(backStackEntry) {
                navController.getBackStackEntry(Screen.Inspection.route)
            }
            val inspectionViewModel: InspectionViewModel = hiltViewModel(inspectionEntry)

            CameraXScreen(
                viewModel = inspectionViewModel,
                label = label,
                onPhotoCaptured = { photoPath ->
                    inspectionViewModel.setPhotoPath(label, photoPath)
                    navController.popBackStack()
                },
                onBack = { navController.popBackStack() }
            )
        }
    }

    // One place decides which side of the login wall we are on.
    LaunchedEffect(uiState.isLoggedIn) {
        val onLoginScreen = navController.currentDestination?.route == Screen.Login.route
        if (uiState.isLoggedIn && onLoginScreen) {
            navController.navigate(Screen.CollectionPoints.route) {
                popUpTo(Screen.Login.route) { inclusive = true }
            }
        } else if (!uiState.isLoggedIn && !onLoginScreen) {
            navController.navigate(Screen.Login.route) {
                popUpTo(navController.graph.id) { inclusive = true }
            }
        }
    }
}
