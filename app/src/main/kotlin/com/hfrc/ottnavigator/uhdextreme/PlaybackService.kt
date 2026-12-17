package com.hfrc.ottnavigator.uhdextreme

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.util.Log
import com.hfrc.ottnavigator.uhdextreme.playback.PlaybackController
import com.hfrc.ottnavigator.uhdextreme.playback.PlaybackSnapshot
import com.hfrc.ottnavigator.uhdextreme.playback.TestHooks
import com.hfrc.ottnavigator.uhdextreme.qoe.QoeRuntime

/**
 * The foreground media playback service.
 *
 * It owns the single [PlaybackController] (and therefore the single ExoPlayer instance), so
 * playback survives the activity being backgrounded and is not killed by a low-memory killer
 * that reclaims the TV UI. `START_STICKY` plus the ongoing notification are the Fire OS / MIUI
 * contract; the service stops itself only on an explicit stop/quit.
 *
 * The activity exchanges the controller through [LocalBinder]; the debug broadcast receiver
 * reaches it through [AppGraph.debugCommandHandler].
 */
class PlaybackService : Service() {

    private val binder = LocalBinder()
    private var notificationManager: NotificationManager? = null
    private var lastNotificationText: String = ""

    var controller: PlaybackController? = null
        private set

    /**
     * The QoE pipeline for this service instance. Discovery goes through `:qoe:api`; with no sink
     * module installed the registry is a NoopSink and the pipeline costs nothing.
     */
    private var qoeRuntime: QoeRuntime? = null

    inner class LocalBinder : Binder() {
        fun controller(): PlaybackController? = this@PlaybackService.controller
    }

    override fun onCreate() {
        super.onCreate()
        StartupTrace.mark("service_oncreate")
        createNotificationChannel()
        val resolved = AppGraph.resolved
        if (resolved == null) {
            Log.w(TAG, "service started before the probe resolved; stopping")
            // Honour the startForegroundService contract before leaving, so a stray debug
            // broadcast that cold-starts the process cannot raise a missing-startForeground error.
            startForegroundCompat(buildNotification("OTT Navigator UHD Extreme", "no device profile"))
            stopSelf()
            return
        }
        val qoe = QoeRuntime.create()
        qoeRuntime = qoe
        controller = PlaybackController(
            context = this,
            profile = resolved.profile,
            announcedPassthrough = resolved.facts.audio.usablePassthrough,
            onSnapshot = { snapshot -> onPlaybackSnapshot(snapshot) },
            qoe = qoe.newObserver(),
            maxConnections = AppGraph.ingestController.current().maxConnections,
            externalHeaders = { AppGraph.externalPlaybackHeaders() },
            externalTokenRefresh = { AppGraph.refreshExternalToken() },
        )
        AppGraph.controller = controller
        AppGraph.debugCommandHandler = { command -> handleDebugCommand(command) }
        startForegroundCompat(buildNotification("OTT Navigator UHD Extreme", "playback idle"))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DEBUG_PLAY -> {
                val url = intent.getStringExtra(TestHooks.EXTRA_URL)
                if (!url.isNullOrBlank()) {
                    val format = TestHooks.formatFromName(intent.getStringExtra(TestHooks.EXTRA_FORMAT))
                        ?: TestHooks.formatFromUrl(url)
                    controller?.playUrl(url, format)
                }
            }
            ACTION_DEBUG_ZAP -> controller?.zapNext()
            ACTION_DEBUG_QUIT, ACTION_STOP -> {
                controller?.stop()
                stopSelf()
                return START_NOT_STICKY
            }
        }
        return START_NOT_STICKY
    }

    /** Tarea eliminada (back/home y swipe): la reproduccion no debe sobrevivir a la app. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        controller?.stop()
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        controller?.release()
        controller = null
        // Stop the QoE dispatcher after the controller emitted its final session end (release).
        qoeRuntime?.close()
        qoeRuntime = null
        AppGraph.controller = null
        AppGraph.debugCommandHandler = null
        notificationManager?.cancel(NOTIFICATION_ID)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        super.onDestroy()
    }

    private fun onPlaybackSnapshot(snapshot: PlaybackSnapshot) {
        AppGraph.ui.playback = snapshot
        val text = if (snapshot.error != null) {
            "error: " + snapshot.error
        } else {
            snapshot.summary
        }
        if (text != lastNotificationText) {
            lastNotificationText = text
            notify(buildNotification("OTT Navigator UHD Extreme", text))
        }
    }

    private fun handleDebugCommand(command: TestHooks.DebugCommand) {
        when (command) {
            is TestHooks.DebugCommand.Play -> controller?.playUrl(command.url, command.format)
            is TestHooks.DebugCommand.Zap -> controller?.zapNext()
            is TestHooks.DebugCommand.Quit -> {
                controller?.stop()
                stopSelf()
            }
            is TestHooks.DebugCommand.Crash -> Unit
            is TestHooks.DebugCommand.Quality -> controller?.cycleQuality()
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        notificationManager = manager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Playback",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Foreground playback status"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(title: String, text: String): Notification {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or immutableFlag()
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            flags,
        )
        val stopIntent = Intent(this, PlaybackService::class.java).setAction(ACTION_STOP)
        val stopPendingIntent = PendingIntent.getService(this, 1, stopIntent, flags)
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentIntent)
            .addAction(android.R.drawable.ic_media_pause, "Stop", stopPendingIntent)
            .build()
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun notify(notification: Notification) {
        try {
            val manager = notificationManager
                ?: getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            notificationManager = manager
            manager?.notify(NOTIFICATION_ID, notification)
        } catch (t: Throwable) {
            // Notification updates are cosmetic; playback must not fail because of them.
        }
    }

    private fun immutableFlag(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0

    companion object {
        private const val TAG: String = "UHDSERVICE"
        private const val CHANNEL_ID: String = "uhd_playback"
        private const val NOTIFICATION_ID: Int = 4101

        const val ACTION_DEBUG_PLAY: String = "com.hfrc.ottnavigator.uhdextreme.action.DEBUG_PLAY"
        const val ACTION_DEBUG_ZAP: String = "com.hfrc.ottnavigator.uhdextreme.action.DEBUG_ZAP"
        const val ACTION_DEBUG_QUIT: String = "com.hfrc.ottnavigator.uhdextreme.action.DEBUG_QUIT"
        const val ACTION_STOP: String = "com.hfrc.ottnavigator.uhdextreme.action.STOP"

        /** Start (or keep) the foreground service; the caller must be able to start a FGS. */
        fun start(context: Context) {
            val intent = Intent(context, PlaybackService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        /** Deliver one debug action to the live controller (or start the service for it). */
        fun command(context: Context, action: String, url: String? = null, format: String? = null) {
            val intent = Intent(context, PlaybackService::class.java).setAction(action)
            if (url != null) intent.putExtra(TestHooks.EXTRA_URL, url)
            if (format != null) intent.putExtra(TestHooks.EXTRA_FORMAT, format)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
