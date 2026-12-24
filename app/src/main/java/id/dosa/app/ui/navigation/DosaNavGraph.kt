package id.dosa.app.ui.navigation

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.AccountBox
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import id.dosa.app.domain.repository.LedgerRepository
import id.dosa.app.ui.category.CategoryListScreen
import id.dosa.app.ui.category.CategoryViewModel
import id.dosa.app.ui.home.HomeScreen
import id.dosa.app.ui.home.HomeViewModel
import id.dosa.app.ui.transaction.TransactionFormScreen
import id.dosa.app.ui.transaction.TransactionFormViewModel
import id.dosa.app.ui.wallet.WalletListScreen
import id.dosa.app.ui.wallet.WalletViewModel

private object Routes {
    const val HOME = "home"
    const val WALLETS = "wallets"
    const val CATEGORIES = "categories"
    const val TRANSACTION_NEW = "transaction/new"
    const val TRANSACTION_EDIT = "transaction/{transactionId}"

    fun editTransaction(id: String): String = "transaction/$id"
}

private data class TopLevelDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
)

private val TopLevelDestinations = listOf(
    TopLevelDestination(Routes.HOME, "Beranda", Icons.Default.Home),
    TopLevelDestination(Routes.WALLETS, "Dompet", Icons.Default.AccountBox),
    TopLevelDestination(Routes.CATEGORIES, "Kategori", Icons.AutoMirrored.Filled.List),
)

@Composable
fun DosaApp(repository: LedgerRepository) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val showBottomBar = TopLevelDestinations.any { dest ->
        currentDestination?.hierarchy?.any { it.route == dest.route } == true
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    TopLevelDestinations.forEach { dest ->
                        val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(dest.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(dest.icon, contentDescription = dest.label) },
                            label = { Text(dest.label) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(Routes.HOME) {
                val vm: HomeViewModel = viewModel(factory = HomeViewModel.factory(repository))
                HomeScreen(
                    viewModel = vm,
                    onOpenFullTransactionForm = {
                        navController.navigate(Routes.TRANSACTION_NEW)
                    },
                    onEditTransaction = { txId ->
                        navController.navigate(Routes.editTransaction(txId))
                    },
                )
            }

            composable(Routes.WALLETS) {
                val vm: WalletViewModel = viewModel(factory = WalletViewModel.factory(repository))
                WalletListScreen(viewModel = vm)
            }

            composable(Routes.CATEGORIES) {
                val vm: CategoryViewModel = viewModel(factory = CategoryViewModel.factory(repository))
                CategoryListScreen(viewModel = vm)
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
        }
    }
}
