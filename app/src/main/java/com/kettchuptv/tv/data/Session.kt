package com.kettchuptv.tv.data

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Stores the signed-in account.
 *
 * The Nova backend authenticates every call with username + MD5(password), so the
 * hash has to be kept. That is a server-side limitation: once the backend issues
 * session tokens, store only the token here.
 */
class Session(context: Context) {
    private val prefs = context.getSharedPreferences("kettchup_session", Context.MODE_PRIVATE)

    // The 1.x app used the MAC address, which Android 6+ hides (02:00:00:00:00:00).
    @SuppressLint("HardwareIds")
    val deviceId: String =
        Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: "unknown"

    /** Random per-install key the gateway approves device by device. Kept across sign-outs. */
    val deviceKey: String = prefs.getString("device_key", null) ?: ByteArray(16)
        .also { SecureRandom().nextBytes(it) }
        .joinToString("") { "%02x".format(it) }
        .also { prefs.edit().putString("device_key", it).apply() }

    /** The 6-character code an admin approves on the gateway. */
    val deviceCode: String get() = deviceKey.take(6).uppercase()

    val email: String? get() = prefs.getString("email", null)
    val passwordHash: String? get() = prefs.getString("pw", null)
    val isSignedIn: Boolean get() = email != null && passwordHash != null

    fun save(email: String, passwordHash: String) =
        prefs.edit().putString("email", email).putString("pw", passwordHash).apply()

    fun clear() = prefs.edit().remove("email").remove("pw").apply()

    fun authQuery(): Map<String, String> = mapOf(
        "device_id" to deviceId,
        "username" to (email ?: ""),
        "password" to (passwordHash ?: ""),
    )

    companion object {
        fun md5(s: String): String =
            MessageDigest.getInstance("MD5").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
