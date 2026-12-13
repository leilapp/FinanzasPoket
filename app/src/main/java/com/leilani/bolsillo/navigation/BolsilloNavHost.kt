package com.leilani.bolsillo.navigation

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.leilani.bolsillo.R
import com.leilani.bolsillo.core.designsystem.BolsilloTheme
import com.leilani.bolsillo.feature.accounts.domain.LoanDirection
import com.leilani.bolsillo.feature.accounts.ui.AccountsScreen
import com.leilani.bolsillo.feature.accounts.ui.LoanDetailScreen
import com.leilani.bolsillo.feature.accounts.ui.LoanDetailViewModel
import com.leilani.bolsillo.feature.accounts.ui.LoanFormScreen
import com.leilani.bolsillo.feature.accounts.ui.LoanFormViewModel
import com.leilani.bolsillo.feature.accounts.ui.PaymentScreen
import com.leilani.bolsillo.feature.accounts.ui.PaymentViewModel
import com.leilani.bolsillo.feature.categories.ui.CategoriesScreen
import com.leilani.bolsillo.feature.home.ui.HomeScreen
import com.leilani.bolsillo.feature.movements.ui.editor.EditorScreen
import com.leilani.bolsillo.feature.movements.ui.editor.EditorViewModel
import com.leilani.bolsillo.feature.reports.ui.ReportsScreen
import com.leilani.bolsillo.feature.settings.ui.SettingsScreen

object Routes {
    const val HOME = "inicio"
    const val REPORTS = "reportes"
    const val ACCOUNTS = "cuentas"
    const val SETTINGS = "ajustes"
    const val CATEGORIES = "categorias"
    const val EDITOR = "movimiento?${EditorViewModel.ARG_ID}={${EditorViewModel.ARG_ID}}"
    fun editor(id: Long = 0) = "movimiento?${EditorViewModel.ARG_ID}=$id"
    const val LOAN = "cuenta/{${LoanDetailViewModel.ARG_ID}}"
    fun loan(id: Long) = "cuenta/$id"
    const val LOAN_FORM = "cuenta-form?${LoanFormViewModel.ARG_ID}={${LoanFormViewModel.ARG_ID}}&${LoanFormViewModel.ARG_DIRECTION}={${LoanFormViewModel.ARG_DIRECTION}}"
    fun loanForm(id: Long = 0, direction: LoanDirection = LoanDirection.LENT) =
        "cuenta-form?${LoanFormViewModel.ARG_ID}=$id&${LoanFormViewModel.ARG_DIRECTION}=${direction.name}"
    const val PAYMENT = "pago/{${PaymentViewModel.ARG_ID}}"
    fun payment(id: Long) = "pago/$id"
}

private enum class TopLevel(val route: String, @StringRes val label: Int, val icon: ImageVector) {
    HOME(Routes.HOME, R.string.nav_home, Icons.Outlined.Home),
    REPORTS(Routes.REPORTS, R.string.nav_reports, Icons.Outlined.BarChart),
    ACCOUNTS(Routes.ACCOUNTS, R.string.nav_accounts, Icons.Outlined.Handshake),
    SETTINGS(Routes.SETTINGS, R.string.nav_settings, Icons.Outlined.Settings),
}

@Composable
fun BolsilloNavHost(appViewModel: AppViewModel = hiltViewModel()) {
    val navController = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val showBottomBar = TopLevel.entries.any { it.route == currentRoute }

    LaunchedEffect(Unit) {
        appViewModel.deletedEvents.collect { movement ->
            val result = snackbar.showSnackbar(
                message = context.getString(R.string.movement_deleted),
                actionLabel = context.getString(R.string.undo),
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) appViewModel.undoDelete(movement)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (showBottomBar) {
                BottomBar(currentRoute, onNavigate = { navController.navigateTopLevel(it) }, onAdd = { navController.navigate(Routes.editor()) })
            }
        },
    ) { padding ->
        NavHost(navController, startDestination = Routes.HOME) {
            composable(Routes.HOME) {
                HomeScreen(contentPadding = padding, onMovementClick = { navController.navigate(Routes.editor(it)) })
            }
            composable(Routes.REPORTS) {
                ReportsScreen(contentPadding = padding, onMovementClick = { navController.navigate(Routes.editor(it)) })
            }
            composable(Routes.ACCOUNTS) {
                AccountsScreen(
                    contentPadding = padding,
                    onOpenLoan = { navController.navigate(Routes.loan(it)) },
                    onNewLoan = { navController.navigate(Routes.loanForm(direction = it)) },
                )
            }
            composable(Routes.LOAN, arguments = listOf(navArgument(LoanDetailViewModel.ARG_ID) { type = NavType.LongType })) {
                LoanDetailScreen(
                    onBack = { navController.popBackStack() },
                    onRegisterPayment = { navController.navigate(Routes.payment(it)) },
                    onEdit = { navController.navigate(Routes.loanForm(id = it)) },
                )
            }
            composable(
                Routes.LOAN_FORM,
                arguments = listOf(
                    navArgument(LoanFormViewModel.ARG_ID) { type = NavType.LongType; defaultValue = 0L },
                    navArgument(LoanFormViewModel.ARG_DIRECTION) { type = NavType.StringType; defaultValue = LoanDirection.LENT.name },
                ),
            ) { LoanFormScreen(onClose = { navController.popBackStack() }) }
            composable(Routes.PAYMENT, arguments = listOf(navArgument(PaymentViewModel.ARG_ID) { type = NavType.LongType })) {
                PaymentScreen(onClose = { navController.popBackStack() })
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(contentPadding = padding, onOpenCategories = { navController.navigate(Routes.CATEGORIES) })
            }
            composable(Routes.CATEGORIES) { CategoriesScreen(onBack = { navController.popBackStack() }) }
            composable(
                Routes.EDITOR,
                arguments = listOf(navArgument(EditorViewModel.ARG_ID) { type = NavType.LongType; defaultValue = 0L }),
            ) {
                EditorScreen(onClose = { navController.popBackStack() })
            }
        }
    }
}

private fun NavHostController.navigateTopLevel(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
private fun BottomBar(currentRoute: String?, onNavigate: (String) -> Unit, onAdd: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().height(72.dp).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                NavItem(TopLevel.HOME, currentRoute, onNavigate, Modifier.weight(1f))
                NavItem(TopLevel.REPORTS, currentRoute, onNavigate, Modifier.weight(1f))
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    val desc = stringResource(R.string.nav_add)
                    Box(
                        Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(MaterialTheme.colorScheme.primary)
                            .clickable(onClickLabel = desc, onClick = onAdd)
                            .semantics { role = Role.Button },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = desc, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(30.dp))
                    }
                }
                NavItem(TopLevel.ACCOUNTS, currentRoute, onNavigate, Modifier.weight(1f))
                NavItem(TopLevel.SETTINGS, currentRoute, onNavigate, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun NavItem(item: TopLevel, currentRoute: String?, onNavigate: (String) -> Unit, modifier: Modifier) {
    val selected = currentRoute == item.route
    val color = if (selected) MaterialTheme.colorScheme.primary else BolsilloTheme.colors.textSecondary
    Column(
        modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable { onNavigate(item.route) }
            .semantics { role = Role.Tab }
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(item.icon, contentDescription = null, tint = color)
        Text(stringResource(item.label), style = MaterialTheme.typography.labelSmall, color = color)
    }
}
