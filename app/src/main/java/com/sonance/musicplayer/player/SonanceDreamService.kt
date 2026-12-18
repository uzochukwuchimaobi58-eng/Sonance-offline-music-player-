package com.sonance.musicplayer.player

import android.graphics.Color
import android.graphics.Typeface
import android.service.dreams.DreamService
import android.text.TextUtils
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.sonance.musicplayer.data.LyricsRepository
import com.sonance.musicplayer.data.LyricsState
import com.sonance.musicplayer.lyrics.LyricsQueryCleaner
import com.sonance.musicplayer.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Android System Screen Saver (Daydream) that displays current music artwork metadata,
 * digital clock, and saved synced/plain lyrics automatically read from internal storage.
 */
class SonanceDreamService : DreamService() {

    private var serviceScope: CoroutineScope? = null
    private var lyricsObserveJob: Job? = null

    private lateinit var clockView: TextView
    private lateinit var dateView: TextView
    private lateinit var titleView: TextView
    private lateinit var artistView: TextView
    private lateinit var lyricsView: TextView
    private lateinit var lyricsScrollView: ScrollView

    private var currentTrackId: String? = null
    private var currentSavedLyrics: LyricsState.Found? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        isScreenBright = false

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(Color.parseColor("#06080D"))
            setPadding(48, 84, 48, 64)
        }

        clockView = TextView(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 48f)
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            gravity = Gravity.CENTER
        }
        root.addView(clockView)

        dateView = TextView(this).apply {
            setTextColor(Color.parseColor("#B8C4D4"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = Gravity.CENTER
            setPadding(0, 4, 0, 28)
        }
        root.addView(dateView)

        titleView = TextView(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            text = "Music Screen Saver"
        }
        root.addView(titleView)

        artistView = TextView(this).apply {
            setTextColor(Color.parseColor("#22C55E"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, 6, 0, 24)
            text = "Sonance"
        }
        root.addView(artistView)

        lyricsScrollView = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
        }
        lyricsView = TextView(this).apply {
            setTextColor(Color.parseColor("#E2E8F0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            gravity = Gravity.CENTER_HORIZONTAL
            setLineSpacing(12f, 1.15f)
            text = "Lyrics not found"
        }
        lyricsScrollView.addView(lyricsView)

        val scrollParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            0,
            1f
        )
        root.addView(lyricsScrollView, scrollParams)
        setContentView(root)
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        serviceScope?.cancel()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        serviceScope = scope

        val lyricsRepo = LyricsRepository.getInstance(applicationContext)

        scope.launch {
            while (isActive) {
                updateClock()
                val pm = PlaybackManager.peekInstance()
                val track = pm?.currentTrack?.value
                val posMs = pm?.currentPositionMs?.value ?: 0L
                renderTrackAndLyrics(track, posMs, lyricsRepo, scope)
                delay(750L)
            }
        }
    }

    private fun updateClock() {
        val now = Date()
        val pattern = if (DateFormat.is24HourFormat(this)) "HH:mm" else "h:mm a"
        clockView.text = SimpleDateFormat(pattern, Locale.getDefault()).format(now)
        dateView.text = SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(now)
    }

    private fun renderTrackAndLyrics(
        track: Track?,
        posMs: Long,
        lyricsRepo: LyricsRepository,
        scope: CoroutineScope
    ) {
        if (track == null) {
            currentTrackId = null
            currentSavedLyrics = null
            titleView.text = "No Music Playing"
            artistView.text = "Sonance Music Player"
            lyricsView.text = "Play a song to view saved lyrics"
            return
        }

        titleView.text = track.title
        artistView.text = if (track.artist.isBlank() || track.artist == "<unknown>") "Unknown Artist" else track.artist

        if (track.id != currentTrackId) {
            currentTrackId = track.id
            currentSavedLyrics = (lyricsRepo.peekCachedLyrics(track.id) as? LyricsState.Found)
                ?: if (track.lyrics.isNotBlank()) {
                    val synced = LyricsQueryCleaner.parseLrc(track.lyrics)
                    if (synced.isNotEmpty()) LyricsState.Found(synced, true, "Saved LRC")
                    else LyricsQueryCleaner.parsePlainLines(track.lyrics).takeIf { it.isNotEmpty() }
                        ?.let { LyricsState.Found(it, false, "Saved") }
                } else null

            lyricsObserveJob?.cancel()
            lyricsObserveJob = scope.launch {
                val saved = lyricsRepo.loadSavedFromInternalStorage(track)
                if (saved != null && track.id == currentTrackId) {
                    currentSavedLyrics = saved
                }
                lyricsRepo.observeLyricsForTrack(track.id).collectLatest { st ->
                    if (st is LyricsState.Found && st.lines.isNotEmpty() && track.id == currentTrackId) {
                        currentSavedLyrics = st
                    }
                }
            }
        }

        val found = currentSavedLyrics
        if (found == null || found.lines.isEmpty()) {
            lyricsView.text = "Lyrics not found"
            return
        }

        if (found.synced) {
            var activeIdx = 0
            for (i in found.lines.indices) {
                if (posMs >= found.lines[i].timeMs) activeIdx = i else break
            }
            val start = (activeIdx - 2).coerceAtLeast(0)
            val end = (activeIdx + 5).coerceAtMost(found.lines.lastIndex)
            val visibleLines = found.lines.subList(start, end + 1).mapIndexed { offset, line ->
                val text = line.text.ifBlank { "♪" }
                if (start + offset == activeIdx) "▶  $text" else text
            }
            lyricsView.text = visibleLines.joinToString("\n\n")
        } else {
            lyricsView.text = found.lines.joinToString("\n") { it.text }
        }
    }

    override fun onDreamingStopped() {
        lyricsObserveJob?.cancel()
        lyricsObserveJob = null
        serviceScope?.cancel()
        serviceScope = null
        super.onDreamingStopped()
    }
}
