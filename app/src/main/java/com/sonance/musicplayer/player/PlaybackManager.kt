package com.sonance.musicplayer.player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import android.media.audiofx.Visualizer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.sonance.musicplayer.model.EqualizerSettings
import com.sonance.musicplayer.model.MusicBassSettings
import com.sonance.musicplayer.model.PlayerSettings
import com.sonance.musicplayer.model.RepeatMode
import com.sonance.musicplayer.model.Track
import com.sonance.musicplayer.model.TrendingAudioEffect
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

@OptIn(ExperimentalCoroutinesApi::class)
class PlaybackManager(
    private val context: Context,
    private val onTrackCompletedCallback: ((Track) -> Unit)? = null
) {
    private val tag = "PlaybackManager"

    @Volatile
    private var mediaPlayer: MediaPlayer? = null
    @Volatile
    private var equalizer: Equalizer? = null
    @Volatile
    private var bassBoost: BassBoost? = null
    @Volatile
    private var virtualizer: Virtualizer? = null
    @Volatile
    private var visualizer: Visualizer? = null
    @Volatile
    private var dynamicsProcessing: DynamicsProcessing? = null

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e(tag, "Playback coroutine error safely caught: ${throwable.message}", throwable)
    }
    private val playerDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main + exceptionHandler)
    private val playerScope = CoroutineScope(SupervisorJob() + playerDispatcher + exceptionHandler)
    private var progressJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var eqCollectorJob: Job? = null
    @Volatile
    private var isReleased: Boolean = false

    private val _currentTrack = MutableStateFlow<Track?>(null)
    val currentTrack: StateFlow<Track?> = _currentTrack.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _currentPositionMs = MutableStateFlow(0L)
    val currentPositionMs: StateFlow<Long> = _currentPositionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _repeatMode = MutableStateFlow(RepeatMode.ALL)
    val repeatMode: StateFlow<RepeatMode> = _repeatMode.asStateFlow()

    private val _isShuffle = MutableStateFlow(false)
    val isShuffle: StateFlow<Boolean> = _isShuffle.asStateFlow()

    private val _volume = MutableStateFlow(1.0f)
    val volume: StateFlow<Float> = _volume.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(1.0f)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    private val _queue = MutableStateFlow<List<Track>>(emptyList())
    val queue: StateFlow<List<Track>> = _queue.asStateFlow()

    private val _queueIndex = MutableStateFlow(0)
    val queueIndex: StateFlow<Int> = _queueIndex.asStateFlow()

    private val _activeEffect = MutableStateFlow(TrendingAudioEffect.OFF)
    val activeEffect: StateFlow<TrendingAudioEffect> = _activeEffect.asStateFlow()

    private val _isKaraokeMode = MutableStateFlow(false)
    val isKaraokeMode: StateFlow<Boolean> = _isKaraokeMode.asStateFlow()
    private var karaokeVocalReduction: Float = 69f
    private var karaokeHighAir: Float = 69f

    private val _musicBassSettings = MutableStateFlow(MusicBassSettings())
    val musicBassSettings: StateFlow<MusicBassSettings> = _musicBassSettings.asStateFlow()

    private val _isBeatInstrumentalMode = MutableStateFlow(false)
    val isBeatInstrumentalMode: StateFlow<Boolean> = _isBeatInstrumentalMode.asStateFlow()

    private val _sleepTimerRemainingSec = MutableStateFlow<Int?>(null)
    val sleepTimerRemainingSec: StateFlow<Int?> = _sleepTimerRemainingSec.asStateFlow()
    val sleepTimerSeconds: StateFlow<Int?> get() = sleepTimerRemainingSec
    val playQueue: StateFlow<List<Track>> get() = queue

    private val _visualizerFft = MutableStateFlow(ByteArray(64))
    val visualizerFft: StateFlow<ByteArray> = _visualizerFft.asStateFlow()

    private var currentEqSettings: EqualizerSettings = EqualizerSettings(enabled = false)
    @Volatile
    private var playerSettings: PlayerSettings = PlayerSettings()

    @Volatile private var lastBassEnabled: Boolean? = null
    @Volatile private var lastBassStrength: Short? = null
    @Volatile private var lastVirtEnabled: Boolean? = null
    @Volatile private var lastVirtStrength: Short? = null
    @Volatile private var lastDpEnabled: Boolean? = null
    @Volatile private var lastDpThreshold: Float? = null
    @Volatile private var lastDpRatio: Float? = null
    @Volatile private var lastEqEnabled: Boolean? = null
    @Volatile private var lastEqBands: List<Short>? = null
    @Volatile private var lastAppliedEffectiveVol: Float? = null
    @Volatile private var lastAppliedBalanceEnabled: Boolean? = null
    @Volatile private var lastAppliedBalanceLeft: Float? = null
    @Volatile private var lastAppliedBalanceRight: Float? = null
    @Volatile private var isAppInForeground: Boolean = true
    @Volatile private var lastInternalAdActivityMs: Long = 0L
    @Volatile private var lastStudioModalOpenMs: Long = 0L
    @Volatile private var isAnyStudioModalOpen: Boolean = false
    @Volatile private var isRewardedAdShowing: Boolean = false
    @Volatile private var rewardedAdShownStartMs: Long = 0L
    @Volatile private var lastErrorRecoveryTrackId: String? = null
    @Volatile private var lastErrorRecoveryTimeMs: Long = 0L

    private var sensorManager: SensorManager? = null
    private var shakeListener: SensorEventListener? = null
    private var lastShakeTime = 0L
    private var headsetReceiver: BroadcastReceiver? = null
    private val notificationManager = PlaybackNotificationManager(context)
    var repository: com.sonance.musicplayer.data.MusicRepository? = null
        set(value) {
            field = value
            eqCollectorJob?.cancel()
            value?.let { repo ->
                currentEqSettings = repo.equalizerSettings.value
                eqCollectorJob = playerScope.launch {
                    repo.equalizerSettings.collect { eq ->
                        currentEqSettings = eq
                        applyEffectiveAudioEffectsInternal()
                    }
                }
            }
        }
    val store by lazy { com.sonance.musicplayer.data.MusicStore(context.applicationContext) }
    val statsTracker by lazy { com.sonance.musicplayer.data.PlayStatsTracker(store) }
    private var currentStatsTrackId: String? = null
    private val audioPrefs by lazy { context.getSharedPreferences("sonance_audio_effects", Context.MODE_PRIVATE) }
    private val audioManager by lazy { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    private var audioFocusRequest: AudioFocusRequest? = null
    @Volatile private var pausedDueToTransientLoss = false
    @Volatile private var pausedDueToCall = false
    @Volatile private var isDuckedByTransientFocus = false
    @Volatile private var wasCallActiveObserved = false
    @Volatile private var lastPausedByFocusLossTimeMs = 0L
    @Volatile private var lastCallBlockedToastMs = 0L
    @Volatile private var lastSavedQueueIdentity: Int = 0
    @Volatile private var lastSavedQueueSize: Int = -1
    @Volatile private var consecutiveStallTicks: Int = 0
    private var pendingCallResumeJob: Job? = null
    private var callMonitorJob: Job? = null
    private var audioPlaybackCallback: AudioManager.AudioPlaybackCallback? = null
    private var audioModeChangedListener: Any? = null

    private val audioFocusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        handleAudioFocusChange(focusChange)
    }

    fun setAppForeground(inForeground: Boolean) {
        isAppInForeground = inForeground
    }

    fun setStudioModalOpen(open: Boolean) {
        isAnyStudioModalOpen = open
        if (open) {
            notifyStudioModalOpened()
        }
    }

    fun markInternalAdActivity() {
        lastInternalAdActivityMs = android.os.SystemClock.elapsedRealtime()
    }

    fun setRewardedAdShowing(showing: Boolean) {
        isRewardedAdShowing = showing
        val now = android.os.SystemClock.elapsedRealtime()
        lastInternalAdActivityMs = now
        if (showing) {
            rewardedAdShownStartMs = now
        } else {
            rewardedAdShownStartMs = 0L
            if (_isPlaying.value && !isCallInProgress() && !pausedDueToCall && !pausedDueToTransientLoss) {
                playerScope.launch {
                    val mp = mediaPlayer ?: return@launch
                    val mpPlaying = try { mp.isPlaying } catch (_: Throwable) { false }
                    if (!mpPlaying && _isPlaying.value && !isCallInProgress()) {
                        requestAudioFocusWithResult()
                        try {
                            applyVolumeInternal(mp, _volume.value, force = true)
                            mp.start()
                        } catch (_: Throwable) {}
                    }
                }
            }
        }
    }

    fun notifyStudioModalOpened() {
        if (isCallInProgress() || pausedDueToCall || pausedDueToTransientLoss) return
        lastStudioModalOpenMs = android.os.SystemClock.elapsedRealtime()
        if (_isPlaying.value) {
            playerScope.launch {
                if (isCallInProgress() || pausedDueToCall || pausedDueToTransientLoss) return@launch
                val mp = mediaPlayer ?: return@launch
                val mpPlaying = try { mp.isPlaying } catch (_: Throwable) { false }
                if (!mpPlaying && _isPlaying.value && !pausedDueToTransientLoss && !pausedDueToCall && !isCallInProgress()) {
                    if (requestAudioFocusWithResult() == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                        try {
                            applyVolumeInternal(mp, _volume.value, force = true)
                            mp.start()
                        } catch (_: Throwable) {}
                    }
                }
            }
        }
    }

    fun isCallInProgress(): Boolean {
        val mode = try {
            audioManager.mode
        } catch (_: Throwable) {
            AudioManager.MODE_NORMAL
        }
        val isCallMode = mode == AudioManager.MODE_RINGTONE ||
            mode == AudioManager.MODE_IN_CALL ||
            mode == AudioManager.MODE_IN_COMMUNICATION ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && mode == AudioManager.MODE_CALL_SCREENING) ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && (
                mode == AudioManager.MODE_CALL_REDIRECT ||
                mode == AudioManager.MODE_COMMUNICATION_REDIRECT
            ))
        if (isCallMode) return true

        val hasCallAudioPlayback = try {
            audioManager.activePlaybackConfigurations.any { cfg ->
                val usage = cfg.audioAttributes?.usage
                usage == AudioAttributes.USAGE_VOICE_COMMUNICATION ||
                    usage == AudioAttributes.USAGE_NOTIFICATION_RINGTONE
            }
        } catch (_: Throwable) {
            false
        }
        return hasCallAudioPlayback
    }

    private fun showCallBlockedToast() {
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastCallBlockedToastMs < 2000L) return
        lastCallBlockedToastMs = now
        Handler(Looper.getMainLooper()).post {
            android.widget.Toast.makeText(
                context,
                "Music paused until call ends",
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun setupCallStateMonitors() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && audioModeChangedListener == null) {
            try {
                val listener = AudioManager.OnModeChangedListener { _ ->
                    checkCallStateAndSyncPlayback()
                }
                audioManager.addOnModeChangedListener(ContextCompat.getMainExecutor(context), listener)
                audioModeChangedListener = listener
            } catch (t: Throwable) {
                Log.w(tag, "OnModeChangedListener setup skipped: ${t.message}")
            }
        }

        if (audioPlaybackCallback == null) {
            try {
                val cb = object : AudioManager.AudioPlaybackCallback() {
                    override fun onPlaybackConfigChanged(configs: MutableList<android.media.AudioPlaybackConfiguration>?) {
                        super.onPlaybackConfigChanged(configs)
                        val callConfigActive = configs?.any { cfg ->
                            val usage = cfg.audioAttributes?.usage
                            usage == AudioAttributes.USAGE_VOICE_COMMUNICATION ||
                                usage == AudioAttributes.USAGE_NOTIFICATION_RINGTONE
                        } == true
                        if (callConfigActive || wasCallActiveObserved || pausedDueToCall) {
                            checkCallStateAndSyncPlayback()
                        }
                    }
                }
                audioManager.registerAudioPlaybackCallback(cb, Handler(Looper.getMainLooper()))
                audioPlaybackCallback = cb
            } catch (t: Throwable) {
                Log.w(tag, "AudioPlaybackCallback setup skipped: ${t.message}")
            }
        }

        callMonitorJob?.cancel()
        // Run periodic call check on Dispatchers.IO (not serialized playerDispatcher) at a calm cadence
        // so slow OEM binder calls never stall mp.start()/prepare() when the device is busy.
        callMonitorJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                if (mediaPlayer != null || _isPlaying.value || pausedDueToCall || pausedDueToTransientLoss || lastPausedByFocusLossTimeMs > 0L) {
                    try {
                        checkCallStateAndSyncPlayback()
                    } catch (t: Throwable) {
                        Log.w(tag, "Safe catch in callMonitorJob: ${t.message}")
                    }
                }
                delay(1000L)
            }
        }
    }

    private fun checkCallStateAndSyncPlayback() {
        val callActive = isCallInProgress()
        val now = android.os.SystemClock.elapsedRealtime()

        if (callActive) {
            wasCallActiveObserved = true
            pendingCallResumeJob?.cancel()
            pendingCallResumeJob = null

            // Upgrade recent AUDIOFOCUS_LOSS pause (e.g. dialer grabbing focus right before mode switches)
            if (!_isPlaying.value && !pausedDueToCall && lastPausedByFocusLossTimeMs > 0L && (now - lastPausedByFocusLossTimeMs) <= 2500L) {
                pausedDueToCall = true
                pausedDueToTransientLoss = true
                lastPausedByFocusLossTimeMs = 0L
            }

            val mp = mediaPlayer
            val mpActuallyPlaying = try { mp?.isPlaying == true } catch (_: Throwable) { false }
            if (_isPlaying.value || mpActuallyPlaying) {
                Log.i(tag, "Incoming/outgoing/active phone call detected; pausing music at ${_currentPositionMs.value}ms.")
                pausedDueToCall = true
                pausedDueToTransientLoss = true
                pause(fromTransientLoss = true, fromCall = true)
            }
        } else if (wasCallActiveObserved) {
            wasCallActiveObserved = false
            if (pausedDueToCall || pausedDueToTransientLoss) {
                scheduleResumeAfterCallEnds(delayMs = 600L)
            }
        }
    }

    private fun scheduleResumeAfterCallEnds(delayMs: Long = 600L) {
        pendingCallResumeJob?.cancel()
        pendingCallResumeJob = playerScope.launch {
            delay(delayMs)
            if (isCallInProgress()) {
                wasCallActiveObserved = true
                return@launch
            }
            if (pausedDueToCall || pausedDueToTransientLoss) {
                Log.i(tag, "Phone call finished; resuming playback at ${_currentPositionMs.value}ms.")
                pausedDueToCall = false
                pausedDueToTransientLoss = false
                lastPausedByFocusLossTimeMs = 0L
                resume(fromCallAutoResume = true)
            }
        }
    }

    private fun isInternalAdOrModalFocusHijack(): Boolean {
        if (isCallInProgress()) return false
        val videoPlaying = com.sonance.musicplayer.video.GlobalVideoManager.peekInstance()?.isPlaying?.value == true
        if (videoPlaying) return false
        val now = android.os.SystemClock.elapsedRealtime()
        if (isRewardedAdShowing) {
            if ((now - rewardedAdShownStartMs) <= 180_000L) {
                return true
            } else {
                isRewardedAdShowing = false
            }
        }
        val bannerActivelyLoading = try {
            com.sonance.musicplayer.ui.components.PersistentBannerManager.isBannerLoading()
        } catch (_: Throwable) {
            false
        }
        val bannerActiveInForeground = try {
            com.sonance.musicplayer.ui.components.PersistentBannerManager.isAdActiveInForeground()
        } catch (_: Throwable) {
            false
        }
        // Protect against delayed WebView/AdMob AudioFocus pings on slow phones after mobile data turns on,
        // even if the user briefly pulled down Quick Settings / notification shade.
        if (bannerActivelyLoading || (now - lastInternalAdActivityMs) <= 12_000L) {
            return true
        }
        if (!isAppInForeground) return false
        if (isAnyStudioModalOpen || bannerActiveInForeground) return true
        return (now - lastInternalAdActivityMs) <= 30_000L || (now - lastStudioModalOpenMs) <= 10_000L
    }

    private fun reclaimPlaybackDuringMutedAd() {
        if (isCallInProgress() || pausedDueToCall) return
        requestAudioFocusWithResult()
        playerScope.launch {
            for (delayMs in longArrayOf(80L, 280L)) {
                delay(delayMs)
                val mp = mediaPlayer ?: return@launch
                val mpPlaying = try { mp.isPlaying } catch (_: Throwable) { false }
                if (!mpPlaying && _isPlaying.value && !isCallInProgress() && !pausedDueToCall) {
                    try {
                        requestAudioFocusWithResult()
                        applyVolumeInternal(mp, _volume.value, force = true)
                        mp.start()
                    } catch (_: Throwable) {}
                } else if (mpPlaying) {
                    try {
                        applyVolumeInternal(mp, _volume.value, force = true)
                    } catch (_: Throwable) {}
                }
            }
        }
    }

    private fun handleAudioFocusChange(focusChange: Int) {
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                val callNow = isCallInProgress()
                if (!callNow && isInternalAdOrModalFocusHijack() && _isPlaying.value) {
                    reclaimPlaybackDuringMutedAd()
                    Log.i(tag, "Ignored duck focus ping during in-app ad/studio modal load.")
                    return
                }
                // Duck smoothly instead of pausing/stopping music on notification pings when data turns on.
                if (_isPlaying.value && !callNow) {
                    isDuckedByTransientFocus = true
                    playerScope.launch {
                        mediaPlayer?.let { applyVolumeInternal(it, (_volume.value * 0.25f).coerceIn(0.05f, 0.35f), force = true) }
                    }
                    Log.i(tag, "Audio focus ducked briefly for notification sound; keeping music playing.")
                } else if (callNow && (_isPlaying.value || playJob?.isActive == true)) {
                    pausedDueToTransientLoss = true
                    pausedDueToCall = true
                    wasCallActiveObserved = true
                    pause(fromTransientLoss = true, fromCall = true)
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                val callNow = isCallInProgress()
                if (!callNow && isInternalAdOrModalFocusHijack() && _isPlaying.value) {
                    reclaimPlaybackDuringMutedAd()
                    Log.i(tag, "Ignored transient focus ping during in-app ad/studio modal load.")
                    return
                }
                if (_isPlaying.value || playJob?.isActive == true) {
                    Log.i(tag, "Audio focus lost transiently (callActive=$callNow). Auto-pausing playback.")
                    pausedDueToTransientLoss = true
                    if (callNow) {
                        pausedDueToCall = true
                        wasCallActiveObserved = true
                    } else {
                        lastPausedByFocusLossTimeMs = android.os.SystemClock.elapsedRealtime()
                    }
                    pause(fromTransientLoss = true, fromCall = callNow)
                }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                if (isCallInProgress()) {
                    wasCallActiveObserved = true
                    return
                }
                if (isDuckedByTransientFocus) {
                    isDuckedByTransientFocus = false
                    playerScope.launch {
                        mediaPlayer?.let { applyVolumeInternal(it, _volume.value, force = true) }
                    }
                }
                if (pausedDueToCall) {
                    scheduleResumeAfterCallEnds(delayMs = 350L)
                } else if (pausedDueToTransientLoss) {
                    Log.i(tag, "Audio focus regained after interruption. Auto-resuming playback.")
                    pausedDueToTransientLoss = false
                    lastPausedByFocusLossTimeMs = 0L
                    resume(fromCallAutoResume = true)
                } else {
                    try {
                        mediaPlayer?.let { applyVolumeInternal(it, _volume.value, force = true) }
                    } catch (_: Exception) {}
                }
            }
            AudioManager.AUDIOFOCUS_LOSS -> {
                val callNow = isCallInProgress()
                if (!callNow && isInternalAdOrModalFocusHijack() && _isPlaying.value) {
                    reclaimPlaybackDuringMutedAd()
                    Log.i(tag, "Ignored in-app AdMob/modal audio focus steal while music is active; reclaiming focus.")
                    return
                }
                val wasActive = _isPlaying.value || playJob?.isActive == true
                Log.i(tag, "Audio focus lost (callActive=$callNow, wasActive=$wasActive). Pausing playback.")
                if (callNow && wasActive) {
                    pausedDueToCall = true
                    pausedDueToTransientLoss = true
                    wasCallActiveObserved = true
                    pause(fromTransientLoss = true, fromCall = true)
                } else {
                    if (wasActive) {
                        lastPausedByFocusLossTimeMs = android.os.SystemClock.elapsedRealtime()
                    }
                    pausedDueToCall = false
                    pausedDueToTransientLoss = false
                    pause(fromTransientLoss = false, fromCall = false)
                }
            }
        }
    }

    private fun requestAudioFocusWithResult(): Int {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val playbackAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
                val request = audioFocusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(playbackAttributes)
                    .setAcceptsDelayedFocusGain(true)
                    .setOnAudioFocusChangeListener(audioFocusChangeListener, Handler(Looper.getMainLooper()))
                    .build()
                    .also { audioFocusRequest = it }
                audioManager.requestAudioFocus(request)
            } else {
                @Suppress("DEPRECATION")
                audioManager.requestAudioFocus(
                    audioFocusChangeListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN
                )
            }
        } catch (e: Exception) {
            Log.w(tag, "Error requesting audio focus", e)
            AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
    }

    private fun requestAudioFocus(): Boolean {
        return requestAudioFocusWithResult() == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonAudioFocus() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
                audioFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                audioManager.abandonAudioFocus(audioFocusChangeListener)
            }
        } catch (e: Exception) {
            Log.w(tag, "Error abandoning audio focus", e)
        }
    }

    init {
        startNotificationTracker()
        startProgressTracker()
        playerScope.launch {
            try {
                val musicPrefs = context.getSharedPreferences("sonance_music_prefs", Context.MODE_PRIVATE)
                val savedEqJson = musicPrefs.getString("equalizer_settings", null)
                if (!savedEqJson.isNullOrBlank()) {
                    try {
                        currentEqSettings = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }.decodeFromString(savedEqJson)
                    } catch (_: Exception) {
                        currentEqSettings = EqualizerSettings(enabled = false)
                    }
                } else {
                    currentEqSettings = EqualizerSettings(enabled = false)
                }

                val savedBassEnabled = audioPrefs.getBoolean("bass_enabled", false)
                val savedBassBoost = audioPrefs.getInt("bass_boost", 85)
                val savedSubRumble = audioPrefs.getInt("bass_sub_rumble", 80)
                val savedPunchKick = audioPrefs.getInt("bass_punch_kick", 75)
                val savedClarity = audioPrefs.getInt("bass_clarity", 50)
                val savedPreset = audioPrefs.getString("bass_preset", "Deep Bass") ?: "Deep Bass"
                val savedVirtEnabled = audioPrefs.getBoolean("bass_virt_enabled", false)
                val savedVirtStrength = audioPrefs.getInt("bass_virt_strength", 75)
                val savedBalEnabled = audioPrefs.getBoolean("bass_bal_enabled", false)
                val savedBalLeft = audioPrefs.getFloat("bass_bal_left", 100f)
                val savedBalRight = audioPrefs.getFloat("bass_bal_right", 100f)
                _musicBassSettings.value = MusicBassSettings(
                    enabled = savedBassEnabled,
                    bassBoost = savedBassBoost,
                    subBassRumble = savedSubRumble,
                    punchKick = savedPunchKick,
                    clarityHighs = savedClarity,
                    presetName = savedPreset,
                    virtualizerEnabled = savedVirtEnabled,
                    virtualizerStrength = savedVirtStrength,
                    soundBalanceEnabled = savedBalEnabled,
                    soundBalanceLeft = savedBalLeft,
                    soundBalanceRight = savedBalRight
                )

                val savedKaraokeEnabled = audioPrefs.getBoolean("karaoke_enabled", false)
                val savedVocalReduction = audioPrefs.getFloat("karaoke_reduction", 69f)
                val savedHighAir = audioPrefs.getFloat("karaoke_high_air", 69f)
                _isKaraokeMode.value = savedKaraokeEnabled
                karaokeVocalReduction = savedVocalReduction
                karaokeHighAir = savedHighAir

                setupHeadsetReceiver()
                setupCallStateMonitors()
            } catch (t: Throwable) {
                Log.w(tag, "Init warning: ${t.message}")
            }
        }
    }

    private fun startNotificationTracker() {
        scope.launch {
            kotlinx.coroutines.flow.combine(_currentTrack, _isPlaying) { track, isPlaying ->
                Pair(track, isPlaying)
            }.collect { (track, isPlaying) ->
                notificationManager.updateNotification(track, isPlaying, _currentPositionMs.value, _durationMs.value)
            }
        }
    }

    fun updateNotificationImmediate() {
        val track = _currentTrack.value ?: return
        notificationManager.updateNotification(track, _isPlaying.value, _currentPositionMs.value, _durationMs.value)
    }

    fun updateSettings(settings: PlayerSettings) {
        playerSettings = settings
        updateShakeDetection(settings.shakeToPlayNext)
    }

    fun getPlayerSettings(): PlayerSettings = playerSettings

    private fun setupHeadsetReceiver() {
        headsetReceiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                when (intent?.action) {
                    AudioManager.ACTION_AUDIO_BECOMING_NOISY -> {
                        if (playerSettings.headsetPauseWhenUnplugged) {
                            pause()
                        }
                    }
                    Intent.ACTION_HEADSET_PLUG -> {
                        val state = intent.getIntExtra("state", -1)
                        if (state == 1 && playerSettings.headsetPlayWhenInserted) {
                            if (!_isPlaying.value && _currentTrack.value != null) {
                                resume()
                            }
                        } else if (state == 0 && playerSettings.headsetPauseWhenUnplugged) {
                            pause()
                        }
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            addAction(Intent.ACTION_HEADSET_PLUG)
        }
        try {
            androidx.core.content.ContextCompat.registerReceiver(
                context,
                headsetReceiver,
                filter,
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
            )
        } catch (t: Throwable) {
            Log.e(tag, "Failed to register headset receiver", t)
        }
    }

    private fun updateShakeDetection(enabled: Boolean) {
        try {
            if (sensorManager == null) {
                sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            }
            val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return

            if (enabled && shakeListener == null) {
                shakeListener = object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent?) {
                        if (event == null) return
                        val x = event.values[0]
                        val y = event.values[1]
                        val z = event.values[2]
                        val gX = x / SensorManager.GRAVITY_EARTH
                        val gY = y / SensorManager.GRAVITY_EARTH
                        val gZ = z / SensorManager.GRAVITY_EARTH
                        val gForce = kotlin.math.sqrt((gX * gX + gY * gY + gZ * gZ).toDouble())
                        if (gForce > 2.4) {
                            val now = System.currentTimeMillis()
                            if (now - lastShakeTime > 1500) {
                                lastShakeTime = now
                                skipToNext()
                            }
                        }
                    }
                    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
                }
                sensorManager?.registerListener(shakeListener, sensor, SensorManager.SENSOR_DELAY_UI)
            } else if (!enabled && shakeListener != null) {
                sensorManager?.unregisterListener(shakeListener)
                shakeListener = null
            }
        } catch (e: Exception) {
            Log.e(tag, "Error configuring shake sensor", e)
        }
    }

    private var pendingPlayNextTrack: Track? = null

    fun addToQueue(track: Track) {
        val current = _queue.value
        if (!current.any { it.id == track.id }) {
            _queue.value = current + track
        }
    }

    fun addTracksToQueue(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val current = _queue.value.toMutableList()
        val existingIds = current.map { it.id }.toSet()
        val newTracks = tracks.filterNot { existingIds.contains(it.id) }
        if (newTracks.isNotEmpty()) {
            _queue.value = current + newTracks
        }
        if (_currentTrack.value == null && _queue.value.isNotEmpty()) {
            playTrack(_queue.value.first())
        }
    }

    fun playNext(track: Track) {
        try {
            pendingPlayNextTrack = track
            val current = ArrayList(_queue.value)
            val currentIndex = _queueIndex.value
            current.removeAll { it.id == track.id }
            val insertAt = (currentIndex + 1).coerceIn(0, current.size)
            current.add(insertAt, track)
            _queue.value = current
        } catch (t: Throwable) {
            Log.w(tag, "playNext error: ${t.message}")
        }
    }

    fun setQueue(newQueue: List<Track>, startIndex: Int = 0) {
        if (newQueue.isEmpty()) return
        if (isCallInProgress()) {
            Log.i(tag, "Blocked setQueue while call is active.")
            showCallBlockedToast()
            return
        }
        _queue.value = newQueue
        val safeIndex = startIndex.coerceIn(0, newQueue.size - 1)
        _queueIndex.value = safeIndex
        playTrack(newQueue[safeIndex], newQueue)
    }

    fun removeTracksFromQueue(trackIds: Set<String>) {
        if (trackIds.isEmpty()) return
        val current = _queue.value
        val filtered = current.filter { it.id !in trackIds }
        _queue.value = filtered

        val currentId = _currentTrack.value?.id
        if (currentId != null && currentId in trackIds) {
            if (filtered.isNotEmpty()) {
                val nextIdx = _queueIndex.value.coerceIn(0, filtered.size - 1)
                _queueIndex.value = nextIdx
                loadAndPlay(filtered[nextIdx])
            } else {
                stop()
            }
        } else {
            val newIdx = filtered.indexOfFirst { it.id == currentId }
            if (newIdx >= 0) {
                _queueIndex.value = newIdx
            }
        }
    }

    fun skipToNext() = next()
    fun skipToPrevious() = previous()
    fun cycleRepeatMode() = toggleRepeat()
    fun toggleKaraokeMode() = toggleKaraoke()

    fun playTrack(track: Track, newQueue: List<Track>? = null, startPositionMs: Long = 0L) {
        if (isCallInProgress()) {
            Log.i(tag, "Blocked playTrack(${track.title}) while call is active.")
            showCallBlockedToast()
            return
        }
        if (newQueue != null && newQueue.isNotEmpty()) {
            _queue.value = newQueue
            val idx = newQueue.indexOfFirst { it.id == track.id }
            _queueIndex.value = if (idx >= 0) idx else 0
        } else if (!_queue.value.any { it.id == track.id }) {
            _queue.value = listOf(track) + _queue.value
            _queueIndex.value = 0
        } else {
            val idx = _queue.value.indexOfFirst { it.id == track.id }
            if (idx >= 0) _queueIndex.value = idx
        }

        _currentTrack.value = track
        statsTracker.onTrackStarted(track.id)
        repository?.recordRecentPlay(track.id, track.title, track.artist)
        loadAndPlay(track, startPositionMs)
    }

    private var playJob: Job? = null
    private var autoLyricsJob: Job? = null

    private fun autoFetchLyricsInBackground(track: Track) {
        autoLyricsJob?.cancel()
        autoLyricsJob = scope.launch(Dispatchers.IO) {
            try {
                // Brief settle so rapid next/prev skips don't issue redundant HTTP calls
                delay(300L)
                val lyricsRepo = com.sonance.musicplayer.data.LyricsRepository.getInstance(context)
                val result = lyricsRepo.load(track, forceNetworkRefresh = false)
                if (result is com.sonance.musicplayer.data.LyricsState.Found && result.lines.isNotEmpty()) {
                    val serialized = com.sonance.musicplayer.data.LyricsRepository.serializeLyrics(result)
                    if (track.lyrics != serialized) {
                        repository?.updateLyrics(track.id, serialized)
                        val active = _currentTrack.value
                        if (active != null && active.id == track.id && active.lyrics != serialized) {
                            _currentTrack.value = active.copy(lyrics = serialized)
                        }
                    }
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.w(tag, "Safe catch in background lyrics lookup for ${track.title}: ${t.message}")
            }
        }
    }

    private fun loadAndPlay(track: Track, startPositionMs: Long = 0L) {
        playJob?.cancel()
        autoFetchLyricsInBackground(track)

        val initialDuration = if (track.duration > 0L) track.duration * 1000L else 0L
        _durationMs.value = initialDuration
        _currentPositionMs.value = startPositionMs
        currentStatsTrackId = track.id

        if (initialDuration <= 0L && track.url.isNotEmpty()) {
            scope.launch(com.sonance.musicplayer.util.SafeMediaRetriever.boundedDispatcher) {
                val pDur = com.sonance.musicplayer.util.SafeMediaRetriever.useRetriever { retriever ->
                    if (!com.sonance.musicplayer.util.SafeMediaRetriever.setDataSourceSafely(retriever, context, track.url)) {
                        return@useRetriever 0L
                    }
                    retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                } ?: 0L
                if (pDur > 0L && _currentTrack.value?.id == track.id && _durationMs.value <= 0L) {
                    _durationMs.value = pDur
                    notificationManager.updateNotification(track, _isPlaying.value, _currentPositionMs.value, pDur)
                }
            }
        }

        playJob = playerScope.launch {
            releasePlayerSync()
            var createdPlayer: MediaPlayer? = null
            try {
                val mp = MediaPlayer()
                createdPlayer = mp
                try {
                    mp.setWakeMode(context.applicationContext, PowerManager.PARTIAL_WAKE_LOCK)
                } catch (t: Throwable) {
                    Log.w(tag, "WakeMode setup notice: ${t.message}")
                }
                mp.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )

                // High compatibility data source resolution across Android OEMs
                when {
                    track.url.startsWith("content://") -> {
                        val uri = Uri.parse(track.url)
                        var sourceSet = false
                        try {
                            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                                mp.setDataSource(pfd.fileDescriptor)
                                sourceSet = true
                            }
                        } catch (e: Throwable) {
                            Log.w(tag, "openFileDescriptor fallback: ${e.message}")
                        }
                        if (!sourceSet) {
                            mp.setDataSource(context, uri)
                        }
                    }
                    track.url.startsWith("file://") || track.url.startsWith("/") -> {
                        val filePath = if (track.url.startsWith("file://")) {
                            Uri.parse(track.url).path ?: track.url.removePrefix("file://")
                        } else {
                            track.url
                        }
                        val file = File(filePath)
                        if (file.exists() && file.canRead()) {
                            FileInputStream(file).use { fis ->
                                mp.setDataSource(fis.fd)
                            }
                        } else {
                            mp.setDataSource(context, Uri.parse(track.url))
                        }
                    }
                    track.url.startsWith("http://") || track.url.startsWith("https://") -> {
                        mp.setDataSource(context, Uri.parse(track.url))
                    }
                    track.url.isNotEmpty() -> {
                        mp.setDataSource(track.url)
                    }
                    else -> {
                        mp.setDataSource(context, Uri.parse("https://www.soundhelix.com/examples/mp3/SoundHelix-Song-1.mp3"))
                    }
                }

                mp.setOnPreparedListener { preparedPlayer ->
                    playerScope.launch {
                        if (mediaPlayer !== preparedPlayer) {
                            try { preparedPlayer.release() } catch (_: Throwable) {}
                            return@launch
                        }
                        try {
                            val pDur = try { preparedPlayer.duration.toLong() } catch (_: Throwable) { 0L }
                            val safeDuration = when {
                                pDur > 0L -> pDur
                                track.duration > 0L -> track.duration * 1000L
                                _durationMs.value > 0L -> _durationMs.value
                                else -> 0L
                            }
                            _durationMs.value = safeDuration
                            if (pDur > 0L && track.duration <= 0L) {
                                repository?.updateTrackDuration(track.id, pDur / 1000L)
                            }
                            if (startPositionMs > 0L) {
                                try {
                                    preparedPlayer.seekTo(startPositionMs.toInt())
                                    _currentPositionMs.value = startPositionMs
                                } catch (_: Throwable) {}
                            }

                            // Mute initially, attach DSP effects BEFORE starting playback so raw audio
                            // (e.g. unattenuated vocals in Karaoke mode) never leaks before effects engage.
                            try {
                                preparedPlayer.setVolume(0f, 0f)
                            } catch (_: Throwable) {}

                            repository?.let { currentEqSettings = it.equalizerSettings.value }
                            val sessionId = try { preparedPlayer.audioSessionId } catch (_: Throwable) { 0 }
                            attachAudioEffects(sessionId, allowStallRecovery = false)

                            val updatedTrack = track.copy(
                                duration = if (safeDuration > 0L) safeDuration / 1000L else track.duration,
                                lastPlayed = System.currentTimeMillis()
                            )
                            _currentTrack.value = updatedTrack

                            if (isCallInProgress()) {
                                Log.i(tag, "Call became active before track prepared; holding ${track.title} paused.")
                                pausedDueToCall = true
                                pausedDueToTransientLoss = true
                                wasCallActiveObserved = true
                                _isPlaying.value = false
                                notificationManager.updateNotification(updatedTrack, false, if (startPositionMs > 0L) startPositionMs else 0L, safeDuration)
                                return@launch
                            }

                            val focusResult = requestAudioFocusWithResult()
                            if (focusResult != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                                Log.i(tag, "Audio focus not granted on prepare (res=$focusResult); keeping track paused.")
                                if (focusResult == AudioManager.AUDIOFOCUS_REQUEST_DELAYED) {
                                    pausedDueToTransientLoss = true
                                    if (isCallInProgress()) {
                                        pausedDueToCall = true
                                        wasCallActiveObserved = true
                                    }
                                } else {
                                    abandonAudioFocus()
                                }
                                _isPlaying.value = false
                                notificationManager.updateNotification(updatedTrack, false, if (startPositionMs > 0L) startPositionMs else 0L, safeDuration)
                                return@launch
                            }

                            pausedDueToCall = false
                            pausedDueToTransientLoss = false
                            lastPausedByFocusLossTimeMs = 0L
                            preparedPlayer.start()
                            val speed = _playbackSpeed.value
                            if (kotlin.math.abs(speed - 1.0f) > 0.01f) {
                                applySpeedInternal(preparedPlayer, speed)
                            }
                            _isPlaying.value = true

                            // Brief settle & smooth ramp so DSP engage never clicks or pops on next track
                            delay(25L)
                            if (mediaPlayer === preparedPlayer) {
                                applyVolumeInternal(preparedPlayer, _volume.value * 0.35f, force = true)
                                delay(20L)
                            }
                            if (mediaPlayer === preparedPlayer) {
                                applyVolumeInternal(preparedPlayer, _volume.value, force = true)
                            }

                            notificationManager.updateNotification(updatedTrack, true, if (startPositionMs > 0L) startPositionMs else 0L, safeDuration)
                        } catch (t: Throwable) {
                            Log.e(tag, "Error starting prepared player for ${track.title}", t)
                            _isPlaying.value = false
                        }
                    }
                }

                mp.setOnCompletionListener { completedPlayer ->
                    if (mediaPlayer === completedPlayer) {
                        scope.launch { handleTrackCompletion() }
                    }
                }

                mp.setOnErrorListener { erroredPlayer, what, extra ->
                    Log.e(tag, "MediaPlayer error: what=$what extra=$extra")
                    if (mediaPlayer === erroredPlayer) {
                        val activeTrack = _currentTrack.value
                        val wasPlaying = _isPlaying.value
                        val now = android.os.SystemClock.elapsedRealtime()
                        val canAutoRecover = wasPlaying && activeTrack != null &&
                            (lastErrorRecoveryTrackId != activeTrack.id || (now - lastErrorRecoveryTimeMs) > 4000L)
                        if (canAutoRecover && activeTrack != null) {
                            lastErrorRecoveryTrackId = activeTrack.id
                            lastErrorRecoveryTimeMs = now
                            Log.w(tag, "Recovering active track after transient MediaPlayer error at ${_currentPositionMs.value}ms")
                            loadAndPlay(activeTrack, _currentPositionMs.value)
                        } else {
                            _isPlaying.value = false
                        }
                    }
                    true
                }

                if (!isActive) {
                    try { mp.release() } catch (_: Throwable) {}
                    return@launch
                }
                mediaPlayer = mp
                mp.prepareAsync()
            } catch (t: Throwable) {
                if (mediaPlayer === createdPlayer) {
                    mediaPlayer = null
                }
                try { createdPlayer?.release() } catch (_: Throwable) {}
                Log.e(tag, "Error loading track ${track.title}", t)
                _isPlaying.value = false
            }
        }
    }

    private fun handleTrackCompletion() {
        val completedTrack = _currentTrack.value
        val trackId = completedTrack?.id ?: currentStatsTrackId
        if (trackId != null) {
            statsTracker.onTrackFinished(trackId)
            repository?.syncTrackPlayCount(trackId)
            if (completedTrack != null) {
                onTrackCompletedCallback?.invoke(completedTrack)
            }
        }

        if (isCallInProgress()) {
            pausedDueToCall = true
            pausedDueToTransientLoss = true
            wasCallActiveObserved = true
            _isPlaying.value = false
            return
        }

        when (_repeatMode.value) {
            RepeatMode.ONE -> {
                statsTracker.resetCountedForRepeat()
                _currentTrack.value?.let { loadAndPlay(it) }
            }
            RepeatMode.ALL -> {
                next()
            }
            RepeatMode.OFF -> {
                if (_queueIndex.value < _queue.value.size - 1) {
                    next()
                } else {
                    _isPlaying.value = false
                    _currentPositionMs.value = 0L
                }
            }
        }
    }

    fun togglePlayPause() {
        val current = _currentTrack.value
        if (mediaPlayer != null) {
            playerScope.launch {
                val mp = mediaPlayer ?: return@launch
                val playing = try { mp.isPlaying } catch (_: Throwable) { false }
                if (playing) {
                    pausedDueToTransientLoss = false
                    pausedDueToCall = false
                    lastPausedByFocusLossTimeMs = 0L
                    pendingCallResumeJob?.cancel()
                    try {
                        val pos = try { mp.currentPosition.toLong() } catch (_: Throwable) { _currentPositionMs.value }
                        if (pos >= 0L) _currentPositionMs.value = pos
                        mp.pause()
                    } catch (_: Throwable) {}
                    _isPlaying.value = false
                    _currentTrack.value?.let { track ->
                        repository?.saveLastPlaybackState(
                            track.id,
                            _currentPositionMs.value,
                            _queue.value.map { it.id },
                            _queueIndex.value
                        )
                    }
                } else {
                    if (isCallInProgress()) {
                        Log.i(tag, "Blocked togglePlayPause() start while call is active.")
                        _isPlaying.value = false
                        showCallBlockedToast()
                        return@launch
                    }
                    val focusRes = requestAudioFocusWithResult()
                    if (focusRes != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                        Log.i(tag, "Blocked togglePlayPause() start: audio focus not granted (res=$focusRes).")
                        if (focusRes == AudioManager.AUDIOFOCUS_REQUEST_DELAYED && !pausedDueToCall && !pausedDueToTransientLoss) {
                            abandonAudioFocus()
                        }
                        _isPlaying.value = false
                        showCallBlockedToast()
                        return@launch
                    }
                    pausedDueToCall = false
                    pausedDueToTransientLoss = false
                    lastPausedByFocusLossTimeMs = 0L
                    pendingCallResumeJob?.cancel()
                    try {
                        applyVolumeInternal(mp, _volume.value, force = true)
                        mp.start()
                        _isPlaying.value = true
                    } catch (t: Throwable) {
                        Log.w(tag, "Failed to start player: ${t.message}")
                        _currentTrack.value?.let { loadAndPlay(it, _currentPositionMs.value) }
                    }
                }
            }
        } else {
            if (isCallInProgress()) {
                Log.i(tag, "Blocked togglePlayPause() cold start while call is active.")
                _isPlaying.value = false
                showCallBlockedToast()
                return
            }
            val repo = repository
            if (current == null && _queue.value.isEmpty() && repo != null && repo.tracks.value.isNotEmpty()) {
                restoreLastPlaybackState(repo.tracks.value)
            }
            val track = _currentTrack.value ?: _queue.value.firstOrNull() ?: repo?.tracks?.value?.firstOrNull()
            if (track != null) {
                if (_queue.value.isEmpty()) {
                    val lib = repo?.tracks?.value ?: listOf(track)
                    _queue.value = lib
                    val idx = lib.indexOfFirst { it.id == track.id }
                    _queueIndex.value = if (idx >= 0) idx else 0
                }
                _currentTrack.value = track
                loadAndPlay(track, _currentPositionMs.value)
            }
        }
    }

    fun pause(fromTransientLoss: Boolean = false, fromCall: Boolean = false) {
        if (!fromTransientLoss && !fromCall) {
            pausedDueToTransientLoss = false
            pausedDueToCall = false
            lastPausedByFocusLossTimeMs = 0L
            pendingCallResumeJob?.cancel()
            pendingCallResumeJob = null
        }
        _isPlaying.value = false
        playerScope.launch {
            val mp = mediaPlayer ?: return@launch
            val playing = try { mp.isPlaying } catch (_: Throwable) { false }
            val currentPos = try { mp.currentPosition.toLong() } catch (_: Throwable) { _currentPositionMs.value }
            if (currentPos >= 0L) {
                _currentPositionMs.value = currentPos
            }
            _currentTrack.value?.let { track ->
                repository?.saveLastPlaybackState(
                    track.id,
                    _currentPositionMs.value,
                    _queue.value.map { it.id },
                    _queueIndex.value
                )
            }
            if (playing) {
                if (playerSettings.playPauseFade && !fromTransientLoss && !fromCall) {
                    fadeVolume(1f, 0f, 250L) {
                        playerScope.launch {
                            try {
                                mp.pause()
                            } catch (_: Throwable) {}
                            _isPlaying.value = false
                            try {
                                applyVolumeInternal(mp, _volume.value, force = true)
                            } catch (_: Throwable) {}
                        }
                    }
                } else {
                    try {
                        mp.pause()
                    } catch (_: Throwable) {}
                    _isPlaying.value = false
                }
            }
        }
    }

    fun resume(fromCallAutoResume: Boolean = false) {
        if (isCallInProgress()) {
            Log.i(tag, "Blocked resume() while call is active.")
            if (!fromCallAutoResume) {
                showCallBlockedToast()
            }
            return
        }
        playerScope.launch {
            if (isCallInProgress()) {
                _isPlaying.value = false
                return@launch
            }
            val mp = mediaPlayer
            if (mp == null) {
                _currentTrack.value?.let { loadAndPlay(it, _currentPositionMs.value) }
                return@launch
            }
            val playing = try { mp.isPlaying } catch (_: Throwable) { false }
            if (!playing) {
                val focusRes = requestAudioFocusWithResult()
                if (focusRes != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                    Log.i(tag, "Blocked resume(): audio focus not granted (res=$focusRes).")
                    if (focusRes == AudioManager.AUDIOFOCUS_REQUEST_DELAYED && !pausedDueToCall && !pausedDueToTransientLoss) {
                        abandonAudioFocus()
                    }
                    _isPlaying.value = false
                    if (!fromCallAutoResume && isCallInProgress()) {
                        showCallBlockedToast()
                    }
                    return@launch
                }
                pausedDueToCall = false
                pausedDueToTransientLoss = false
                lastPausedByFocusLossTimeMs = 0L
                pendingCallResumeJob?.cancel()
                if (playerSettings.playPauseFade) {
                    try {
                        mp.setVolume(0f, 0f)
                        mp.start()
                        _isPlaying.value = true
                        fadeVolume(0f, _volume.value, 250L)
                    } catch (t: Throwable) {
                        Log.w(tag, "Resume start error: ${t.message}")
                        _currentTrack.value?.let { loadAndPlay(it, _currentPositionMs.value) }
                    }
                } else {
                    try {
                        applyVolumeInternal(mp, _volume.value, force = true)
                        mp.start()
                        _isPlaying.value = true
                    } catch (t: Throwable) {
                        Log.w(tag, "Resume start error: ${t.message}")
                        _currentTrack.value?.let { loadAndPlay(it, _currentPositionMs.value) }
                    }
                }
            }
        }
    }

    fun stop() {
        pausedDueToTransientLoss = false
        pausedDueToCall = false
        lastPausedByFocusLossTimeMs = 0L
        pendingCallResumeJob?.cancel()
        pendingCallResumeJob = null
        playJob?.cancel()
        _isPlaying.value = false
        _currentTrack.value = null
        _durationMs.value = 0L
        _currentPositionMs.value = 0L
        progressJob?.cancel()
        notificationManager.cancelNotification()
        playerScope.launch {
            abandonAudioFocus()
            releasePlayerSync()
        }
    }

    private fun fadeVolume(from: Float, to: Float, durationMs: Long = 250L, onComplete: (() -> Unit)? = null) {
        scope.launch {
            val steps = 10
            val stepTime = durationMs / steps
            for (i in 0..steps) {
                val vol = from + (to - from) * (i.toFloat() / steps)
                try {
                    mediaPlayer?.setVolume(vol, vol)
                } catch (_: Throwable) {}
                delay(stepTime)
            }
            onComplete?.invoke()
        }
    }

    fun next() {
        try {
            if (isCallInProgress()) {
                Log.i(tag, "Blocked next() while call is active.")
                showCallBlockedToast()
                return
            }
            var q = _queue.value.toList()
            if (q.isEmpty() || q.size <= 1) {
                val libraryTracks = repository?.tracks?.value?.toList() ?: emptyList()
                if (libraryTracks.isNotEmpty()) {
                    val currentId = _currentTrack.value?.id
                    val curIdx = if (currentId != null) libraryTracks.indexOfFirst { it.id == currentId } else -1
                    _queue.value = libraryTracks
                    q = libraryTracks
                    _queueIndex.value = if (curIdx >= 0) curIdx else 0
                }
            }
            if (q.isEmpty()) return

            val playNextTarget = pendingPlayNextTrack
            if (playNextTarget != null) {
                pendingPlayNextTrack = null
                val idx = q.indexOfFirst { it.id == playNextTarget.id }
                if (idx >= 0) {
                    _queueIndex.value = idx
                    _currentTrack.value = playNextTarget
                    repository?.recordRecentPlay(playNextTarget.id, playNextTarget.title, playNextTarget.artist)
                    loadAndPlay(playNextTarget)
                    return
                }
            }

            val currentIdx = _queueIndex.value.coerceIn(0, q.size - 1)
            val nextIndex = if (_isShuffle.value) {
                if (q.size > 1) {
                    var rand = (0 until q.size).random()
                    if (rand == currentIdx) {
                        rand = (rand + 1) % q.size
                    }
                    rand
                } else 0
            } else {
                (currentIdx + 1) % q.size
            }
            _queueIndex.value = nextIndex
            val nextTrack = q[nextIndex]
            _currentTrack.value = nextTrack
            repository?.recordRecentPlay(nextTrack.id, nextTrack.title, nextTrack.artist)
            loadAndPlay(nextTrack)
        } catch (t: Throwable) {
            Log.e(tag, "Safe catch in next(): ${t.message}", t)
        }
    }

    fun previous() {
        try {
            if (isCallInProgress()) {
                Log.i(tag, "Blocked previous() while call is active.")
                showCallBlockedToast()
                return
            }
            var q = _queue.value.toList()
            if (q.isEmpty() || q.size <= 1) {
                val libraryTracks = repository?.tracks?.value?.toList() ?: emptyList()
                if (libraryTracks.isNotEmpty()) {
                    val currentId = _currentTrack.value?.id
                    val curIdx = if (currentId != null) libraryTracks.indexOfFirst { it.id == currentId } else -1
                    _queue.value = libraryTracks
                    q = libraryTracks
                    _queueIndex.value = if (curIdx >= 0) curIdx else 0
                }
            }
            if (q.isEmpty()) return

            // If played more than 3 seconds and actively playing, restart current track
            if (_currentPositionMs.value > 3000L && _isPlaying.value) {
                seekTo(0L)
                return
            }

            val currentIdx = _queueIndex.value.coerceIn(0, q.size - 1)
            val prevIndex = if (currentIdx > 0) currentIdx - 1 else q.size - 1
            _queueIndex.value = prevIndex
            val prevTrack = q[prevIndex]
            _currentTrack.value = prevTrack
            repository?.recordRecentPlay(prevTrack.id, prevTrack.title, prevTrack.artist)
            loadAndPlay(prevTrack)
        } catch (t: Throwable) {
            Log.e(tag, "Safe catch in previous(): ${t.message}", t)
        }
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceIn(0L, _durationMs.value.coerceAtLeast(1000L))
        _currentPositionMs.value = clamped
        notificationManager.updateNotification(_currentTrack.value, _isPlaying.value, clamped, _durationMs.value)
        playerScope.launch {
            try {
                mediaPlayer?.seekTo(clamped.toInt())
            } catch (t: Throwable) {
                Log.w(tag, "seekTo safe catch: ${t.message}")
            }
        }
        _currentTrack.value?.let { track ->
            repository?.saveLastPlaybackState(
                track.id,
                clamped,
                _queue.value.map { it.id },
                _queueIndex.value
            )
        }
    }

    fun setRepeatMode(mode: RepeatMode) {
        _repeatMode.value = mode
        com.sonance.musicplayer.widget.SonanceMusicWidgetProvider.updateFromPlaybackManager(context, this)
    }

    fun toggleRepeat() {
        _repeatMode.value = when (_repeatMode.value) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        com.sonance.musicplayer.widget.SonanceMusicWidgetProvider.updateFromPlaybackManager(context, this)
    }

    fun toggleShuffle() {
        _isShuffle.value = !_isShuffle.value
        com.sonance.musicplayer.widget.SonanceMusicWidgetProvider.updateFromPlaybackManager(context, this)
    }

    fun setVolume(vol: Float) {
        val clamped = vol.coerceIn(0f, 1f)
        _volume.value = clamped
        playerScope.launch {
            mediaPlayer?.let { applyVolumeInternal(it, clamped) }
        }
    }

    fun setSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        _playbackSpeed.value = clamped
        playerScope.launch {
            mediaPlayer?.let { applySpeedInternal(it, clamped) }
        }
    }

    private fun safeSetBassStrength(strength: Short) {
        try {
            bassBoost?.let { bb ->
                if (bb.hasControl()) {
                    bb.setStrength(strength)
                }
            }
        } catch (t: Throwable) {
            Log.w(tag, "BassBoost strength operation safely caught: ${t.message}")
        }
    }

    private fun safeSetVirtualizerStrength(strength: Short) {
        try {
            virtualizer?.let { vz ->
                if (vz.hasControl()) {
                    vz.setStrength(strength)
                }
            }
        } catch (t: Throwable) {
            Log.w(tag, "Virtualizer strength operation safely caught: ${t.message}")
        }
    }

    fun setAudioEffect(effect: TrendingAudioEffect) {
        _activeEffect.value = effect
        when (effect) {
            TrendingAudioEffect.OFF -> {
                setSpeed(1.0f)
                safeSetBassStrength(currentEqSettings.bassBoost.toShort())
                safeSetVirtualizerStrength(currentEqSettings.spatialReverb.toShort())
            }
            TrendingAudioEffect.BASS_BOOST -> {
                setSpeed(1.0f)
                safeSetBassStrength(1000.toShort())
            }
            TrendingAudioEffect.SLOWED_REVERB -> {
                setSpeed(0.85f)
                safeSetVirtualizerStrength(800.toShort())
            }
            TrendingAudioEffect.NIGHTCORE -> {
                setSpeed(1.25f)
                safeSetBassStrength(400.toShort())
            }
            TrendingAudioEffect.HIFI_STUDIO -> {
                setSpeed(1.0f)
                safeSetBassStrength(300.toShort())
                safeSetVirtualizerStrength(400.toShort())
            }
        }
    }

    fun getKaraokeVocalReduction(): Float = karaokeVocalReduction

    fun getKaraokeMusicVolume(): Float = karaokeHighAir

    fun setKaraokeMode(enabled: Boolean, vocalReductionPercent: Float = 69f, highAirPercent: Float = 69f) {
        _isKaraokeMode.value = enabled
        karaokeVocalReduction = vocalReductionPercent
        karaokeHighAir = highAirPercent
        audioPrefs.edit()
            .putBoolean("karaoke_enabled", enabled)
            .putFloat("karaoke_reduction", vocalReductionPercent)
            .putFloat("karaoke_high_air", highAirPercent)
            .apply()
        applyEffectiveAudioEffects()
    }

    fun toggleKaraoke() {
        val newState = !_isKaraokeMode.value
        setKaraokeMode(newState, karaokeVocalReduction, karaokeHighAir)
    }

    fun applyKaraokeProcessing(enabled: Boolean, vocalReductionPercent: Float = 69f, highAirPercent: Float = 69f) {
        setKaraokeMode(enabled, vocalReductionPercent, highAirPercent)
    }

    fun applyMusicBass(settings: MusicBassSettings) {
        _musicBassSettings.value = settings
        audioPrefs.edit()
            .putBoolean("bass_enabled", settings.enabled)
            .putInt("bass_boost", settings.bassBoost)
            .putInt("bass_sub_rumble", settings.subBassRumble)
            .putInt("bass_punch_kick", settings.punchKick)
            .putInt("bass_clarity", settings.clarityHighs)
            .putString("bass_preset", settings.presetName)
            .putBoolean("bass_virt_enabled", settings.virtualizerEnabled)
            .putInt("bass_virt_strength", settings.virtualizerStrength)
            .putBoolean("bass_bal_enabled", settings.soundBalanceEnabled)
            .putFloat("bass_bal_left", settings.soundBalanceLeft)
            .putFloat("bass_bal_right", settings.soundBalanceRight)
            .apply()
        applyEffectiveAudioEffects()
    }

    fun applyEffectiveAudioEffects() {
        playerScope.launch {
            applyEffectiveAudioEffectsInternal()
        }
    }

    private fun ensureBassBoostControl(sessionId: Int): BassBoost? {
        if (sessionId == 0) return null
        val existing = bassBoost
        if (existing != null) {
            val hasCtl = try { existing.hasControl() } catch (_: Throwable) { false }
            if (hasCtl) return existing
            try { existing.release() } catch (_: Throwable) {}
            bassBoost = null
            lastBassEnabled = null
            lastBassStrength = null
        }
        return try {
            BassBoost(0, sessionId).also { bassBoost = it }
        } catch (e: Throwable) {
            Log.w(tag, "BassBoost recreate skipped: ${e.message}")
            null
        }
    }

    private fun ensureVirtualizerControl(sessionId: Int): Virtualizer? {
        if (sessionId == 0) return null
        val existing = virtualizer
        if (existing != null) {
            val hasCtl = try { existing.hasControl() } catch (_: Throwable) { false }
            if (hasCtl) return existing
            try { existing.release() } catch (_: Throwable) {}
            virtualizer = null
            lastVirtEnabled = null
            lastVirtStrength = null
        }
        return try {
            Virtualizer(0, sessionId).also { virtualizer = it }
        } catch (e: Throwable) {
            Log.w(tag, "Virtualizer recreate skipped: ${e.message}")
            null
        }
    }

    private fun ensureEqualizerControl(sessionId: Int): Equalizer? {
        if (sessionId == 0) return null
        val existing = equalizer
        if (existing != null) {
            val hasCtl = try { existing.hasControl() } catch (_: Throwable) { false }
            if (hasCtl) return existing
            try { existing.release() } catch (_: Throwable) {}
            equalizer = null
            lastEqEnabled = null
            lastEqBands = null
        }
        return try {
            Equalizer(0, sessionId).also { equalizer = it }
        } catch (e: Throwable) {
            Log.w(tag, "Equalizer recreate skipped: ${e.message}")
            null
        }
    }

    private fun verifyAndRecoverPlaybackIfStalled() {
        if (!_isPlaying.value || pausedDueToTransientLoss || pausedDueToCall || isCallInProgress()) return
        val mp = mediaPlayer ?: return
        val currentlyPlaying = try { mp.isPlaying } catch (_: Throwable) { false }
        if (!currentlyPlaying) {
            Log.w(tag, "Detected stalled MediaPlayer after DSP toggle; resuming playback seamlessly.")
            if (requestAudioFocusWithResult() != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return
            try {
                applyVolumeInternal(mp, _volume.value, force = true)
                mp.start()
            } catch (t: Throwable) {
                Log.w(tag, "Direct restart after DSP stall failed, reloading at ${_currentPositionMs.value}ms: ${t.message}")
                _currentTrack.value?.let { tr ->
                    loadAndPlay(tr, _currentPositionMs.value)
                }
            }
        }
    }

    private fun applyEffectiveAudioEffectsInternal(allowStallRecovery: Boolean = true) {
        val shouldStayPlaying = _isPlaying.value && !pausedDueToTransientLoss
        val mpSessionId = try { mediaPlayer?.audioSessionId ?: 0 } catch (_: Throwable) { 0 }

        val bassSettings = _musicBassSettings.value
        val karaokeActive = _isKaraokeMode.value
        val eqEnabled = currentEqSettings.enabled

        // 1. Hardware BassBoost Engine: Active in Karaoke (mapped to Bass Volume), Music Bass, or EQ
        val needBass = karaokeActive || bassSettings.enabled || (eqEnabled && currentEqSettings.bassBoost > 0)
        val rawBassStrength: Short = when {
            karaokeActive -> ((karaokeHighAir / 100f) * 1000).toInt().coerceIn(0, 1000).toShort()
            bassSettings.enabled -> ((bassSettings.bassBoost / 100f) * 1000).toInt().coerceIn(0, 1000).toShort()
            eqEnabled && currentEqSettings.bassBoost > 0 -> ((currentEqSettings.bassBoost / 100f) * 1000).toInt().coerceIn(0, 1000).toShort()
            else -> 0
        }
        val targetBassEnabled = needBass && rawBassStrength > 0
        if (targetBassEnabled || bassBoost != null) {
            val bb = if (targetBassEnabled) ensureBassBoostControl(mpSessionId) else bassBoost
            bb?.let {
                try {
                    if (lastBassEnabled != targetBassEnabled) {
                        val status = it.setEnabled(targetBassEnabled)
                        if (status == android.media.audiofx.AudioEffect.SUCCESS) {
                            lastBassEnabled = targetBassEnabled
                        }
                    }
                    if (targetBassEnabled && lastBassStrength != rawBassStrength && it.hasControl()) {
                        it.setStrength(rawBassStrength)
                        lastBassStrength = rawBassStrength
                    }
                } catch (t: Throwable) {
                    Log.w(tag, "Failed to apply bass boost: ${t.message}")
                }
            }
        }

        // 2. Hardware 3D Virtualizer: In Bass Virtualizer OR Karaoke mode OR (Equalizer is enabled and spatialReverb > 0)
        val needVirt = bassSettings.virtualizerEnabled || karaokeActive || (eqEnabled && currentEqSettings.spatialReverb > 0)
        val rawVirtStrength: Short = when {
            bassSettings.virtualizerEnabled -> ((bassSettings.virtualizerStrength / 100f) * 1000).toInt().coerceIn(0, 1000).toShort()
            karaokeActive -> 850.toShort()
            eqEnabled && currentEqSettings.spatialReverb > 0 -> ((currentEqSettings.spatialReverb / 100f) * 1000).toInt().coerceIn(0, 1000).toShort()
            else -> 0
        }
        val targetVirtEnabled = needVirt && rawVirtStrength > 0
        if (targetVirtEnabled || virtualizer != null) {
            val vz = if (targetVirtEnabled) ensureVirtualizerControl(mpSessionId) else virtualizer
            vz?.let {
                try {
                    if (lastVirtEnabled != targetVirtEnabled) {
                        val status = it.setEnabled(targetVirtEnabled)
                        if (status == android.media.audiofx.AudioEffect.SUCCESS) {
                            lastVirtEnabled = targetVirtEnabled
                        }
                    }
                    if (targetVirtEnabled && lastVirtStrength != rawVirtStrength && it.hasControl()) {
                        it.setStrength(rawVirtStrength)
                        lastVirtStrength = rawVirtStrength
                    }
                } catch (t: Throwable) {
                    Log.w(tag, "Failed to apply virtualizer: ${t.message}")
                }
            }
        }

        // 3. Stereo Channel Sound Balance + Limiter Headroom Scaling
        mediaPlayer?.let { applyVolumeInternal(it, _volume.value) }

        // 4. Hardware Equalizer bands with soft-knee headroom compensation
        val needEq = eqEnabled || karaokeActive
        if (needEq || equalizer != null) {
            val eq = if (needEq) ensureEqualizerControl(mpSessionId) else equalizer
            eq?.let {
                try {
                    if (!needEq) {
                        if (lastEqEnabled != false) {
                            val status = it.setEnabled(false)
                            if (status == android.media.audiofx.AudioEffect.SUCCESS) {
                                lastEqEnabled = false
                            }
                            val numBands = it.numberOfBands
                            val zeroList = List(numBands.toInt()) { 0.toShort() }
                            if (lastEqBands != zeroList && it.hasControl()) {
                                for (i in 0 until numBands) {
                                    try {
                                        it.setBandLevel(i.toShort(), 0)
                                    } catch (_: Throwable) {}
                                }
                                lastEqBands = zeroList
                            }
                        }
                    } else {
                        if (lastEqEnabled != true) {
                            val status = it.setEnabled(true)
                            if (status == android.media.audiofx.AudioEffect.SUCCESS) {
                                lastEqEnabled = true
                            }
                        }
                        if (it.hasControl()) {
                            val numBands = it.numberOfBands
                            val levelRange = it.bandLevelRange
                            val minLevel = levelRange[0]
                            val maxLevel = levelRange[1]
                            val targetLevels = ArrayList<Short>(numBands.toInt())

                            if (eqEnabled) {
                                val maxPositiveDb = currentEqSettings.bands.values.maxOrNull()?.coerceAtLeast(0) ?: 0
                                val headroomRatio = if (maxPositiveDb <= 4) 0f else ((maxPositiveDb - 4) / 8f) * 0.28f
                                val headroomOffsetMb = (headroomRatio * maxLevel).toInt()

                                for (i in 0 until numBands) {
                                    val centerFreqHz = it.getCenterFreq(i.toShort()) / 1000
                                    val targetGain = currentEqSettings.bands.minByOrNull { band -> Math.abs(band.key - centerFreqHz) }?.value ?: 0
                                    val softGain = if (targetGain > 6) {
                                        6f + (targetGain - 6f) * 0.85f
                                    } else {
                                        targetGain.toFloat()
                                    }
                                    val scaledLevel = (((softGain / 12f) * maxLevel).toInt() - headroomOffsetMb)
                                        .coerceIn(minLevel.toInt(), maxLevel.toInt()).toShort()
                                    targetLevels.add(scaledLevel)
                                }
                            } else if (karaokeActive) {
                                val cutRatio = (karaokeVocalReduction / 100f).coerceIn(0.2f, 1.0f)
                                val vocalCutLevel = (minLevel * cutRatio).toInt().coerceIn(minLevel.toInt(), maxLevel.toInt()).toShort()

                                val bassVolRatio = (karaokeHighAir / 100f).coerceIn(0f, 1f)
                                val bassLevel = (minLevel + (maxLevel - minLevel) * bassVolRatio).toInt().coerceIn(minLevel.toInt(), maxLevel.toInt()).toShort()

                                for (i in 0 until numBands) {
                                    val centerFreqHz = it.getCenterFreq(i.toShort()) / 1000
                                    val bandLevel: Short = when {
                                        centerFreqHz < 250 -> bassLevel
                                        centerFreqHz in 250..4500 -> vocalCutLevel
                                        else -> (minLevel * 0.4f).toInt().coerceIn(minLevel.toInt(), maxLevel.toInt()).toShort()
                                    }
                                    targetLevels.add(bandLevel)
                                }
                            }

                            if (lastEqBands != targetLevels) {
                                for (i in targetLevels.indices) {
                                    if (lastEqBands?.getOrNull(i) != targetLevels[i]) {
                                        it.setBandLevel(i.toShort(), targetLevels[i])
                                    }
                                }
                                lastEqBands = targetLevels
                            }
                        }
                    }
                } catch (t: Throwable) {
                    Log.w(tag, "Failed to apply combined audio effects: ${t.message}")
                }
            }
        }

        // 5. Post-DSP continuity safeguard: ensure turning EQ/Bass/Virtualizer/Karaoke ON never pauses playback
        if (allowStallRecovery && shouldStayPlaying) {
            verifyAndRecoverPlaybackIfStalled()
            playerScope.launch {
                kotlinx.coroutines.delay(90L)
                verifyAndRecoverPlaybackIfStalled()
            }
        }
    }

    fun setBeatInstrumentalProcessing(
        enabled: Boolean,
        vocalLevel: Float = 0f,
        drumsLevel: Float = 120f,
        bassLevel: Float = 130f,
        melodyLevel: Float = 100f
    ) {
        _isBeatInstrumentalMode.value = enabled
        if (enabled) {
            applyMusicBass(
                MusicBassSettings(
                    enabled = true,
                    bassBoost = (bassLevel / 2f).toInt().coerceIn(0, 100),
                    subBassRumble = (bassLevel / 2f).toInt().coerceIn(0, 100),
                    punchKick = (drumsLevel / 2f).toInt().coerceIn(0, 100),
                    clarityHighs = (melodyLevel / 2f).toInt().coerceIn(0, 100),
                    presetName = "Music Bass"
                )
            )
        } else {
            applyMusicBass(_musicBassSettings.value.copy(enabled = false))
        }
    }


    fun setSleepTimer(minutes: Int?) {
        sleepTimerJob?.cancel()
        if (minutes == null || minutes <= 0) {
            _sleepTimerRemainingSec.value = null
            return
        }

        var remainingSeconds = minutes * 60
        _sleepTimerRemainingSec.value = remainingSeconds

        sleepTimerJob = scope.launch {
            while (remainingSeconds > 0 && isActive) {
                delay(1000L)
                remainingSeconds -= 1
                _sleepTimerRemainingSec.value = remainingSeconds
            }
            if (remainingSeconds <= 0) {
                pause()
                _sleepTimerRemainingSec.value = null
            }
        }
    }

    fun applyEqualizerSettings(settings: EqualizerSettings) {
        currentEqSettings = settings
        playerScope.launch {
            try {
                val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
                context.getSharedPreferences("sonance_music_prefs", Context.MODE_PRIVATE)
                    .edit()
                    .putString("equalizer_settings", json.encodeToString(EqualizerSettings.serializer(), settings))
                    .apply()
            } catch (_: Throwable) {}

            if (equalizer == null) {
                val sid = try { mediaPlayer?.audioSessionId ?: 0 } catch (_: Throwable) { 0 }
                if (sid != 0) {
                    try {
                        equalizer = Equalizer(0, sid).apply {
                            enabled = settings.enabled || _isKaraokeMode.value
                        }
                        lastEqEnabled = null
                        lastEqBands = null
                    } catch (e: Throwable) {
                        Log.w(tag, "Lazy Equalizer init skipped: ${e.message}")
                    }
                }
            }
            applyEffectiveAudioEffectsInternal()
        }
    }

    private fun resetEffectCaches() {
        lastBassEnabled = null
        lastBassStrength = null
        lastVirtEnabled = null
        lastVirtStrength = null
        lastDpEnabled = null
        lastDpThreshold = null
        lastDpRatio = null
        lastEqEnabled = null
        lastEqBands = null
        lastAppliedEffectiveVol = null
        lastAppliedBalanceEnabled = null
        lastAppliedBalanceLeft = null
        lastAppliedBalanceRight = null
    }

    private fun attachAudioEffects(audioSessionId: Int, allowStallRecovery: Boolean = true) {
        if (audioSessionId == 0) return
        resetEffectCaches()

        try {
            equalizer?.release()
        } catch (_: Throwable) {}
        equalizer = null

        try {
            bassBoost?.release()
        } catch (_: Throwable) {}
        bassBoost = null

        try {
            virtualizer?.release()
        } catch (_: Throwable) {}
        virtualizer = null

        try {
            visualizer?.release()
        } catch (_: Throwable) {}
        visualizer = null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                dynamicsProcessing?.release()
            } catch (_: Throwable) {}
            dynamicsProcessing = null
        }

        val isEqActive = currentEqSettings.enabled || _isKaraokeMode.value
        if (isEqActive) {
            try {
                equalizer = Equalizer(0, audioSessionId).apply {
                    enabled = true
                }
            } catch (e: Throwable) {
                Log.w(tag, "Equalizer effect not supported: ${e.message}")
            }
        }

        val isBassActive = _isKaraokeMode.value || _musicBassSettings.value.enabled || (currentEqSettings.enabled && currentEqSettings.bassBoost > 0)
        if (isBassActive) {
            try {
                bassBoost = BassBoost(0, audioSessionId).apply {
                    enabled = true
                }
            } catch (e: Throwable) {
                Log.w(tag, "BassBoost effect not supported: ${e.message}")
            }
        }

        val isVirtActive = _musicBassSettings.value.virtualizerEnabled || _isKaraokeMode.value || (currentEqSettings.enabled && currentEqSettings.spatialReverb > 0)
        if (isVirtActive) {
            try {
                virtualizer = Virtualizer(0, audioSessionId).apply {
                    enabled = true
                }
            } catch (e: Throwable) {
                Log.w(tag, "Virtualizer effect not supported: ${e.message}")
            }
        }

        // Soft-knee headroom attenuation in applyVolumeInternal + EQ scaling protects against clipping
        // without creating unneeded AudioEffects on MediaPlayer's session (prevents OEM AudioHAL stalls).

        applyEffectiveAudioEffectsInternal(allowStallRecovery = allowStallRecovery)

        val hasRecordAudioPermission = androidx.core.content.ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.RECORD_AUDIO
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED

        if (hasRecordAudioPermission) {
            try {
                val capRate = Visualizer.getMaxCaptureRate()
                visualizer = Visualizer(audioSessionId).apply {
                    captureSize = 64
                    setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                        override fun onWaveFormDataCapture(vis: Visualizer?, waveform: ByteArray?, samplingRate: Int) {
                            waveform?.let { _visualizerFft.value = it }
                        }
                        override fun onFftDataCapture(vis: Visualizer?, fft: ByteArray?, samplingRate: Int) {}
                    }, capRate / 2, true, false)
                    enabled = true
                }
            } catch (e: Throwable) {
                Log.w(tag, "Visualizer initialization skipped: ${e.message}")
            }
        }
    }

    private fun applyVolumeInternal(player: MediaPlayer, vol: Float, force: Boolean = false) {
        try {
            val bassSettings = _musicBassSettings.value
            val maxPositiveDb = if (currentEqSettings.enabled) {
                (currentEqSettings.bands.values.maxOrNull()?.coerceAtLeast(0) ?: 0)
            } else 0
            // Soft pre-attenuation headroom when large boosts are active to avoid DAC clipping
            val headroomScale = when {
                maxPositiveDb <= 4 -> 1.0f
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && dynamicsProcessing != null ->
                    1.0f - ((maxPositiveDb - 4) / 8f) * 0.10f
                else ->
                    1.0f - ((maxPositiveDb - 4) / 8f) * 0.22f
            }.coerceIn(0.75f, 1.0f)

            val effectiveVol = (vol * headroomScale).coerceIn(0f, 1f)
            val balEnabled = bassSettings.soundBalanceEnabled
            val balLeft = bassSettings.soundBalanceLeft
            val balRight = bassSettings.soundBalanceRight
            if (!force &&
                lastAppliedEffectiveVol == effectiveVol &&
                lastAppliedBalanceEnabled == balEnabled &&
                (!balEnabled || (lastAppliedBalanceLeft == balLeft && lastAppliedBalanceRight == balRight))
            ) {
                return
            }
            lastAppliedEffectiveVol = effectiveVol
            lastAppliedBalanceEnabled = balEnabled
            lastAppliedBalanceLeft = balLeft
            lastAppliedBalanceRight = balRight

            if (balEnabled) {
                val left = (effectiveVol * (balLeft / 100f)).coerceIn(0f, 1f)
                val right = (effectiveVol * (balRight / 100f)).coerceIn(0f, 1f)
                player.setVolume(left, right)
            } else {
                player.setVolume(effectiveVol, effectiveVol)
            }
        } catch (t: Throwable) {
            Log.w(tag, "Volume update safe catch: ${t.message}")
        }
    }

    private fun applySpeedInternal(player: MediaPlayer, speed: Float) {
        try {
            val params = player.playbackParams
            params.speed = speed
            player.playbackParams = params
        } catch (t: Throwable) {
            Log.w(tag, "Speed change not supported on this device/file: ${t.message}")
        }
    }

    private var lastSaveTime = 0L

    private fun savePlaybackStateThrottled(trackId: String, posMs: Long, forceQueueSave: Boolean = false) {
        val currentQueue = _queue.value
        val identity = System.identityHashCode(currentQueue)
        val size = currentQueue.size
        val queueChanged = forceQueueSave || identity != lastSavedQueueIdentity || size != lastSavedQueueSize
        if (queueChanged) {
            lastSavedQueueIdentity = identity
            lastSavedQueueSize = size
            repository?.saveLastPlaybackState(
                trackId,
                posMs,
                currentQueue.map { it.id },
                _queueIndex.value
            )
        } else {
            repository?.saveLastPlaybackPositionOnly(
                trackId,
                posMs,
                _queueIndex.value
            )
        }
    }

    private fun startProgressTracker() {
        progressJob?.cancel()
        // Run on Dispatchers.IO so polling never contends with single-threaded playerDispatcher audio commands.
        progressJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                try {
                    val mp = mediaPlayer
                    if (mp != null && _isPlaying.value) {
                        val isActuallyPlaying = try { mp.isPlaying } catch (_: Throwable) { false }
                        if (isActuallyPlaying) {
                            consecutiveStallTicks = 0
                            val pos = try { mp.currentPosition.toLong() } catch (_: Throwable) { _currentPositionMs.value }
                            if (pos >= 0L) {
                                _currentPositionMs.value = pos
                            }
                            val dur = try { mp.duration.toLong() } catch (_: Throwable) { 0L }
                            if ((_durationMs.value <= 0L || _durationMs.value < pos) && dur > 0) {
                                _durationMs.value = dur
                            }
                            val now = System.currentTimeMillis()
                            if (now - lastSaveTime > 5000L) {
                                lastSaveTime = now
                                _currentTrack.value?.let { track ->
                                    savePlaybackStateThrottled(track.id, pos)
                                }
                                if (com.sonance.musicplayer.widget.SonanceMusicWidgetProvider.hasAnyPinnedWidgets(context)) {
                                    com.sonance.musicplayer.widget.SonanceMusicWidgetProvider.updateFromPlaybackManager(context, this@PlaybackManager)
                                }
                            }
                        } else if (!pausedDueToCall && !pausedDueToTransientLoss && !isCallInProgress() && playJob?.isActive != true) {
                            // Stall auto-recovery: if OEM audio service paused MediaPlayer silently while device hung,
                            // restart playback automatically after 2 consecutive ticks (~1s).
                            consecutiveStallTicks++
                            if (consecutiveStallTicks >= 2) {
                                consecutiveStallTicks = 0
                                Log.w(tag, "Detected stalled playback while active; auto-recovering at ${_currentPositionMs.value}ms")
                                playerScope.launch {
                                    val activeMp = mediaPlayer ?: return@launch
                                    if (!_isPlaying.value || pausedDueToCall || pausedDueToTransientLoss || isCallInProgress()) return@launch
                                    val playingNow = try { activeMp.isPlaying } catch (_: Throwable) { false }
                                    if (!playingNow) {
                                        val res = requestAudioFocusWithResult()
                                        if (res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                                            try {
                                                applyVolumeInternal(activeMp, _volume.value, force = true)
                                                activeMp.start()
                                            } catch (_: Throwable) {
                                                _currentTrack.value?.let { tr -> loadAndPlay(tr, _currentPositionMs.value) }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        consecutiveStallTicks = 0
                    }
                } catch (t: Throwable) {
                    Log.w(tag, "Progress tracker safe catch: ${t.message}")
                }
                delay(500L)
            }
        }
    }

    fun restoreLastPlaybackState(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        if (_currentTrack.value != null) return

        val repo = repository ?: return
        val lastTrackId = repo.getLastPlaybackTrackId()
        val track = if (lastTrackId != null) {
            tracks.find { it.id == lastTrackId } ?: tracks.firstOrNull()
        } else {
            tracks.firstOrNull()
        } ?: return
        val lastPos = repo.getLastPlaybackPositionMs()
        val queueIds = repo.getLastQueueIds()
        val queueIdx = repo.getLastQueueIndex()

        val restoredQueue = if (queueIds.isNotEmpty() && queueIds.size > 1) {
            val q = queueIds.mapNotNull { qId -> tracks.find { it.id == qId } }
            if (q.isNotEmpty()) q else tracks
        } else {
            tracks
        }

        val effectiveIndex = if (queueIds.isNotEmpty() && queueIds.size > 1) {
            queueIdx.coerceIn(0, restoredQueue.size - 1)
        } else {
            val foundIdx = restoredQueue.indexOfFirst { it.id == track.id }
            if (foundIdx >= 0) foundIdx else 0
        }

        _queue.value = restoredQueue
        _queueIndex.value = effectiveIndex
        _currentTrack.value = track
        _currentPositionMs.value = lastPos
        _durationMs.value = track.duration * 1000L
        notificationManager.updateNotification(track, false, lastPos, _durationMs.value)
        com.sonance.musicplayer.widget.SonanceMusicWidgetProvider.updateWidgets(
            context,
            track.title,
            track.artist,
            false
        )
    }

    fun toggleFavoriteCurrent() {
        val track = _currentTrack.value ?: return
        toggleFavorite(track.id)
    }

    fun toggleFavorite(trackId: String) {
        val repo = repository
        val targetTrack = repo?.tracks?.value?.find { it.id == trackId }
        val newFav = !(targetTrack?.isFavorite ?: (_currentTrack.value?.takeIf { it.id == trackId }?.isFavorite ?: false))
        repo?.toggleFavorite(trackId)

        val cur = _currentTrack.value
        if (cur != null && cur.id == trackId) {
            val updatedTrack = cur.copy(isFavorite = newFav)
            _currentTrack.value = updatedTrack
            _queue.value = _queue.value.map { if (it.id == trackId) updatedTrack else it }
            notificationManager.updateNotification(updatedTrack, _isPlaying.value, _currentPositionMs.value, _durationMs.value)
        } else {
            _queue.value = _queue.value.map { if (it.id == trackId) it.copy(isFavorite = newFav) else it }
        }
    }

    fun stopPlaybackAndDismiss() {
        pausedDueToCall = false
        pausedDueToTransientLoss = false
        lastPausedByFocusLossTimeMs = 0L
        pendingCallResumeJob?.cancel()
        pendingCallResumeJob = null
        _isPlaying.value = false
        _currentTrack.value?.let { track ->
            repository?.saveLastPlaybackState(
                track.id,
                _currentPositionMs.value,
                _queue.value.map { it.id },
                _queueIndex.value
            )
        }
        notificationManager.cancelNotification()
        playerScope.launch {
            abandonAudioFocus()
            try {
                mediaPlayer?.pause()
                mediaPlayer?.stop()
            } catch (_: Throwable) {}
        }
    }

    private fun releasePlayerSync() {
        resetEffectCaches()
        val oldPlayer = mediaPlayer
        mediaPlayer = null
        val oldEq = equalizer
        equalizer = null
        val oldBb = bassBoost
        bassBoost = null
        val oldVz = virtualizer
        virtualizer = null
        val oldVis = visualizer
        visualizer = null
        val oldDp = dynamicsProcessing
        dynamicsProcessing = null

        try { oldVis?.release() } catch (_: Throwable) {}
        try { oldDp?.release() } catch (_: Throwable) {}
        try { oldEq?.release() } catch (_: Throwable) {}
        try { oldBb?.release() } catch (_: Throwable) {}
        try { oldVz?.release() } catch (_: Throwable) {}
        try { oldPlayer?.stop() } catch (_: Throwable) {}
        try { oldPlayer?.release() } catch (_: Throwable) {}
    }

    fun release() {
        isReleased = true
        pausedDueToTransientLoss = false
        pausedDueToCall = false
        wasCallActiveObserved = false
        lastPausedByFocusLossTimeMs = 0L
        pendingCallResumeJob?.cancel()
        callMonitorJob?.cancel()
        eqCollectorJob?.cancel()
        playJob?.cancel()
        progressJob?.cancel()
        sleepTimerJob?.cancel()
        notificationManager.release()
        try {
            shakeListener?.let { sensorManager?.unregisterListener(it) }
            shakeListener = null
            headsetReceiver?.let { context.unregisterReceiver(it) }
            headsetReceiver = null
            audioPlaybackCallback?.let { audioManager.unregisterAudioPlaybackCallback(it) }
            audioPlaybackCallback = null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (audioModeChangedListener as? AudioManager.OnModeChangedListener)?.let {
                    audioManager.removeOnModeChangedListener(it)
                }
            }
            audioModeChangedListener = null
        } catch (_: Throwable) {}
        synchronized(PlaybackManager::class.java) {
            if (instance === this) {
                instance = null
            }
        }
        playerScope.launch {
            abandonAudioFocus()
            releasePlayerSync()
        }
    }

    companion object {
        @Volatile
        private var instance: PlaybackManager? = null

        fun peekInstance(): PlaybackManager? = instance?.takeIf { !it.isReleased }

        fun getInstance(
            context: Context,
            repository: com.sonance.musicplayer.data.MusicRepository? = null
        ): PlaybackManager {
            val existing = instance
            val inst = if (existing != null && !existing.isReleased) {
                existing
            } else {
                synchronized(this) {
                    val locked = instance
                    if (locked != null && !locked.isReleased) {
                        locked
                    } else {
                        PlaybackManager(context.applicationContext) { _ ->
                        }.also { instance = it }
                    }
                }
            }
            if (repository != null && inst.repository !== repository) {
                inst.repository = repository
            }
            return inst
        }
    }
}
