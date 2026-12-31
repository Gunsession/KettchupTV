package com.kettchuptv.tv.ui

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.pm.PackageManager
import android.os.Build
import android.util.Rational
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Picture-in-picture for the player: a small floating window that keeps playing while
 * the person uses other apps or takes a call. Android 8+ only; TVs and phones that
 * don't support it simply never enter it.
 */
object Pip {
    /** True while the player screen is open, so leaving the app shrinks it into a window. */
    @Volatile var playerOpen = false
    private val _active = MutableStateFlow(false)
    val active: StateFlow<Boolean> = _active
    internal fun setActive(v: Boolean) { _active.value = v }

    fun supported(a: Activity) = Build.VERSION.SDK_INT >= 26 &&
        a.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    private fun params(auto: Boolean): PictureInPictureParams? {
        if (Build.VERSION.SDK_INT < 26) return null
        val b = PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9))
        if (Build.VERSION.SDK_INT >= 31) b.setAutoEnterEnabled(auto).setSeamlessResizeEnabled(true)
        return b.build()
    }

    /** Android 12+: shrink to a window automatically on Home / app switch while playing. */
    fun setAuto(a: Activity, on: Boolean) {
        if (Build.VERSION.SDK_INT >= 26 && supported(a)) runCatching { a.setPictureInPictureParams(params(on)!!) }
    }

    fun enter(a: Activity) {
        if (Build.VERSION.SDK_INT >= 26 && supported(a)) runCatching { a.enterPictureInPictureMode(params(true)!!) }
    }
}
