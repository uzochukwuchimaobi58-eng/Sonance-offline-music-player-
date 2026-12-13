package com.sonance.musicplayer
 
import android.app.Application
import android.content.Context
import android.util.Log
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class MusicApplication : Application(), ImageLoaderFactory {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.15)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("coil_image_cache"))
                    .maxSizeBytes(32L * 1024L * 1024L)
                    .build()
            }
            .crossfade(true)
            .build()
    }

    override fun onCreate() {
        super.onCreate()
        instance = this

        // Global uncaught exception handler to prevent silent native crashes and log detailed diagnostic traces
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            Log.e("FATAL_CRASH", "Uncaught exception on thread ${thread.name}: ${throwable.message}", throwable)
            try {
                val prefs = getSharedPreferences("sonance_crash_logs", Context.MODE_PRIVATE)
                val stackTrace = Log.getStackTraceString(throwable)
                prefs.edit()
                    .putString("last_crash", stackTrace)
                    .putLong("crash_time", System.currentTimeMillis())
                    .commit()
            } catch (_: Throwable) {}
            defaultHandler?.uncaughtException(thread, throwable)
        }

        // Run TLS Provider update, AdMob initialization, and Play Billing connection off the main thread
        appScope.launch {
            try {
                com.google.android.gms.security.ProviderInstaller.installIfNeeded(this@MusicApplication)
                Log.d("SecurityProvider", "GMS TLS security provider verified/updated.")
            } catch (t: Throwable) {
                Log.w("SecurityProvider", "TLS provider check notice: ${t.message}")
            }

            android.os.Handler(android.os.Looper.getMainLooper()).post {
                try {
                    com.google.android.gms.ads.MobileAds.initialize(this@MusicApplication) { initStatus ->
                        try {
                            com.google.android.gms.ads.MobileAds.setAppMuted(true)
                            com.google.android.gms.ads.MobileAds.setAppVolume(0f)
                        } catch (_: Throwable) {}
                        _isAdsInitialized.value = true
                        Log.d("AdMob", "Google Mobile Ads initialized successfully: $initStatus")
                    }
                    try {
                        com.google.android.gms.ads.MobileAds.setAppMuted(true)
                        com.google.android.gms.ads.MobileAds.setAppVolume(0f)
                    } catch (_: Throwable) {}
                } catch (t: Throwable) {
                    _isAdsInitialized.value = true
                    Log.w("AdMob", "Safe catch during MobileAds initialization: ${t.message}")
                }
            }

            // Fallback safeguard so banner slots never stall if offline or SDK init callback is delayed
            launch {
                delay(3000L)
                if (!_isAdsInitialized.value) {
                    _isAdsInitialized.value = true
                }
            }

            delay(400L)
            try {
                com.sonance.musicplayer.billing.GooglePlayBillingManager
                    .getInstance(this@MusicApplication)
                    .startConnection()
            } catch (t: Throwable) {
                Log.w("BillingManager", "Billing startup connection error: ${t.message}")
            }
        }
    }

    companion object {
        lateinit var instance: MusicApplication
            private set

        private val _isAdsInitialized = MutableStateFlow(false)
        val isAdsInitialized: StateFlow<Boolean> = _isAdsInitialized.asStateFlow()

        fun isEmulatorDevice(): Boolean {
            val finger = android.os.Build.FINGERPRINT.lowercase()
            val model = android.os.Build.MODEL.lowercase()
            val brand = android.os.Build.BRAND.lowercase()
            val device = android.os.Build.DEVICE.lowercase()
            val product = android.os.Build.PRODUCT.lowercase()
            val hardware = android.os.Build.HARDWARE.lowercase()
            return finger.startsWith("generic")
                || finger.startsWith("unknown")
                || model.contains("google_sdk")
                || model.contains("emulator")
                || model.contains("android sdk built for x86")
                || hardware.contains("goldfish")
                || hardware.contains("ranchu")
                || product.contains("sdk_gphone")
                || product.contains("google_sdk")
                || product.contains("sdk")
                || product.contains("vbox86p")
                || (brand.startsWith("generic") && device.startsWith("generic"))
        }
    }
}
