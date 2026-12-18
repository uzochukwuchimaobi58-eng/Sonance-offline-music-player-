package com.sonance.musicplayer

import com.sonance.musicplayer.billing.GooglePlayBillingManager
import com.sonance.musicplayer.data.TimedUnlockPassPolicy
import com.sonance.musicplayer.model.AppTheme
import com.sonance.musicplayer.model.PlayerTheme
import com.sonance.musicplayer.model.UserSubscription
import com.sonance.musicplayer.ui.components.RewardedAdController
import com.sonance.musicplayer.ui.components.RewardedAdLoadGate
import com.sonance.musicplayer.widget.WidgetStyleId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MonetizationAndAdPolicyTest {

    @Test
    fun rewardedAdLoadGate_enforcesSingleFlightAnd65sFailureCooldown() {
        val gate = RewardedAdLoadGate(failureCooldownMs = 65_000L)

        // Initial load starts cleanly when no ad is ready
        assertTrue(gate.tryStartLoad(hasReadyAd = false, nowMs = 10_000L))
        assertTrue(gate.isLoadingNow())

        // Concurrent request while loading is blocked
        assertFalse(gate.tryStartLoad(hasReadyAd = false, nowMs = 10_500L))

        // Load fails -> cooldown activates for 65 seconds
        gate.onLoadFailed(nowMs = 11_000L)
        assertFalse(gate.isLoadingNow())
        assertFalse(gate.tryStartLoad(hasReadyAd = false, nowMs = 11_001L))
        assertFalse(gate.tryStartLoad(hasReadyAd = false, nowMs = 75_999L))

        // At >= 65_000ms after failure, reload is permitted once
        assertTrue(gate.tryStartLoad(hasReadyAd = false, nowMs = 76_000L))
        gate.onLoadSuccess()
        assertFalse(gate.isLoadingNow())

        // While a ready ad is cached, no preload starts
        assertFalse(gate.tryStartLoad(hasReadyAd = true, nowMs = 77_000L))
    }

    @Test
    fun rewardedAdController_exposesExactUnavailableCopyAndCooldownAndMaxAdsConstant() {
        assertEquals(65_000L, RewardedAdController.FAILURE_COOLDOWN_MS)
        assertEquals(1, RewardedAdController.MAX_REWARDED_ADS)
        assertEquals(
            "Ad is still loading, try again shortly",
            RewardedAdController.MESSAGE_AD_STILL_LOADING
        )
        assertEquals(
            "Rewarded ad limit (1 ad) reached for this session",
            RewardedAdController.MESSAGE_AD_LIMIT_REACHED
        )
    }

    @Test
    fun rewardedAdLoadGate_capsSessionAtOneRewardedAd() {
        val gate = RewardedAdLoadGate(failureCooldownMs = 65_000L, maxAdsPerSession = 1)

        // Ad #1 load and show
        assertTrue(gate.tryStartLoad(hasReadyAd = false, nowMs = 1_000L))
        gate.onLoadSuccess()
        assertFalse(gate.hasReachedLimit())
        gate.onAdShown()
        assertEquals(1, gate.adsShownCount())
        assertTrue(gate.hasReachedLimit())

        // Ad #2 must be blocked from preloading
        assertFalse(gate.canStartLoad(hasReadyAd = false, nowMs = 100_000L))
        assertFalse(gate.tryStartLoad(hasReadyAd = false, nowMs = 100_000L))
    }

    @Test
    fun billingIdsBasePlansAndPrices_matchMonthlyYearlyLifetimeConfig() {
        assertEquals("sonance_monthly", GooglePlayBillingManager.PRODUCT_MONTHLY)
        assertEquals("sonance-monthly-access", GooglePlayBillingManager.BASE_PLAN_MONTHLY)
        assertEquals("sonance_yearly", GooglePlayBillingManager.PRODUCT_YEARLY)
        assertEquals("sonance-yearly-access", GooglePlayBillingManager.BASE_PLAN_YEARLY)
        assertEquals("sonance_lifetime", GooglePlayBillingManager.PRODUCT_LIFETIME)

        assertEquals("monthly", GooglePlayBillingManager.normalizePlanName("Monthly"))
        assertEquals("yearly", GooglePlayBillingManager.normalizePlanName("yearly"))
        assertEquals("lifetime", GooglePlayBillingManager.normalizePlanName("lifetime"))

        assertEquals("sonance_monthly", GooglePlayBillingManager.resolveProductIdForPlan("monthly"))
        assertEquals("sonance-monthly-access", GooglePlayBillingManager.resolveBasePlanIdForPlan("monthly"))
        assertEquals("sonance_yearly", GooglePlayBillingManager.resolveProductIdForPlan("yearly"))
        assertEquals("sonance-yearly-access", GooglePlayBillingManager.resolveBasePlanIdForPlan("yearly"))
        assertEquals("sonance_lifetime", GooglePlayBillingManager.resolveProductIdForPlan("lifetime"))
        assertNull(GooglePlayBillingManager.resolveBasePlanIdForPlan("lifetime"))

        assertEquals("$0.65/mo", GooglePlayBillingManager.defaultFallbackPriceForPlan("monthly"))
        assertEquals("$1.99/yr", GooglePlayBillingManager.defaultFallbackPriceForPlan("yearly"))
        assertEquals("$4.99", GooglePlayBillingManager.defaultFallbackPriceForPlan("lifetime"))

        val baseTime = 1_700_000_000_000L
        assertEquals(
            baseTime + 30L * 24 * 60 * 60 * 1000L,
            GooglePlayBillingManager.computeExpiryTimestamp("monthly", baseTime)
        )
        assertEquals(
            baseTime + 365L * 24 * 60 * 60 * 1000L,
            GooglePlayBillingManager.computeExpiryTimestamp("yearly", baseTime)
        )
        assertEquals(0L, GooglePlayBillingManager.computeExpiryTimestamp("lifetime", baseTime))

        assertTrue(UserSubscription(isPro = true, plan = "monthly", price = "$0.65/mo").isMonthly)
        assertFalse(UserSubscription(isPro = true, plan = "yearly", price = "$1.99/yr").isMonthly)
    }

    @Test
    fun timedUnlockPassPolicy_grants24HourPassesAndExpiresCleanly() {
        val t0 = 1_000_000_000L
        val proWallpaper = AppTheme.entries.first { it.isProOnly }
        val proPlayerTheme = PlayerTheme.entries.first { it.isProOnly }

        var entries = emptyMap<String, Long>()
        entries = TimedUnlockPassPolicy.grantPass(
            entries,
            TimedUnlockPassPolicy.wallpaperKey(proWallpaper),
            t0
        )
        entries = TimedUnlockPassPolicy.grantPass(
            entries,
            TimedUnlockPassPolicy.playerThemeKey(proPlayerTheme),
            t0 + 1_000L
        )
        entries = TimedUnlockPassPolicy.grantPass(
            entries,
            TimedUnlockPassPolicy.KEY_KARAOKE_STUDIO,
            t0 + 2_000L
        )

        val midCheck = t0 + 12L * 60 * 60 * 1000L
        assertTrue(
            TimedUnlockPassPolicy.activeWallpaperIds(entries, emptySet(), midCheck)
                .contains(proWallpaper.idStr)
        )
        assertTrue(
            TimedUnlockPassPolicy.activePlayerThemeIds(entries, midCheck)
                .contains(proPlayerTheme.idStr)
        )
        assertEquals(
            t0 + 2_000L + TimedUnlockPassPolicy.PASS_DURATION_MS,
            TimedUnlockPassPolicy.activeKaraokeExpiry(entries, midCheck)
        )

        val after24h = t0 + TimedUnlockPassPolicy.PASS_DURATION_MS + 5_000L
        assertFalse(
            TimedUnlockPassPolicy.activeWallpaperIds(entries, emptySet(), after24h)
                .contains(proWallpaper.idStr)
        )
        assertTrue(
            TimedUnlockPassPolicy.activeWallpaperIds(entries, setOf("legacy_wall"), after24h)
                .contains("legacy_wall")
        )
        assertTrue(TimedUnlockPassPolicy.activePlayerThemeIds(entries, after24h).isEmpty())
        assertEquals(0L, TimedUnlockPassPolicy.activeKaraokeExpiry(entries, after24h))
    }

    @Test
    fun widgetCatalogAndTimedPass_hasTenFreeAndFiveProWidgets() {
        val allWidgets = WidgetStyleId.entries
        assertEquals(15, allWidgets.size)
        assertEquals(10, allWidgets.count { !it.isProOnly })
        assertEquals(5, allWidgets.count { it.isProOnly })
        assertEquals(15, allWidgets.map { it.id }.distinct().size)
        assertEquals(15, allWidgets.map { it.providerClass }.distinct().size)

        val t0 = 2_000_000_000L
        val proWidget = allWidgets.first { it.isProOnly }
        val entries = TimedUnlockPassPolicy.grantPass(
            emptyMap(),
            TimedUnlockPassPolicy.widgetKey(proWidget.id),
            t0
        )

        assertTrue(
            TimedUnlockPassPolicy.activeWidgetIds(entries, t0 + 1_000L)
                .contains(proWidget.id)
        )
        assertTrue(
            TimedUnlockPassPolicy.activeWidgetIds(
                entries,
                t0 + TimedUnlockPassPolicy.PASS_DURATION_MS + 1_000L
            ).isEmpty()
        )
    }

    @Test
    fun rewardedAdController_onlyPreloadsDuringActiveOnlineMusicPlayback() {
        assertFalse(
            RewardedAdController.shouldPreloadOnMusicPlayback(
                isPlaying = false,
                hasTrack = true,
                isOnline = true,
                isPro = false,
                admobEnabled = true
            )
        )
        assertFalse(
            RewardedAdController.shouldPreloadOnMusicPlayback(
                isPlaying = true,
                hasTrack = false,
                isOnline = true,
                isPro = false,
                admobEnabled = true
            )
        )
        assertFalse(
            RewardedAdController.shouldPreloadOnMusicPlayback(
                isPlaying = true,
                hasTrack = true,
                isOnline = false,
                isPro = false,
                admobEnabled = true
            )
        )
        assertFalse(
            RewardedAdController.shouldPreloadOnMusicPlayback(
                isPlaying = true,
                hasTrack = true,
                isOnline = true,
                isPro = true,
                admobEnabled = true
            )
        )
        assertFalse(
            RewardedAdController.shouldPreloadOnMusicPlayback(
                isPlaying = true,
                hasTrack = true,
                isOnline = true,
                isPro = false,
                admobEnabled = false
            )
        )
        assertTrue(
            RewardedAdController.shouldPreloadOnMusicPlayback(
                isPlaying = true,
                hasTrack = true,
                isOnline = true,
                isPro = false,
                admobEnabled = true
            )
        )
    }

    @Test
    fun userOptInRewardedAds_alwaysAllowedBeyondAutomaticCapToUnlockFeatures() {
        assertTrue(RewardedAdController.allowOptInBeyondAutoCap(isUserOptIn = true, autoCapReached = true))
        assertTrue(RewardedAdController.allowOptInBeyondAutoCap(isUserOptIn = true, autoCapReached = false))
        assertFalse(RewardedAdController.allowOptInBeyondAutoCap(isUserOptIn = false, autoCapReached = true))
        assertTrue(RewardedAdController.canShowUserOptInRewardedAd(isOnline = true, admobEnabled = true))
        assertFalse(RewardedAdController.canShowUserOptInRewardedAd(isOnline = false, admobEnabled = true))
    }
}
