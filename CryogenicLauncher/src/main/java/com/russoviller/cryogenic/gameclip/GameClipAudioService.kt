package com.russoviller.cryogenic.gameclip

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.ServiceCompat
import android.content.pm.ServiceInfo

/**
 * Owns the foreground MediaProjection session used only for internal playback capture.
 * It deliberately does not request or open the microphone.
 */
class GameClipAudioService : Service() {
    private var projection: MediaProjection? = null
    private var capture: GameClipAudioCapture? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        createNotificationChannel()
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("GameClip audio capture")
            .setContentText("Capturing internal game audio")
            .setOngoing(true)
            .build()
        try {
            ServiceCompat.startForeground(
                this, NOTIFICATION_ID, notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
            val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, 0)
                ?: throw IllegalArgumentException("Missing projection result")
            @Suppress("DEPRECATION")
            val resultData = intent.getParcelableExtra<Intent>(EXTRA_RESULT_DATA)
                ?: throw IllegalArgumentException("Missing projection permission data")
            val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            projection = manager.getMediaProjection(resultCode, resultData)
                ?: throw IllegalStateException("Android did not create a MediaProjection")
            val session = GameClipAudioCapture(
                projection = projection!!,
                onFormat = { format -> GameClipAudioBridge.sink?.onAudioFormat(format) },
                onSample = { bytes, pts, sampleFlags ->
                    GameClipAudioBridge.sink?.onAudioSample(bytes, pts, sampleFlags)
                },
                onFailure = { failure ->
                    Log.e(TAG, "Internal audio capture failed", failure)
                    GameClipAudioBridge.sink?.onAudioFailure(failure)
                    stopSelf()
                }
            )
            capture = session
            session.start()
        } catch (failure: Throwable) {
            Log.e(TAG, "Could not start internal audio capture", failure)
            GameClipAudioBridge.sink?.onAudioFailure(failure)
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        runCatching { capture?.close() }
        capture = null
        runCatching { projection?.stop() }
        projection = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "GameClip audio", NotificationManager.IMPORTANCE_LOW)
                )
            }
        }
    }

    companion object {
        const val EXTRA_RESULT_CODE = "gameclip.projection.result_code"
        const val EXTRA_RESULT_DATA = "gameclip.projection.result_data"
        private const val CHANNEL_ID = "gameclip_audio_capture"
        private const val NOTIFICATION_ID = 7311
        private const val TAG = "GameClipAudioService"
    }
}
