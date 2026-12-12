package com.sonance.musicplayer.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context

class WidgetGlassDeckProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        SonanceMusicWidgetProvider.updateProviderWidgets(context, appWidgetManager, appWidgetIds, WidgetStyleId.GLASS_DECK)
    }
}

class WidgetVinylProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        SonanceMusicWidgetProvider.updateProviderWidgets(context, appWidgetManager, appWidgetIds, WidgetStyleId.VINYL_TURNTABLE)
    }
}

class WidgetNeonCyanProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        SonanceMusicWidgetProvider.updateProviderWidgets(context, appWidgetManager, appWidgetIds, WidgetStyleId.NEON_CYAN)
    }
}

class WidgetMinimalLightProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        SonanceMusicWidgetProvider.updateProviderWidgets(context, appWidgetManager, appWidgetIds, WidgetStyleId.MINIMAL_LIGHT)
    }
}

class WidgetGoldLuxeProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        SonanceMusicWidgetProvider.updateProviderWidgets(context, appWidgetManager, appWidgetIds, WidgetStyleId.GOLD_LUXE)
    }
}

class WidgetSquareMiniProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        SonanceMusicWidgetProvider.updateProviderWidgets(context, appWidgetManager, appWidgetIds, WidgetStyleId.SQUARE_MINI)
    }
}

class WidgetWaveformProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        SonanceMusicWidgetProvider.updateProviderWidgets(context, appWidgetManager, appWidgetIds, WidgetStyleId.WAVEFORM_STRIP)
    }
}

class WidgetSunsetCardProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        SonanceMusicWidgetProvider.updateProviderWidgets(context, appWidgetManager, appWidgetIds, WidgetStyleId.SUNSET_CARD)
    }
}

class WidgetAmoledBlackProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        SonanceMusicWidgetProvider.updateProviderWidgets(context, appWidgetManager, appWidgetIds, WidgetStyleId.AMOLED_BLACK)
    }
}

class WidgetTitaniumProProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        SonanceMusicWidgetProvider.updateProviderWidgets(context, appWidgetManager, appWidgetIds, WidgetStyleId.TITANIUM_PRO_DECK)
    }
}

class WidgetAuroraGlassProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        SonanceMusicWidgetProvider.updateProviderWidgets(context, appWidgetManager, appWidgetIds, WidgetStyleId.AURORA_GLASS_BAR)
    }
}

class WidgetCrystalLyricProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        SonanceMusicWidgetProvider.updateProviderWidgets(context, appWidgetManager, appWidgetIds, WidgetStyleId.CRYSTAL_LYRIC_CARD)
    }
}

class WidgetRoyalRubyProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        SonanceMusicWidgetProvider.updateProviderWidgets(context, appWidgetManager, appWidgetIds, WidgetStyleId.ROYAL_RUBY_VINYL)
    }
}

class WidgetStudioMasterProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        SonanceMusicWidgetProvider.updateProviderWidgets(context, appWidgetManager, appWidgetIds, WidgetStyleId.STUDIO_PRO_MASTER)
    }
}
