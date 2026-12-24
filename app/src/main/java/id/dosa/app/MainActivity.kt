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
import id.dosa.app.security.AuthAvailability
import id.dosa.app.security.BiometricAuthHelper
import id.dosa.app.ui.lock.LockScreen
import id.dosa.app.ui.navigation.DosaApp
import id.dosa.app.ui.theme.DosaTheme

class MainActivity : FragmentActivity() {

    private val appContainer: AppContainer
        get() = (application as DosaApplication).container

    private var authAvailability by mutableStateOf(AuthAvailability.AVAILABLE)
    private var lockStatusMessage by mutableStateOf<String?>(null)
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
                    LaunchedEffect(lockState.shouldAutoPrompt, authAvailability) {
                        if (lockState.shouldAutoPrompt && authAvailability == AuthAvailability.AVAILABLE) {
                            appContainer.appLockManager.consumeAutoPrompt()
                            triggerAuthentication()
                        }
                    }

                    LockScreen(
                        availability = authAvailability,
                        statusMessage = lockStatusMessage,
                        onUnlockClick = {
                            refreshAuthAvailability()
                            if (authAvailability == AuthAvailability.AVAILABLE) {
                                triggerAuthentication()
                            }
                        },
                        onOpenSecuritySettings = {
                            BiometricAuthHelper.openSecuritySettings(this@MainActivity)
                        },
                        onRecheckAvailability = {
                            lockStatusMessage = null
                            refreshAuthAvailability()
                            if (authAvailability == AuthAvailability.AVAILABLE) {
                                triggerAuthentication()
                            }
                        },
                    )
                } else {
                    DosaApp(
                        repository = appContainer.ledgerRepository,
                        onLockApp = {
                            lockStatusMessage = null
                            appContainer.appLockManager.lockNow()
                        },
                    )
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
        authAvailability = BiometricAuthHelper.checkAvailability(this)
    }

    private fun triggerAuthentication() {
        if (isAuthPromptActive) return
        isAuthPromptActive = true
        lockStatusMessage = null

        BiometricAuthHelper.authenticate(
            activity = this,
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
}
