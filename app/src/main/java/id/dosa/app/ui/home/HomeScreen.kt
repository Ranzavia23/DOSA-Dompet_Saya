package id.dosa.app.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.dosa.app.R
import id.dosa.app.domain.logic.RupiahFormatter
import id.dosa.app.domain.model.TransactionType
import id.dosa.app.domain.model.WalletBalance
import id.dosa.app.ui.components.EmptyStateSection
import id.dosa.app.ui.components.LedgerSurfaceGroup
import id.dosa.app.ui.components.RupiahVisualTransformation
import id.dosa.app.ui.components.SegmentedControl
import id.dosa.app.ui.components.SelectorDropdown
import id.dosa.app.ui.components.filterRupiahDigitsInput
import id.dosa.app.ui.components.walletTypeIconRes
import id.dosa.app.ui.theme.LocalDosaColors
import id.dosa.app.ui.theme.tabularNumbers

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    isAppLockEnabled: Boolean,
    isDailyRecapReady: Boolean,
    onOpenFullTransactionForm: () -> Unit,
    onNavigateToWallets: () -> Unit,
    onOpenBackupRestore: () -> Unit,
    onOpenLockSettings: () -> Unit,
    onOpenRecapSettings: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showQuickAdd by remember { mutableStateOf(false) }
    var showArchivedWallets by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshTodayDate()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(state.actionMessage) {
        val msg = state.actionMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearActionMessage()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "DOSA",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
                actions = {
                    IconButton(onClick = onOpenBackupRestore) {
                        Icon(
                            painter = painterResource(R.drawable.ic_backup),
                            contentDescription = "Backup dan Restore",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    IconButton(onClick = onOpenRecapSettings) {
                        Icon(
                            painter = painterResource(
                                if (isDailyRecapReady) R.drawable.ic_notif_on else R.drawable.ic_notif_off,
                            ),
                            contentDescription = if (isDailyRecapReady) {
                                "Rekap harian aktif"
                            } else {
                                "Rekap harian nonaktif atau belum diizinkan"
                            },
                            tint = if (isDailyRecapReady) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    IconButton(onClick = onOpenLockSettings) {
                        Icon(
                            painter = painterResource(
                                if (isAppLockEnabled) R.drawable.ic_lock else R.drawable.ic_lock_open,
                            ),
                            contentDescription = if (isAppLockEnabled) {
                                "Keamanan kunci aplikasi aktif"
                            } else {
                                "Keamanan kunci aplikasi nonaktif"
                            },
                            tint = if (isAppLockEnabled) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(22.dp),
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    viewModel.clearQuickAddError()
                    showQuickAdd = true
                },
                shape = RoundedCornerShape(14.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Catat Cepat") },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 4.dp,
                bottom = 96.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            item(key = "hero_balance") {
                HeroBalanceCard(
                    totalBalance = state.totalBalance,
                    archivedNonZeroBalance = state.archivedNonZeroBalanceTotal,
                    todayDate = state.todayDate,
                    todayIncome = state.todaySummary.income,
                    todayExpense = state.todaySummary.expense,
                )
            }

            item(key = "wallets_section") {
                WalletBalancesSection(
                    activeBalances = state.activeWalletBalances,
                    archivedBalances = state.archivedWalletBalances,
                    showArchived = showArchivedWallets,
                    onToggleArchived = { showArchivedWallets = !showArchivedWallets },
                    onNavigateToWallets = onNavigateToWallets,
                )
            }

            item(key = "category_chart") {
                CategoryBreakdownSection(
                    breakdown = state.categoryBreakdown,
                    onSelectType = { viewModel.selectChartType(it) },
                    onSelectPeriod = { viewModel.selectChartPeriod(it) },
                )
            }
        }
    }

    if (showQuickAdd) {
        QuickAddSheet(
            state = state,
            onDismiss = {
                viewModel.clearQuickAddError()
                showQuickAdd = false
            },
            onOpenFullForm = {
                viewModel.clearQuickAddError()
                showQuickAdd = false
                onOpenFullTransactionForm()
            },
            onClearError = { viewModel.clearQuickAddError() },
            onSubmitIncomeExpense = { type, amountRaw, walletId, categoryId ->
                viewModel.submitQuickAdd(
                    type = type,
                    amountRaw = amountRaw,
                    walletId = walletId,
                    categoryId = categoryId,
                    onSuccess = { showQuickAdd = false },
                )
            },
            onSubmitTransfer = { amountRaw, feeRaw, fromWalletId, toWalletId ->
                viewModel.submitQuickTransfer(
                    amountRaw = amountRaw,
                    feeRaw = feeRaw,
                    fromWalletId = fromWalletId,
                    toWalletId = toWalletId,
                    onSuccess = { showQuickAdd = false },
                )
            },
        )
    }
}

@Composable
private fun HeroBalanceCard(
    totalBalance: Long,
    archivedNonZeroBalance: Long,
    todayDate: String,
    todayIncome: Long,
    todayExpense: Long,
) {
    val extended = LocalDosaColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = Color.Transparent,
        border = BorderStroke(1.dp, extended.heroBorder),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            extended.heroGradientStart,
                            extended.heroGradientEnd,
                        ),
                    ),
                ),
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = "Total Saldo",
                    style = MaterialTheme.typography.labelLarge,
                    color = extended.heroMuted,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = RupiahFormatter.format(totalBalance),
                    style = MaterialTheme.typography.displaySmall.tabularNumbers(),
                    color = extended.heroOnSurface,
                )
                if (archivedNonZeroBalance != 0L) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Termasuk dompet arsip: ${RupiahFormatter.format(archivedNonZeroBalance)}",
                        style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                        color = extended.heroMuted,
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(color = extended.heroDivider)
                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "Arus kas hari ini ($todayDate)",
                    style = MaterialTheme.typography.labelMedium,
                    color = extended.heroMuted,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Pemasukan",
                            style = MaterialTheme.typography.bodySmall,
                            color = extended.heroMuted,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (todayIncome > 0L) "+${RupiahFormatter.format(todayIncome)}" else RupiahFormatter.format(0L),
                            style = MaterialTheme.typography.titleMedium.tabularNumbers(),
                            fontWeight = FontWeight.SemiBold,
                            color = extended.heroIncome,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Pengeluaran",
                            style = MaterialTheme.typography.bodySmall,
                            color = extended.heroMuted,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (todayExpense > 0L) "-${RupiahFormatter.format(todayExpense)}" else RupiahFormatter.format(0L),
                            style = MaterialTheme.typography.titleMedium.tabularNumbers(),
                            fontWeight = FontWeight.SemiBold,
                            color = extended.heroExpense,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WalletBalancesSection(
    activeBalances: List<WalletBalance>,
    archivedBalances: List<WalletBalance>,
    showArchived: Boolean,
    onToggleArchived: () -> Unit,
    onNavigateToWallets: () -> Unit,
) {
    val extended = LocalDosaColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Saldo Dompet",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            if (archivedBalances.isNotEmpty()) {
                TextButton(onClick = onToggleArchived) {
                    Text(
                        if (showArchived) {
                            "Sembunyikan arsip"
                        } else {
                            "Lihat arsip (${archivedBalances.size})"
                        },
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        val displayed = if (showArchived) activeBalances + archivedBalances else activeBalances
        if (displayed.isEmpty()) {
            EmptyStateSection(
                title = "Belum ada dompet aktif",
                description = "Tambahkan dompet terlebih dahulu agar kamu bisa mulai mencatat transaksi.",
                actionLabel = "Kelola Dompet",
                onAction = onNavigateToWallets,
            )
        } else {
            LedgerSurfaceGroup {
                displayed.forEachIndexed { index, item ->
                    WalletLedgerRow(item = item)
                    if (index < displayed.lastIndex) {
                        HorizontalDivider(
                            color = extended.hairline,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WalletLedgerRow(item: WalletBalance) {
    val iconTint = if (item.wallet.archived) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(walletTypeIconRes(item.wallet.type)),
            contentDescription = item.wallet.type.label,
            tint = iconTint,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (item.wallet.archived) "${item.wallet.name} (Arsip)" else item.wallet.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = item.wallet.type.label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = RupiahFormatter.format(item.balance),
            style = MaterialTheme.typography.titleSmall.tabularNumbers(),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

private enum class QuickAddMode(val label: String) {
    EXPENSE("Pengeluaran"),
    INCOME("Pemasukan"),
    TRANSFER("Transfer"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickAddSheet(
    state: HomeUiState,
    onDismiss: () -> Unit,
    onOpenFullForm: () -> Unit,
    onClearError: () -> Unit,
    onSubmitIncomeExpense: (TransactionType, String, String?, String?) -> Unit,
    onSubmitTransfer: (String, String, String?, String?) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedMode by remember { mutableStateOf(QuickAddMode.EXPENSE) }
    var amountInput by remember { mutableStateOf("") }
    var feeInput by remember { mutableStateOf("") }

    var selectedWalletId by remember(state.activeWallets) {
        mutableStateOf(state.activeWallets.firstOrNull()?.id)
    }

    val destinationWallets = remember(state.activeWallets, selectedWalletId) {
        state.activeWallets.filter { it.id != selectedWalletId }
    }
    var selectedToWalletId by remember(destinationWallets) {
        mutableStateOf(destinationWallets.firstOrNull()?.id)
    }

    val availableCategories = if (selectedMode == QuickAddMode.INCOME) {
        state.activeIncomeCategories
    } else {
        state.activeExpenseCategories
    }
    var selectedCategoryId by remember(selectedMode, availableCategories) {
        mutableStateOf(availableCategories.firstOrNull()?.id)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Catat Cepat",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                TextButton(onClick = onOpenFullForm) {
                    Text("Form lengkap")
                }
            }

            SegmentedControl(
                options = listOf(QuickAddMode.EXPENSE, QuickAddMode.INCOME, QuickAddMode.TRANSFER),
                selectedOption = selectedMode,
                optionLabel = { it.label },
                onSelect = {
                    selectedMode = it
                    onClearError()
                },
            )

            if (selectedMode == QuickAddMode.TRANSFER && state.activeWallets.size < 2) {
                EmptyStateSection(
                    title = "Butuh minimal 2 dompet aktif",
                    description = "Tambahkan dompet aktif lain melalui menu Dompet agar bisa mencatat transfer antar dompet.",
                )
                Button(
                    onClick = {},
                    enabled = false,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Simpan Transfer")
                }
            } else {
                OutlinedTextField(
                    value = amountInput,
                    onValueChange = {
                        amountInput = filterRupiahDigitsInput(it)
                        onClearError()
                    },
                    label = { Text("Nominal (Rp)") },
                    placeholder = { Text("Contoh: 25.000") },
                    prefix = { Text("Rp ") },
                    textStyle = MaterialTheme.typography.bodyLarge.tabularNumbers(),
                    visualTransformation = remember { RupiahVisualTransformation() },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )

                SelectorDropdown(
                    label = if (selectedMode == QuickAddMode.TRANSFER) "Dompet Asal" else "Dompet",
                    items = state.activeWallets,
                    selectedItem = state.activeWallets.find { it.id == selectedWalletId },
                    itemLabel = { "${it.name} (${it.type.label})" },
                    onSelect = {
                        selectedWalletId = it.id
                        onClearError()
                    },
                    placeholder = "Belum ada dompet aktif",
                )

                if (selectedMode == QuickAddMode.TRANSFER) {
                    SelectorDropdown(
                        label = "Dompet Tujuan",
                        items = destinationWallets,
                        selectedItem = destinationWallets.find { it.id == selectedToWalletId },
                        itemLabel = { "${it.name} (${it.type.label})" },
                        onSelect = {
                            selectedToWalletId = it.id
                            onClearError()
                        },
                        placeholder = "Pilih dompet tujuan",
                    )

                    OutlinedTextField(
                        value = feeInput,
                        onValueChange = {
                            feeInput = filterRupiahDigitsInput(it)
                            onClearError()
                        },
                        label = { Text("Biaya Admin (opsional)") },
                        placeholder = { Text("0") },
                        prefix = { Text("Rp ") },
                        textStyle = MaterialTheme.typography.bodyLarge.tabularNumbers(),
                        visualTransformation = remember { RupiahVisualTransformation() },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    SelectorDropdown(
                        label = "Kategori",
                        items = availableCategories,
                        selectedItem = availableCategories.find { it.id == selectedCategoryId },
                        itemLabel = { it.name },
                        onSelect = {
                            selectedCategoryId = it.id
                            onClearError()
                        },
                        placeholder = "Belum ada kategori aktif",
                    )
                }

                if (state.quickAddError != null) {
                    Text(
                        text = state.quickAddError,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                val canSubmit = when (selectedMode) {
                    QuickAddMode.TRANSFER -> state.activeWallets.size >= 2 &&
                        selectedWalletId != null &&
                        selectedToWalletId != null

                    QuickAddMode.EXPENSE, QuickAddMode.INCOME ->
                        state.activeWallets.isNotEmpty() && availableCategories.isNotEmpty()
                }

                Button(
                    onClick = {
                        when (selectedMode) {
                            QuickAddMode.TRANSFER -> onSubmitTransfer(
                                amountInput,
                                feeInput,
                                selectedWalletId,
                                selectedToWalletId,
                            )

                            QuickAddMode.EXPENSE -> onSubmitIncomeExpense(
                                TransactionType.EXPENSE,
                                amountInput,
                                selectedWalletId,
                                selectedCategoryId,
                            )

                            QuickAddMode.INCOME -> onSubmitIncomeExpense(
                                TransactionType.INCOME,
                                amountInput,
                                selectedWalletId,
                                selectedCategoryId,
                            )
                        }
                    },
                    enabled = canSubmit,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        if (selectedMode == QuickAddMode.TRANSFER) "Simpan Transfer" else "Simpan Transaksi",
                    )
                }
            }
        }
    }
}
