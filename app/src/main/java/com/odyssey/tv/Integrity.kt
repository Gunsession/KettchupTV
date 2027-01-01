package com.odyssey.tv

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.security.MessageDigest
import java.net.HttpURLConnection
import java.net.URL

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

    /** Best-effort POST of a crash trace. Runs on its own thread (the crash is usually on the
     *  main thread, where Android forbids network), and the caller waits up to a few seconds. */
    fun postCrash(root: String, deviceKey: String, text: String) {
        if (root.isBlank()) return
        val worker = Thread {
            runCatching {
                val c = URL(root + "social/crash").openConnection() as HttpURLConnection
                c.requestMethod = "POST"; c.connectTimeout = 3000; c.readTimeout = 3000; c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.setRequestProperty("X-Device-Key", deviceKey)
                val body = org.json.JSONObject().put("text", text).toString().toByteArray()
                c.outputStream.use { it.write(body) }
                c.responseCode
                c.disconnect()
            }
        }
        worker.start()
        worker.join(4000)
    }
}
