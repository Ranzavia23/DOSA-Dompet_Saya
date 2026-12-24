package id.dosa.app.ui.schedule

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import id.dosa.app.domain.model.ScheduleFrequency
import id.dosa.app.ui.components.ConfirmActionDialog
import id.dosa.app.ui.components.EmptyStateSection
import id.dosa.app.ui.components.RupiahVisualTransformation
import id.dosa.app.ui.components.SegmentedControl
import id.dosa.app.ui.components.SelectorDropdown
import id.dosa.app.ui.components.filterRupiahDigitsInput
import id.dosa.app.ui.theme.tabularNumbers
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduledTransferFormScreen(
    viewModel: ScheduledTransferFormViewModel,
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
                title = {
                    Text(
                        text = if (state.isEditMode) "Edit Jadwal Transfer" else "Buat Jadwal Transfer",
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Kembali",
                        )
                    }
                },
                actions = {
                    if (state.isEditMode) {
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Hapus jadwal transfer",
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
                        text = "Memuat formulir jadwal...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            return@Scaffold
        }

        if (!state.isEditMode && state.activeWalletCount < 2) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(16.dp),
            ) {
                EmptyStateSection(
                    title = "Butuh minimal 2 dompet aktif",
                    description = "Tambahkan atau aktifkan minimal dua dompet untuk membuat jadwal transfer otomatis.",
                    actionLabel = "Kembali",
                    onAction = onBack,
                )
            }
            return@Scaffold
        }

        val todayStr = remember { LocalDate.now().toString() }
        val parsedDate = remember(state.nextRunDateInput) {
            runCatching { LocalDate.parse(state.nextRunDateInput) }.getOrNull()
        }
        val isStartingToday = !state.isEditMode && state.nextRunDateInput == todayStr

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = state.nameInput,
                onValueChange = { viewModel.onNameChange(it) },
                label = { Text("Nama Jadwal (opsional)") },
                placeholder = { Text("Misal: Tabungan rutin atau bayar kos") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            SelectorDropdown(
                label = "Dompet Asal",
                items = state.availableFromWallets,
                selectedItem = state.availableFromWallets.find { it.id == state.fromWalletId },
                itemLabel = { wallet ->
                    val archiveTag = if (wallet.archived) " (Arsip)" else ""
                    "${wallet.name}$archiveTag (${wallet.type.label})"
                },
                onSelect = { viewModel.onFromWalletChange(it.id) },
                placeholder = "Pilih dompet asal",
            )

            SelectorDropdown(
                label = "Dompet Tujuan",
                items = state.availableToWallets,
                selectedItem = state.availableToWallets.find { it.id == state.toWalletId },
                itemLabel = { wallet ->
                    val archiveTag = if (wallet.archived) " (Arsip)" else ""
                    "${wallet.name}$archiveTag (${wallet.type.label})"
                },
                onSelect = { viewModel.onToWalletChange(it.id) },
                placeholder = "Butuh minimal 2 dompet aktif",
            )

            OutlinedTextField(
                value = state.amountInput,
                onValueChange = { viewModel.onAmountChange(filterRupiahDigitsInput(it)) },
                label = { Text("Nominal Transfer (Rp)") },
                prefix = { Text("Rp ") },
                textStyle = MaterialTheme.typography.bodyLarge.tabularNumbers(),
                visualTransformation = remember { RupiahVisualTransformation() },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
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

            Text(
                text = "Frekuensi",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SegmentedControl(
                options = ScheduleFrequency.entries,
                selectedOption = state.frequency,
                optionLabel = { it.label },
                onSelect = { viewModel.onFrequencyChange(it) },
            )

            OutlinedTextField(
                value = state.nextRunDateInput,
                onValueChange = { viewModel.onDateChange(it) },
                label = {
                    Text(
                        if (state.isEditMode) {
                            "Jadwal Berikutnya (YYYY-MM-DD)"
                        } else {
                            "Tanggal Mulai (YYYY-MM-DD)"
                        },
                    )
                },
                textStyle = MaterialTheme.typography.bodyLarge.tabularNumbers(),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                trailingIcon = {
                    IconButton(onClick = { showDatePicker = true }) {
                        Icon(
                            imageVector = Icons.Default.DateRange,
                            contentDescription = "Pilih tanggal jadwal",
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )

            if (state.frequency == ScheduleFrequency.MONTHLY && parsedDate != null) {
                val day = parsedDate.dayOfMonth
                val monthlyHint = if (day >= 29) {
                    "Jadwal bulanan mengikuti tanggal $day. Pada bulan yang lebih pendek, transfer menyesuaikan hari terakhir bulan lalu kembali ke tanggal $day."
                } else {
                    "Jadwal bulanan akan berulang setiap tanggal $day."
                }
                Text(
                    text = monthlyHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (isStartingToday) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Tanggal mulai adalah hari ini. Transfer pertama akan langsung diproses saat jadwal disimpan jika saldo dompet asal mencukupi.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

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
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp),
            ) {
                Text(if (state.isEditMode) "Simpan Perubahan" else "Simpan Jadwal")
            }
        }
    }

    if (showDatePicker) {
        val initialMillis = runCatching {
            LocalDate.parse(state.nextRunDateInput)
                .atStartOfDay(ZoneOffset.UTC)
                .toInstant()
                .toEpochMilli()
        }.getOrElse {
            LocalDate.now().plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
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
            title = "Hapus jadwal transfer?",
            message = "Jadwal ini akan dihapus permanen. Transaksi yang sudah pernah tercipta sebelumnya tetap tersimpan.",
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
