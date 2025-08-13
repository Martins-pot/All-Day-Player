package com.mertscript.alldayplay.ui.activities

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Looper.prepare
import android.util.Log
import android.view.KeyEvent
import android.view.View
import android.view.animation.Animation
import android.view.animation.TranslateAnimation
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import com.airbnb.lottie.LottieDrawable
import com.airbnb.lottie.LottieProperty
import com.airbnb.lottie.model.KeyPath
import com.airbnb.lottie.value.LottieValueCallback
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.gif.GifDrawable
import com.google.android.material.slider.Slider
import com.mertscript.alldayplay.R
import com.mertscript.alldayplay.classes.AudioService
import com.mertscript.alldayplay.classes.AudioService.AudioPlayer.mediaPlayer
import com.mertscript.alldayplay.classes.AudioService.AudioPlayer.start
import com.mertscript.alldayplay.databinding.ActivityMainBinding
import java.io.File
import java.io.FileOutputStream

class MainActivity : AppCompatActivity() {
    private lateinit var volumeSeekBar: SeekBar
    private lateinit var loudnessIndicator: TextView

    private val handler = Handler(Looper.getMainLooper())


    private var binding : ActivityMainBinding? = null
    private var hideSliderHandler: Handler? = null
    private var hideSliderRunnable: Runnable? = null

//    move to utility
    private val PREFS_NAME = "audio_prefs"
    private val KEY_IS_PLAYING = "is_audio_playing"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding?.root)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, 0, systemBars.right, 0)
            insets
        }


        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
            }
        }


        startUp()
        handler.post(updateRunnable)

        checkNext()


        setBtns()

//        animate()











//        volumeSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
//            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
//                saveUserVolume(progress)
//                AudioService.AudioPlayer.smoothSetVolume(progress.toFloat(), this@MainActivity)
//
//
//                // Show estimated loudness percentage
//                val loudness = AudioService.AudioPlayer.getEffectiveLoudness(progress.toFloat(), this@MainActivity)
//                loudnessIndicator.text = "Actual Loudness: ${(loudness * 100).toInt()}%"
//            }
//
//            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
//            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
//        })




    }

    private fun checkNext(){
        val track = AudioService.AudioPlayer.getCurrentTrackName(this)

        when(track){
           "Masked Audio" -> transitionToSilent()
            "Silent Audio" -> transitionToMasked()
        }
    }

    private fun checkStart(){
        val track = AudioService.AudioPlayer.getCurrentTrackName(this)

        when(track){
            "Masked Audio" -> setupMasked()
            "Silent Audio" -> setupSilent()
        }
    }

    private fun showSelect(){
        binding?.llTracks?.fadeOut(500)
        binding?.llControls?.fadeOut(500)

        slideUp(binding?.flSelect!!)
        binding?.ivBlack?.fadeIn(700)
    }

    private fun hideSelect(){
        binding?.llTracks?.fadeInFull(600)
        binding?.llControls?.fadeInFull(600)

        slideDown(binding?.flSelect!!)
        binding?.ivBlack?.fadeOut(700)
    }

    private fun setupMasked(){
        binding?.ivTopSilent?.visibility = View.GONE
        binding?.ivBottomSilent?.visibility = View.GONE
        binding?.bgSilent?.visibility = View.GONE

        binding?.bgMasked?.visibility = View.VISIBLE
        binding?.ivTopMasked?.visibility = View.VISIBLE
        binding?.ivBottomMasked?.visibility = View.VISIBLE

        binding?.lottieViewSilent?.visibility = View.GONE
        binding?.lottieView?.visibility = View.VISIBLE

        binding?.ivMbSilent?.visibility = View.GONE
        binding?.ivMbMasked?.visibility = View.VISIBLE

        binding?.ivSilent?.visibility = View.GONE
        binding?.ivMasked?.visibility = View.VISIBLE
//        binding?.lottieView?.visibility = View.VISIBLE
//        binding?.lottieViewSilent?.visibility = View.GONE

        binding?.tvPlaying?.setTextColor(ContextCompat.getColor(this, android.R.color.white))
        binding?.tvPlaying?.alpha = .7f
        binding?.tvPlaying?.text = "Playing\nMasked"
        binding?.tvCurrentTrack?.text = "Masked Track"

    }

    private fun setupSilent(){
        binding?.bgMasked?.visibility = View.GONE
        binding?.ivBottomMasked?.visibility = View.GONE
        binding?.ivTopMasked?.visibility = View.GONE

        binding?.bgSilent?.visibility = View.VISIBLE
        binding?.ivTopSilent?.visibility = View.VISIBLE
        binding?.ivBottomSilent?.visibility = View.VISIBLE

        binding?.lottieView?.visibility = View.GONE
        binding?.lottieViewSilent?.visibility = View.VISIBLE

        binding?.ivMbMasked?.visibility = View.GONE
        binding?.ivMbSilent?.visibility = View.VISIBLE

        binding?.ivMasked?.visibility = View.GONE
        binding?.ivSilent?.visibility = View.VISIBLE
//        binding?.lottieView?.visibility = View.GONE
//        binding?.lottieViewSilent?.visibility = View.VISIBLE


        binding?.tvPlaying?.setTextColor(ContextCompat.getColor(this, android.R.color.darker_gray))
        binding?.tvPlaying?.alpha = .9f
        binding?.tvPlaying?.text = "Playing\nSilent"
        binding?.tvCurrentTrack?.text = "Silent Track"
    }

    private fun transitionToMasked(){
        binding?.ivTopSilent?.fadeOut(500)
        binding?.ivBottomSilent?.fadeOut(600)
        binding?.bgSilent?.fadeOutFull(500)

        binding?.bgMasked?.fadeInFull(700)
        binding?.ivTopMasked?.fadeIn(1000)
        binding?.ivBottomMasked?.fadeIn(1200)

        binding?.lottieViewSilent?.fadeOut(500)
        binding?.lottieView?.fadeInFull(500)

        binding?.ivMbSilent?.fadeOut(500)
        binding?.ivMbMasked?.fadeInFull(500)

        binding?.ivMbSilent2?.fadeOut(500)
        binding?.ivMbMasked2?.fadeInFull(500)

        binding?.ivSilent?.fadeOut(500)
        binding?.ivMasked?.fadeInFull(500)
//        binding?.lottieView?.visibility = View.VISIBLE
//        binding?.lottieViewSilent?.visibility = View.GONE

        binding?.tvPlaying?.setTextColor(ContextCompat.getColor(this, android.R.color.white))
        binding?.tvPlaying?.alpha = .7f
        binding?.tvPlaying?.text = "Playing\nMasked"
        binding?.tvCurrentTrack?.text = "Masked Track"

    }

    private fun transitionToSilent(){
        binding?.bgMasked?.fadeInFull(500)
        binding?.ivBottomMasked?.fadeOut(600)
        binding?.ivTopMasked?.fadeOut(500)

        binding?.bgSilent?.fadeInFull(700)
        binding?.ivTopSilent?.fadeIn(1000)
        binding?.ivBottomSilent?.fadeIn(1200)

        binding?.lottieView?.fadeOut(500)
        binding?.lottieViewSilent?.fadeInFull(500)

        binding?.ivMbMasked?.fadeOut(500)
        binding?.ivMbSilent?.fadeInFull(500)

        binding?.ivMbMasked2?.fadeOut(500)
        binding?.ivMbSilent2?.fadeInFull(500)

        binding?.ivMasked?.fadeOut(500)
        binding?.ivSilent?.fadeInFull(500)
//        binding?.lottieView?.visibility = View.GONE
//        binding?.lottieViewSilent?.visibility = View.VISIBLE


        binding?.tvPlaying?.setTextColor(ContextCompat.getColor(this, android.R.color.darker_gray))
        binding?.tvPlaying?.alpha = .9f
        binding?.tvPlaying?.text = "Playing\nSilent"
        binding?.tvCurrentTrack?.text = "Silent Track"



    }



         private val updateRunnable = object : Runnable {
            override fun run() {
                if (AudioService.AudioPlayer.isPlaying) {
                    val currentPos = AudioService.AudioPlayer.getCurrentPosition()
                    val totalDuration = AudioService.AudioPlayer.getDuration()

                    // Example: Update a TextView or ProgressBar
                    binding?.pb?.max = totalDuration
                    binding?.pb?.progress = currentPos



                    val timeLeftMillis = totalDuration - currentPos
                    val minutes = (timeLeftMillis / 1000) / 60
                    val seconds = (timeLeftMillis / 1000) % 60

                    val timeLeftFormatted = String.format("%d:%02d", minutes, seconds)

                    binding?.tvTotal?.text = timeLeftFormatted


                }

                handler.postDelayed(this, 500)
            }
        }


    private fun slideUp(view: View) {
        val screenHeight = Resources.getSystem().displayMetrics.heightPixels
        val targetHeight = (screenHeight * 0.6).toInt() // 60% of screen height

        // Set height dynamically
        view.layoutParams.height = targetHeight
        view.requestLayout()

        // Ensure visibility before animation starts
        view.visibility = View.VISIBLE

        val animate = TranslateAnimation(0f, 0f, targetHeight.toFloat(), 0f)
        animate.duration = 500
        view.startAnimation(animate)
    }

    private fun slideDown(view: View) {
        view.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        val height = view.measuredHeight.toFloat() // Get actual height

        val animate = TranslateAnimation(0f, 0f, 0f, height)
        animate.duration = 500

        animate.setAnimationListener(object : Animation.AnimationListener {
            override fun onAnimationStart(animation: Animation?) {}

            override fun onAnimationEnd(animation: Animation?) {
                view.visibility = View.INVISIBLE // Change to INVISIBLE instead of GONE
            }

            override fun onAnimationRepeat(animation: Animation?) {}
        })

        view.startAnimation(animate)
    }


    fun View.fadeOut(duration: Long = 500, onEnd: (() -> Unit)? = null) {
        this.animate()
            .alpha(0f)
            .setDuration(duration)
            .withEndAction {
                this.visibility = View.GONE
                onEnd?.invoke()
            }
            .start()
    }

    fun View.fadeIn(duration: Long = 500, onEnd: (() -> Unit)? = null) {
        this.alpha = 0f
        this.visibility = View.VISIBLE
        this.animate()
            .alpha(.6f)
            .setDuration(duration)
            .withEndAction {
                onEnd?.invoke()
            }
            .start()
    }

    fun View.fadeOutFull(duration: Long = 500, onEnd: (() -> Unit)? = null) {
        this.animate()
            .alpha(0f)
            .setDuration(duration)
            .withEndAction {
                this.visibility = View.GONE
                onEnd?.invoke()
            }
            .start()
    }

    fun View.fadeInFull(duration: Long = 500, onEnd: (() -> Unit)? = null) {
        this.alpha = 0f
        this.visibility = View.VISIBLE
        this.animate()
            .alpha(1f)
            .setDuration(duration)
            .withEndAction {
                onEnd?.invoke()
            }
            .start()
    }
    private fun startUp(){
        updateButtonLabel(binding?.flPlayPause!!, AudioService.AudioPlayer.isPlaying)
        val sharedPrefs = getSharedPreferences("audio_prefs", MODE_PRIVATE)
        val initialIsPlaying = sharedPrefs.getBoolean("is_audio_playing", true)
        AudioService.AudioPlayer.start(this, resume = initialIsPlaying)
        // Start the service
        val intent = Intent(this, AudioService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }

        // Setup volume SeekBar
        volumeSeekBar = findViewById(R.id.volumeSeekBar)


        val savedVolume = loadUserVolume()
        volumeSeekBar.progress = savedVolume
        AudioService.AudioPlayer.setVolume(savedVolume.toFloat(), this)

        loudnessIndicator = findViewById(R.id.loudnessIndicator)


        val newProgress = volumeSeekBar.progress
        val loudness = AudioService.AudioPlayer.getEffectiveLoudness(newProgress.toFloat(), this@MainActivity)
        loudnessIndicator.text = "Actual Loudness: ${(loudness * 100).toInt()}%"

        val slider = findViewById<Slider>(R.id.volumeSlider)

        slider.value = savedVolume.toFloat()
        slider.addOnChangeListener { _, value, fromUser ->
            saveUserVolume(value.toInt())
            resetHideTimer()
            AudioService.AudioPlayer.smoothSetVolume(value, this)

            val loudness = AudioService.AudioPlayer.getEffectiveLoudness(value, this)
            loudnessIndicator.text = "Actual Loudness: ${(loudness * 100).toInt()}%"
        }
    }
    private fun pausePlay() {
        val sharedPrefs = getSharedPreferences("audio_prefs", MODE_PRIVATE)
        val initialIsPlaying = sharedPrefs.getBoolean("is_audio_playing", true)

        // Only call start ONCE — not every time the button is clicked
        if (AudioService.AudioPlayer.mediaPlayer == null) {
            AudioService.AudioPlayer.start(this, resume = initialIsPlaying)
        }

        updateButtonLabel(binding?.flPlayPause!!, AudioService.AudioPlayer.isPlaying)

        binding?.flPlayPause?.setOnClickListener {
            val intent = Intent(this, AudioService::class.java)
            intent.action = if (AudioService.AudioPlayer.isPlaying) {
                AudioService.ACTION_PAUSE
            } else {
                AudioService.ACTION_PLAY
            }
            startService(intent)

            // Give time for service to update the state
            Handler(Looper.getMainLooper()).postDelayed({
                updateButtonLabel(binding?.flPlayPause!!, AudioService.AudioPlayer.isPlaying)
            }, 200) // Small delay to ensure state is synced
        }
    }





    private fun updateButtonLabel(fl : FrameLayout, isPlaying: Boolean) {
        binding?.ivPlayPause?.setImageResource(if (isPlaying) R.drawable.pause else R.drawable.play)
        binding?.tvTrackTitle?.text = if (isPlaying) "Playing..." else "Paused"

      /*  if (isPlaying) {
            binding?.lottieView?.playAnimation()
            binding?.lottieViewSilent?.playAnimation()

        } else {


            binding?.lottieView?.pauseAnimation()
            binding?.lottieViewSilent?.pauseAnimation()

        }*/


    }

    private fun copyAudioToInternalStorage(uri: Uri) {
        try {
            val inputStream = contentResolver.openInputStream(uri) ?: return
            val file = File(filesDir, "masked_audio.mp3")

            inputStream.use { input ->
                FileOutputStream(file).use { output ->
                    input.copyTo(output)
                }
            }

            AudioService.AudioPlayer.replaceWithFile(file, this, replaceMasked = false)

        } catch (e: Exception) {
            e.printStackTrace()
        }
    }



    private fun copyAudioToInternalStorageSilent(uri: Uri) {
        try {
            val inputStream = contentResolver.openInputStream(uri) ?: return
            val file = File(filesDir, "silent_audio.mp3")

            inputStream.use { input ->
                FileOutputStream(file).use { output ->
                    input.copyTo(output)
                }
            }

            AudioService.AudioPlayer.replaceWithFile(file, this, replaceMasked = true)

        } catch (e: Exception) {
            e.printStackTrace()
        }
    }


    private fun saveUserVolume(volume: Int) {
        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        prefs.edit().putInt("user_volume", volume).apply()
    }

    private fun loadUserVolume(): Int {
        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        return prefs.getInt("user_volume", 50) // Default to 50%
    }



    private fun animate(){
        val imageView = findViewById<ImageView>(R.id.gifView)

        Glide.with(this)
            .asGif()
            .load(R.drawable.spectrum_gif) // or load from URL
            .into(object : com.bumptech.glide.request.target.ImageViewTarget<GifDrawable>(imageView) {
                override fun setResource(resource: GifDrawable?) {
                    imageView.setImageDrawable(resource)

                    // Loop forever
                    resource?.setLoopCount(GifDrawable.LOOP_FOREVER)

                    //  Start animation
                    resource?.start()

                    // Later, you can pause and resume:
                    imageView.setOnClickListener {
                        if (resource?.isRunning == true) {
                            resource.stop() // Pause
                        } else {
                            resource?.start() // Resume
                        }
                    }
                }
            })
    }


    private fun setBtns(){
        binding?.flVolumeBtn?.setOnClickListener {
            volumeButton()
        }


        val pickAudio = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            uri?.let {
                copyAudioToInternalStorage(it)
            }
        }

        val pickAudioSilent = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            uri?.let {
                copyAudioToInternalStorageSilent(it)
            }
        }

        binding?.flEdit?.setOnClickListener {

            showSelect()

        }

        binding?.flCancel?.setOnClickListener {
            hideSelect()
        }

        binding?.llSelectMasked?.setOnClickListener {
            pickAudio.launch("audio/*")

        }
        binding?.llSelectSilent?.setOnClickListener {
            pickAudioSilent.launch("audio/*")

        }


        binding?.flSkip?.setOnClickListener {
            AudioService.AudioPlayer.skipToNext(this)
            checkNext()

        }


        pausePlay()
    }

    private fun volumeButton() {
        binding?.volumeSlider?.visibility = View.VISIBLE
        resetHideTimer() // Start/Reset the hide timer
    }
    private fun resetHideTimer() {
        hideSliderRunnable?.let { hideSliderHandler?.removeCallbacks(it) } // Cancel previous timer if any

        if (hideSliderHandler == null) {
            hideSliderHandler = Handler(Looper.getMainLooper())
        }

        if (hideSliderRunnable == null) {
            hideSliderRunnable = Runnable {
                binding?.volumeSlider?.visibility = View.GONE
            }
        }

        hideSliderHandler?.postDelayed(hideSliderRunnable!!, 3000) // 5 seconds
    }

    private val playbackReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            Log.d("PlaybackReceiver", "Broadcast received")

            val index = intent?.getIntExtra("trackIndex", 0) ?: 0
            val isPlaying = intent?.getBooleanExtra("isPlaying", false) ?: false
            val skip = intent?.getBooleanExtra("skip", false) ?: false

            Handler(Looper.getMainLooper()).post {
                if (skip) {
                    Log.d("PlaybackReceiver", "Calling updateUI")
                    updateUI(index, isPlaying)
                } else {
                    Log.d("PlaybackReceiver", "Calling updateButtonLabel")
                    updateButtonLabel(binding?.flPlayPause!!, AudioService.AudioPlayer.isPlaying)
                }
            }
        }

//        override fun onReceive(context: Context?, intent: Intent?) {
//            if (intent?.action == "AUDIO_PLAYBACK_STATUS") {
//                val index = intent.getIntExtra("trackIndex", 0)
//                val isPlaying = intent.getBooleanExtra("isPlaying", false)
//                val skip = intent.getBooleanExtra("skip", false)
//
//                if (skip){
//                    updateUI(index, isPlaying)
//                }
//                else{
//                    updateButtonLabel(binding?.flPlayPause!!, AudioService.AudioPlayer.isPlaying)
//
//                }
//                // Now you know which track is playing and if it's playing or paused
//            }
//        }
    }




    private fun updateUI(trackIndex: Int, isPlaying: Boolean) {
        updateButtonLabel(binding?.flPlayPause!!, AudioService.AudioPlayer.isPlaying)
        checkNext()
    }


    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        return when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN -> {

                true
            }
            else -> super.onKeyDown(keyCode, event)
        }
    }


    override fun onStart() {
        super.onStart()
        val filter = IntentFilter("AUDIO_PLAYBACK_STATUS")
        LocalBroadcastManager.getInstance(this)
            .registerReceiver(playbackReceiver, filter)
    }




    override fun onStop() {
        super.onStop()
        LocalBroadcastManager.getInstance(this)
            .unregisterReceiver(playbackReceiver)
    }



    override fun onResume() {
        super.onResume()
        handler.post(updateRunnable)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(updateRunnable)
    }


    override fun onDestroy() {
        super.onDestroy()
        binding = null
        hideSliderRunnable?.let { hideSliderHandler?.removeCallbacks(it) }
    }


}
