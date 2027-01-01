package com.kettchuptv.tv.offline

import android.app.Notification
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.Scheduler
import com.kettchuptv.tv.R

/** Keeps downloads going with the app in the background, with a progress notification. */
@UnstableApi
class OdysseyDownloadService : DownloadService(
    1001, DEFAULT_FOREGROUND_NOTIFICATION_UPDATE_INTERVAL, CHANNEL, R.string.downloads_channel, 0,
) {
    private val helper by lazy { DownloadNotificationHelper(this, CHANNEL) }
    override fun getDownloadManager(): DownloadManager = Downloads.manager
    override fun getScheduler(): Scheduler? = null
    override fun getForegroundNotification(downloads: MutableList<Download>, notMetRequirements: Int): Notification =
        helper.buildProgressNotification(this, R.drawable.ic_stat_download, null, null, downloads, notMetRequirements)
    companion object { const val CHANNEL = "downloads" }
}
