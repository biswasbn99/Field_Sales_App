package com.bnbiswas.fieldsalesapp.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.bnbiswas.fieldsalesapp.domain.model.CheckInOutcome
import com.bnbiswas.fieldsalesapp.domain.model.UserRole
import com.bnbiswas.fieldsalesapp.feature.auth.LoginScreen
import com.bnbiswas.fieldsalesapp.feature.checkin.CheckInScreen
import com.bnbiswas.fieldsalesapp.feature.home.HomeScreen
import com.bnbiswas.fieldsalesapp.feature.shops.ShopListScreen
import com.bnbiswas.fieldsalesapp.feature.splash.SplashDestination
import com.bnbiswas.fieldsalesapp.feature.splash.SplashScreen

@Composable
fun FieldSalesNavGraph(
    navController: NavHostController = rememberNavController()
) {
    NavHost(
        navController = navController,
        startDestination = Routes.SPLASH
    ) {
        composable(Routes.SPLASH) {
            SplashScreen(
                onNavigate = { dest ->
                    val target = when (dest) {
                        SplashDestination.Login -> Routes.LOGIN
                        SplashDestination.RepHome -> Routes.REP_HOME
                        SplashDestination.ManagerHome -> Routes.MANAGER_HOME
                    }
                    navController.navigate(target) {
                        popUpTo(Routes.SPLASH) { inclusive = true }
                    }
                }
            )
        }
        composable(Routes.LOGIN) {
            LoginScreen(
                onLoginSuccess = { role ->
                    val target = when (role) {
                        UserRole.REP -> Routes.REP_HOME
                        UserRole.MANAGER -> Routes.MANAGER_HOME
                    }
                    navController.navigate(target) {
                        popUpTo(Routes.LOGIN) { inclusive = true }
                    }
                }
            )
        }
        composable(Routes.REP_HOME) {
            HomeScreen(
                onOpenShops = { navController.navigate(Routes.SHOP_LIST) },
                onOpenHistory = { navController.navigate(Routes.HISTORY) },
                onOpenSyncStatus = { navController.navigate(Routes.SYNC_STATUS) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) }
            )
        }
        composable(Routes.SHOP_LIST) {
            ShopListScreen(
                onBack = { navController.popBackStack() },
                onShopClick = { shopId -> navController.navigate(Routes.checkIn(shopId)) }
            )
        }
        composable(
            route = Routes.CHECK_IN,
            arguments = listOf(navArgument("shopId") { type = NavType.StringType })
        ) {
            CheckInScreen(
                onBack = { navController.popBackStack() },
                onCheckInComplete = { outcome, shopId, checkInId ->
                    if (outcome == CheckInOutcome.ORDER_TAKEN) {
                        navController.navigate(Routes.order(shopId, checkInId)) {
                            popUpTo(Routes.CHECK_IN) { inclusive = true }
                        }
                    } else {
                        navController.popBackStack()
                    }
                }
            )
        }
        composable(
            route = Routes.ORDER,
            arguments = listOf(
                navArgument("shopId") { type = NavType.StringType },
                navArgument("checkInId") { type = NavType.StringType }
            )
        ) {
            PlaceholderScreen("Order Screen (Phase 6)")
        }
        composable(Routes.HISTORY) {
            PlaceholderScreen("History Screen (Phase 6)")
        }
        composable(Routes.SYNC_STATUS) {
            PlaceholderScreen("Sync Status Screen (Phase 7)")
        }
        composable(Routes.SETTINGS) {
            PlaceholderScreen("Settings Screen (Phase 8)")
        }
        composable(Routes.MANAGER_HOME) {
            PlaceholderScreen("Manager Home (Phase 8)")
        }
    }
}

@Composable
private fun PlaceholderScreen(label: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(label)
    }
}
