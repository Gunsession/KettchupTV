package com.kettchuptv.tv

import android.content.Context
import android.os.Bundle
import android.view.ContextThemeWrapper
import androidx.mediarouter.app.MediaRouteChooserDialog
import androidx.mediarouter.app.MediaRouteChooserDialogFragment
import androidx.mediarouter.app.MediaRouteControllerDialog
import androidx.mediarouter.app.MediaRouteControllerDialogFragment
import androidx.mediarouter.app.MediaRouteDialogFactory

/**
 * The Cast device list and controls need an AppCompat theme with solid colours; the app's own
 * theme has none, which made the list crash ("background can not be translucent").
 */
object CastDialogs {
    private fun themed(c: Context) = ContextThemeWrapper(c, androidx.appcompat.R.style.Theme_AppCompat_Dialog)

    class Chooser : MediaRouteChooserDialogFragment() {
        override fun onCreateChooserDialog(context: Context, savedInstanceState: Bundle?) = MediaRouteChooserDialog(themed(context))
    }

    class Controller : MediaRouteControllerDialogFragment() {
        override fun onCreateControllerDialog(context: Context, savedInstanceState: Bundle?) = MediaRouteControllerDialog(themed(context))
    }

    class Factory : MediaRouteDialogFactory() {
        override fun onCreateChooserDialogFragment() = Chooser()
        override fun onCreateControllerDialogFragment() = Controller()
    }
}
