package com.sonance.musicplayer.ui.components

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.sonance.musicplayer.MusicApplication
import com.sonance.musicplayer.player.PlaybackManager

const val PRODUCTION_REWARDED_UNIT_ID = "ca-app-pub-6322953088287505/6817514112"

/**
 * Pure JVM-testable load gate enforcing single-flight RewardedAd preloading, a 65-second
 * failure cooldown so failed requests never hammer AdMob, and a strict 1-ad session cap.
 */
internal class RewardedAdLoadGate(
    private val failureCooldownMs: Long = RewardedAdController.FAILURE_COOLDOWN_MS,
    private val maxAdsPerSession: Int = RewardedAdController.MAX_REWARDED_ADS
) {
    @Volatile
    private var isLoading: Boolean = false

    @Volatile
    private var lastLoadFailedAtMs: Long = 0L

    @Volatile
    private var adsShownCount: Int = 0

    @Synchronized
    fun hasReachedLimit(): Boolean = adsShownCount >= maxAdsPerSession

    @Synchronized
    fun adsShownCount(): Int = adsShownCount

    @Synchronized
    fun canStartLoad(hasReadyAd: Boolean, nowMs: Long): Boolean {
        if (hasReachedLimit() || hasReadyAd || isLoading) return false
        if (lastLoadFailedAtMs > 0L && (nowMs - lastLoadFailedAtMs) < failureCooldownMs) {
            return false
        }
        return true
    }

    @Synchronized
    fun tryStartLoad(hasReadyAd: Boolean, nowMs: Long): Boolean {
        if (!canStartLoad(hasReadyAd, nowMs)) return false
        isLoading = true
        return true
    }

    @Synchronized
    fun onLoadSuccess() {
        isLoading = false
        lastLoadFailedAtMs = 0L
    }

    @Synchronized
    fun onLoadFailed(nowMs: Long) {
        isLoading = false
        lastLoadFailedAtMs = nowMs.coerceAtLeast(1L)
    }

    @Synchronized
    fun onAdShown() {
        adsShownCount += 1
    }

    @Synchronized
    fun resetForTest() {
        isLoading = false
        lastLoadFailedAtMs = 0L
        adsShownCount = 0
    }

    fun isLoadingNow(): Boolean = isLoading
}

object RewardedAdController {
    private const val TAG = "RewardedAd"
    private const val PREFS_NAME = "sonance_ad_prefs"
    private const val KEY_REWARDED_SHOWN_ONCE = "rewarded_ad_shown_once_per_user"
    private const val KEY_HAS_PLAYED_MUSIC_ONCE = "has_played_music_once"

    const val MAX_REWARDED_ADS = 1
    const val FAILURE_COOLDOWN_MS = 65_000L
    const val MESSAGE_AD_STILL_LOADING = "Ad is still loading, try again shortly"
    const val MESSAGE_AD_LIMIT_REACHED = "Rewarded ad limit (1 ad) reached for this session"

    private val lock = Any()

    @Volatile
    private var rewardedAd: RewardedAd? = null
    private val loadGate = RewardedAdLoadGate(FAILURE_COOLDOWN_MS, MAX_REWARDED_ADS)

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
                        Log.w(TAG, "Safe catch on main rewarded ad dispatch: ${t.message}")
                    }
                }
            }
        } catch (_: Throwable) {
            block()
        }
    }

    private fun safeInvoke(callback: () -> Unit) {
        runOnMain {
            try {
                callback()
            } catch (t: Throwable) {
                Log.w(TAG, "Safe catch invoking rewarded ad UI callback: ${t.message}")
            }
        }
    }

    fun hasReachedSessionAdLimit(): Boolean = loadGate.hasReachedLimit()

    fun unavailableMessage(): String =
        if (loadGate.hasReachedLimit()) MESSAGE_AD_LIMIT_REACHED else MESSAGE_AD_STILL_LOADING

    private fun enforceAdMobMuted() {
        try {
            MobileAds.setAppMuted(true)
            MobileAds.setAppVolume(0f)
        } catch (_: Throwable) {}
    }

    fun hasShownOncePerUser(context: Context): Boolean {
        return try {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_REWARDED_SHOWN_ONCE, false)
        } catch (_: Throwable) {
            false
        }
    }

    fun markShownOncePerUser(context: Context) {
        try {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_REWARDED_SHOWN_ONCE, true)
                .apply()
        } catch (_: Throwable) {}
    }

    fun hasPlayedMusicOnce(context: Context): Boolean {
        return try {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_HAS_PLAYED_MUSIC_ONCE, false)
        } catch (_: Throwable) {
            false
        }
    }

    fun markMusicPlayed(context: Context) {
        try {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (!prefs.getBoolean(KEY_HAS_PLAYED_MUSIC_ONCE, false)) {
                prefs.edit().putBoolean(KEY_HAS_PLAYED_MUSIC_ONCE, true).apply()
            }
        } catch (_: Throwable) {}
    }

    fun shouldPreloadOnMusicPlayback(
        isPlaying: Boolean,
        hasTrack: Boolean,
        isOnline: Boolean,
        isPro: Boolean,
        admobEnabled: Boolean
    ): Boolean {
        return isPlaying &&
            hasTrack &&
            isOnline &&
            !isPro &&
            admobEnabled &&
            !loadGate.hasReachedLimit() &&
            !isAdReady()
    }

    fun shouldShowOncePerUserForMusicSection(
        context: Context,
        isPro: Boolean,
        admobEnabled: Boolean,
        isMusicLibraryOrHome: Boolean
    ): Boolean {
        if (isPro || !admobEnabled) return false
        if (isMusicLibraryOrHome) return false
        if (loadGate.hasReachedLimit()) return false
        if (!hasPlayedMusicOnce(context)) return false
        if (hasShownOncePerUser(context)) return false
        return isAdReady()
    }

    /**
     * Preloads at most one RewardedAd ahead of time once MobileAds is initialized and the 1-ad
     * session cap has not been reached, never force-retries on failure, and enforces a 65s+ cooldown.
     */
    fun loadRewardedAd(context: Context, adUnitId: String = PRODUCTION_REWARDED_UNIT_ID) {
        val adsReady = try {
            MusicApplication.isAdsInitialized.value
        } catch (_: Throwable) {
            true
        }
        if (!adsReady) {
            Log.d(TAG, "Deferring RewardedAd preload until MobileAds initialization finishes.")
            return
        }

        val started = synchronized(lock) {
            loadGate.tryStartLoad(hasReadyAd = rewardedAd != null, nowMs = System.currentTimeMillis())
        }
        if (!started) return

        val appContext = context.applicationContext
        val targetUnitId = adUnitId.ifBlank { PRODUCTION_REWARDED_UNIT_ID }

        runOnMain {
            if (loadGate.hasReachedLimit()) {
                synchronized(lock) {
                    rewardedAd = null
                    loadGate.onLoadSuccess()
                }
                return@runOnMain
            }

            enforceAdMobMuted()
            val adRequest = AdRequest.Builder().build()
            try {
                RewardedAd.load(
                    appContext,
                    targetUnitId,
                    adRequest,
                    object : RewardedAdLoadCallback() {
                        override fun onAdLoaded(ad: RewardedAd) {
                            synchronized(lock) {
                                rewardedAd = if (loadGate.hasReachedLimit()) null else ad
                                loadGate.onLoadSuccess()
                            }
                            enforceAdMobMuted()
                            Log.d(TAG, "AdMob Rewarded ad preloaded successfully ($targetUnitId)")
                        }

                        override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                            synchronized(lock) {
                                rewardedAd = null
                                loadGate.onLoadFailed(System.currentTimeMillis())
                            }
                            // Never force-retry here; next load waits >= 65s cooldown
                            Log.w(
                                TAG,
                                "AdMob Rewarded ad failed to load (cooldown ${FAILURE_COOLDOWN_MS / 1000}s): ${loadAdError.message} (code ${loadAdError.code})"
                            )
                        }
                    }
                )
            } catch (t: Throwable) {
                synchronized(lock) {
                    loadGate.onLoadFailed(System.currentTimeMillis())
                }
                Log.e(TAG, "Error initiating RewardedAd load", t)
            }
        }
    }

    fun isAdReady(): Boolean = !loadGate.hasReachedLimit() && rewardedAd != null

    /**
     * Shows the muted, non-pausing rewarded ad at most once per user lifetime when entering a
     * non-library music section after the user has played music (and within the 1-ad session cap).
     */
    fun showOncePerUserMutedRewardedAd(
        activity: Activity,
        adUnitId: String = PRODUCTION_REWARDED_UNIT_ID,
        onComplete: () -> Unit
    ) {
        runOnMain {
            if (activity.isFinishing || activity.isDestroyed || hasShownOncePerUser(activity) || loadGate.hasReachedLimit()) {
                synchronized(lock) {
                    if (loadGate.hasReachedLimit()) rewardedAd = null
                }
                safeInvoke(onComplete)
                return@runOnMain
            }
            val ad = synchronized(lock) { rewardedAd }
            if (ad == null) {
                loadRewardedAd(activity.applicationContext, adUnitId)
                safeInvoke(onComplete)
                return@runOnMain
            }

            enforceAdMobMuted()
            PlaybackManager.peekInstance()?.setRewardedAdShowing(true)

            ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdShowedFullScreenContent() {
                    enforceAdMobMuted()
                    markShownOncePerUser(activity.applicationContext)
                    synchronized(lock) {
                        loadGate.onAdShown()
                    }
                    PlaybackManager.peekInstance()?.setRewardedAdShowing(true)
                    Log.d(TAG, "Once-per-user muted RewardedAd showed full screen.")
                }

                override fun onAdDismissedFullScreenContent() {
                    synchronized(lock) { rewardedAd = null }
                    PlaybackManager.peekInstance()?.setRewardedAdShowing(false)
                    if (!loadGate.hasReachedLimit()) {
                        loadRewardedAd(activity.applicationContext, adUnitId)
                    }
                    safeInvoke(onComplete)
                }

                override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                    synchronized(lock) { rewardedAd = null }
                    PlaybackManager.peekInstance()?.setRewardedAdShowing(false)
                    if (!loadGate.hasReachedLimit()) {
                        loadRewardedAd(activity.applicationContext, adUnitId)
                    }
                    Log.w(TAG, "RewardedAd failed to show: ${adError.message}")
                    safeInvoke(onComplete)
                }
            }

            try {
                ad.show(activity) { rewardItem ->
                    Log.d(TAG, "User earned once-per-user reward: ${rewardItem.amount} ${rewardItem.type}")
                }
            } catch (t: Throwable) {
                synchronized(lock) { rewardedAd = null }
                PlaybackManager.peekInstance()?.setRewardedAdShowing(false)
                Log.w(TAG, "Safe catch during RewardedAd.show: ${t.message}")
                safeInvoke(onComplete)
            }
        }
    }

    /**
     * Shows a preloaded opt-in RewardedAd (strictly capped at 1 ad per session). If none is
     * ready yet, triggers at most one cooldown-safe preload and calls [onAdUnavailable] immediately.
     */
    fun showRewardedAd(
        activity: Activity,
        adUnitId: String = PRODUCTION_REWARDED_UNIT_ID,
        onUserEarnedReward: () -> Unit,
        onAdUnavailable: () -> Unit
    ) {
        runOnMain {
            if (activity.isFinishing || activity.isDestroyed) {
                safeInvoke(onAdUnavailable)
                return@runOnMain
            }
            if (loadGate.hasReachedLimit()) {
                synchronized(lock) { rewardedAd = null }
                safeInvoke(onAdUnavailable)
                return@runOnMain
            }
            val ad = synchronized(lock) { rewardedAd }
            if (ad == null) {
                Log.d(TAG, "RewardedAd not ready yet; ensuring cooldown-safe preload and notifying UI.")
                loadRewardedAd(activity.applicationContext, adUnitId)
                safeInvoke(onAdUnavailable)
                return@runOnMain
            }

            enforceAdMobMuted()
            PlaybackManager.peekInstance()?.setRewardedAdShowing(true)
            var rewardGranted = false
            ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdDismissedFullScreenContent() {
                    synchronized(lock) { rewardedAd = null }
                    PlaybackManager.peekInstance()?.setRewardedAdShowing(false)
                    // Cap is 1 ad per session; only preload again if ad never showed
                    if (!loadGate.hasReachedLimit()) {
                        loadRewardedAd(activity.applicationContext, adUnitId)
                    }
                    if (rewardGranted) {
                        safeInvoke(onUserEarnedReward)
                    }
                }

                override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                    synchronized(lock) { rewardedAd = null }
                    PlaybackManager.peekInstance()?.setRewardedAdShowing(false)
                    Log.w(TAG, "RewardedAd failed to show: ${adError.message}")
                    if (!loadGate.hasReachedLimit()) {
                        loadRewardedAd(activity.applicationContext, adUnitId)
                    }
                    safeInvoke(onAdUnavailable)
                }

                override fun onAdShowedFullScreenContent() {
                    enforceAdMobMuted()
                    synchronized(lock) {
                        loadGate.onAdShown()
                    }
                    PlaybackManager.peekInstance()?.setRewardedAdShowing(true)
                    Log.d(TAG, "AdMob RewardedAd showed full screen content.")
                }
            }

            try {
                ad.show(activity) { rewardItem ->
                    rewardGranted = true
                    Log.d(TAG, "User earned reward: ${rewardItem.amount} ${rewardItem.type}")
                }
            } catch (t: Throwable) {
                synchronized(lock) { rewardedAd = null }
                PlaybackManager.peekInstance()?.setRewardedAdShowing(false)
                Log.w(TAG, "Safe catch during RewardedAd.show: ${t.message}")
                safeInvoke(onAdUnavailable)
            }
        }
    }
}
