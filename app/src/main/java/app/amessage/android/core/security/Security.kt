package app.amessage.android.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import app.amessage.android.BuildConfig
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Privacy-preserving logger that never prints message bodies, email bodies,
 * auth tokens, or unredacted personal identifiers.
 */
object RedactingLogger {
    private const val TAG_PREFIX = "AMessage/"

    fun d(component: String, message: String) {
        if (BuildConfig.DEBUG) {
            Log.d("$TAG_PREFIX$component", message)
        }
    }

    fun w(component: String, message: String, error: Throwable? = null) {
        if (error != null) {
            Log.w("$TAG_PREFIX$component", "$message (${error.javaClass.simpleName})")
        } else {
            Log.w("$TAG_PREFIX$component", message)
        }
    }

    fun e(component: String, message: String, error: Throwable? = null) {
        if (error != null) {
            Log.e("$TAG_PREFIX$component", "$message (${error.javaClass.simpleName})")
        } else {
            Log.e("$TAG_PREFIX$component", message)
        }
    }
}

/**
 * Manages AES-256-GCM symmetric keys backed by Android Keystore.
 */
object KeystoreManager {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val DB_KEY_ALIAS = "amessage_db_master_key_v1"
    private const val ATTACHMENT_KEY_ALIAS = "amessage_attachment_key_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val IV_LENGTH_BYTES = 12

    fun getOrCreateKey(alias: String): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getEntry(alias, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        val spec = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    fun encrypt(alias: String, plaintext: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey(alias))
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext)
        return ByteArray(iv.size + ciphertext.size).also { out ->
            System.arraycopy(iv, 0, out, 0, iv.size)
            System.arraycopy(ciphertext, 0, out, iv.size, ciphertext.size)
        }
    }

    fun decrypt(alias: String, payload: ByteArray): ByteArray {
        require(payload.size > IV_LENGTH_BYTES) { "Encrypted payload is corrupted" }
        val iv = payload.copyOfRange(0, IV_LENGTH_BYTES)
        val ciphertext = payload.copyOfRange(IV_LENGTH_BYTES, payload.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val spec = GCMParameterSpec(GCM_TAG_BITS, iv)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(alias), spec)
        return cipher.doFinal(ciphertext)
    }

    fun dbMasterKeyAlias(): String = DB_KEY_ALIAS
    fun attachmentKeyAlias(): String = ATTACHMENT_KEY_ALIAS
}

/**
 * Generates and stores a random 32-byte SQLCipher passphrase wrapped with
 * the Android Keystore master key in app-private storage.
 */
object DatabaseKeyProvider {
    private const val PREFS_NAME = "amessage_secure_meta"
    private const val KEY_WRAPPED_PASSPHRASE = "db_key_wrapped_v1"

    data class KeyResult(
        val passphrase: ByteArray?,
        val keyWasReset: Boolean
    )

    fun loadOrCreatePassphrase(context: Context): KeyResult {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val encoded = prefs.getString(KEY_WRAPPED_PASSPHRASE, null)
        if (!encoded.isNullOrBlank()) {
            return try {
                val wrapped = Base64.decode(encoded, Base64.NO_WRAP)
                val raw = KeystoreManager.decrypt(KeystoreManager.dbMasterKeyAlias(), wrapped)
                KeyResult(raw, keyWasReset = false)
            } catch (e: Exception) {
                RedactingLogger.e("Security", "Keystore unwrap failed; database recovery required", e)
                // Do not silently destroy existing data without letting caller handle recovery
                KeyResult(null, keyWasReset = true)
            }
        }
        val fresh = ByteArray(32).also { SecureRandom().nextBytes(it) }
        return try {
            val wrapped = KeystoreManager.encrypt(KeystoreManager.dbMasterKeyAlias(), fresh)
            prefs.edit()
                .putString(KEY_WRAPPED_PASSPHRASE, Base64.encodeToString(wrapped, Base64.NO_WRAP))
                .apply()
            KeyResult(fresh, keyWasReset = false)
        } catch (e: Exception) {
            RedactingLogger.e("Security", "Keystore wrapping unavailable", e)
            KeyResult(null, keyWasReset = false)
        }
    }

    fun resetPassphrase(context: Context): ByteArray {
        val fresh = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val wrapped = KeystoreManager.encrypt(KeystoreManager.dbMasterKeyAlias(), fresh)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_WRAPPED_PASSPHRASE, Base64.encodeToString(wrapped, Base64.NO_WRAP))
            .apply()
        return fresh
    }
}

/**
 * Encrypts and decrypts locally stored attachment files using AES-256-GCM.
 */
object AttachmentCipher {
    fun writeEncrypted(file: File, bytes: ByteArray) {
        file.parentFile?.mkdirs()
        val encrypted = KeystoreManager.encrypt(KeystoreManager.attachmentKeyAlias(), bytes)
        file.writeBytes(encrypted)
    }

    fun readEncrypted(file: File): ByteArray {
        val encrypted = file.readBytes()
        return KeystoreManager.decrypt(KeystoreManager.attachmentKeyAlias(), encrypted)
    }
}

/**
 * Safe BiometricPrompt helper allowing optional local app lock.
 */
object BiometricLockManager {
    private const val ALLOWED_AUTHENTICATORS =
        BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL

    fun canAuthenticate(context: Context): Boolean {
        val manager = BiometricManager.from(context)
        return manager.canAuthenticate(ALLOWED_AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun promptUnlock(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                onError(errString.toString())
            }
        }
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(ALLOWED_AUTHENTICATORS)
            .build()
        BiometricPrompt(activity, executor, callback).authenticate(promptInfo)
    }
}
