// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal.security

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import uk.jj.removal.R
import uk.jj.removal.data.Repo
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Decides when the app locks itself. Leaving for the email app and coming straight back doesn't lock it, unless the user wants that. */
object Lock {
    private val main = Handler(Looper.getMainLooper()); private var leftAt = 0L; private var heldUntil = 0L
    private fun now() = SystemClock.elapsedRealtime()
    private fun limit() = maxOf(Repo.state.lockMinutes * 60_000L, heldUntil - leftAt, 0L)
    /** While letters are going out, locking waits, so each one is still recorded as sent. */
    @Volatile var busy: () -> Boolean = { false }
    private val run: Runnable = object : Runnable { override fun run() { if (leftAt > 0) { if (busy()) main.postDelayed(this, 3_000) else Repo.lock() } } }

    /** Android's own file picker covers the app, which would count as leaving it. */
    fun hold(ms: Long = 10 * 60_000L) { heldUntil = now() + ms }
    fun release() { if (leftAt == 0L) heldUntil = 0 }
    fun left() { if (!Repo.hasLock || Repo.locked) return; leftAt = now(); main.removeCallbacks(run); main.postDelayed(run, limit()) }
    fun back() { main.removeCallbacks(run); if (leftAt > 0 && now() - leftAt >= limit() && !busy()) Repo.lock(); leftAt = 0; heldUntil = 0 }
}

/** The phone's own fingerprint, face or PIN check. */
object PhoneCheck {
    private const val ALIAS = "removal-fingerprint-v1"; private var active: CancellationSignal? = null
    private fun saved(c: Context) = File(c.noBackupFilesDir, "fingerprint")
    private fun store() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    /** Whether the phone has any screen lock at all. */
    fun secure(c: Context) = c.getSystemService(KeyguardManager::class.java).isDeviceSecure
    /** Whether a fingerprint (or an equally strong face check) is set up. */
    fun fingerprint(c: Context): Boolean = try {
        val m = c.getSystemService(android.hardware.biometrics.BiometricManager::class.java)
        @Suppress("DEPRECATION") (if (Build.VERSION.SDK_INT >= 30) m.canAuthenticate(Authenticators.BIOMETRIC_STRONG) else m.canAuthenticate()) == android.hardware.biometrics.BiometricManager.BIOMETRIC_SUCCESS
    } catch (_: Exception) { false }

    /** Also ends the extra time the prompt was given, or the app would stay open long after the user left it. */
    fun cancel() { active?.cancel(); active = null; Lock.release() }

    /** Fingerprint, face or phone PIN. Used when the app lock follows the phone. */
    fun ask(a: Activity, done: (Boolean) -> Unit) {
        val b = BiometricPrompt.Builder(a).setTitle(a.getString(R.string.lk_prompt)).setSubtitle(a.getString(R.string.lk_prompt_sub))
        @Suppress("DEPRECATION") if (Build.VERSION.SDK_INT >= 30) b.setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL) else b.setDeviceCredentialAllowed(true)
        show(a, b, null) { ok, _ -> done(ok) }
    }

    /** The fingerprint opens a password-locked app through its own chip key, which is cancelled if a new fingerprint is added. */
    fun enrolled(c: Context) = saved(c).isFile
    fun forget(c: Context) { saved(c).delete(); runCatching { store().deleteEntry(ALIAS) } }
    fun enrol(a: Activity, key: ByteArray, done: (Boolean) -> Unit) = try {
        forget(a)
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256)
            .setUserAuthenticationRequired(true).setInvalidatedByBiometricEnrollment(true).apply { if (Build.VERSION.SDK_INT >= 30) setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG) }.build()
        val k = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply { init(spec) }.generateKey()
        strong(a, Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, k) }) { ok, c ->
            val worked = ok && c != null && runCatching { atomicWrite(saved(a), c.iv + c.doFinal(key)) }.isSuccess; key.fill(0); if (!worked) forget(a); done(worked)
        }
    } catch (_: Exception) { key.fill(0); forget(a); done(false) }
    /** Gives back the data key, or null. [gone] means the fingerprint has to be set up again. */
    fun open(a: Activity, done: (key: ByteArray?, gone: Boolean) -> Unit) {
        val (cipher, b) = try { val b = saved(a).readBytes(); Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, store().getKey(ALIAS, null) as SecretKey, GCMParameterSpec(128, b, 0, 12)) } to b } catch (_: Exception) { forget(a); done(null, true); return }
        strong(a, cipher) { ok, c -> done(if (ok && c != null) runCatching { c.doFinal(b, 12, b.size - 12) }.getOrNull() else null, false) }
    }
    private fun strong(a: Activity, cipher: Cipher, done: (Boolean, Cipher?) -> Unit) {
        val b = BiometricPrompt.Builder(a).setTitle(a.getString(R.string.lk_prompt)).setNegativeButton(a.getString(R.string.lk_use_password), a.mainExecutor) { _, _ -> cancel(); done(false, null) }
        if (Build.VERSION.SDK_INT >= 30) b.setAllowedAuthenticators(Authenticators.BIOMETRIC_STRONG)
        show(a, b, cipher, done)
    }
    private fun show(a: Activity, b: BiometricPrompt.Builder, cipher: Cipher?, done: (Boolean, Cipher?) -> Unit) {
        cancel(); val signal = CancellationSignal(); active = signal; Lock.hold()
        val back = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult) { if (active === signal) { active = null; Lock.release(); done(true, r.cryptoObject?.cipher) } }
            override fun onAuthenticationError(code: Int, m: CharSequence) { if (active === signal) { active = null; Lock.release(); done(false, null) } }
        }
        try { b.setConfirmationRequired(false).build().let { if (cipher == null) it.authenticate(signal, a.mainExecutor, back) else it.authenticate(BiometricPrompt.CryptoObject(cipher), signal, a.mainExecutor, back) } } catch (_: Exception) { active = null; Lock.release(); done(false, null) }
    }
}
