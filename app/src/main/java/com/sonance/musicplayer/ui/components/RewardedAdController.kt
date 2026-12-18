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

    @Volatile
    private var isOptInLoadPending: Boolean = false

    fun allowOptInBeyondAutoCap(isUserOptIn: Boolean, autoCapReached: Boolean): Boolean =
        isUserOptIn || !autoCapReached

    fun canShowUserOptInRewardedAd(isOnline: Boolean, admobEnabled: Boolean): Boolean =
        admobEnabled && isOnline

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
     * Preloads at most one automatic RewardedAd ahead of time once MobileAds is initialized
     * and the 1-ad automatic session cap has not been reached, enforcing a 65s+ failure cooldown.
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

    /**
     * Warms up a RewardedAd when the user opens a PRO unlock screen so choosing "Watch Ad" responds
     * quickly even after the automatic 1-ad cap has been reached.
     */
    fun preloadForUserOptIn(context: Context, adUnitId: String = PRODUCTION_REWARDED_UNIT_ID) {
        val adsReady = try {
            MusicApplication.isAdsInitialized.value
        } catch (_: Throwable) {
            true
        }
        if (!adsReady) return
        if (!loadGate.hasReachedLimit()) {
            loadRewardedAd(context, adUnitId)
        } else {
            preloadNextOptInRewardedAd(context, adUnitId)
        }
    }

    /**
     * Preloads a fresh RewardedAd specifically for future user-initiated 24h feature unlocks.
     * Ignores the automatic 1-ad cap so users who choose to watch ads can always unlock features.
     */
    private fun preloadNextOptInRewardedAd(context: Context, adUnitId: String) {
        val appContext = context.applicationContext
        val targetUnitId = adUnitId.ifBlank { PRODUCTION_REWARDED_UNIT_ID }
        val shouldStart = synchronized(lock) {
            if (rewardedAd != null || isOptInLoadPending) false
            else {
                isOptInLoadPending = true
                true
            }
        }
        if (!shouldStart) return

        runOnMain {
            enforceAdMobMuted()
            try {
                RewardedAd.load(
                    appContext,
                    targetUnitId,
                    AdRequest.Builder().build(),
                    object : RewardedAdLoadCallback() {
                        override fun onAdLoaded(ad: RewardedAd) {
                            synchronized(lock) {
                                rewardedAd = ad
                                isOptInLoadPending = false
                            }
                            enforceAdMobMuted()
                            Log.d(TAG, "Opt-in RewardedAd warmed up for next 24h unlock")
                        }

                        override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                            synchronized(lock) {
                                isOptInLoadPending = false
                            }
                            Log.w(TAG, "Opt-in preload skipped: ${loadAdError.message}")
                        }
                    }
                )
            } catch (t: Throwable) {
                synchronized(lock) { isOptInLoadPending = false }
                Log.w(TAG, "Opt-in preload error: ${t.message}")
            }
        }
    }

    fun isAdReady(): Boolean = !loadGate.hasReachedLimit() && rewardedAd != null

    /**
     * Shows the muted, non-pausing rewarded ad at most once per user lifetime when entering a
     * non-library music section after the user has played music (within the automatic 1-ad cap).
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
                    InterstitialAdController.markRewardedAdShown(activity.applicationContext)
                    synchronized(lock) {
                        loadGate.onAdShown()
                    }
                    PlaybackManager.peekInstance()?.setRewardedAdShowing(true)
                    Log.d(TAG, "Once-per-user muted RewardedAd showed full screen.")
                }

                override fun onAdDismissedFullScreenContent() {
                    synchronized(lock) { rewardedAd = null }
                    PlaybackManager.peekInstance()?.setRewardedAdShowing(false)
                    preloadNextOptInRewardedAd(activity.applicationContext, adUnitId)
                    safeInvoke(onComplete)
                }

                override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                    synchronized(lock) { rewardedAd = null }
                    PlaybackManager.peekInstance()?.setRewardedAdShowing(false)
                    preloadNextOptInRewardedAd(activity.applicationContext, adUnitId)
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
     * Shows a user opt-in RewardedAd to unlock any PRO feature for 24 hours.
     * Users who explicitly choose to watch an ad are ALWAYS allowed to watch an ad (even if they
     * already watched one earlier), and if none is currently cached, a fresh ad is loaded on demand.
     */
    fun showRewardedAd(
        activity: Activity,
        adUnitId: String = PRODUCTION_REWARDED_UNIT_ID,
        allowMultipleOptIn: Boolean = true,
        onUserEarnedReward: () -> Unit,
        onAdUnavailable: () -> Unit
    ) {
        runOnMain {
            if (activity.isFinishing || activity.isDestroyed) {
                safeInvoke(onAdUnavailable)
                return@runOnMain
            }
            if (!allowOptInBeyondAutoCap(allowMultipleOptIn, loadGate.hasReachedLimit())) {
                synchronized(lock) { rewardedAd = null }
                safeInvoke(onAdUnavailable)
                return@runOnMain
            }

            val cachedAd = synchronized(lock) {
                rewardedAd.also { rewardedAd = null }
            }
            if (cachedAd != null) {
                presentOptInRewardedAd(
                    activity = activity,
                    ad = cachedAd,
                    adUnitId = adUnitId,
                    onUserEarnedReward = onUserEarnedReward,
                    onAdUnavailable = onAdUnavailable
                )
                return@runOnMain
            }

            val canStartDemandLoad = synchronized(lock) {
                if (isOptInLoadPending) false
                else {
                    isOptInLoadPending = true
                    true
                }
            }
            if (!canStartDemandLoad) {
                android.widget.Toast.makeText(
                    activity,
                    MESSAGE_AD_STILL_LOADING,
                    android.widget.Toast.LENGTH_SHORT
                ).show()
                return@runOnMain
            }

            android.widget.Toast.makeText(
                activity,
                "Loading short ad to unlock 24h free pass...",
                android.widget.Toast.LENGTH_SHORT
            ).show()

            enforceAdMobMuted()
            val targetUnitId = adUnitId.ifBlank { PRODUCTION_REWARDED_UNIT_ID }
            try {
                RewardedAd.load(
                    activity.applicationContext,
                    targetUnitId,
                    AdRequest.Builder().build(),
                    object : RewardedAdLoadCallback() {
                        override fun onAdLoaded(loadedAd: RewardedAd) {
                            synchronized(lock) { isOptInLoadPending = false }
                            if (activity.isFinishing || activity.isDestroyed) {
                                synchronized(lock) { rewardedAd = loadedAd }
                                return
                            }
                            presentOptInRewardedAd(
                                activity = activity,
                                ad = loadedAd,
                                adUnitId = targetUnitId,
                                onUserEarnedReward = onUserEarnedReward,
                                onAdUnavailable = onAdUnavailable
                            )
                        }

                        override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                            synchronized(lock) { isOptInLoadPending = false }
                            Log.w(TAG, "On-demand opt-in RewardedAd failed: ${loadAdError.message}")
                            safeInvoke(onAdUnavailable)
                        }
                    }
                )
            } catch (t: Throwable) {
                synchronized(lock) { isOptInLoadPending = false }
                Log.w(TAG, "On-demand opt-in RewardedAd exception: ${t.message}")
                safeInvoke(onAdUnavailable)
            }
        }
    }

    private fun presentOptInRewardedAd(
        activity: Activity,
        ad: RewardedAd,
        adUnitId: String,
        onUserEarnedReward: () -> Unit,
        onAdUnavailable: () -> Unit
    ) {
        enforceAdMobMuted()
        PlaybackManager.peekInstance()?.setRewardedAdShowing(true)
        var rewardGranted = false
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                PlaybackManager.peekInstance()?.setRewardedAdShowing(false)
                preloadNextOptInRewardedAd(activity.applicationContext, adUnitId)
                if (rewardGranted) {
                    safeInvoke(onUserEarnedReward)
                }
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                PlaybackManager.peekInstance()?.setRewardedAdShowing(false)
                Log.w(TAG, "RewardedAd failed to show: ${adError.message}")
                preloadNextOptInRewardedAd(activity.applicationContext, adUnitId)
                safeInvoke(onAdUnavailable)
            }

            override fun onAdShowedFullScreenContent() {
                enforceAdMobMuted()
                InterstitialAdController.markRewardedAdShown(activity.applicationContext)
                synchronized(lock) {
                    loadGate.onAdShown()
                }
                PlaybackManager.peekInstance()?.setRewardedAdShowing(true)
                Log.d(TAG, "Opt-in RewardedAd showed full screen content for 24h unlock.")
            }
        }

        try {
            ad.show(activity) { rewardItem ->
                rewardGranted = true
                Log.d(TAG, "User earned 24h unlock reward: ${rewardItem.amount} ${rewardItem.type}")
            }
        } catch (t: Throwable) {
            PlaybackManager.peekInstance()?.setRewardedAdShowing(false)
            Log.w(TAG, "Safe catch during opt-in RewardedAd.show: ${t.message}")
            safeInvoke(onAdUnavailable)
        }
    }
}
