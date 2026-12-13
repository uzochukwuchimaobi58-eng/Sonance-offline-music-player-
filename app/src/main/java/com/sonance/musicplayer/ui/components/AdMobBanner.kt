package com.sonance.musicplayer.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.FrameLayout
import java.util.concurrent.atomic.AtomicLong
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import com.sonance.musicplayer.MusicApplication
import com.sonance.musicplayer.model.ThemeConfig
import com.sonance.musicplayer.player.PlaybackManager

private const val TAG = "AdMobBanner"
const val PRODUCTION_BANNER_UNIT_ID = "ca-app-pub-6322953088287505/5517813262"
const val TEST_BANNER_UNIT_ID = "ca-app-pub-3940256099942544/6300978111"
private const val RELOAD_COOLDOWN_MS = 60_000L

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun checkCurrentNetworkConnected(context: Context): Boolean {
    return try {
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN))
    } catch (_: Throwable) {
        false
    }
}

private fun hardenAdWebViewAudio(root: View) {
    try {
        if (root is WebView) {
            root.settings.mediaPlaybackRequiresUserGesture = true
        } else if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                hardenAdWebViewAudio(root.getChildAt(i))
            }
        }
    } catch (_: Throwable) {}
}

/**
 * Holds ONE persistent AdView across the entire app session so navigating screens or
 * opening/closing modals never destroys the WebView or discards matched banner ads.
 */
object PersistentBannerManager {
    private val nextSlotCounter = AtomicLong(1L)
    private val slotStack = mutableListOf<Long>()
    val topSlotId = mutableStateOf<Long?>(null)

    private var cachedAdView: AdView? = null
    private var cachedUnitId: String? = null
    private var cachedActivityHash: Int = 0
    private var resolvedAdWidthDp: Int = 320
    private var resolvedAdHeightDp: Int = 50

    val isOnlineState = mutableStateOf(false)
    val isAdLoadedState = mutableStateOf(false)
    val adFailedState = mutableStateOf(false)
    val bannerWidthDpState = mutableStateOf(320.dp)
    val bannerHeightDpState = mutableStateOf(50.dp)

    private var isLoadingInFlight = false
    private var lastLoadAttemptElapsedMs = 0L

    private var registeredConnectivityManager: ConnectivityManager? = null
    private var registeredNetworkCallback: ConnectivityManager.NetworkCallback? = null

    private fun runOnMain(block: () -> Unit) {
        try {
            val mainLooper = Looper.getMainLooper()
            if (mainLooper == null || Looper.myLooper() == mainLooper) {
                block()
            } else {
                Handler(mainLooper).post(block)
            }
        } catch (_: Throwable) {
            block()
        }
    }

    fun allocateSlotId(): Long = nextSlotCounter.getAndIncrement()

    fun registerSlot(slotId: Long) {
        if (!slotStack.contains(slotId)) {
            slotStack.add(slotId)
        }
        topSlotId.value = slotStack.lastOrNull()
    }

    fun unregisterSlot(slotId: Long) {
        slotStack.remove(slotId)
        topSlotId.value = slotStack.lastOrNull()
    }

    fun ensureNetworkMonitor(context: Context) {
        val appCtx = context.applicationContext
        isOnlineState.value = checkCurrentNetworkConnected(appCtx)
        if (registeredNetworkCallback != null) return

        val cm = appCtx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                runOnMain { isOnlineState.value = true }
            }

            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                val connected = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                runOnMain { isOnlineState.value = connected }
            }

            override fun onLost(network: Network) {
                val connected = checkCurrentNetworkConnected(appCtx)
                runOnMain { isOnlineState.value = connected }
            }
        }
        try {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(request, callback)
            registeredConnectivityManager = cm
            registeredNetworkCallback = callback
        } catch (_: Throwable) {
            isOnlineState.value = checkCurrentNetworkConnected(appCtx)
        }
    }

    private fun resolveStableBannerSize(context: Context): AdSize {
        val dm = context.resources.displayMetrics
        val density = dm.density.coerceAtLeast(1f)
        val screenWidthDp = (dm.widthPixels / density).toInt().coerceIn(320, 728)
        return try {
            val adaptive = AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, screenWidthDp)
            if (adaptive.width > 0 && adaptive.height > 0) adaptive else AdSize.BANNER
        } catch (_: Throwable) {
            AdSize.BANNER
        }
    }

    fun attachToHost(
        host: FrameLayout,
        unitId: String,
        context: Context,
        isAdsReady: Boolean,
        isOnline: Boolean
    ) {
        if (!isAdsReady) return
        val activity = context.findActivity()
        val hostActivity = host.context.findActivity()
        // Never reparent the MainActivity-bound singleton AdView into a separate Dialog/ModalBottomSheet window
        if (hostActivity == null && activity != null && cachedActivityHash != 0) {
            return
        }
        val effectiveActivity = hostActivity ?: activity
        if (effectiveActivity != null && (effectiveActivity.isFinishing || effectiveActivity.isDestroyed)) {
            return
        }
        val hostContext: Context = effectiveActivity ?: context.applicationContext
        val activityHash = effectiveActivity?.let { System.identityHashCode(it) } ?: 0

        if (cachedAdView != null && (cachedUnitId != unitId || (activityHash != 0 && cachedActivityHash != activityHash))) {
            destroyCachedAdView()
        }

        val existingAdView = cachedAdView
        if (existingAdView != null &&
            existingAdView.parent === host &&
            cachedUnitId == unitId &&
            (isAdLoadedState.value || isLoadingInFlight)
        ) {
            return
        }

        val adView = existingAdView ?: run {
            try {
                val adSize = resolveStableBannerSize(hostContext)
                resolvedAdWidthDp = adSize.width.coerceAtLeast(320)
                resolvedAdHeightDp = adSize.height.coerceAtLeast(50)
                bannerWidthDpState.value = resolvedAdWidthDp.dp
                bannerHeightDpState.value = resolvedAdHeightDp.dp

                AdView(hostContext).apply {
                    setAdSize(adSize)
                    this.adUnitId = unitId
                    this.adListener = object : AdListener() {
                        override fun onAdLoaded() {
                            super.onAdLoaded()
                            runOnMain {
                                isLoadingInFlight = false
                                isAdLoadedState.value = true
                                adFailedState.value = false
                                PlaybackManager.peekInstance()?.markInternalAdActivity()
                                hardenAdWebViewAudio(this@apply)
                            }
                            Log.d(TAG, "Persistent AdMob banner loaded successfully ($unitId).")
                        }

                        override fun onAdFailedToLoad(error: LoadAdError) {
                            super.onAdFailedToLoad(error)
                            runOnMain {
                                isLoadingInFlight = false
                                isAdLoadedState.value = false
                                adFailedState.value = true
                            }
                            Log.w(TAG, "Persistent AdMob banner notice: ${error.message} (code ${error.code})")
                        }

                        override fun onAdOpened() {
                            super.onAdOpened()
                            Log.d(TAG, "AdMob banner opened by user.")
                        }
                    }
                }.also { created ->
                    cachedAdView = created
                    cachedUnitId = unitId
                    cachedActivityHash = activityHash
                }
            } catch (t: Throwable) {
                isLoadingInFlight = false
                isAdLoadedState.value = false
                adFailedState.value = true
                Log.w(TAG, "Safe catch creating persistent AdView: ${t.message}")
                null
            }
        } ?: return

        val currentParent = adView.parent as? ViewGroup
        if (currentParent !== host) {
            try {
                currentParent?.removeView(adView)
                host.removeAllViews()
                host.addView(
                    adView,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.CENTER
                    )
                )
            } catch (t: Throwable) {
                Log.w(TAG, "Safe catch attaching persistent AdView to host: ${t.message}")
            }
        }

        ensureLoadedIfNeeded(
            unitId = unitId,
            isAdsReady = isAdsReady,
            isOnline = isOnline
        )
    }

    fun detachHost(host: FrameLayout) {
        try {
            val adView = cachedAdView
            if (adView != null && adView.parent === host) {
                host.removeView(adView)
            }
        } catch (_: Throwable) {}
    }

    fun ensureLoadedIfNeeded(
        unitId: String,
        isAdsReady: Boolean,
        isOnline: Boolean
    ) {
        val adView = cachedAdView ?: return
        if (cachedUnitId != unitId) return
        if (!isAdsReady || !isOnline) return
        if (isAdLoadedState.value || isLoadingInFlight) return

        val now = SystemClock.elapsedRealtime()
        if (lastLoadAttemptElapsedMs > 0L && (now - lastLoadAttemptElapsedMs) < RELOAD_COOLDOWN_MS) {
            return
        }

        isLoadingInFlight = true
        lastLoadAttemptElapsedMs = now
        adFailedState.value = false

        try {
            PlaybackManager.peekInstance()?.markInternalAdActivity()
            hardenAdWebViewAudio(adView)
            adView.loadAd(AdRequest.Builder().build())
        } catch (t: Throwable) {
            isLoadingInFlight = false
            adFailedState.value = true
            Log.w(TAG, "Safe catch during persistent AdView.loadAd: ${t.message}")
        }
    }

    fun onResume() {
        try {
            PlaybackManager.peekInstance()?.markInternalAdActivity()
            cachedAdView?.resume()
        } catch (_: Throwable) {}
    }

    fun onPause() {
        try {
            cachedAdView?.pause()
        } catch (_: Throwable) {}
    }

    fun release() {
        destroyCachedAdView()
        slotStack.clear()
        topSlotId.value = null
    }

    fun destroyForActivity(activity: Activity) {
        val hash = System.identityHashCode(activity)
        if (cachedActivityHash == 0 || cachedActivityHash == hash) {
            destroyCachedAdView()
        }
        try {
            registeredNetworkCallback?.let { cb ->
                registeredConnectivityManager?.unregisterNetworkCallback(cb)
            }
        } catch (_: Throwable) {}
        registeredNetworkCallback = null
        registeredConnectivityManager = null
        slotStack.clear()
        topSlotId.value = null
    }

    private fun destroyCachedAdView() {
        val adView = cachedAdView
        cachedAdView = null
        cachedUnitId = null
        cachedActivityHash = 0
        isLoadingInFlight = false
        isAdLoadedState.value = false
        adFailedState.value = false
        lastLoadAttemptElapsedMs = 0L

        if (adView != null) {
            try {
                (adView.parent as? ViewGroup)?.removeView(adView)
                adView.pause()
                adView.destroy()
            } catch (t: Throwable) {
                Log.e(TAG, "Error destroying persistent AdView", t)
            }
        }
    }
}

@Composable
fun AdMobBanner(
    isPro: Boolean,
    admobEnabled: Boolean = false,
    onOpenProUpgrade: () -> Unit,
    theme: ThemeConfig,
    adUnitId: String = PRODUCTION_BANNER_UNIT_ID,
    modifier: Modifier = Modifier
) {
    if (isPro || !admobEnabled) return
    if (LocalInspectionMode.current) return

    val context = LocalContext.current
    val isAdsReady by MusicApplication.isAdsInitialized.collectAsState()
    val effectiveUnitId = remember(adUnitId) {
        adUnitId.ifBlank { PRODUCTION_BANNER_UNIT_ID }
    }

    val slotId by remember { mutableLongStateOf(PersistentBannerManager.allocateSlotId()) }

    LaunchedEffect(context) {
        PersistentBannerManager.ensureNetworkMonitor(context)
    }

    DisposableEffect(slotId) {
        PersistentBannerManager.registerSlot(slotId)
        onDispose {
            PersistentBannerManager.unregisterSlot(slotId)
        }
    }

    val topSlotId by PersistentBannerManager.topSlotId
    val isTopSlot = topSlotId == slotId
    val isOnline by PersistentBannerManager.isOnlineState
    val isAdLoaded by PersistentBannerManager.isAdLoadedState
    val adFailed by PersistentBannerManager.adFailedState
    val bannerWidthDp by PersistentBannerManager.bannerWidthDpState
    val bannerHeightDp: Dp by PersistentBannerManager.bannerHeightDpState

    // Trigger at most one initial load (or one cooldown-gated load on reconnect)
    LaunchedEffect(isTopSlot, isAdsReady, isOnline, effectiveUnitId) {
        if (isTopSlot && isAdsReady) {
            PersistentBannerManager.ensureLoadedIfNeeded(
                unitId = effectiveUnitId,
                isAdsReady = isAdsReady,
                isOnline = isOnline
            )
        }
    }

    val hideBanner = !isOnline || adFailed
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(if (hideBanner) 0.dp else (bannerHeightDp + 4.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (!hideBanner) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 2.dp)
                    .height(bannerHeightDp)
                    .clip(RoundedCornerShape(8.dp))
                    .border(0.8.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(8.dp))
                    .testTag("admob_banner_container"),
                color = if (isAdLoaded) Color(0xFF141416) else Color(0xFF101216).copy(alpha = 0.72f),
                tonalElevation = 2.dp
            ) {}
        }

        if (isTopSlot && isAdsReady && !hideBanner) {
            AndroidView(
                modifier = Modifier
                    .width(bannerWidthDp)
                    .height(bannerHeightDp),
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        PersistentBannerManager.attachToHost(
                            host = this,
                            unitId = effectiveUnitId,
                            context = context,
                            isAdsReady = isAdsReady,
                            isOnline = isOnline
                        )
                    }
                },
                update = { host ->
                    PersistentBannerManager.attachToHost(
                        host = host,
                        unitId = effectiveUnitId,
                        context = context,
                        isAdsReady = isAdsReady,
                        isOnline = isOnline
                    )
                },
                onRelease = { host ->
                    PersistentBannerManager.detachHost(host)
                }
            )
        }
    }
}
