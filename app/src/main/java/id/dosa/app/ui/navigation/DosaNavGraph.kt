package id.dosa.app.ui.navigation

import androidx.annotation.DrawableRes
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import id.dosa.app.R
import id.dosa.app.domain.model.WalletType
import id.dosa.app.domain.repository.LedgerRepository
import id.dosa.app.ui.category.CategoryListScreen
import id.dosa.app.ui.category.CategoryViewModel
import id.dosa.app.ui.components.FirstVisitWipeIn
import id.dosa.app.ui.history.HistoryScreen
import id.dosa.app.ui.history.HistoryViewModel
import id.dosa.app.ui.home.HomeScreen
import id.dosa.app.ui.home.HomeViewModel
import id.dosa.app.ui.schedule.ScheduledTransferFormScreen
import id.dosa.app.ui.schedule.ScheduledTransferFormViewModel
import id.dosa.app.ui.schedule.ScheduledTransferListScreen
import id.dosa.app.ui.schedule.ScheduledTransferViewModel
import id.dosa.app.ui.theme.LocalDosaColors
import id.dosa.app.ui.transaction.TransactionFormScreen
import id.dosa.app.ui.transaction.TransactionFormViewModel
import id.dosa.app.ui.wallet.WalletListScreen
import id.dosa.app.ui.wallet.WalletViewModel

private object Routes {
    const val HOME = "home"
    const val HISTORY = "history"
    const val WALLETS = "wallets"
    const val CATEGORIES = "categories"
    const val TRANSACTION_NEW = "transaction/new"
    const val TRANSACTION_EDIT = "transaction/{transactionId}"
    const val SCHEDULES = "schedules"
    const val SCHEDULE_NEW = "schedule/new?fromWalletId={fromWalletId}&toWalletId={toWalletId}"
    const val SCHEDULE_EDIT = "schedule/edit/{scheduleId}"

    fun editTransaction(id: String): String = "transaction/$id"

    fun newSchedule(fromWalletId: String? = null, toWalletId: String? = null): String {
        val params = buildList {
            if (!fromWalletId.isNullOrBlank()) add("fromWalletId=$fromWalletId")
            if (!toWalletId.isNullOrBlank()) add("toWalletId=$toWalletId")
        }
        return if (params.isEmpty()) "schedule/new" else "schedule/new?${params.joinToString("&")}"
    }

    fun editSchedule(id: String): String = "schedule/edit/$id"
}

private data class TopLevelDestination(
    val route: String,
    val label: String,
    @DrawableRes val iconRes: Int,
)

private val TopLevelDestinations = listOf(
    TopLevelDestination(Routes.HOME, "Beranda", R.drawable.ic_nav_home),
    TopLevelDestination(Routes.HISTORY, "Riwayat", R.drawable.ic_nav_history),
    TopLevelDestination(Routes.WALLETS, "Dompet", R.drawable.ic_nav_wallet),
    TopLevelDestination(Routes.CATEGORIES, "Kategori", R.drawable.ic_nav_category),
)

@Composable
fun DosaApp(
    repository: LedgerRepository,
    isAppLockEnabled: Boolean,
    isDailyRecapReady: Boolean,
    onOpenBackupRestore: () -> Unit,
    onOpenLockSettings: () -> Unit,
    onOpenRecapSettings: () -> Unit,
    onSchedulesChanged: () -> Unit,
) {
    val navController = rememberNavController()
    val visitedRoutes = remember { mutableSetOf<String>() }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val extended = LocalDosaColors.current
    val showBottomBar = TopLevelDestinations.any { dest ->
        currentDestination?.hierarchy?.any { it.route == dest.route } == true
    }

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBottomBar) {
                Column {
                    HorizontalDivider(color = extended.hairline)
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp,
                    ) {
                        TopLevelDestinations.forEach { dest ->
                            val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    Icon(
                                        painter = painterResource(dest.iconRes),
                                        contentDescription = dest.label,
                                        modifier = Modifier.size(22.dp),
                                    )
                                },
                                label = {
                                    Text(
                                        text = dest.label,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            enterTransition = { EnterTransition.None },
            exitTransition = { ExitTransition.None },
            popEnterTransition = { EnterTransition.None },
            popExitTransition = { ExitTransition.None },
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(Routes.HOME) {
                FirstVisitWipeIn(routeKey = Routes.HOME, visitedRoutes = visitedRoutes) {
                    val vm: HomeViewModel = viewModel(factory = HomeViewModel.factory(repository))
                    HomeScreen(
                        viewModel = vm,
                        isAppLockEnabled = isAppLockEnabled,
                        isDailyRecapReady = isDailyRecapReady,
                        onOpenFullTransactionForm = {
                            navController.navigate(Routes.TRANSACTION_NEW)
                        },
                        onNavigateToWallets = {
                            navigateTopLevel(Routes.WALLETS)
                        },
                        onOpenBackupRestore = onOpenBackupRestore,
                        onOpenLockSettings = onOpenLockSettings,
                        onOpenRecapSettings = onOpenRecapSettings,
                    )
                }
            }

            composable(Routes.HISTORY) {
                FirstVisitWipeIn(routeKey = Routes.HISTORY, visitedRoutes = visitedRoutes) {
                    val vm: HistoryViewModel = viewModel(factory = HistoryViewModel.factory(repository))
                    HistoryScreen(
                        viewModel = vm,
                        onAddTransaction = {
                            navController.navigate(Routes.TRANSACTION_NEW)
                        },
                        onEditTransaction = { txId ->
                            navController.navigate(Routes.editTransaction(txId))
                        },
                    )
                }
            }

            composable(Routes.WALLETS) {
                FirstVisitWipeIn(routeKey = Routes.WALLETS, visitedRoutes = visitedRoutes) {
                    val vm: WalletViewModel = viewModel(factory = WalletViewModel.factory(repository))
                    WalletListScreen(
                        viewModel = vm,
                        onOpenScheduledTransfers = {
                            navController.navigate(Routes.SCHEDULES)
                        },
                        onQuickScheduleWallet = { wallet ->
                            val route = if (wallet.type == WalletType.SAVINGS) {
                                Routes.newSchedule(toWalletId = wallet.id)
                            } else {
                                Routes.newSchedule(fromWalletId = wallet.id)
                            }
                            navController.navigate(route)
                        },
                    )
                }
            }

            composable(Routes.CATEGORIES) {
                FirstVisitWipeIn(routeKey = Routes.CATEGORIES, visitedRoutes = visitedRoutes) {
                    val vm: CategoryViewModel = viewModel(factory = CategoryViewModel.factory(repository))
                    CategoryListScreen(viewModel = vm)
                }
            }

            composable(Routes.TRANSACTION_NEW) {
                val vm: TransactionFormViewModel = viewModel(
                    factory = TransactionFormViewModel.factory(repository, transactionId = null),
                )
                TransactionFormScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() },
                )
            }

            composable(
                route = Routes.TRANSACTION_EDIT,
                arguments = listOf(navArgument("transactionId") { type = NavType.StringType }),
            ) { entry ->
                val txId = entry.arguments?.getString("transactionId")
                val vm: TransactionFormViewModel = viewModel(
                    factory = TransactionFormViewModel.factory(repository, transactionId = txId),
                )
                TransactionFormScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() },
                )
            }

            composable(Routes.SCHEDULES) {
                val vm: ScheduledTransferViewModel = viewModel(
                    factory = ScheduledTransferViewModel.factory(
                        repository = repository,
                        onSchedulesChanged = onSchedulesChanged,
                    ),
                )
                ScheduledTransferListScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() },
                    onAddSchedule = { navController.navigate(Routes.newSchedule()) },
                    onEditSchedule = { scheduleId ->
                        navController.navigate(Routes.editSchedule(scheduleId))
                    },
                )
            }

            composable(
                route = Routes.SCHEDULE_NEW,
                arguments = listOf(
                    navArgument("fromWalletId") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument("toWalletId") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                ),
            ) { entry ->
                val fromWalletId = entry.arguments?.getString("fromWalletId")
                val toWalletId = entry.arguments?.getString("toWalletId")
                val vm: ScheduledTransferFormViewModel = viewModel(
                    factory = ScheduledTransferFormViewModel.factory(
                        repository = repository,
                        scheduleId = null,
                        initialFromWalletId = fromWalletId,
                        initialToWalletId = toWalletId,
                        onSchedulesChanged = onSchedulesChanged,
                    ),
                )
                ScheduledTransferFormScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() },
                )
            }

            composable(
                route = Routes.SCHEDULE_EDIT,
                arguments = listOf(navArgument("scheduleId") { type = NavType.StringType }),
            ) { entry ->
                val scheduleId = entry.arguments?.getString("scheduleId")
                val vm: ScheduledTransferFormViewModel = viewModel(
                    factory = ScheduledTransferFormViewModel.factory(
                        repository = repository,
                        scheduleId = scheduleId,
                        initialFromWalletId = null,
                        initialToWalletId = null,
                        onSchedulesChanged = onSchedulesChanged,
                    ),
                )
                ScheduledTransferFormScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() },
                )
            }
        }
    }
}
