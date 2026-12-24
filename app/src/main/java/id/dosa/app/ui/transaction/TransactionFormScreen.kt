package id.dosa.app.ui.transaction

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.dosa.app.domain.model.TransactionType
import id.dosa.app.ui.components.ConfirmActionDialog
import id.dosa.app.ui.components.RupiahVisualTransformation
import id.dosa.app.ui.components.SelectorDropdown
import id.dosa.app.ui.components.filterRupiahDigitsInput
import id.dosa.app.ui.theme.tabularNumbers
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransactionFormScreen(
    viewModel: TransactionFormViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showDatePicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(state.isSaved, state.isDeleted) {
        if (state.isSaved || state.isDeleted) {
            onBack()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(if (state.isEditMode) "Edit Transaksi" else "Tambah Transaksi") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
                actions = {
                    if (state.isEditMode) {
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Hapus transaksi",
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        if (state.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator()
                    Text(
                        text = "Memuat formulir transaksi...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Jenis Transaksi",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf(
                    TransactionType.EXPENSE,
                    TransactionType.INCOME,
                    TransactionType.TRANSFER,
                    TransactionType.ADJUSTMENT,
                    TransactionType.OPENING,
                ).forEach { type ->
                    FilterChip(
                        selected = state.type == type,
                        onClick = { viewModel.onTypeChange(type) },
                        shape = RoundedCornerShape(10.dp),
                        label = { Text(type.label) },
                    )
                }
            }

            if (state.type == TransactionType.ADJUSTMENT) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !state.adjustmentNegative,
                        onClick = { viewModel.onAdjustmentSignChange(false) },
                        shape = RoundedCornerShape(10.dp),
                        label = { Text("+ Tambah Saldo") },
                    )
                    FilterChip(
                        selected = state.adjustmentNegative,
                        onClick = { viewModel.onAdjustmentSignChange(true) },
                        shape = RoundedCornerShape(10.dp),
                        label = { Text("- Kurangi Saldo") },
                    )
                }
            }

            OutlinedTextField(
                value = state.amountInput,
                onValueChange = { viewModel.onAmountChange(filterRupiahDigitsInput(it)) },
                label = {
                    Text(
                        when (state.type) {
                            TransactionType.OPENING -> "Nominal Saldo Awal (boleh 0)"
                            TransactionType.ADJUSTMENT -> "Nominal Koreksi"
                            else -> "Nominal (Rp)"
                        },
                    )
                },
                prefix = {
                    val sign = if (state.type == TransactionType.ADJUSTMENT && state.adjustmentNegative) "-" else ""
                    Text("${sign}Rp ")
                },
                textStyle = MaterialTheme.typography.bodyLarge.tabularNumbers(),
                visualTransformation = remember { RupiahVisualTransformation() },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )

            SelectorDropdown(
                label = if (state.type == TransactionType.TRANSFER) "Dompet Asal" else "Dompet",
                items = state.availableWallets,
                selectedItem = state.availableWallets.find { it.id == state.walletId },
                itemLabel = { wallet ->
                    val archiveTag = if (wallet.archived) " (Arsip)" else ""
                    "${wallet.name}$archiveTag (${wallet.type.label})"
                },
                onSelect = { viewModel.onWalletChange(it.id) },
                placeholder = "Belum ada dompet",
            )

            if (state.type == TransactionType.TRANSFER) {
                SelectorDropdown(
                    label = "Dompet Tujuan",
                    items = state.availableToWallets,
                    selectedItem = state.availableToWallets.find { it.id == state.toWalletId },
                    itemLabel = { wallet ->
                        val archiveTag = if (wallet.archived) " (Arsip)" else ""
                        "${wallet.name}$archiveTag (${wallet.type.label})"
                    },
                    onSelect = { viewModel.onToWalletChange(it.id) },
                    placeholder = "Butuh minimal 2 dompet",
                )

                OutlinedTextField(
                    value = state.feeInput,
                    onValueChange = { viewModel.onFeeChange(filterRupiahDigitsInput(it)) },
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
            }

            if (state.type == TransactionType.INCOME || state.type == TransactionType.EXPENSE) {
                SelectorDropdown(
                    label = "Kategori",
                    items = state.availableCategories,
                    selectedItem = state.availableCategories.find { it.id == state.categoryId },
                    itemLabel = { category ->
                        if (category.archived) "${category.name} (Arsip)" else category.name
                    },
                    onSelect = { viewModel.onCategoryChange(it.id) },
                    placeholder = "Belum ada kategori",
                )
            }

            OutlinedTextField(
                value = state.dateInput,
                onValueChange = { viewModel.onDateChange(it) },
                label = { Text("Tanggal (YYYY-MM-DD)") },
                textStyle = MaterialTheme.typography.bodyLarge.tabularNumbers(),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                trailingIcon = {
                    IconButton(onClick = { showDatePicker = true }) {
                        Icon(Icons.Default.DateRange, contentDescription = "Pilih tanggal")
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = state.noteInput,
                onValueChange = { viewModel.onNoteChange(it) },
                label = { Text("Catatan (opsional)") },
                maxLines = 3,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            if (state.errorMessage != null) {
                Text(
                    text = state.errorMessage.orEmpty(),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = { viewModel.save() },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (state.isEditMode) "Simpan Perubahan" else "Simpan Transaksi")
            }
        }
    }

    if (showDatePicker) {
        val initialMillis = runCatching {
            LocalDate.parse(state.dateInput)
                .atStartOfDay(ZoneOffset.UTC)
                .toInstant()
                .toEpochMilli()
        }.getOrElse {
            LocalDate.now().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val selectedMillis = datePickerState.selectedDateMillis
                        if (selectedMillis != null) {
                            val localDate = Instant.ofEpochMilli(selectedMillis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                            viewModel.onDateChange(localDate.toString())
                        }
                        showDatePicker = false
                    },
                ) {
                    Text("Pilih")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Batal")
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showDeleteConfirm) {
        ConfirmActionDialog(
            title = "Hapus transaksi?",
            message = "Transaksi ini akan dihapus permanen dan saldo dompet akan dihitung ulang.",
            confirmText = "Hapus",
            isDestructive = true,
            onConfirm = {
                showDeleteConfirm = false
                viewModel.delete()
            },
            onDismiss = { showDeleteConfirm = false },
        )
    }
}
