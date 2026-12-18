package com.bnbiswas.fieldsalesapp.navigation

import androidx.compose.runtime.Composable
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
import com.bnbiswas.fieldsalesapp.feature.history.HistoryScreen
import com.bnbiswas.fieldsalesapp.feature.home.HomeScreen
import com.bnbiswas.fieldsalesapp.feature.manager.ManagerHomeScreen
import com.bnbiswas.fieldsalesapp.feature.manager.OrderDetailScreen
import com.bnbiswas.fieldsalesapp.feature.manager.RepDetailScreen
import com.bnbiswas.fieldsalesapp.feature.manager.VisitDetailScreen
import com.bnbiswas.fieldsalesapp.feature.order.OrderScreen
import com.bnbiswas.fieldsalesapp.feature.settings.SettingsScreen
import com.bnbiswas.fieldsalesapp.feature.shops.ShopListScreen
import com.bnbiswas.fieldsalesapp.feature.splash.SplashDestination
import com.bnbiswas.fieldsalesapp.feature.splash.SplashScreen
import com.bnbiswas.fieldsalesapp.feature.syncstatus.SyncStatusScreen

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
                onBackToLogin = {
                    navController.navigate(Routes.LOGIN) {
                        popUpTo(Routes.REP_HOME) { inclusive = true }
                    }
                },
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
            OrderScreen(
                onBack = { navController.popBackStack() },
                onOrderSaved = {
                    navController.navigate(Routes.HISTORY) {
                        popUpTo(Routes.ORDER) { inclusive = true }
                    }
                }
            )
        }
        composable(
            route = Routes.EDIT_ORDER,
            arguments = listOf(navArgument("orderId") { type = NavType.StringType })
        ) {
            OrderScreen(
                onBack = { navController.popBackStack() },
                onOrderSaved = { navController.popBackStack() }
            )
        }
        composable(Routes.HISTORY) {
            HistoryScreen(
                onBack = { navController.popBackStack() },
                onEditOrder = { orderId -> navController.navigate(Routes.editOrder(orderId)) }
            )
        }
        composable(Routes.SYNC_STATUS) {
            SyncStatusScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                onBack = { navController.popBackStack() },
                onLoggedOut = {
                    navController.navigate(Routes.LOGIN) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            )
        }
        composable(Routes.MANAGER_HOME) {
            ManagerHomeScreen(
                onBackToLogin = {
                    navController.navigate(Routes.LOGIN) {
                        popUpTo(Routes.MANAGER_HOME) { inclusive = true }
                    }
                },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                onOpenRep = { repId, repName, visitDate ->
                    navController.navigate(Routes.repDetail(repId, repName, visitDate))
                }
            )
        }
        composable(
            route = Routes.REP_DETAIL,
            arguments = listOf(
                navArgument("repId") { type = NavType.StringType },
                navArgument("repName") { type = NavType.StringType },
                navArgument("visitDate") { type = NavType.StringType }
            )
        ) {
            RepDetailScreen(
                onBack = { navController.popBackStack() },
                onOpenVisit = { checkInId -> navController.navigate(Routes.visitDetail(checkInId)) },
                onOpenOrder = { orderId -> navController.navigate(Routes.orderDetail(orderId)) }
            )
        }
        composable(
            route = Routes.VISIT_DETAIL,
            arguments = listOf(navArgument("checkInId") { type = NavType.StringType })
        ) {
            VisitDetailScreen(onBack = { navController.popBackStack() })
        }
        composable(
            route = Routes.ORDER_DETAIL,
            arguments = listOf(navArgument("orderId") { type = NavType.StringType })
        ) {
            OrderDetailScreen(onBack = { navController.popBackStack() })
        }
    }
}
