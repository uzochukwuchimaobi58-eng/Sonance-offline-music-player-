package com.sonance.musicplayer.ui.components

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.sonance.musicplayer.MusicApplication
import com.sonance.musicplayer.model.ThemeConfig
import com.sonance.musicplayer.player.PlaybackManager

const val PRODUCTION_INTERSTITIAL_UNIT_ID = "ca-app-pub-6322953088287505/2734992395"
const val TEST_INTERSTITIAL_UNIT_ID = "ca-app-pub-3940256099942544/1033173712"

/**
 * Interstitial policy:
 * - Never shows on app open or daily wall-clock timers.
 * - Becomes eligible ONLY after at least one Rewarded ad has shown AND the user has accumulated
 *   40–60 minutes (default 45 minutes) of active in-app foreground usage.
 * - Mutes AdMob and protects PlaybackManager audio focus so music continues uninterrupted.
 */
object InterstitialAdController {
    private const val TAG = "InterstitialAd"
    private const val PREFS_NAME = "sonance_interstitial_prefs"
    private const val KEY_REWARDED_SHOWN = "rewarded_ad_shown"
    private const val KEY_ACCUMULATED_ACTIVE_MS = "accumulated_active_ms"

    const val MIN_ACTIVE_INTERVAL_MS = 40L * 60L * 1000L
    const val MAX_ACTIVE_INTERVAL_MS = 60L * 60L * 1000L
    const val DEFAULT_ACTIVE_INTERVAL_MS = 45L * 60L * 1000L
    const val PRELOAD_LEAD_TIME_MS = 2L * 60L * 1000L
    const val FAILURE_COOLDOWN_MS = 65_000L
    private const val MAX_SINGLE_TICK_MS = 120_000L

    private val lock = Any()

    @Volatile
    var interstitialAd: InterstitialAd? = null
        private set

    @Volatile
    private var isLoading: Boolean = false

    @Volatile
    private var lastLoadFailedAtMs: Long = 0L

    private fun runOnMain(block: () -> Unit) {
        try {
            val mainLooper = Looper.getMainLooper()
            if (mainLooper == null || Looper.myLooper() == mainLooper) {
                block()
            } else {
                Handler(mainLooper).post {
                    try {
                        block()
                    } catch (t: Throwable) {
                        Log.w(TAG, "Safe catch on interstitial main dispatch: ${t.message}")
                    }
                }
            }
        } catch (_: Throwable) {
            try {
                block()
            } catch (_: Throwable) {}
        }
    }

    private fun enforceMuted() {
        try {
            MobileAds.setAppMuted(true)
            MobileAds.setAppVolume(0f)
        } catch (_: Throwable) {}
    }

    fun markRewardedAdShown(context: Context) {
        try {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val alreadyMarked = prefs.getBoolean(KEY_REWARDED_SHOWN, false)
            prefs.edit().apply {
                putBoolean(KEY_REWARDED_SHOWN, true)
                if (!alreadyMarked) {
                    // Start a fresh 45-min active usage interval after the first rewarded ad
                    putLong(KEY_ACCUMULATED_ACTIVE_MS, 0L)
                }
                apply()
            }
        } catch (_: Throwable) {}
    }

    fun hasShownRewardedAd(context: Context): Boolean {
        return try {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_REWARDED_SHOWN, false)
        } catch (_: Throwable) {
            false
        }
    }

    fun getAccumulatedActiveInAppMs(context: Context): Long {
        return try {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getLong(KEY_ACCUMULATED_ACTIVE_MS, 0L)
                .coerceAtLeast(0L)
        } catch (_: Throwable) {
            0L
        }
    }

    /**
     * Accumulates ONLY active foreground time while the user is using the app (never wall-clock daily time)
     * and only after at least one rewarded ad has already been shown.
     */
    fun accumulateActiveTime(context: Context, deltaMs: Long) {
        if (deltaMs <= 0L) return
        val clampedDelta = deltaMs.coerceAtMost(MAX_SINGLE_TICK_MS)
        try {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (!prefs.getBoolean(KEY_REWARDED_SHOWN, false)) return
            val current = prefs.getLong(KEY_ACCUMULATED_ACTIVE_MS, 0L).coerceAtLeast(0L)
            val next = (current + clampedDelta).coerceAtMost(MAX_ACTIVE_INTERVAL_MS * 2L)
            prefs.edit().putLong(KEY_ACCUMULATED_ACTIVE_MS, next).apply()
        } catch (_: Throwable) {}
    }

    fun resetActiveTimerAfterShow(context: Context) {
        try {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putLong(KEY_ACCUMULATED_ACTIVE_MS, 0L)
                .apply()
        } catch (_: Throwable) {}
    }

    fun shouldPreloadInterstitial(
        isPro: Boolean,
        admobEnabled: Boolean,
        isOnline: Boolean,
        hasShownRewardedAd: Boolean,
        accumulatedActiveInAppMs: Long,
        intervalMs: Long = DEFAULT_ACTIVE_INTERVAL_MS
    ): Boolean {
        if (isPro || !admobEnabled || !isOnline || !hasShownRewardedAd) return false
        val safeInterval = intervalMs.coerceIn(MIN_ACTIVE_INTERVAL_MS, MAX_ACTIVE_INTERVAL_MS)
        return accumulatedActiveInAppMs >= (safeInterval - PRELOAD_LEAD_TIME_MS)
    }

    fun shouldTriggerInterstitial(
        isPro: Boolean,
        admobEnabled: Boolean,
        isOnline: Boolean,
        hasShownRewardedAd: Boolean,
        accumulatedActiveInAppMs: Long,
        intervalMs: Long = DEFAULT_ACTIVE_INTERVAL_MS
    ): Boolean {
        if (isPro || !admobEnabled || !isOnline || !hasShownRewardedAd) return false
        val safeInterval = intervalMs.coerceIn(MIN_ACTIVE_INTERVAL_MS, MAX_ACTIVE_INTERVAL_MS)
        return accumulatedActiveInAppMs >= safeInterval
    }

    /** Fallback 2-arg signature returns false until active foreground usage & rewarded checks pass. */
    fun shouldTriggerInterstitial(isPro: Boolean, admobEnabled: Boolean): Boolean = false

    fun loadInterstitialIfEligible(
        context: Context,
        isPro: Boolean,
        admobEnabled: Boolean,
        isOnline: Boolean,
        adUnitId: String = PRODUCTION_INTERSTITIAL_UNIT_ID,
        intervalMs: Long = DEFAULT_ACTIVE_INTERVAL_MS
    ) {
        if (
            !shouldPreloadInterstitial(
                isPro = isPro,
                admobEnabled = admobEnabled,
                isOnline = isOnline,
                hasShownRewardedAd = hasShownRewardedAd(context),
                accumulatedActiveInAppMs = getAccumulatedActiveInAppMs(context),
                intervalMs = intervalMs
            )
        ) {
            return
        }
        loadInterstitial(context, adUnitId)
    }

    fun loadInterstitial(context: Context, adUnitId: String = PRODUCTION_INTERSTITIAL_UNIT_ID) {
        val adsReady = try {
            MusicApplication.isAdsInitialized.value
        } catch (_: Throwable) {
            true
        }
        if (!adsReady) return

        val now = System.currentTimeMillis()
        val canStart = synchronized(lock) {
            if (interstitialAd != null || isLoading) {
                false
            } else if (lastLoadFailedAtMs > 0L && (now - lastLoadFailedAtMs) < FAILURE_COOLDOWN_MS) {
                false
            } else {
                isLoading = true
                true
            }
        }
        if (!canStart) return

        val appContext = context.applicationContext
        val targetUnitId = adUnitId.ifBlank { PRODUCTION_INTERSTITIAL_UNIT_ID }

        runOnMain {
            enforceMuted()
            try {
                InterstitialAd.load(
                    appContext,
                    targetUnitId,
                    AdRequest.Builder().build(),
                    object : InterstitialAdLoadCallback() {
                        override fun onAdLoaded(ad: InterstitialAd) {
                            synchronized(lock) {
                                interstitialAd = ad
                                isLoading = false
                                lastLoadFailedAtMs = 0L
                            }
                            enforceMuted()
                            Log.d(TAG, "InterstitialAd preloaded ($targetUnitId)")
                        }

                        override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                            synchronized(lock) {
                                interstitialAd = null
                                isLoading = false
                                lastLoadFailedAtMs = System.currentTimeMillis()
                            }
                            Log.w(TAG, "InterstitialAd failed to load: ${loadAdError.message}")
                        }
                    }
                )
            } catch (t: Throwable) {
                synchronized(lock) {
                    isLoading = false
                    lastLoadFailedAtMs = System.currentTimeMillis()
                }
                Log.w(TAG, "Safe catch loading InterstitialAd: ${t.message}")
            }
        }
    }

    fun maybeShowOnNaturalTransition(
        activity: Activity,
        isPro: Boolean,
        admobEnabled: Boolean,
        isOnline: Boolean,
        adUnitId: String = PRODUCTION_INTERSTITIAL_UNIT_ID,
        intervalMs: Long = DEFAULT_ACTIVE_INTERVAL_MS,
        onComplete: () -> Unit
    ) {
        if (
            !shouldTriggerInterstitial(
                isPro = isPro,
                admobEnabled = admobEnabled,
                isOnline = isOnline,
                hasShownRewardedAd = hasShownRewardedAd(activity),
                accumulatedActiveInAppMs = getAccumulatedActiveInAppMs(activity),
                intervalMs = intervalMs
            )
        ) {
            loadInterstitialIfEligible(activity, isPro, admobEnabled, isOnline, adUnitId, intervalMs)
            onComplete()
            return
        }

        val ad = synchronized(lock) { interstitialAd.also { interstitialAd = null } }
        if (ad == null || activity.isFinishing || activity.isDestroyed) {
            loadInterstitialIfEligible(activity, isPro, admobEnabled, isOnline, adUnitId, intervalMs)
            onComplete()
            return
        }

        runOnMain {
            enforceMuted()
            PlaybackManager.peekInstance()?.setRewardedAdShowing(true)
            ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdShowedFullScreenContent() {
                    enforceMuted()
                    resetActiveTimerAfterShow(activity)
                    PlaybackManager.peekInstance()?.setRewardedAdShowing(true)
                    Log.d(TAG, "InterstitialAd showed after 45m active app usage.")
                }

                override fun onAdDismissedFullScreenContent() {
                    PlaybackManager.peekInstance()?.setRewardedAdShowing(false)
                    onComplete()
                }

                override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                    PlaybackManager.peekInstance()?.setRewardedAdShowing(false)
                    Log.w(TAG, "InterstitialAd failed to show: ${adError.message}")
                    onComplete()
                }
            }

            try {
                ad.show(activity)
            } catch (t: Throwable) {
                PlaybackManager.peekInstance()?.setRewardedAdShowing(false)
                Log.w(TAG, "Safe catch showing InterstitialAd: ${t.message}")
                onComplete()
            }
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
    LaunchedEffect(isOpen) {
        onDismiss()
    }
}
