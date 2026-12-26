package id.dosa.app.ui.recap

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import id.dosa.app.R
import id.dosa.app.recap.DailyRecapState
import id.dosa.app.recap.DailyRecapTargetDay
import id.dosa.app.ui.components.LedgerSurfaceGroup
import id.dosa.app.ui.components.SegmentedControl
import id.dosa.app.ui.theme.LocalDosaColors
import id.dosa.app.ui.theme.tabularNumbers

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyRecapSettingsSheet(
    recapState: DailyRecapState,
    hasNotificationPermission: Boolean,
    requiresRuntimePermission: Boolean = true,
    showOpenSettingsFallback: Boolean,
    statusMessage: String?,
    onDismiss: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onUpdateSchedule: (hour: Int, minute: Int, targetDay: DailyRecapTargetDay) -> Unit,
    onRequestPermission: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onSendTestNotification: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val extended = LocalDosaColors.current
    var showTimePickerDialog by remember { mutableStateOf(false) }

    val formattedTime = recapState.formattedTime()
    val targetLabelLower = recapState.targetDay.label.lowercase()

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
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Rekap Harian",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Ringkasan pemasukan dan pengeluaran $targetLabelLower dikirim setiap hari sekitar pukul $formattedTime.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            LedgerSurfaceGroup {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 64.dp)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Aktifkan Rekap Harian",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (recapState.enabled) {
                                "Aktif (sekitar $formattedTime, data $targetLabelLower)"
                            } else {
                                "Jadwal nonaktif"
                            },
                            style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = recapState.enabled,
                        onCheckedChange = onToggleEnabled,
                    )
                }
            }

            LedgerSurfaceGroup {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 56.dp)
                            .clickable { showTimePickerDialog = true }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Jam Rekap",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Format 24 jam (00:00 sampai 23:59)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = formattedTime,
                            style = MaterialTheme.typography.titleMedium.tabularNumbers(),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }

                    HorizontalDivider(
                        color = extended.hairline,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Data yang Direkap",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        SegmentedControl(
                            options = listOf(DailyRecapTargetDay.YESTERDAY, DailyRecapTargetDay.TODAY),
                            selectedOption = recapState.targetDay,
                            optionLabel = { it.label },
                            onSelect = { newTarget ->
                                if (newTarget != recapState.targetDay) {
                                    onUpdateSchedule(recapState.recapHour, recapState.recapMinute, newTarget)
                                }
                            },
                        )
                        Text(
                            text = if (recapState.targetDay == DailyRecapTargetDay.YESTERDAY) {
                                "Cocok untuk jadwal dini hari atau pagi (misal 00:05)."
                            } else {
                                "Cocok untuk jadwal malam hari (misal 21:00)."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            LedgerSurfaceGroup {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Izin notifikasi",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = when {
                                hasNotificationPermission -> "Diizinkan"
                                requiresRuntimePermission -> "Belum diizinkan"
                                else -> "Nonaktif di pengaturan"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = if (hasNotificationPermission) {
                                extended.income
                            } else {
                                extended.expense
                            },
                        )
                    }

                    HorizontalDivider(color = extended.hairline)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Rekap terakhir dikirim",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = recapState.lastSentDate ?: "Belum pernah",
                            style = MaterialTheme.typography.labelLarge.tabularNumbers(),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    HorizontalDivider(color = extended.hairline)

                    Text(
                        text = "Privasi layar kunci: hanya menampilkan \"Rekap harian tersedia\" tanpa nominal. Nominal baru terlihat saat layar dibuka.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Penjadwalan memakai WorkManager tanpa alarm presisi; keterlambatan akibat Doze atau manajemen baterai perangkat dapat terjadi.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            val showRuntimeRequestButton = requiresRuntimePermission && !showOpenSettingsFallback
            if (!hasNotificationPermission) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (showRuntimeRequestButton) {
                        Button(
                            onClick = onRequestPermission,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp),
                        ) {
                            Text("Izinkan Notifikasi")
                        }
                        TextButton(
                            onClick = onOpenNotificationSettings,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp),
                        ) {
                            Text("Buka Pengaturan Notifikasi")
                        }
                    } else {
                        Button(
                            onClick = onOpenNotificationSettings,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp),
                        ) {
                            Text("Buka Pengaturan Notifikasi")
                        }
                    }
                }
            }

            if (!statusMessage.isNullOrBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, extended.hairline),
                ) {
                    Text(
                        text = statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = onSendTestNotification,
                    enabled = hasNotificationPermission,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_notif_on),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Kirim Notifikasi Uji")
                }
                Text(
                    text = when {
                        hasNotificationPermission ->
                            "Pratinjau memakai data transaksi hari ini dan tidak memengaruhi jadwal anti-duplikat harian."
                        requiresRuntimePermission ->
                            "Izinkan notifikasi terlebih dahulu untuk mengirim pratinjau."
                        else ->
                            "Aktifkan notifikasi di Pengaturan Notifikasi perangkat untuk mengirim pratinjau."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (showTimePickerDialog) {
        val timePickerState = rememberTimePickerState(
            initialHour = recapState.recapHour,
            initialMinute = recapState.recapMinute,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { showTimePickerDialog = false },
            title = { Text("Pilih Jam Rekap") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    TimePicker(state = timePickerState)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showTimePickerDialog = false
                        onUpdateSchedule(
                            timePickerState.hour,
                            timePickerState.minute,
                            recapState.targetDay,
                        )
                    },
                ) {
                    Text("Simpan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePickerDialog = false }) {
                    Text("Batal")
                }
            },
        )
    }
}
