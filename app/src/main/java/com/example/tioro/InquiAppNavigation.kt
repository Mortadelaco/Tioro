package com.example.tioro

import io.github.mortadelaco.tioro.R
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.ui.res.stringResource

@Composable
fun InquiAppNavigation(viewModel: InquiViewModel) {
    val uiState by viewModel.uiState.collectAsState()
    
    if (uiState.isAppLoading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Color(0xFFE5C07B))
        }
        return
    }

    val startDestination = "splash"
    val navController = rememberNavController()

    NavHost(
        navController = navController, 
        startDestination = startDestination,
        enterTransition = { EnterTransition.None },
        exitTransition = { ExitTransition.None },
        popEnterTransition = { EnterTransition.None },
        popExitTransition = { ExitTransition.None }
    ) {
        
        composable("splash") {
            StartupSplashScreen(
                navController = navController,
                viewModel = viewModel
            )
        }

        composable("welcome") {
            WelcomeScreen(
                onSaveName = { name ->
                    viewModel.saveUserName(name)
                    navController.navigate("tutorial") {
                        popUpTo("welcome") { inclusive = true }
                    }
                }
            )
        }

        composable(
            "tutorial",
            enterTransition = { slideInHorizontally(initialOffsetX = { it }, animationSpec = tween(250)) + fadeIn(tween(200)) },
            exitTransition = { fadeOut(tween(250)) },
            popEnterTransition = { fadeIn(tween(250)) },
            popExitTransition = { slideOutHorizontally(targetOffsetX = { it }, animationSpec = tween(250)) + fadeOut(tween(200)) }
        ) {
            TutorialScreen(
                navController = navController,
                viewModel = viewModel
            )
        }

        composable(
            "home",
            enterTransition = { EnterTransition.None },
            exitTransition = { ExitTransition.None }
        ) {
            InquiHomeScreen(
                navController = navController,
                viewModel = viewModel,
                onNavigateToRegister = { activityType ->
                    navController.navigate("register/$activityType")
                },
                onNavigateToDailyList = {
                    navController.navigate("full_daily_list")
                },
                onNavigateToNewProject = { createNew ->
                    navController.navigate("new_project?createNew=$createNew")
                }
            )
        }

        composable(
            "full_daily_list",
            enterTransition = { slideInHorizontally(initialOffsetX = { it }, animationSpec = tween(250)) + fadeIn(tween(200)) },
            exitTransition = { fadeOut(tween(250)) },
            popEnterTransition = { fadeIn(tween(250)) },
            popExitTransition = { slideOutHorizontally(targetOffsetX = { it }, animationSpec = tween(250)) + fadeOut(tween(200)) }
        ) {
            FullDailyListScreen(
                navController = navController,
                viewModel = viewModel
            )
        }

        composable(
            route = "register/{activityType}",
            arguments = listOf(navArgument("activityType") { type = NavType.StringType }),
            enterTransition = { slideInHorizontally(initialOffsetX = { it }, animationSpec = tween(250)) + fadeIn(tween(200)) },
            exitTransition = { fadeOut(tween(250)) },
            popEnterTransition = { fadeIn(tween(250)) },
            popExitTransition = { slideOutHorizontally(targetOffsetX = { it }, animationSpec = tween(250)) + fadeOut(tween(200)) }
        ) { backStackEntry ->
            val activityType = backStackEntry.arguments?.getString("activityType") ?: "Actividad"
            
            RegistrarActividadScreen(
                navController = navController,
                viewModel = viewModel,
                initialActivityType = activityType
            )
        }
        
        composable(
            "new_project?createNew={createNew}",
            arguments = listOf(navArgument("createNew") { type = NavType.BoolType; defaultValue = false }),
            enterTransition = { slideInHorizontally(initialOffsetX = { it }, animationSpec = tween(250)) + fadeIn(tween(200)) },
            exitTransition = { fadeOut(tween(250)) },
            popEnterTransition = { fadeIn(tween(250)) },
            popExitTransition = { slideOutHorizontally(targetOffsetX = { it }, animationSpec = tween(250)) + fadeOut(tween(200)) }
        ) { backStackEntry ->
            val createNew = backStackEntry.arguments?.getBoolean("createNew") ?: false
            NewProjectScreen(
                navController = navController,
                viewModel = viewModel,
                createNew = createNew
            )
        }

        composable(
            "weekly_stats",
            enterTransition = { slideInHorizontally(initialOffsetX = { it }, animationSpec = tween(250)) + fadeIn(tween(200)) },
            exitTransition = { fadeOut(tween(250)) },
            popEnterTransition = { fadeIn(tween(250)) },
            popExitTransition = { slideOutHorizontally(targetOffsetX = { it }, animationSpec = tween(250)) + fadeOut(tween(200)) }
        ) {
            WeeklyStatsScreen(
                navController = navController,
                viewModel = viewModel
            )
        }

        composable(
            route = "monthly_stats?year={year}&month={month}",
            arguments = listOf(
                navArgument("year") { type = NavType.IntType; defaultValue = -1 },
                navArgument("month") { type = NavType.IntType; defaultValue = -1 }
            ),
            enterTransition = { slideInHorizontally(initialOffsetX = { it }, animationSpec = tween(250)) + fadeIn(tween(200)) },
            exitTransition = { fadeOut(tween(250)) },
            popEnterTransition = { fadeIn(tween(250)) },
            popExitTransition = { slideOutHorizontally(targetOffsetX = { it }, animationSpec = tween(250)) + fadeOut(tween(200)) }
        ) { backStackEntry ->
            val year = backStackEntry.arguments?.getInt("year").takeIf { it != -1 } ?: java.time.LocalDate.now().year
            val month = backStackEntry.arguments?.getInt("month").takeIf { it != -1 } ?: java.time.LocalDate.now().monthValue

            MonthlyStatsScreen(
                navController = navController,
                viewModel = viewModel,
                selectedYear = year,
                selectedMonth = month
            )
        }

        composable(
            "yearly_stats",
            enterTransition = { slideInHorizontally(initialOffsetX = { it }, animationSpec = tween(250)) + fadeIn(tween(200)) },
            exitTransition = { fadeOut(tween(250)) },
            popEnterTransition = { fadeIn(tween(250)) },
            popExitTransition = { slideOutHorizontally(targetOffsetX = { it }, animationSpec = tween(250)) + fadeOut(tween(200)) }
        ) {
            AnnualStatsScreen(
                navController = navController,
                viewModel = viewModel
            )
        }

        composable(
            "settings",
            enterTransition = { EnterTransition.None },
            exitTransition = { ExitTransition.None }
        ) {
            SettingsScreen(
                navController = navController,
                viewModel = viewModel
            )
        }

        composable(
            "backup_screen",
            enterTransition = { slideInHorizontally(initialOffsetX = { it }, animationSpec = tween(250)) + fadeIn(tween(200)) },
            exitTransition = { fadeOut(tween(250)) },
            popEnterTransition = { fadeIn(tween(250)) },
            popExitTransition = { slideOutHorizontally(targetOffsetX = { it }, animationSpec = tween(250)) + fadeOut(tween(200)) }
        ) {
            BackupScreen(
                navController = navController,
                viewModel = viewModel
            )
        }

        composable(
            "notifications_screen",
            enterTransition = { slideInHorizontally(initialOffsetX = { it }, animationSpec = tween(250)) + fadeIn(tween(200)) },
            exitTransition = { fadeOut(tween(250)) },
            popEnterTransition = { fadeIn(tween(250)) },
            popExitTransition = { slideOutHorizontally(targetOffsetX = { it }, animationSpec = tween(250)) + fadeOut(tween(200)) }
        ) {
            NotificationsScreen(
                navController = navController,
                viewModel = viewModel
            )
        }

        composable(
            "success_activity",
            enterTransition = { fadeIn(tween(250)) },
            exitTransition = { fadeOut(tween(250)) }
        ) {
            ConfirmationScreen(
                navController = navController,
                title = stringResource(R.string.confirmation_title_default),
                subtitle = stringResource(R.string.confirmation_activity_sub),
                accentColor = Color(0xFFE5C07B)
            )
        }

        composable(
            "success_project",
            enterTransition = { fadeIn(tween(250)) },
            exitTransition = { fadeOut(tween(250)) }
        ) {
            ConfirmationScreen(
                navController = navController,
                title = "¡Excelente!",
                subtitle = "Proyecto registrado",
                accentColor = Color(0xFFE5C07B)
            )
        }
    }
}
