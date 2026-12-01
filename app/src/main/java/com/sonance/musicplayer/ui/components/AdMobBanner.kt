package com.sonance.musicplayer.ui.components

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.util.Log
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import com.sonance.musicplayer.MusicApplication
import com.sonance.musicplayer.model.ThemeConfig
import kotlinx.coroutines.delay

private const val TAG = "AdMobBanner"
const val PRODUCTION_BANNER_UNIT_ID = "ca-app-pub-6322953088287505/5517813262"
const val TEST_BANNER_UNIT_ID = "ca-app-pub-3940256099942544/6300978111"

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

@Composable
private fun rememberNetworkConnected(): Boolean {
    val context = LocalContext.current
    var isConnected by remember(context) { mutableStateOf(checkCurrentNetworkConnected(context)) }

    DisposableEffect(context) {
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (cm == null) {
            onDispose {}
        } else {
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    isConnected = true
                }

                override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                    isConnected = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                }

                override fun onLost(network: Network) {
                    isConnected = checkCurrentNetworkConnected(context)
                }
            }
            try {
                val request = NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build()
                cm.registerNetworkCallback(request, callback)
            } catch (_: Throwable) {
                isConnected = checkCurrentNetworkConnected(context)
            }
            onDispose {
                try {
                    cm.unregisterNetworkCallback(callback)
                } catch (_: Throwable) {}
            }
        }
    }

    return isConnected
}

@Composable
private fun AdaptiveAdMobSlot(
    effectiveUnitId: String,
    isOnline: Boolean,
    adFailed: Boolean,
    retryToken: Int,
    loadDebounceMs: Long = 0L,
    onAdLoaded: () -> Unit,
    onAdFailed: () -> Unit,
    onHeightResolved: (Dp) -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (LocalInspectionMode.current) return

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isAdsReady by MusicApplication.isAdsInitialized.collectAsState()

    BoxWithConstraints(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        val adWidthDp = maxWidth.value.toInt().coerceAtLeast(320)
        val adSize = remember(context, adWidthDp) {
            try {
                val adaptive = AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, adWidthDp)
                if (adaptive.width > 0 && adaptive.height > 0) adaptive else AdSize.BANNER
            } catch (_: Throwable) {
                AdSize.BANNER
            }
        }
        val bannerWidthDp = adSize.width.coerceAtLeast(320).dp
        val bannerHeightDp = adSize.height.coerceAtLeast(50).dp

        LaunchedEffect(bannerHeightDp) {
            onHeightResolved(bannerHeightDp)
        }

        key(effectiveUnitId, adWidthDp) {
            var activeAdView by remember { mutableStateOf<AdView?>(null) }
            var lastLoadedToken by remember { mutableIntStateOf(-1) }

            DisposableEffect(activeAdView, lifecycleOwner) {
                val view = activeAdView
                if (view == null) {
                    onDispose {}
                } else {
                    val observer = LifecycleEventObserver { _, event ->
                        try {
                            when (event) {
                                Lifecycle.Event.ON_RESUME -> {
                                    com.sonance.musicplayer.player.PlaybackManager.peekInstance()?.markInternalAdActivity()
                                    view.resume()
                                }
                                Lifecycle.Event.ON_PAUSE -> view.pause()
                                else -> Unit
                            }
                        } catch (_: Throwable) {}
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                        try {
                            view.pause()
                        } catch (_: Throwable) {}
                    }
                }
            }

            LaunchedEffect(activeAdView, isAdsReady, isOnline, retryToken) {
                val view = activeAdView ?: return@LaunchedEffect
                if (!isAdsReady || !isOnline) return@LaunchedEffect
                if (lastLoadedToken == retryToken) return@LaunchedEffect
                if (loadDebounceMs > 0L) {
                    delay(loadDebounceMs)
                }
                lastLoadedToken = retryToken
                try {
                    com.sonance.musicplayer.player.PlaybackManager.peekInstance()?.markInternalAdActivity()
                    hardenAdWebViewAudio(view)
                    view.loadAd(AdRequest.Builder().build())
                } catch (t: Throwable) {
                    Log.w(TAG, "Safe catch during AdView.loadAd: ${t.message}")
                    onAdFailed()
                }
            }

            AndroidView(
                modifier = Modifier
                    .width(bannerWidthDp)
                    .height(if (!isOnline || adFailed) 0.dp else bannerHeightDp),
                factory = { ctx ->
                    AdView(ctx).apply {
                        setAdSize(adSize)
                        this.adUnitId = effectiveUnitId
                        this.adListener = object : AdListener() {
                            override fun onAdLoaded() {
                                super.onAdLoaded()
                                com.sonance.musicplayer.player.PlaybackManager.peekInstance()?.markInternalAdActivity()
                                hardenAdWebViewAudio(this@apply)
                                onAdLoaded()
                                Log.d(TAG, "AdMob banner loaded successfully ($effectiveUnitId).")
                            }

                            override fun onAdFailedToLoad(error: LoadAdError) {
                                super.onAdFailedToLoad(error)
                                onAdFailed()
                                Log.w(TAG, "AdMob banner notice: ${error.message} (code ${error.code})")
                            }

                            override fun onAdOpened() {
                                super.onAdOpened()
                                Log.d(TAG, "AdMob banner opened by user.")
                            }
                        }
                        activeAdView = this
                    }
                },
                onRelease = { adView ->
                    activeAdView = null
                    try {
                        adView.pause()
                        adView.removeAllViews()
                        adView.destroy()
                    } catch (t: Throwable) {
                        Log.e(TAG, "Error destroying AdView", t)
                    }
                }
            )
        }
    }
}

private fun hardenAdWebViewAudio(root: android.view.View) {
    try {
        if (root is android.webkit.WebView) {
            root.settings.mediaPlaybackRequiresUserGesture = true
        } else if (root is android.view.ViewGroup) {
            for (i in 0 until root.childCount) {
                hardenAdWebViewAudio(root.getChildAt(i))
            }
        }
    } catch (_: Throwable) {}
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

    val isOnline = rememberNetworkConnected()
    val effectiveUnitId = remember(adUnitId) {
        adUnitId.ifBlank { PRODUCTION_BANNER_UNIT_ID }
    }
    var isAdLoaded by remember(effectiveUnitId) { mutableStateOf(false) }
    var adFailed by remember(effectiveUnitId) { mutableStateOf(false) }
    var retryToken by remember(effectiveUnitId) { mutableIntStateOf(0) }
    var retryAttempts by remember(effectiveUnitId) { mutableIntStateOf(0) }
    var resolvedHeightDp by remember { mutableStateOf(50.dp) }

    // Automatically reload banner when network reconnects or retry safely after transient failures while online
    LaunchedEffect(isOnline) {
        if (isOnline && (!isAdLoaded || adFailed)) {
            adFailed = false
            retryToken++
        }
    }
    LaunchedEffect(adFailed, isOnline, retryAttempts) {
        if (adFailed && isOnline && retryAttempts < 3) {
            delay(8_000L * (retryAttempts + 1))
            if (isOnline) {
                retryAttempts++
                adFailed = false
                retryToken++
            }
        }
    }

    val hideBanner = !isOnline || adFailed
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(if (hideBanner) 0.dp else (resolvedHeightDp + 4.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (!hideBanner) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 2.dp)
                    .height(resolvedHeightDp)
                    .clip(RoundedCornerShape(8.dp))
                    .border(0.8.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(8.dp))
                    .testTag("admob_banner_container"),
                color = if (isAdLoaded) Color(0xFF141416) else Color(0xFF101216).copy(alpha = 0.72f),
                tonalElevation = 2.dp
            ) {}
        }

        AdaptiveAdMobSlot(
            effectiveUnitId = effectiveUnitId,
            isOnline = isOnline,
            adFailed = adFailed,
            retryToken = retryToken,
            onAdLoaded = {
                isAdLoaded = true
                adFailed = false
                retryAttempts = 0
            },
            onAdFailed = {
                isAdLoaded = false
                adFailed = true
            },
            onHeightResolved = { resolvedHeightDp = it }
        )
    }
}

@Composable
fun InlineTrackAdCard(
    isPro: Boolean,
    admobEnabled: Boolean,
    onOpenProUpgrade: () -> Unit,
    theme: ThemeConfig,
    adUnitId: String = PRODUCTION_BANNER_UNIT_ID,
    modifier: Modifier = Modifier
) {
    if (isPro || !admobEnabled) return

    val isOnline = rememberNetworkConnected()
    val effectiveUnitId = remember(adUnitId) {
        adUnitId.ifBlank { PRODUCTION_BANNER_UNIT_ID }
    }
    var inlineAdLoaded by remember(effectiveUnitId) { mutableStateOf(false) }
    var inlineAdFailed by remember(effectiveUnitId) { mutableStateOf(false) }
    var retryToken by remember(effectiveUnitId) { mutableIntStateOf(0) }
    var retryAttempts by remember(effectiveUnitId) { mutableIntStateOf(0) }
    var resolvedHeightDp by remember { mutableStateOf(50.dp) }

    LaunchedEffect(isOnline) {
        if (isOnline && (!inlineAdLoaded || inlineAdFailed)) {
            inlineAdFailed = false
            retryToken++
        }
    }
    LaunchedEffect(inlineAdFailed, isOnline, retryAttempts) {
        if (inlineAdFailed && isOnline && retryAttempts < 3) {
            delay(8_000L * (retryAttempts + 1))
            if (isOnline) {
                retryAttempts++
                inlineAdFailed = false
                retryToken++
            }
        }
    }

    val hideBanner = !isOnline || inlineAdFailed
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(if (hideBanner) 0.dp else (resolvedHeightDp + 14.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (!hideBanner) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp, horizontal = 4.dp)
                    .height(resolvedHeightDp + 6.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(
                        1.dp,
                        Color(0xFFFFB300).copy(alpha = if (inlineAdLoaded) 0.35f else 0.16f),
                        RoundedCornerShape(10.dp)
                    )
                    .testTag("inline_track_ad_banner"),
                color = theme.sidebarBg.copy(alpha = 0.85f)
            ) {}
        }

        AdaptiveAdMobSlot(
            effectiveUnitId = effectiveUnitId,
            isOnline = isOnline,
            adFailed = inlineAdFailed,
            retryToken = retryToken,
            loadDebounceMs = 350L,
            onAdLoaded = {
                inlineAdLoaded = true
                inlineAdFailed = false
                retryAttempts = 0
            },
            onAdFailed = {
                inlineAdLoaded = false
                inlineAdFailed = true
            },
            onHeightResolved = { resolvedHeightDp = it }
        )
    }
}
