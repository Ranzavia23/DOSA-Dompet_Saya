package id.dosa.app

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import id.dosa.app.notification.NotificationPermissionHelper
import id.dosa.app.recap.DailyRecapScheduleCalculator
import id.dosa.app.security.AppLockMethod
import id.dosa.app.security.AuthAvailability
import id.dosa.app.security.BiometricAuthHelper
import id.dosa.app.ui.backup.BackupRestoreScreen
import id.dosa.app.ui.lock.AppLockSettingsSheet
import id.dosa.app.ui.lock.LockScreen
import id.dosa.app.ui.navigation.DosaApp
import id.dosa.app.ui.recap.DailyRecapSettingsSheet
import id.dosa.app.ui.theme.DosaTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : FragmentActivity() {

    private val appContainer: AppContainer
        get() = (application as DosaApplication).container

    private var authAvailability by mutableStateOf(AuthAvailability.AVAILABLE)
    private var deviceCredentialFallbackAvailable by mutableStateOf(false)
    private var lockStatusMessage by mutableStateOf<String?>(null)

    private var showLockSettingsSheet by mutableStateOf(false)
    private var settingsStatusMessage by mutableStateOf<String?>(null)
    private var settingsShowOpenSecurity by mutableStateOf(false)
    private var settingsTargetMethod by mutableStateOf(AppLockMethod.BIOMETRIC_OR_DEVICE_CREDENTIAL)

    private var showRecapSettingsSheet by mutableStateOf(false)
    private var showBackupRestoreScreen by mutableStateOf(false)
    private var hasNotificationPermission by mutableStateOf(false)
    private var showOpenNotifSettingsFallback by mutableStateOf(false)
    private var recapStatusMessage by mutableStateOf<String?>(null)

    private var isAuthPromptActive = false

    private val createBackupDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        appContainer.backupCoordinator.onExportDocumentPicked(uri)
    }

    private val openBackupDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        appContainer.backupCoordinator.onRestoreDocumentPicked(uri)
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        refreshNotificationPermission()
        if (granted) {
            showOpenNotifSettingsFallback = false
            recapStatusMessage = "Izin notifikasi aktif."
        } else {
            val canAskAgain = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                false
            }
            showOpenNotifSettingsFallback = !canAskAgain
            recapStatusMessage = if (canAskAgain) {
                "Izin notifikasi belum diberikan."
            } else {
                "Izin notifikasi ditolak permanen. Aktifkan melalui Pengaturan Notifikasi perangkat."
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showBackupRestoreScreen = savedInstanceState?.getBoolean(KEY_SHOW_BACKUP_SCREEN, false) ?: false
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE,
        )
        enableEdgeToEdge()
        refreshAuthAvailability()
        refreshNotificationPermission()

        setContent {
            DosaTheme {
                val lockState by appContainer.appLockManager.lockState.collectAsStateWithLifecycle()
                val recapState by appContainer.dailyRecapState.collectAsStateWithLifecycle()
                val backupUiState by appContainer.backupCoordinator.uiState.collectAsStateWithLifecycle()

                if (lockState.isLocked) {
                    LaunchedEffect(lockState.shouldAutoPrompt, lockState.lockMethod, authAvailability) {
                        refreshAuthAvailability()
                        if (lockState.shouldAutoPrompt && authAvailability == AuthAvailability.AVAILABLE) {
                            appContainer.appLockManager.consumeAutoPrompt()
                            triggerUnlockAuthentication(lockState.lockMethod)
                        }
                    }

                    LockScreen(
                        lockMethod = lockState.lockMethod,
                        availability = authAvailability,
                        canFallbackToDeviceCredential = deviceCredentialFallbackAvailable,
                        statusMessage = lockStatusMessage,
                        onUnlockClick = {
                            refreshAuthAvailability()
                            if (authAvailability == AuthAvailability.AVAILABLE) {
                                triggerUnlockAuthentication(lockState.lockMethod)
                            }
                        },
                        onFallbackDeviceCredentialClick = {
                            refreshAuthAvailability()
                            if (deviceCredentialFallbackAvailable) {
                                triggerUnlockAuthentication(AppLockMethod.DEVICE_CREDENTIAL_ONLY)
                            }
                        },
                        onOpenSecuritySettings = {
                            BiometricAuthHelper.openSecuritySettings(
                                activity = this@MainActivity,
                                method = lockState.lockMethod,
                            )
                        },
                        onRecheckAvailability = {
                            lockStatusMessage = null
                            refreshAuthAvailability()
                            if (authAvailability == AuthAvailability.AVAILABLE) {
                                triggerUnlockAuthentication(lockState.lockMethod)
                            }
                        },
                    )
                } else if (showBackupRestoreScreen) {
                    BackupRestoreScreen(
                        uiState = backupUiState,
                        onBack = {
                            appContainer.backupCoordinator.onScreenClosed()
                            showBackupRestoreScreen = false
                        },
                        onRequestExport = { password, confirmPassword ->
                            val fileName = appContainer.backupCoordinator.prepareExport(
                                password = password,
                                confirmPassword = confirmPassword,
                            )
                            if (fileName != null) {
                                try {
                                    createBackupDocumentLauncher.launch(fileName)
                                } catch (_: ActivityNotFoundException) {
                                    appContainer.backupCoordinator.onExportDocumentPicked(null)
                                }
                            }
                        },
                        onPickRestoreFile = {
                            try {
                                openBackupDocumentLauncher.launch(arrayOf("*/*"))
                            } catch (_: ActivityNotFoundException) {
                                appContainer.backupCoordinator.onRestoreDocumentPicked(null)
                            }
                        },
                        onConfirmRestore = { password ->
                            appContainer.backupCoordinator.startRestore(password)
                        },
                    )
                } else {
                    DosaApp(
                        repository = appContainer.ledgerRepository,
                        isAppLockEnabled = lockState.isAppLockEnabled,
                        isDailyRecapReady = recapState.enabled && hasNotificationPermission,
                        onOpenBackupRestore = {
                            showBackupRestoreScreen = true
                        },
                        onOpenLockSettings = {
                            settingsStatusMessage = null
                            settingsShowOpenSecurity = false
                            settingsTargetMethod = lockState.lockMethod
                            showLockSettingsSheet = true
                        },
                        onOpenRecapSettings = {
                            recapStatusMessage = null
                            refreshNotificationPermission()
                            appContainer.refreshDailyRecapState()
                            showRecapSettingsSheet = true
                        },
                        onSchedulesChanged = {
                            appContainer.triggerScheduledTransferProcessing()
                        },
                    )

                    if (showLockSettingsSheet) {
                        AppLockSettingsSheet(
                            lockState = lockState,
                            statusMessage = settingsStatusMessage,
                            showOpenSettingsButton = settingsShowOpenSecurity,
                            onDismiss = {
                                appContainer.appLockManager.endInAppVerification()
                                showLockSettingsSheet = false
                                settingsStatusMessage = null
                                settingsShowOpenSecurity = false
                            },
                            onToggleEnabled = { enable ->
                                handleToggleAppLock(enable = enable, currentMethod = lockState.lockMethod)
                            },
                            onSelectMethod = { newMethod ->
                                handleSelectLockMethod(newMethod = newMethod, currentMethod = lockState.lockMethod)
                            },
                            onLockNow = {
                                showLockSettingsSheet = false
                                settingsStatusMessage = null
                                settingsShowOpenSecurity = false
                                lockStatusMessage = null
                                appContainer.appLockManager.lockNow()
                            },
                            onOpenSecuritySettings = {
                                BiometricAuthHelper.openSecuritySettings(
                                    activity = this@MainActivity,
                                    method = settingsTargetMethod,
                                )
                            },
                        )
                    }

                    if (showRecapSettingsSheet) {
                        DailyRecapSettingsSheet(
                            recapState = recapState,
                            hasNotificationPermission = hasNotificationPermission,
                            requiresRuntimePermission = NotificationPermissionHelper.requiresRuntimePermission(),
                            showOpenSettingsFallback = showOpenNotifSettingsFallback,
                            statusMessage = recapStatusMessage,
                            onDismiss = {
                                showRecapSettingsSheet = false
                                recapStatusMessage = null
                            },
                            onToggleEnabled = { enabled ->
                                appContainer.setDailyRecapEnabled(enabled)
                                recapStatusMessage = if (enabled) {
                                    "Jadwal rekap harian diaktifkan (sekitar ${recapState.formattedTime()}, data ${recapState.targetDay.label.lowercase()})."
                                } else {
                                    "Jadwal rekap harian dimatikan."
                                }
                            },
                            onUpdateSchedule = { hour, minute, targetDay ->
                                appContainer.updateDailyRecapSchedule(hour, minute, targetDay)
                                val timeText = DailyRecapScheduleCalculator.formatTime(hour, minute)
                                recapStatusMessage = if (recapState.enabled) {
                                    "Jadwal diperbarui: sekitar $timeText (data ${targetDay.label.lowercase()})."
                                } else {
                                    "Pengaturan disimpan ($timeText, data ${targetDay.label.lowercase()}). Aktifkan jadwal untuk menjalankan rekap."
                                }
                            },
                            onRequestPermission = {
                                recapStatusMessage = null
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    try {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } catch (_: ActivityNotFoundException) {
                                        showOpenNotifSettingsFallback = true
                                        recapStatusMessage = "Buka Pengaturan Notifikasi perangkat untuk mengaktifkan izin."
                                        openAppNotificationSettings()
                                    }
                                } else {
                                    openAppNotificationSettings()
                                }
                            },
                            onOpenNotificationSettings = {
                                openAppNotificationSettings()
                            },
                            onSendTestNotification = {
                                sendPreviewRecapNotification()
                            },
                        )
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_SHOW_BACKUP_SCREEN, showBackupRestoreScreen)
    }

    override fun onDestroy() {
        if (!isChangingConfigurations) {
            appContainer.backupCoordinator.clearPendingExportPassword()
        }
        super.onDestroy()
    }

    override fun onPause() {
        super.onPause()
        isAuthPromptActive = false
    }

    override fun onResume() {
        super.onResume()
        appContainer.appLockManager.onAppForegrounded()
        refreshNotificationPermission()
        appContainer.refreshDailyRecapState()
        if (appContainer.appLockManager.lockState.value.isLocked) {
            refreshAuthAvailability()
        }
    }

    private fun refreshAuthAvailability() {
        val currentMethod = appContainer.appLockManager.lockState.value.lockMethod
        authAvailability = BiometricAuthHelper.checkAvailability(this, currentMethod)
        deviceCredentialFallbackAvailable =
            BiometricAuthHelper.checkAvailability(this, AppLockMethod.DEVICE_CREDENTIAL_ONLY) ==
                AuthAvailability.AVAILABLE
    }

    private fun refreshNotificationPermission() {
        hasNotificationPermission = appContainer.dailyRecapNotifier.hasPermission()
        if (hasNotificationPermission) {
            showOpenNotifSettingsFallback = false
        } else if (
            !NotificationPermissionHelper.requiresRuntimePermission() ||
            NotificationPermissionHelper.isRuntimePostNotificationsGranted(this)
        ) {
            showOpenNotifSettingsFallback = true
        }
    }

    private fun openAppNotificationSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        }
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            val detailsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
            }
            startActivity(detailsIntent)
        }
    }

    private fun sendPreviewRecapNotification() {
        lifecycleScope.launch {
            val sent = withContext(Dispatchers.IO) {
                appContainer.dailyRecapExecutor.sendPreviewRecap()
            }
            recapStatusMessage = if (sent) {
                "Notifikasi uji dikirim. Kunci layar untuk mengecek privasi layar kunci."
            } else {
                "Gagal mengirim notifikasi uji. Pastikan izin notifikasi aktif."
            }
        }
    }

    private fun triggerUnlockAuthentication(method: AppLockMethod) {
        if (isAuthPromptActive) return
        isAuthPromptActive = true
        lockStatusMessage = null

        BiometricAuthHelper.authenticate(
            activity = this,
            method = method,
            title = "Buka DOSA",
            subtitle = "Verifikasi dengan ${method.label}",
            onSuccess = {
                isAuthPromptActive = false
                lockStatusMessage = null
                appContainer.appLockManager.onAuthenticated()
            },
            onCanceled = {
                isAuthPromptActive = false
                lockStatusMessage = "Autentikasi dibatalkan. Tekan Buka Kunci untuk mencoba lagi."
            },
            onError = { message ->
                isAuthPromptActive = false
                lockStatusMessage = message
            },
        )
    }

    private fun handleToggleAppLock(enable: Boolean, currentMethod: AppLockMethod) {
        if (enable) {
            verifyAndApplySetting(
                method = currentMethod,
                title = "Aktifkan Kunci Aplikasi",
                subtitle = "Verifikasi dengan ${currentMethod.label}",
                onVerified = {
                    appContainer.appLockManager.enableAppLock(currentMethod)
                    settingsStatusMessage = "Kunci aplikasi diaktifkan."
                    settingsShowOpenSecurity = false
                },
            )
        } else {
            val primaryAvail = BiometricAuthHelper.checkAvailability(this, currentMethod)
            val methodToVerify = if (
                primaryAvail != AuthAvailability.AVAILABLE &&
                currentMethod == AppLockMethod.BIOMETRIC_ONLY &&
                BiometricAuthHelper.checkAvailability(this, AppLockMethod.DEVICE_CREDENTIAL_ONLY) ==
                AuthAvailability.AVAILABLE
            ) {
                AppLockMethod.DEVICE_CREDENTIAL_ONLY
            } else {
                currentMethod
            }

            verifyAndApplySetting(
                method = methodToVerify,
                title = "Nonaktifkan Kunci Aplikasi",
                subtitle = "Verifikasi dengan ${methodToVerify.label}",
                onVerified = {
                    appContainer.appLockManager.disableAppLock()
                    settingsStatusMessage = "Kunci aplikasi dinonaktifkan."
                    settingsShowOpenSecurity = false
                },
            )
        }
    }

    private fun handleSelectLockMethod(newMethod: AppLockMethod, currentMethod: AppLockMethod) {
        if (newMethod == currentMethod) return
        verifyAndApplySetting(
            method = newMethod,
            title = "Ubah Metode Kunci",
            subtitle = "Verifikasi ${newMethod.label} sebelum menyimpan",
            onVerified = {
                appContainer.appLockManager.updateLockMethod(newMethod)
                settingsStatusMessage = "Metode kunci diubah ke ${newMethod.label}."
                settingsShowOpenSecurity = false
            },
        )
    }

    private fun verifyAndApplySetting(
        method: AppLockMethod,
        title: String,
        subtitle: String,
        onVerified: () -> Unit,
    ) {
        if (isAuthPromptActive) return
        settingsTargetMethod = method
        val availability = BiometricAuthHelper.checkAvailability(this, method)
        if (availability != AuthAvailability.AVAILABLE) {
            settingsStatusMessage = BiometricAuthHelper.unavailableMessage(method, availability)
            settingsShowOpenSecurity = true
            return
        }

        isAuthPromptActive = true
        settingsStatusMessage = null
        settingsShowOpenSecurity = false
        appContainer.appLockManager.beginInAppVerification()

        BiometricAuthHelper.authenticate(
            activity = this,
            method = method,
            title = title,
            subtitle = subtitle,
            onSuccess = {
                isAuthPromptActive = false
                onVerified()
                appContainer.appLockManager.endInAppVerification()
            },
            onCanceled = {
                isAuthPromptActive = false
                appContainer.appLockManager.endInAppVerification()
                settingsStatusMessage = "Verifikasi dibatalkan. Pengaturan tidak diubah."
                settingsShowOpenSecurity = false
            },
            onError = { message ->
                isAuthPromptActive = false
                appContainer.appLockManager.endInAppVerification()
                settingsStatusMessage = message
                settingsShowOpenSecurity = false
            },
        )
    }

    companion object {
        private const val KEY_SHOW_BACKUP_SCREEN = "show_backup_restore_screen"
    }
}
