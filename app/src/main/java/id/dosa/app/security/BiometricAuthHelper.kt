package id.dosa.app.security

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

enum class AuthAvailability {
    AVAILABLE,
    NOT_ENROLLED,
    UNAVAILABLE,
}

object BiometricAuthHelper {

    fun checkAvailability(context: Context, method: AppLockMethod): AuthAvailability {
        val manager = BiometricManager.from(context)
        return when (manager.canAuthenticate(method.toAndroidXAuthenticators())) {
            BiometricManager.BIOMETRIC_SUCCESS -> AuthAvailability.AVAILABLE
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> AuthAvailability.NOT_ENROLLED
            else -> AuthAvailability.UNAVAILABLE
        }
    }

    fun unavailableMessage(method: AppLockMethod, availability: AuthAvailability): String =
        when (availability) {
            AuthAvailability.NOT_ENROLLED -> when (method) {
                AppLockMethod.BIOMETRIC_ONLY ->
                    "Sidik jari atau biometrik belum terdaftar di perangkat. Daftarkan terlebih dahulu di Pengaturan Keamanan."

                AppLockMethod.DEVICE_CREDENTIAL_ONLY ->
                    "PIN, pola, atau sandi kunci layar belum aktif di perangkat. Aktifkan terlebih dahulu di Pengaturan Keamanan."

                AppLockMethod.BIOMETRIC_OR_DEVICE_CREDENTIAL ->
                    "Kunci layar atau biometrik belum aktif di perangkat. Aktifkan terlebih dahulu di Pengaturan Keamanan."
            }

            AuthAvailability.UNAVAILABLE -> when (method) {
                AppLockMethod.BIOMETRIC_ONLY ->
                    "Biometrik perangkat saat ini tidak tersedia. Gunakan metode Password / PIN HP atau periksa Pengaturan Keamanan."

                AppLockMethod.DEVICE_CREDENTIAL_ONLY,
                AppLockMethod.BIOMETRIC_OR_DEVICE_CREDENTIAL,
                -> "Autentikasi perangkat saat ini tidak tersedia. Periksa Pengaturan Keamanan perangkat lalu coba lagi."
            }

            AuthAvailability.AVAILABLE -> ""
        }

    fun authenticate(
        activity: FragmentActivity,
        method: AppLockMethod,
        title: String = "Buka DOSA",
        subtitle: String = "Verifikasi identitas perangkat untuk membuka catatan dompet",
        onSuccess: () -> Unit,
        onCanceled: () -> Unit,
        onError: (String) -> Unit,
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                when (errorCode) {
                    BiometricPrompt.ERROR_USER_CANCELED,
                    BiometricPrompt.ERROR_NEGATIVE_BUTTON,
                    BiometricPrompt.ERROR_CANCELED,
                    -> onCanceled()

                    BiometricPrompt.ERROR_LOCKOUT,
                    BiometricPrompt.ERROR_LOCKOUT_PERMANENT,
                    -> onError("Terlalu banyak percobaan gagal. Gunakan kunci layar perangkat atau coba lagi sebentar.")

                    else -> onError("Autentikasi belum berhasil. Silakan coba lagi.")
                }
            }

            override fun onAuthenticationFailed() {
                super.onAuthenticationFailed()
            }
        }

        val prompt = BiometricPrompt(activity, executor, callback)
        val builder = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(method.toAndroidXAuthenticators())

        // Aturan ketat API BiometricPrompt:
        // setNegativeButtonText WAJIB untuk BIOMETRIC_STRONG saja,
        // dan DILARANG ketika DEVICE_CREDENTIAL diikutsertakan.
        if (method == AppLockMethod.BIOMETRIC_ONLY) {
            builder.setNegativeButtonText("Batal")
        }

        prompt.authenticate(builder.build())
    }

    fun openSecuritySettings(activity: FragmentActivity, method: AppLockMethod) {
        val enrollIntent = Intent(Settings.ACTION_BIOMETRIC_ENROLL).apply {
            putExtra(
                Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED,
                method.toFrameworkAuthenticators(),
            )
        }
        try {
            activity.startActivity(enrollIntent)
        } catch (_: ActivityNotFoundException) {
            openFallbackSecuritySettings(activity)
        } catch (_: SecurityException) {
            openFallbackSecuritySettings(activity)
        }
    }

    private fun openFallbackSecuritySettings(activity: FragmentActivity) {
        try {
            activity.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
        } catch (_: ActivityNotFoundException) {
            activity.startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    private fun AppLockMethod.toAndroidXAuthenticators(): Int = when (this) {
        AppLockMethod.BIOMETRIC_ONLY -> BiometricManager.Authenticators.BIOMETRIC_STRONG
        AppLockMethod.DEVICE_CREDENTIAL_ONLY -> BiometricManager.Authenticators.DEVICE_CREDENTIAL
        AppLockMethod.BIOMETRIC_OR_DEVICE_CREDENTIAL ->
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
    }

    private fun AppLockMethod.toFrameworkAuthenticators(): Int = when (this) {
        AppLockMethod.BIOMETRIC_ONLY ->
            android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG

        AppLockMethod.DEVICE_CREDENTIAL_ONLY ->
            android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL

        AppLockMethod.BIOMETRIC_OR_DEVICE_CREDENTIAL ->
            android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG or
                android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL
    }
}
