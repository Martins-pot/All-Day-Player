package com.mertscript.alldayplay.classes

import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import android.telephony.PhoneStateListener
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat.startForeground
import androidx.core.content.ContextCompat
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import com.mertscript.alldayplay.R
import java.io.File
const val PREF_AUDIO_INDEX = "audio_index"
const val PREF_AUDIO_POSITION = "audio_position"


class AudioService : Service() {

    companion object {
        const val ACTION_PLAY = "com.mertscript.alldayplay.ACTION_PLAY"
        const val ACTION_PAUSE = "com.mertscript.alldayplay.ACTION_PAUSE"
        const val ACTION_NEXT = "com.mertscript.alldayplay.ACTION_NEXT"
    }

    private lateinit var mediaPlayer: MediaPlayer

    private lateinit var receiver: BroadcastReceiver
    private var wasPausedBySystem = false
    private lateinit var bluetoothReceiver: BroadcastReceiver
    private lateinit var telephonyManager: TelephonyManager
    private lateinit var phoneStateListener: PhoneStateListener
    private lateinit var mediaSession: MediaSessionCompat


    override fun onCreate() {
        super.onCreate()
//        AudioPlayer.start(this)

        val prefs = getSharedPreferences("audio_prefs", Context.MODE_PRIVATE)
        val isPlaying = prefs.getBoolean("is_audio_playing", true)
        AudioPlayer.start(this, resume = isPlaying)



        // Register broadcast receiver
        receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    BluetoothDevice.ACTION_ACL_CONNECTED -> {
                        if (AudioPlayer.isPlaying) {
                            AudioPlayer.pause(this@AudioService)
                            wasPausedBySystem = true
                        }
                    }
                    BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                        if (wasPausedBySystem) {
                            AudioPlayer.resume(this@AudioService)
                            wasPausedBySystem = false
                        }
                    }
                    TelephonyManager.ACTION_PHONE_STATE_CHANGED -> {
                        val stateStr = intent.getStringExtra(TelephonyManager.EXTRA_STATE)
                        when (stateStr) {
                            TelephonyManager.EXTRA_STATE_RINGING,
                            TelephonyManager.EXTRA_STATE_OFFHOOK -> {
                                if (AudioPlayer.isPlaying) {
                                    AudioPlayer.pause(this@AudioService)
                                    wasPausedBySystem = true
                                }
                            }
                            TelephonyManager.EXTRA_STATE_IDLE -> {
                                if (wasPausedBySystem) {
                                    AudioPlayer.resume(this@AudioService)
                                    wasPausedBySystem = false
                                }
                            }
                        }
                    }
                }
            }
        }

        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(TelephonyManager.ACTION_PHONE_STATE_CHANGED)
        }
        registerReceiver(receiver, filter)


    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Create notification to comply with foreground service
        val notification = AudioPlayer.createNotification(
            this,
            if (AudioPlayer.isPlaying) "Audio" else "Paused",
            AudioPlayer.isPlaying,
            AudioPlayer.mediaPlayer?.currentPosition ?: 0,
            AudioPlayer.mediaPlayer?.duration ?: 0
        )
        startForeground(1, notification)

        when (intent?.action) {
            ACTION_PLAY -> {
                if (AudioPlayer.mediaPlayer != null) {
                    AudioPlayer.resume(this)
                } else {
                    AudioPlayer.start(this, true)
                }
            }
            ACTION_PAUSE -> AudioPlayer.pause(this)
            ACTION_NEXT -> AudioPlayer.skipToNext(this)
        }
        return START_STICKY
    }

//    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
//        when (intent?.action) {
//            ACTION_PLAY -> {
//                if (AudioPlayer.mediaPlayer != null) {
//                    AudioPlayer.resume(this)
//                } else {
//                    AudioPlayer.start(this, true)
//                }
//            }
//            ACTION_PAUSE -> AudioPlayer.pause(this)
//            ACTION_NEXT -> AudioPlayer.skipToNext(this)
//        }
//        return START_STICKY
//    }

    override fun onDestroy() {
        super.onDestroy()
        AudioPlayer.mediaPlayer?.release()
        AudioPlayer.mediaPlayer = null

        // Unregister the receiver you registered in onCreate
        if (::receiver.isInitialized) {
            unregisterReceiver(receiver)
        }

        // If you had registered bluetoothReceiver separately, unregister it
        if (::bluetoothReceiver.isInitialized) {
            unregisterReceiver(bluetoothReceiver)
        }

        // Stop listening for phone state changes
        if (::telephonyManager.isInitialized && ::phoneStateListener.isInitialized) {
            telephonyManager.listen(phoneStateListener, PhoneStateListener.LISTEN_NONE)
        }
    }




    object AudioPlayer {
         var mediaPlayer: MediaPlayer? = null
        private var currentIndex = 0
        private lateinit var audioUris: List<Uri>

        val isPlaying: Boolean
            get() = mediaPlayer?.isPlaying == true

        fun start(context: Context, resume: Boolean = true) {
            val file1 = File(context.filesDir, "masked_audio.mp3")
            val file2 = File(context.filesDir, "silent_audio.mp3")

            // Load currentIndex before building the list
            val savedPosition = loadState(context)

            ContextCompat.startForegroundService(
                context,
                Intent(context, AudioService::class.java)
            )

            // Now build the audio list (order must be consistent!)
            audioUris = listOf(
                if (file1.exists()) Uri.fromFile(file1)
                else Uri.parse("android.resource://${context.packageName}/${R.raw.masked_audio}"),
                if (file2.exists()) Uri.fromFile(file2)
                else Uri.parse("android.resource://${context.packageName}/${R.raw.silent_audio}")
            )

            play(context, currentIndex, savedPosition, resume)


        }



        private fun play(context: Context, index: Int, position: Int, resume: Boolean) {
            release(context)

            try {
                mediaPlayer = MediaPlayer().apply {
                    setDataSource(context, audioUris[index])
                    isLooping = true
                    prepare()

                    applyVolumeFromPrefs(context)

                    if (resume) {
                        seekTo(position)
                        start()
                        val title = if (index == 0) "Silent" else "Masked"
                        createNotification(context, title, true, position, duration)
                    }

                    setOnCompletionListener {
                        currentIndex = (currentIndex + 1) % audioUris.size
                        saveState(context, 0)
                        play(context, currentIndex, 0, resume = true)
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }


        fun pause(context: Context) {
            mediaPlayer?.let {
                it.pause()
                saveState(context, it.currentPosition)
                createNotification(context, if (currentIndex == 0) "Silent" else "Masked", false, it.currentPosition, it.duration)
                sendPlaybackStatus(context, false, false)
            }
            context.getSharedPreferences("audio_prefs", Context.MODE_PRIVATE)
                .edit().putBoolean("is_audio_playing", false).apply()
        }

        fun resume(context: Context) {
            mediaPlayer?.let {
                it.start()
                createNotification(context, if (currentIndex == 0) "Silent" else "Masked", true, it.currentPosition, it.duration)
                sendPlaybackStatus(context, true, false)
            }

            context.getSharedPreferences("audio_prefs", Context.MODE_PRIVATE)
                .edit().putBoolean("is_audio_playing", true).apply()
        }

        fun release(context: Context) {
            mediaPlayer?.let {
                saveState(context, it.currentPosition)
                it.release()

            }
            mediaPlayer = null
            mediaSession?.release()
            mediaSession = null

        }

        fun getCurrentTrackName(context: Context): String {
            return when (currentIndex) {
                0 -> "Masked Audio"
                1 -> "Silent Audio"
                else -> "Unknown"
            }
        }
        fun getCurrentTrackFilename(context: Context): String {
            return audioUris.getOrNull(currentIndex)?.lastPathSegment ?: "Unknown"
        }

        fun setVolume(appVolumePercent: Float, context: Context) {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val currentVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
            val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).toFloat()
            val systemFraction = if (maxVolume == 0f) 1f else currentVolume / maxVolume
            val minSystemFraction = 0.05f
            val safeFraction = systemFraction.coerceAtLeast(minSystemFraction)

            val internalVolume = (appVolumePercent / 100f) / safeFraction
            val clampedVolume = internalVolume.coerceIn(0f, 1f)

            mediaPlayer?.setVolume(clampedVolume, clampedVolume)

            context.getSharedPreferences("audio_prefs", Context.MODE_PRIVATE)
                .edit().putInt("user_volume", appVolumePercent.toInt()).apply()
        }

        fun getEffectiveLoudness(appVolumePercent: Float, context: Context): Float {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val currentVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
            val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).toFloat()
            val systemFraction = if (maxVolume == 0f) 1f else currentVolume / maxVolume
            return (appVolumePercent / 100f) * systemFraction
        }

        fun smoothSetVolume(targetPercent: Float, context: Context) {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val currentVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
            val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).toFloat()
            val systemFraction = if (maxVolume == 0f) 1f else currentVolume / maxVolume
            val minSystemFraction = 0.05f
            val safeFraction = systemFraction.coerceAtLeast(minSystemFraction)

            val targetVolume = (targetPercent / 100f) / safeFraction
            val clampedTarget = targetVolume.coerceIn(0f, 1f)

            val current = FloatArray(1)
            mediaPlayer?.let {
                it.getVolume(current)
                val animator = ValueAnimator.ofFloat(current[0], clampedTarget).apply {
                    duration = 300
                    addUpdateListener { animation ->
                        val value = animation.animatedValue as Float
                        mediaPlayer?.setVolume(value, value)
                    }
                    start()
                }
            }
        }

        fun getCurrentPosition(): Int {
            return mediaPlayer?.currentPosition ?: 0
        }

        fun getDuration(): Int {
            return mediaPlayer?.duration ?: 0
        }

//        fun isPlaying(): Boolean {
//            return mediaPlayer?.isPlaying == true
//        }
fun replaceWithFile(file: File, context: Context, replaceMasked: Boolean) {
    val newUri = Uri.fromFile(file)

    val otherFile = File(
        context.filesDir,
        if (replaceMasked) "masked_audio.mp3" else "silent_audio.mp3"
    )

    val otherUri = if (otherFile.exists()) {
        Uri.fromFile(otherFile)
    } else {
        Uri.parse("android.resource://${context.packageName}/${if (replaceMasked) R.raw.masked_audio else R.raw.silent_audio}")
    }

    // Place new audio in the correct position
    audioUris = if (replaceMasked) {
        listOf(newUri, otherUri)
    } else {
        listOf(otherUri, newUri)
    }

    currentIndex = if (replaceMasked) 0 else 1

    release(context)
    saveState(context, 0)
    play(context, currentIndex, 0, resume = true)
    sendPlaybackStatus(context, true, true)
}




        fun skipToNext(context: Context) {
            if (audioUris.isEmpty()) return

            val currentPos = mediaPlayer?.currentPosition ?: 0
            val prefs = context.getSharedPreferences("audio_prefs", Context.MODE_PRIVATE)
            prefs.edit()
                .putInt(PREF_AUDIO_INDEX, currentIndex)
                .putInt("last_position_$currentIndex", currentPos)
                .apply()

            currentIndex = (currentIndex + 1) % audioUris.size
            val savedPosition = prefs.getInt("last_position_$currentIndex", 0)

            release(context)
            play(context, currentIndex, savedPosition, true)

            sendPlaybackStatus(context, false, true)
        }


        private fun MediaPlayer.getVolume(out: FloatArray) {
            out[0] = 0.5f // crude estimate — Android does not expose actual volume
        }

        private fun MediaPlayer.applyVolumeFromPrefs(context: Context) {
            val prefs = context.getSharedPreferences("audio_prefs", Context.MODE_PRIVATE)
            val volumePercent = prefs.getInt("user_volume", 50)
            val volume = volumePercent / 100f
            setVolume(volume, volume)
        }



        private fun saveState(context: Context, position: Int) {
            val prefs = context.getSharedPreferences("audio_prefs", Context.MODE_PRIVATE)
            prefs.edit()
                .putInt(PREF_AUDIO_INDEX, currentIndex)
                .putInt("last_position_$currentIndex", position)
                .putBoolean("is_audio_playing", mediaPlayer?.isPlaying == true)
                .apply()
        }





        private fun loadState(context: Context): Int {
            val prefs = context.getSharedPreferences("audio_prefs", Context.MODE_PRIVATE)
            currentIndex = prefs.getInt(PREF_AUDIO_INDEX, 0)
            return prefs.getInt("last_position_$currentIndex", 0)
        }



        private const val PREF_AUDIO_INDEX = "audio_index"
        private const val PREF_AUDIO_POSITION = "audio_position"

        private var mediaSession: MediaSessionCompat? = null

        fun createNotification(
            context: Context,
            title: String,
            isPlaying: Boolean,
            position: Int,
            duration: Int
        ): Notification {
            val channelId = "audio_channel"
            val notificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            // Create notification channel (Android 8+)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    channelId,
                    "Audio Playback",
                    NotificationManager.IMPORTANCE_LOW
                )
                notificationManager.createNotificationChannel(channel)
            }

            // MediaSession to show lockscreen controls
            if (mediaSession == null) {
                mediaSession = MediaSessionCompat(context, "AudioSession").apply {
                    isActive = true
                    setCallback(object : MediaSessionCompat.Callback() {
                        override fun onPause() {
                            pause(context)
                            sendPlaybackStatus(context, false, false)

                        }

                        override fun onPlay() {
                            resume(context)
                            sendPlaybackStatus(context, true, false)

                        }

                        override fun onSkipToNext() {
                            currentIndex = (currentIndex + 1) % audioUris.size
                            play(context, currentIndex, 0, resume = true)
                            sendPlaybackStatus(context, true, true)

                        }
                    })
                }
            }


            val playbackState = PlaybackStateCompat.Builder()
                .setActions(
                    PlaybackStateCompat.ACTION_PLAY or
                            PlaybackStateCompat.ACTION_PAUSE or
                            PlaybackStateCompat.ACTION_SKIP_TO_NEXT
                )
                .setState(
                    if (isPlaying) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED,
                    position.toLong(),
                    1.0f
                )
                .build()

            mediaSession?.setPlaybackState(playbackState)

            val playPauseAction = if (isPlaying) {
                NotificationCompat.Action(
                    android.R.drawable.ic_media_pause,
                    "Pause",
                    getPendingIntent(context, AudioService.ACTION_PAUSE)
                )
            } else {
                NotificationCompat.Action(
                    android.R.drawable.ic_media_play,
                    "Play",
                    getPendingIntent(context, AudioService.ACTION_PLAY)
                )
            }

            val nextAction = NotificationCompat.Action(
                android.R.drawable.ic_media_next,
                "Next",
                getPendingIntent(context, AudioService.ACTION_NEXT)
            )

            val notification = NotificationCompat.Builder(context, channelId)
                .setContentTitle(title)
                .setContentText(if (isPlaying) "Playing" else "Paused")
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setOnlyAlertOnce(true)
                .setOngoing(isPlaying)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC) // Show on lockscreen
                .addAction(playPauseAction)
                .addAction(nextAction)
                .setStyle(
                    androidx.media.app.NotificationCompat.MediaStyle()
                        .setMediaSession(mediaSession?.sessionToken)
                        .setShowActionsInCompactView(0, 1) // show play/pause and next on lock screen
                )
                .build()

            notificationManager.notify(1, notification)

            return notification
        }

        private fun getPendingIntent(context: Context, action: String): PendingIntent {
            val intent = Intent(context, AudioService::class.java).apply {
                this.action = action
            }

            return PendingIntent.getService(
                context,
                action.hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }


        private fun sendPlaybackStatus(context: Context, isPlaying: Boolean, skip : Boolean) {
            val intent = Intent("AUDIO_PLAYBACK_STATUS")
            intent.putExtra("trackIndex", currentIndex)
            intent.putExtra("isPlaying", isPlaying)
            intent.putExtra("skip", skip)
//            context.sendBroadcast(intent)

            LocalBroadcastManager.getInstance(context).sendBroadcast(intent)
        }




    }




    override fun onBind(intent: Intent?): IBinder? = null
}















//object AudioPlayer {
////        var mediaPlayer: MediaPlayer? = null
//
//    fun MediaPlayer.getVolume(out: FloatArray) {
//        // crude estimate, because Android doesn't expose getVolume
//        out[0] = 0.5f // assume midpoint as default
//    }
//
//    var mediaPlayer: MediaPlayer? = null
//    val isPlaying: Boolean
//        get() = mediaPlayer?.isPlaying == true
//
//
//    fun start(context: Context, resume: Boolean = true) {
//        if (mediaPlayer == null) {
//            val file = File(context.filesDir, "selected_audio.mp3")
//            mediaPlayer = MediaPlayer().apply {
//                try {
//                    if (file.exists()) {
//                        setDataSource(file.absolutePath)
//                    } else {
//                        setDataSource(context, Uri.parse("android.resource://${context.packageName}/${R.raw.bg_music}"))
//                    }
//                    isLooping = true
//                    prepare()
//
//                    applyVolumeFromPrefs(context) // 🔥 Correct volume application
//
//                    if (resume) start()
//                } catch (e: Exception) {
//                    e.printStackTrace()
//                }
//            }
//        } else {
//            mediaPlayer?.applyVolumeFromPrefs(context) // 🔥 even if already exists
//            if (resume) mediaPlayer?.start()
//        }
//    }
//
//
//
//    fun pause(context: Context) {
//        mediaPlayer?.pause()
//        context.getSharedPreferences("audio_prefs", Context.MODE_PRIVATE)
//            .edit().putBoolean("is_audio_playing", false).apply()
//    }
//
//    fun resume(context: Context) {
//        mediaPlayer?.start()
//        context.getSharedPreferences("audio_prefs", Context.MODE_PRIVATE)
//            .edit().putBoolean("is_audio_playing", true).apply()
//    }
//
//
////        fun start(context: Context) {
////            if (mediaPlayer == null) {
////                mediaPlayer = MediaPlayer.create(context, R.raw.bg_music).apply {
////                    isLooping = true
////                    setVolume(0.5f, 0.5f) // Start at 50% volume
////                    start()
////                }
////            }
////        }
//
//    fun replaceWithFile(file: File, context: Context) {
//        mediaPlayer?.stop()
//        mediaPlayer?.release()
//        mediaPlayer = MediaPlayer().apply {
//            setDataSource(file.absolutePath)
//            isLooping = true
//            prepare()
//            start()
//        }
//    }
//
//    fun getEffectiveLoudness(appVolumePercent: Float, context: Context): Float {
//        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
//        val currentVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
//        val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).toFloat()
//        val systemFraction = if (maxVolume == 0f) 1f else currentVolume / maxVolume
//        return (appVolumePercent / 100f) * systemFraction
//    }
//
//    fun setVolume(appVolumePercent: Float, context: Context) {
//        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
//        val currentVolume = audioManager.getStreamVolume(android.media.AudioManager.STREAM_MUSIC).toFloat()
//        val maxVolume = audioManager.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC).toFloat()
//        val systemFraction = if (maxVolume == 0f) 1f else currentVolume / maxVolume
//
//        // Prevents division explosion if system volume is extremely low
//        val minSystemFraction = 0.05f
//        val safeFraction = systemFraction.coerceAtLeast(minSystemFraction)
//
//        val internalVolume = (appVolumePercent / 100f) / safeFraction
//        val clampedVolume = internalVolume.coerceIn(0f, 1f)
//
//        mediaPlayer?.setVolume(clampedVolume, clampedVolume)
//
//        context.getSharedPreferences("audio_prefs", Context.MODE_PRIVATE)
//            .edit().putInt("user_volume", appVolumePercent.toInt()).apply()
//    }
//
//
//    fun smoothSetVolume(targetPercent: Float, context: Context) {
//        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
//        val currentVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
//        val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).toFloat()
//        val systemFraction = if (maxVolume == 0f) 1f else currentVolume / maxVolume
//        val minSystemFraction = 0.05f
//        val safeFraction = systemFraction.coerceAtLeast(minSystemFraction)
//
//        val targetVolume = (targetPercent / 100f) / safeFraction
//        val clampedTarget = targetVolume.coerceIn(0f, 1f)
//
//        val current = FloatArray(1)
//        mediaPlayer?.let {
//            it.getVolume(current) // Custom extension to track current volume (next section)
//            val animator = ValueAnimator.ofFloat(current[0], clampedTarget).apply {
//                duration = 300 // milliseconds
//                addUpdateListener { animation ->
//                    val value = animation.animatedValue as Float
//                    mediaPlayer?.setVolume(value, value)
//                }
//                start()
//            }
//        }
//    }
//
//
//    private fun MediaPlayer.applyVolumeFromPrefs(context: Context) {
//        val prefs = context.getSharedPreferences("audio_prefs", Context.MODE_PRIVATE)
//        val volumePercent = prefs.getInt("user_volume", 50) // 0–100
//        val volume = volumePercent / 100f
//        setVolume(volume, volume)
//        Log.d("AudioService", "Applied saved volume: $volumePercent% -> $volume")
//    }
//
//
//
//}

