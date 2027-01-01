package com.odyssey.tv

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.security.MessageDigest

/** Checks the app is signed with our release key. A modified, re-signed copy fails this. */
internal object Integrity {
    private const val RELEASE_CERT = "1d819f187df326decd198f5443b16fdff731164c7d44496bcfe6c9c618f031a0"

    fun genuine(c: Context): Boolean = runCatching {
        val pm = c.packageManager
        @Suppress("DEPRECATION")
        val certs = if (Build.VERSION.SDK_INT >= 28)
            pm.getPackageInfo(c.packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo?.apkContentsSigners
        else pm.getPackageInfo(c.packageName, PackageManager.GET_SIGNATURES).signatures
        certs.orEmpty().any { sig -> MessageDigest.getInstance("SHA-256").digest(sig.toByteArray()).joinToString("") { "%02x".format(it) } == RELEASE_CERT }
    }.getOrDefault(false)
}
