package id.dosa.app

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.dosa.app.security.AppLockMethod
import id.dosa.app.security.AuthAvailability
import id.dosa.app.security.BiometricAuthHelper
import id.dosa.app.ui.lock.AppLockSettingsSheet
import id.dosa.app.ui.lock.LockScreen
import id.dosa.app.ui.navigation.DosaApp
import id.dosa.app.ui.theme.DosaTheme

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

    private var isAuthPromptActive = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE,
        )
        enableEdgeToEdge()
        refreshAuthAvailability()

        setContent {
            DosaTheme {
                val lockState by appContainer.appLockManager.lockState.collectAsStateWithLifecycle()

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
                } else {
                    DosaApp(
                        repository = appContainer.ledgerRepository,
                        isAppLockEnabled = lockState.isAppLockEnabled,
                        onOpenLockSettings = {
                            settingsStatusMessage = null
                            settingsShowOpenSecurity = false
                            settingsTargetMethod = lockState.lockMethod
                            showLockSettingsSheet = true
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
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        isAuthPromptActive = false
    }

    override fun onResume() {
        super.onResume()
        appContainer.appLockManager.onAppForegrounded()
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
}
