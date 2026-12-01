package com.sonance.musicplayer.ui.components

import android.app.Activity
import android.content.Context
import android.util.Log
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.sonance.musicplayer.player.PlaybackManager

const val PRODUCTION_REWARDED_UNIT_ID = "ca-app-pub-6322953088287505/6817514112"

object RewardedAdController {
    private const val TAG = "RewardedAd"
    private const val PREFS_NAME = "sonance_ad_prefs"
    private const val KEY_REWARDED_SHOWN_ONCE = "rewarded_ad_shown_once_per_user"
    private const val KEY_HAS_PLAYED_MUSIC_ONCE = "has_played_music_once"

    private var rewardedAd: RewardedAd? = null
    private var isLoading = false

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

    fun shouldShowOncePerUserForMusicSection(
        context: Context,
        isPro: Boolean,
        admobEnabled: Boolean,
        isMusicLibraryOrHome: Boolean
    ): Boolean {
        if (isPro || !admobEnabled) return false
        if (isMusicLibraryOrHome) return false
        if (!hasPlayedMusicOnce(context)) return false
        if (hasShownOncePerUser(context)) return false
        return isAdReady()
    }

    fun loadRewardedAd(context: Context, adUnitId: String = PRODUCTION_REWARDED_UNIT_ID) {
        if (rewardedAd != null || isLoading) return
        if (hasShownOncePerUser(context)) return
        isLoading = true
        enforceAdMobMuted()
        val targetUnitId = adUnitId.ifBlank { PRODUCTION_REWARDED_UNIT_ID }
        val adRequest = AdRequest.Builder().build()
        try {
            RewardedAd.load(
                context.applicationContext,
                targetUnitId,
                adRequest,
                object : RewardedAdLoadCallback() {
                    override fun onAdLoaded(ad: RewardedAd) {
                        rewardedAd = ad
                        isLoading = false
                        enforceAdMobMuted()
                        Log.d(TAG, "AdMob Rewarded ad loaded successfully ($targetUnitId)")
                    }

                    override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                        rewardedAd = null
                        isLoading = false
                        Log.w(TAG, "AdMob Rewarded ad failed to load: ${loadAdError.message} (code ${loadAdError.code})")
                    }
                }
            )
        } catch (t: Throwable) {
            isLoading = false
            Log.e(TAG, "Error initiating RewardedAd load", t)
        }
    }

    fun isAdReady(): Boolean = rewardedAd != null

    /**
     * Shows the muted, non-pausing rewarded ad at most once per user lifetime when entering a
     * non-library music section after the user has played music.
     */
    fun showOncePerUserMutedRewardedAd(
        activity: Activity,
        adUnitId: String = PRODUCTION_REWARDED_UNIT_ID,
        onComplete: () -> Unit
    ) {
        if (activity.isFinishing || activity.isDestroyed || hasShownOncePerUser(activity)) {
            onComplete()
            return
        }
        val ad = rewardedAd
        if (ad == null) {
            loadRewardedAd(activity, adUnitId)
            onComplete()
            return
        }

        enforceAdMobMuted()
        PlaybackManager.peekInstance()?.setRewardedAdShowing(true)

        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                enforceAdMobMuted()
                markShownOncePerUser(activity)
                PlaybackManager.peekInstance()?.setRewardedAdShowing(true)
                Log.d(TAG, "Once-per-user muted RewardedAd showed full screen.")
            }

            override fun onAdDismissedFullScreenContent() {
                rewardedAd = null
                PlaybackManager.peekInstance()?.setRewardedAdShowing(false)
                onComplete()
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                rewardedAd = null
                PlaybackManager.peekInstance()?.setRewardedAdShowing(false)
                Log.w(TAG, "RewardedAd failed to show: ${adError.message}")
                onComplete()
            }
        }

        try {
            ad.show(activity) { rewardItem ->
                Log.d(TAG, "User earned once-per-user reward: ${rewardItem.amount} ${rewardItem.type}")
            }
        } catch (t: Throwable) {
            rewardedAd = null
            PlaybackManager.peekInstance()?.setRewardedAdShowing(false)
            Log.w(TAG, "Safe catch during RewardedAd.show: ${t.message}")
            onComplete()
        }
    }

    fun showRewardedAd(
        activity: Activity,
        adUnitId: String = PRODUCTION_REWARDED_UNIT_ID,
        onUserEarnedReward: () -> Unit,
        onAdUnavailable: () -> Unit
    ) {
        if (activity.isFinishing || activity.isDestroyed) {
            onAdUnavailable()
            return
        }
        val ad = rewardedAd
        if (ad == null) {
            Log.w(TAG, "RewardedAd not ready yet. Initiating preload.")
            loadRewardedAd(activity, adUnitId)
            onAdUnavailable()
            return
        }

        enforceAdMobMuted()
        PlaybackManager.peekInstance()?.setRewardedAdShowing(true)
        var rewardGranted = false
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                rewardedAd = null
                PlaybackManager.peekInstance()?.setRewardedAdShowing(false)
                loadRewardedAd(activity, adUnitId)
                if (rewardGranted) {
                    onUserEarnedReward()
                }
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                rewardedAd = null
                PlaybackManager.peekInstance()?.setRewardedAdShowing(false)
                Log.w(TAG, "RewardedAd failed to show: ${adError.message}")
                loadRewardedAd(activity, adUnitId)
                onAdUnavailable()
            }

            override fun onAdShowedFullScreenContent() {
                enforceAdMobMuted()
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
            rewardedAd = null
            PlaybackManager.peekInstance()?.setRewardedAdShowing(false)
            Log.w(TAG, "Safe catch during RewardedAd.show: ${t.message}")
            onAdUnavailable()
        }
    }
}
