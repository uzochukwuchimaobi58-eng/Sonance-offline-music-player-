package com.sonance.musicplayer.ui.components

import android.app.Activity
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.sonance.musicplayer.model.ThemeConfig

const val PRODUCTION_INTERSTITIAL_UNIT_ID = "ca-app-pub-6322953088287505/2734992395"
const val TEST_INTERSTITIAL_UNIT_ID = "ca-app-pub-3940256099942544/1033173712"

/**
 * Interstitial ads are disabled per app UX configuration.
 * All navigation and feature triggers proceed immediately without interstitial interruptions.
 */
object InterstitialAdController {
    var interstitialAd: InterstitialAd? = null
        private set

    fun markSessionStarted(context: Context) {
        // No-op: interstitials disabled
    }

    fun recordSongPlayed(context: Context) {
        // No-op: interstitials disabled
    }

    fun loadInterstitial(context: Context, adUnitId: String = PRODUCTION_INTERSTITIAL_UNIT_ID) {
        // No-op: interstitials disabled
    }

    fun shouldTriggerInterstitial(isPro: Boolean, admobEnabled: Boolean): Boolean = false

    fun recordAdImpression() {
        // No-op: interstitials disabled
    }

    fun showInterstitial(
        activity: Activity,
        adUnitId: String = PRODUCTION_INTERSTITIAL_UNIT_ID,
        onAdDismissed: () -> Unit
    ): Boolean {
        onAdDismissed()
        return false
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
