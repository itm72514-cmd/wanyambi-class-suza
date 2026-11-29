package com.example.data.security

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

data class BiometricCapability(
    val isAvailable: Boolean,
    val statusMessage: String,
    val needsDeviceEnrollment: Boolean = false
)

object BiometricAuthHelper {

    fun checkCapability(context: Context): BiometricCapability {
        return runCatching {
            val manager = BiometricManager.from(context)
            val authenticators = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                BIOMETRIC_STRONG or BIOMETRIC_WEAK or DEVICE_CREDENTIAL
            } else {
                BIOMETRIC_STRONG or BIOMETRIC_WEAK
            }
            when (manager.canAuthenticate(authenticators)) {
                BiometricManager.BIOMETRIC_SUCCESS -> BiometricCapability(
                    isAvailable = true,
                    statusMessage = "Alama ya Kidole / Biometric iko tayari kutumika kwenye kifaa hiki."
                )
                BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricCapability(
                    isAvailable = false,
                    needsDeviceEnrollment = true,
                    statusMessage = "Simu hii haina Alama ya Kidole iliyosajiliwa. Tafadhali weka Fingerprint kwenye Settings za simu yako."
                )
                BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> BiometricCapability(
                    isAvailable = false,
                    statusMessage = "Kifaa hiki hakina sensa ya Alama ya Kidole."
                )
                BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> BiometricCapability(
                    isAvailable = false,
                    statusMessage = "Sensa ya Alama ya Kidole haipatikani kwa sasa."
                )
                else -> BiometricCapability(
                    isAvailable = false,
                    statusMessage = "Uthibitishaji wa Alama ya Kidole haupatikani kwenye kifaa hiki."
                )
            }
        }.getOrElse {
            BiometricCapability(
                isAvailable = false,
                statusMessage = "Imeshindikana kukagua sensa ya Alama ya Kidole."
            )
        }
    }

    tailrec fun findFragmentActivity(context: Context): FragmentActivity? {
        return when (context) {
            is FragmentActivity -> context
            is ContextWrapper -> findFragmentActivity(context.baseContext)
            else -> null
        }
    }

    fun authenticate(
        context: Context,
        title: String = "Kuingia kwa Alama ya Kidole",
        subtitle: String = "Thibitisha utambulisho wako kwenye Wanyambi Class",
        description: String = "Gusa sensa ya alama ya kidole ili kufungua akaunti yako kwa usalama.",
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
        onCancelled: () -> Unit = {}
    ) {
        val activity = findFragmentActivity(context)
        if (activity == null) {
            onError("Dirisha la Alama ya Kidole halikupatikana. Tumia Barua Pepe na Nenosiri.")
            return
        }

        val capability = checkCapability(activity)
        if (!capability.isAvailable) {
            onError(capability.statusMessage)
            return
        }

        runCatching {
            val executor = ContextCompat.getMainExecutor(activity)
            val prompt = BiometricPrompt(
                activity,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        super.onAuthenticationSucceeded(result)
                        onSuccess()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        super.onAuthenticationError(errorCode, errString)
                        if (errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                            errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                            errorCode == BiometricPrompt.ERROR_CANCELED
                        ) {
                            onCancelled()
                        } else {
                            onError(errString.toString().ifBlank { "Uthibitishaji wa alama ya kidole umeshindikana." })
                        }
                    }

                    override fun onAuthenticationFailed() {
                        super.onAuthenticationFailed()
                    }
                }
            )

            val promptBuilder = BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setDescription(description)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                promptBuilder.setAllowedAuthenticators(BIOMETRIC_STRONG or BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
            } else {
                promptBuilder
                    .setAllowedAuthenticators(BIOMETRIC_STRONG or BIOMETRIC_WEAK)
                    .setNegativeButtonText("Tumia Nenosiri")
            }

            prompt.authenticate(promptBuilder.build())
        }.onFailure { err ->
            onError(err.localizedMessage ?: "Imeshindikana kufungua sensa ya Alama ya Kidole.")
        }
    }

    fun openDeviceBiometricSettings(context: Context): Boolean {
        val enrollIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_BIOMETRIC_ENROLL).apply {
                putExtra(
                    Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED,
                    BIOMETRIC_STRONG or BIOMETRIC_WEAK or DEVICE_CREDENTIAL
                )
            }
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }.apply {
            if (context !is android.app.Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

        return runCatching {
            context.startActivity(enrollIntent)
            true
        }.getOrElse {
            runCatching {
                val fallback = Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                    if (context !is android.app.Activity) {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                }
                context.startActivity(fallback)
                true
            }.getOrDefault(false)
        }
    }
}
