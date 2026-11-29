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
    private var pausedDueToTransientLoss = false

    private val audioFocusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        handleAudioFocusChange(focusChange)
    }

    private fun handleAudioFocusChange(focusChange: Int) {
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                // Incoming or outgoing phone call, or system priority sound
                if (_isPlaying.value) {
                    Log.i(tag, "Audio focus lost transiently (e.g. phone call). Auto-pausing playback.")
                    pausedDueToTransientLoss = true
                    pause(fromTransientLoss = true)
                }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                // Phone call finished: resume playback right where it stopped
                if (pausedDueToTransientLoss) {
                    Log.i(tag, "Audio focus regained after phone call ended. Auto-resuming playback.")
                    pausedDueToTransientLoss = false
                    resume()
                } else {
                    try {
                        mediaPlayer?.setVolume(_volume.value, _volume.value)
                    } catch (_: Exception) {}
                }
            }
            AudioManager.AUDIOFOCUS_LOSS -> {
                Log.i(tag, "Audio focus lost permanently. Pausing playback.")
                pausedDueToTransientLoss = false
                pause(fromTransientLoss = false)
            }
        }
    }

    private fun requestAudioFocus(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val playbackAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
                val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(playbackAttributes)
                    .setAcceptsDelayedFocusGain(true)
                    .setOnAudioFocusChangeListener(audioFocusChangeListener, Handler(Looper.getMainLooper()))
                    .build()
                audioFocusRequest = request
                audioManager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            } else {
                @Suppress("DEPRECATION")
                audioManager.requestAudioFocus(
                    audioFocusChangeListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN
                ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            }
        } catch (e: Exception) {
            Log.w(tag, "Error requesting audio focus", e)
            true
        }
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

    private fun loadAndPlay(track: Track, startPositionMs: Long = 0L) {
        playJob?.cancel()

        val initialDuration = if (track.duration > 0L) track.duration * 1000L else 0L
        _durationMs.value = initialDuration
        _currentPositionMs.value = startPositionMs
        currentStatsTrackId = track.id

        if (initialDuration <= 0L && track.url.isNotEmpty()) {
            scope.launch(Dispatchers.IO) {
                var retriever: android.media.MediaMetadataRetriever? = null
                try {
                    retriever = android.media.MediaMetadataRetriever()
                    if (track.url.startsWith("content://")) {
                        retriever.setDataSource(context, Uri.parse(track.url))
                    } else if (track.url.startsWith("/") || track.url.startsWith("file://")) {
                        val path = if (track.url.startsWith("file://")) Uri.parse(track.url).path ?: track.url else track.url
                        retriever.setDataSource(path)
                    }
                    val dStr = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)
                    val pDur = dStr?.toLongOrNull() ?: 0L
                    if (pDur > 0L && _currentTrack.value?.id == track.id && _durationMs.value <= 0L) {
                        _durationMs.value = pDur
                        notificationManager.updateNotification(track, _isPlaying.value, _currentPositionMs.value, pDur)
                    }
                } catch (_: Throwable) {
                } finally {
                    try {
                        retriever?.release()
                    } catch (_: Throwable) {}
                }
            }
        }

        playJob = playerScope.launch {
            releasePlayerSync()
            try {
                val mp = MediaPlayer()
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
                            applySpeedInternal(preparedPlayer, _playbackSpeed.value)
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
                            attachAudioEffects(sessionId)

                            requestAudioFocus()
                            preparedPlayer.start()
                            _isPlaying.value = true

                            // Brief settle & smooth ramp so DSP engage never clicks or pops on next track
                            delay(25L)
                            if (mediaPlayer === preparedPlayer) {
                                applyVolumeInternal(preparedPlayer, _volume.value * 0.35f)
                                delay(20L)
                            }
                            if (mediaPlayer === preparedPlayer) {
                                applyVolumeInternal(preparedPlayer, _volume.value)
                            }

                            val updatedTrack = track.copy(
                                duration = if (safeDuration > 0L) safeDuration / 1000L else track.duration,
                                lastPlayed = System.currentTimeMillis()
                            )
                            _currentTrack.value = updatedTrack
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
                        _isPlaying.value = false
                    }
                    true
                }

                mediaPlayer = mp
                mp.prepareAsync()
            } catch (t: Throwable) {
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
                    try {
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
                    requestAudioFocus()
                    try {
                        mp.start()
                        _isPlaying.value = true
                    } catch (t: Throwable) {
                        Log.w(tag, "Failed to start player: ${t.message}")
                        _currentTrack.value?.let { loadAndPlay(it, _currentPositionMs.value) }
                    }
                }
            }
        } else {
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

    fun pause(fromTransientLoss: Boolean = false) {
        if (!fromTransientLoss) {
            pausedDueToTransientLoss = false
        }
        playerScope.launch {
            val mp = mediaPlayer ?: return@launch
            val playing = try { mp.isPlaying } catch (_: Throwable) { false }
            if (playing) {
                if (playerSettings.playPauseFade && !fromTransientLoss) {
                    fadeVolume(1f, 0f, 250L) {
                        playerScope.launch {
                            try {
                                mp.pause()
                            } catch (_: Throwable) {}
                            _isPlaying.value = false
                            try {
                                mp.setVolume(1f, 1f)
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

    fun resume() {
        playerScope.launch {
            val mp = mediaPlayer
            if (mp == null) {
                _currentTrack.value?.let { loadAndPlay(it, _currentPositionMs.value) }
                return@launch
            }
            val playing = try { mp.isPlaying } catch (_: Throwable) { false }
            if (!playing) {
                requestAudioFocus()
                if (playerSettings.playPauseFade) {
                    try {
                        mp.setVolume(0f, 0f)
                        mp.start()
                        _isPlaying.value = true
                        fadeVolume(0f, 1f, 250L)
                    } catch (t: Throwable) {
                        Log.w(tag, "Resume start error: ${t.message}")
                        _currentTrack.value?.let { loadAndPlay(it, _currentPositionMs.value) }
                    }
                } else {
                    try {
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
        var q = _queue.value
        if (q.isEmpty() || q.size <= 1) {
            val libraryTracks = repository?.tracks?.value ?: emptyList()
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
                loadAndPlay(playNextTarget)
                return
            }
        }

        val nextIndex = if (_isShuffle.value) {
            if (q.size > 1) {
                var rand = (0 until q.size).random()
                if (rand == _queueIndex.value) {
                    rand = (rand + 1) % q.size
                }
                rand
            } else 0
        } else {
            (_queueIndex.value + 1) % q.size
        }
        _queueIndex.value = nextIndex
        val nextTrack = q[nextIndex]
        _currentTrack.value = nextTrack
        loadAndPlay(nextTrack)
    }

    fun previous() {
        var q = _queue.value
        if (q.isEmpty() || q.size <= 1) {
            val libraryTracks = repository?.tracks?.value ?: emptyList()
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

        val prevIndex = if (_queueIndex.value > 0) _queueIndex.value - 1 else q.size - 1
        _queueIndex.value = prevIndex
        val prevTrack = q[prevIndex]
        _currentTrack.value = prevTrack
        loadAndPlay(prevTrack)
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

    private fun applyEffectiveAudioEffectsInternal() {
        val bassSettings = _musicBassSettings.value
        val karaokeActive = _isKaraokeMode.value
        val eqEnabled = currentEqSettings.enabled

        // 1. Hardware BassBoost Engine: Active in Karaoke (mapped to Bass Volume), Music Bass, or EQ
        bassBoost?.let { bb ->
            try {
                val targetEnabled: Boolean
                val targetStrength: Short
                if (karaokeActive) {
                    targetEnabled = true
                    targetStrength = ((karaokeHighAir / 100f) * 1000).toInt().coerceIn(0, 1000).toShort()
                } else if (bassSettings.enabled) {
                    targetEnabled = true
                    targetStrength = ((bassSettings.bassBoost / 100f) * 1000).toInt().coerceIn(0, 1000).toShort()
                } else if (eqEnabled && currentEqSettings.bassBoost > 0) {
                    targetEnabled = true
                    targetStrength = ((currentEqSettings.bassBoost / 100f) * 1000).toInt().coerceIn(0, 1000).toShort()
                } else {
                    targetEnabled = false
                    targetStrength = 0
                }
                if (lastBassEnabled != targetEnabled) {
                    bb.enabled = targetEnabled
                    lastBassEnabled = targetEnabled
                }
                if (targetEnabled && lastBassStrength != targetStrength) {
                    bb.setStrength(targetStrength)
                    lastBassStrength = targetStrength
                }
            } catch (t: Throwable) {
                Log.w(tag, "Failed to apply bass boost: ${t.message}")
            }
        }

        // 2. Hardware 3D Virtualizer: In Bass Virtualizer OR Karaoke mode OR (Equalizer is enabled and spatialReverb > 0)
        virtualizer?.let { vz ->
            try {
                val targetEnabled: Boolean
                val targetStrength: Short
                if (bassSettings.virtualizerEnabled) {
                    targetEnabled = true
                    targetStrength = ((bassSettings.virtualizerStrength / 100f) * 1000).toInt().coerceIn(0, 1000).toShort()
                } else if (karaokeActive) {
                    targetEnabled = true
                    targetStrength = 850.toShort()
                } else if (eqEnabled && currentEqSettings.spatialReverb > 0) {
                    targetEnabled = true
                    targetStrength = ((currentEqSettings.spatialReverb / 100f) * 1000).toInt().coerceIn(0, 1000).toShort()
                } else {
                    targetEnabled = false
                    targetStrength = 0
                }
                if (lastVirtEnabled != targetEnabled) {
                    vz.enabled = targetEnabled
                    lastVirtEnabled = targetEnabled
                }
                if (targetEnabled && lastVirtStrength != targetStrength) {
                    vz.setStrength(targetStrength)
                    lastVirtStrength = targetStrength
                }
            } catch (t: Throwable) {
                Log.w(tag, "Failed to apply virtualizer: ${t.message}")
            }
        }

        // 3. Stereo Channel Sound Balance + Limiter Headroom Scaling
        mediaPlayer?.let { applyVolumeInternal(it, _volume.value) }

        // 4. Soft Limiter (API 28+ DynamicsProcessing) to prevent clipping at +12 dB
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            dynamicsProcessing?.let { dp ->
                try {
                    val hasAnyBoost = eqEnabled || bassSettings.enabled || karaokeActive
                    if (lastDpEnabled != hasAnyBoost) {
                        dp.enabled = hasAnyBoost
                        lastDpEnabled = hasAnyBoost
                    }
                    if (hasAnyBoost) {
                        val maxPositiveDb = if (eqEnabled) {
                            (currentEqSettings.bands.values.maxOrNull()?.coerceAtLeast(0) ?: 0)
                        } else 0
                        val thresholdDb = if (maxPositiveDb >= 9) -2.2f else -1.5f
                        val ratio = if (maxPositiveDb >= 9) 10.0f else 8.0f
                        if (lastDpThreshold != thresholdDb || lastDpRatio != ratio) {
                            dp.setLimiterAllChannelsTo(
                                DynamicsProcessing.Limiter(
                                    true,
                                    true,
                                    0,
                                    2.0f,
                                    60.0f,
                                    ratio,
                                    thresholdDb,
                                    0.0f
                                )
                            )
                            lastDpThreshold = thresholdDb
                            lastDpRatio = ratio
                        }
                    }
                } catch (t: Throwable) {
                    Log.w(tag, "Failed to update DynamicsProcessing soft limiter: ${t.message}")
                }
            }
        }

        // 5. Hardware Equalizer bands with soft-knee headroom compensation
        equalizer?.let { eq ->
            try {
                if (!eqEnabled && !karaokeActive) {
                    if (lastEqEnabled != false) {
                        eq.enabled = false
                        lastEqEnabled = false
                        val numBands = eq.numberOfBands
                        val zeroList = List(numBands.toInt()) { 0.toShort() }
                        if (lastEqBands != zeroList) {
                            for (i in 0 until numBands) {
                                try {
                                    eq.setBandLevel(i.toShort(), 0)
                                } catch (_: Throwable) {}
                            }
                            lastEqBands = zeroList
                        }
                    }
                    return@let
                }

                if (lastEqEnabled != true) {
                    eq.enabled = true
                    lastEqEnabled = true
                }
                val numBands = eq.numberOfBands
                val levelRange = eq.bandLevelRange
                val minLevel = levelRange[0]
                val maxLevel = levelRange[1]
                val targetLevels = ArrayList<Short>(numBands.toInt())

                if (eqEnabled) {
                    val maxPositiveDb = currentEqSettings.bands.values.maxOrNull()?.coerceAtLeast(0) ?: 0
                    val hasHardwareLimiter = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && dynamicsProcessing != null
                    // Soft-knee headroom attenuation prevents digital clipping on +6..+12 dB boosts
                    val headroomRatio = when {
                        maxPositiveDb <= 4 -> 0f
                        hasHardwareLimiter -> ((maxPositiveDb - 4) / 8f) * 0.14f
                        else -> ((maxPositiveDb - 4) / 8f) * 0.28f
                    }
                    val headroomOffsetMb = (headroomRatio * maxLevel).toInt()

                    for (i in 0 until numBands) {
                        val centerFreqHz = eq.getCenterFreq(i.toShort()) / 1000
                        val targetGain = currentEqSettings.bands.minByOrNull { Math.abs(it.key - centerFreqHz) }?.value ?: 0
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
                        val centerFreqHz = eq.getCenterFreq(i.toShort()) / 1000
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
                            eq.setBandLevel(i.toShort(), targetLevels[i])
                        }
                    }
                    lastEqBands = targetLevels
                }
            } catch (t: Throwable) {
                Log.w(tag, "Failed to apply combined audio effects: ${t.message}")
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
    }

    private fun attachAudioEffects(audioSessionId: Int) {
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
        try {
            equalizer = Equalizer(0, audioSessionId).apply {
                enabled = isEqActive
            }
        } catch (e: Throwable) {
            Log.w(tag, "Equalizer effect not supported: ${e.message}")
        }

        val isBassActive = _musicBassSettings.value.enabled || (currentEqSettings.enabled && currentEqSettings.bassBoost > 0)
        try {
            bassBoost = BassBoost(0, audioSessionId).apply {
                enabled = isBassActive
            }
        } catch (e: Throwable) {
            Log.w(tag, "BassBoost effect not supported: ${e.message}")
        }

        val isVirtActive = _isKaraokeMode.value || (currentEqSettings.enabled && currentEqSettings.spatialReverb > 0)
        try {
            virtualizer = Virtualizer(0, audioSessionId).apply {
                enabled = isVirtActive
            }
        } catch (e: Throwable) {
            Log.w(tag, "Virtualizer effect not supported: ${e.message}")
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                val dpConfig = DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                    2,
                    false, 0,
                    false, 0,
                    false, 0,
                    true
                ).build()
                dynamicsProcessing = DynamicsProcessing(0, audioSessionId, dpConfig).apply {
                    setLimiterAllChannelsTo(
                        DynamicsProcessing.Limiter(
                            true,
                            true,
                            0,
                            2.0f,
                            60.0f,
                            8.0f,
                            -1.5f,
                            0.0f
                        )
                    )
                    enabled = isEqActive || isBassActive
                }
            } catch (e: Throwable) {
                Log.w(tag, "DynamicsProcessing limiter not supported: ${e.message}")
                dynamicsProcessing = null
            }
        }

        applyEffectiveAudioEffectsInternal()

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

    private fun applyVolumeInternal(player: MediaPlayer, vol: Float) {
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
            if (bassSettings.soundBalanceEnabled) {
                val left = (effectiveVol * (bassSettings.soundBalanceLeft / 100f)).coerceIn(0f, 1f)
                val right = (effectiveVol * (bassSettings.soundBalanceRight / 100f)).coerceIn(0f, 1f)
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

    private fun startProgressTracker() {
        progressJob?.cancel()
        progressJob = playerScope.launch {
            while (isActive) {
                try {
                    val mp = mediaPlayer
                    if (mp != null && _isPlaying.value) {
                        val isPlaying = try { mp.isPlaying } catch (_: Throwable) { false }
                        if (isPlaying) {
                            val pos = try { mp.currentPosition.toLong() } catch (_: Throwable) { 0L }
                            _currentPositionMs.value = pos
                            val dur = try { mp.duration.toLong() } catch (_: Throwable) { 0L }
                            if ((_durationMs.value <= 0L || _durationMs.value < pos) && dur > 0) {
                                _durationMs.value = dur
                            }
                            val now = System.currentTimeMillis()
                            if (now - lastSaveTime > 2000L) {
                                lastSaveTime = now
                                _currentTrack.value?.let { track ->
                                    repository?.saveLastPlaybackState(
                                        track.id,
                                        pos,
                                        _queue.value.map { it.id },
                                        _queueIndex.value
                                    )
                                }
                                if (com.sonance.musicplayer.widget.SonanceMusicWidgetProvider.hasAnyPinnedWidgets(context)) {
                                    com.sonance.musicplayer.widget.SonanceMusicWidgetProvider.updateFromPlaybackManager(context, this@PlaybackManager)
                                }
                            }
                        }
                    }
                } catch (t: Throwable) {
                    Log.w(tag, "Progress tracker safe catch: ${t.message}")
                }
                delay(250L)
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
        pausedDueToTransientLoss = false
        playJob?.cancel()
        progressJob?.cancel()
        sleepTimerJob?.cancel()
        notificationManager.cancelNotification()
        try {
            shakeListener?.let { sensorManager?.unregisterListener(it) }
            shakeListener = null
            headsetReceiver?.let { context.unregisterReceiver(it) }
            headsetReceiver = null
        } catch (_: Throwable) {}
        playerScope.launch {
            abandonAudioFocus()
            releasePlayerSync()
        }
    }

    companion object {
        @Volatile
        private var instance: PlaybackManager? = null

        fun peekInstance(): PlaybackManager? = instance

        fun getInstance(
            context: Context,
            repository: com.sonance.musicplayer.data.MusicRepository? = null
        ): PlaybackManager {
            val inst = instance ?: synchronized(this) {
                instance ?: PlaybackManager(context.applicationContext) { _ ->
                }.also { instance = it }
            }
            if (repository != null && inst.repository !== repository) {
                inst.repository = repository
            }
            return inst
        }
    }
}
