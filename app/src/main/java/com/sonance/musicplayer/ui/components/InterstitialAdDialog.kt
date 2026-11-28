package com.sonance.musicplayer.ui.components

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.sonance.musicplayer.model.ThemeConfig
import kotlinx.coroutines.delay

const val PRODUCTION_INTERSTITIAL_UNIT_ID = "ca-app-pub-6322953088287505/2734992395"
const val TEST_INTERSTITIAL_UNIT_ID = "ca-app-pub-3940256099942544/1033173712"

object InterstitialAdController {
    private const val TAG = "InterstitialAd"
    private const val RETENTION_PREFS = "sonance_retention_prefs"
    private const val KEY_SESSION_COUNT = "session_count"
    private const val KEY_SONGS_PLAYED = "songs_played_count"

    private var lastAdShownTimestamp: Long = 0L
    private var sessionLaunchTimestamp: Long = System.currentTimeMillis()
    private var hasMarkedSessionThisProcess: Boolean = false
    private var cachedSessionCount: Int = 1
    private var cachedSongsPlayedCount: Int = 0

    // Respect user experience: 60s warmup after opening app + 150s (2.5m) cooldown between interstitials
    private const val WARMUP_INTERVAL_MS = 60_000L
    private const val COOLDOWN_INTERVAL_MS = 150_000L

    var interstitialAd: InterstitialAd? = null
        private set
    private var isLoading = false

    fun markSessionStarted(context: Context) {
        if (hasMarkedSessionThisProcess) return
        hasMarkedSessionThisProcess = true
        sessionLaunchTimestamp = System.currentTimeMillis()
        try {
            val prefs = context.applicationContext.getSharedPreferences(RETENTION_PREFS, Context.MODE_PRIVATE)
            val newSessions = prefs.getInt(KEY_SESSION_COUNT, 0) + 1
            cachedSessionCount = newSessions
            cachedSongsPlayedCount = prefs.getInt(KEY_SONGS_PLAYED, 0)
            prefs.edit().putInt(KEY_SESSION_COUNT, newSessions).apply()
        } catch (_: Throwable) {}
    }

    fun recordSongPlayed(context: Context) {
        try {
            val prefs = context.applicationContext.getSharedPreferences(RETENTION_PREFS, Context.MODE_PRIVATE)
            val updated = prefs.getInt(KEY_SONGS_PLAYED, 0) + 1
            cachedSongsPlayedCount = updated
            prefs.edit().putInt(KEY_SONGS_PLAYED, updated).apply()
        } catch (_: Throwable) {}
    }

    fun loadInterstitial(context: Context, adUnitId: String = PRODUCTION_INTERSTITIAL_UNIT_ID) {
        if (interstitialAd != null || isLoading) return
        isLoading = true
        val targetUnitId = adUnitId.ifBlank { PRODUCTION_INTERSTITIAL_UNIT_ID }
        val adRequest = AdRequest.Builder().build()
        try {
            InterstitialAd.load(
                context.applicationContext,
                targetUnitId,
                adRequest,
                object : InterstitialAdLoadCallback() {
                    override fun onAdLoaded(ad: InterstitialAd) {
                        interstitialAd = ad
                        isLoading = false
                        Log.d(TAG, "Production AdMob Interstitial ad loaded successfully.")
                    }

                    override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                        interstitialAd = null
                        isLoading = false
                        Log.w(TAG, "Production AdMob Interstitial failed to load: ${loadAdError.message} (code ${loadAdError.code})")
                    }
                }
            )
        } catch (t: Throwable) {
            isLoading = false
            Log.e(TAG, "Error initiating InterstitialAd load", t)
        }
    }

    fun shouldTriggerInterstitial(isPro: Boolean, admobEnabled: Boolean): Boolean {
        if (isPro || !admobEnabled) return false
        if (interstitialAd == null) return false
        val now = System.currentTimeMillis()
        // Never interrupt during first 60s of opening app
        if (now - sessionLaunchTimestamp < WARMUP_INTERVAL_MS) return false
        // Give brand-new users an interruption-free first session until they have played >= 2 songs
        if (cachedSessionCount <= 1 && cachedSongsPlayedCount < 2) return false
        if (lastAdShownTimestamp > 0L && now - lastAdShownTimestamp < COOLDOWN_INTERVAL_MS) {
            return false
        }
        return true
    }

    fun recordAdImpression() {
        lastAdShownTimestamp = System.currentTimeMillis()
    }

    fun showInterstitial(
        activity: Activity,
        adUnitId: String = PRODUCTION_INTERSTITIAL_UNIT_ID,
        onAdDismissed: () -> Unit
    ): Boolean {
        if (activity.isFinishing || activity.isDestroyed) {
            return false
        }
        val ad = interstitialAd
        if (ad != null) {
            ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdDismissedFullScreenContent() {
                    interstitialAd = null
                    recordAdImpression()
                    loadInterstitial(activity, adUnitId)
                    onAdDismissed()
                }

                override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                    interstitialAd = null
                    Log.w(TAG, "Interstitial ad failed to show: ${adError.message}")
                    loadInterstitial(activity, adUnitId)
                    onAdDismissed()
                }

                override fun onAdShowedFullScreenContent() {
                    recordAdImpression()
                    Log.d(TAG, "AdMob Interstitial showed full screen content.")
                }
            }
            return try {
                ad.show(activity)
                true
            } catch (t: Throwable) {
                interstitialAd = null
                Log.w(TAG, "Safe catch during InterstitialAd.show: ${t.message}")
                false
            }
        } else {
            loadInterstitial(activity, adUnitId)
            return false
        }
    }
}

@Composable
fun InterstitialAdDialog(
    isOpen: Boolean,
    onDismiss: () -> Unit,
    onOpenPro: () -> Unit,
    theme: ThemeConfig,
    adUnitId: String = PRODUCTION_INTERSTITIAL_UNIT_ID
) {
    if (!isOpen) return

    val context = LocalContext.current
    val activity = context as? Activity

    LaunchedEffect(isOpen) {
        if (activity != null) {
            val shown = InterstitialAdController.showInterstitial(activity, adUnitId) {
                onDismiss()
            }
            if (!shown) {
                // If the real Google AdMob ad is not ready, do not show any blocking test banner or dialog
                InterstitialAdController.loadInterstitial(context, adUnitId)
                onDismiss()
            }
        } else {
            onDismiss()
        }
    }
}

