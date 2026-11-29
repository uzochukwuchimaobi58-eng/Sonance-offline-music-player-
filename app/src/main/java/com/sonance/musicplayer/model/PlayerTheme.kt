package com.sonance.musicplayer.model

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import com.sonance.musicplayer.R
import kotlinx.serialization.Serializable

@Serializable
enum class PlayerTheme(
    val idStr: String,
    val displayName: String,
    val subtitle: String,
    val isProOnly: Boolean,
    val previewTopColor: Color,
    val previewBottomColor: Color,
    val previewAccentColor: Color,
    @DrawableRes val previewDrawableRes: Int
) {
    // 5 Free Player Themes (users can freely switch among these 5)
    CLASSIC(
        idStr = "classic",
        displayName = "Classic Studio",
        subtitle = "Signature dark hi-fi player",
        isProOnly = false,
        previewTopColor = Color(0xFF141821),
        previewBottomColor = Color(0xFF0A0D12),
        previewAccentColor = Color(0xFF22C55E),
        previewDrawableRes = R.drawable.img_theme_dark_amoled
    ),
    PALM_DUSK(
        idStr = "palm-dusk",
        displayName = "Palm Dusk",
        subtitle = "Atmospheric dusk glass card",
        isProOnly = false,
        previewTopColor = Color(0xFF6B8A8E),
        previewBottomColor = Color(0xFF3E5255),
        previewAccentColor = Color(0xFFE2E8F0),
        previewDrawableRes = R.drawable.preview_theme_palm_dusk
    ),
    EMERALD_ARC(
        idStr = "emerald-arc",
        displayName = "Emerald Arc",
        subtitle = "Arched cover with curved arc slider",
        isProOnly = false,
        previewTopColor = Color(0xFF152923),
        previewBottomColor = Color(0xFF111315),
        previewAccentColor = Color(0xFF22C55E),
        previewDrawableRes = R.drawable.preview_theme_emerald_arc
    ),
    STUDIO_PIANO(
        idStr = "studio-piano",
        displayName = "Studio Piano",
        subtitle = "Acoustic focus with lyrics drawer",
        isProOnly = false,
        previewTopColor = Color(0xFF9CA3AF),
        previewBottomColor = Color(0xFF27272A),
        previewAccentColor = Color(0xFFEF4444),
        previewDrawableRes = R.drawable.preview_theme_studio_piano
    ),
    VIOLET_PULSE(
        idStr = "violet-pulse",
        displayName = "Violet Pulse",
        subtitle = "Neon purple halo & aurora wave",
        isProOnly = false,
        previewTopColor = Color(0xFF5B21B6),
        previewBottomColor = Color(0xFF160B28),
        previewAccentColor = Color(0xFFA855F7),
        previewDrawableRes = R.drawable.preview_theme_violet_pulse
    ),

    // 12 PRO Player Themes
    GOLD_LUXE(
        idStr = "gold-luxe",
        displayName = "Gold Noir Luxe",
        subtitle = "Obsidian wave & molten gold halo",
        isProOnly = true,
        previewTopColor = Color(0xFF261D0B),
        previewBottomColor = Color(0xFF0A0908),
        previewAccentColor = Color(0xFFF59E0B),
        previewDrawableRes = R.drawable.preview_theme_gold_luxe
    ),
    MONOCHROME_GLASS(
        idStr = "monochrome-glass",
        displayName = "Monochrome Frame",
        subtitle = "Editorial B&W framed glass",
        isProOnly = true,
        previewTopColor = Color(0xFF52525B),
        previewBottomColor = Color(0xFF27272A),
        previewAccentColor = Color(0xFFF4F4F5),
        previewDrawableRes = R.drawable.preview_theme_monochrome_glass
    ),
    MOUNTAIN_TAUPE(
        idStr = "mountain-taupe",
        displayName = "Mountain Taupe",
        subtitle = "Warm taupe card with volume bar",
        isProOnly = true,
        previewTopColor = Color(0xFFA8A29E),
        previewBottomColor = Color(0xFF4A403B),
        previewAccentColor = Color(0xFFFFFFFF),
        previewDrawableRes = R.drawable.preview_theme_mountain_taupe
    ),
    COBALT_BLOSSOM(
        idStr = "cobalt-blossom",
        displayName = "Cobalt Blossom",
        subtitle = "Royal blue gradient & lyric quote",
        isProOnly = true,
        previewTopColor = Color(0xFF2563EB),
        previewBottomColor = Color(0xFF1E3A8A),
        previewAccentColor = Color(0xFF93C5FD),
        previewDrawableRes = R.drawable.preview_theme_cobalt_blossom
    ),
    SUNSET_PILL(
        idStr = "sunset-pill",
        displayName = "Sunset Pill",
        subtitle = "Amber twilight with pill scrubber",
        isProOnly = true,
        previewTopColor = Color(0xFF7C4D6D),
        previewBottomColor = Color(0xFF8C5230),
        previewAccentColor = Color(0xFFFDBA74),
        previewDrawableRes = R.drawable.preview_theme_sunset_pill
    ),
    AUTUMN_GLASS(
        idStr = "autumn-glass",
        displayName = "Autumn Frosted",
        subtitle = "Amber bokeh frosted lyrics card",
        isProOnly = true,
        previewTopColor = Color(0xFF92400E),
        previewBottomColor = Color(0xFF2B1B0C),
        previewAccentColor = Color(0xFFFBBF24),
        previewDrawableRes = R.drawable.preview_theme_autumn_glass
    ),
    ALPINE_OLIVE(
        idStr = "alpine-olive",
        displayName = "Alpine Olive",
        subtitle = "Valley horizon fading to moss",
        isProOnly = true,
        previewTopColor = Color(0xFF3B6E8C),
        previewBottomColor = Color(0xFF293018),
        previewAccentColor = Color(0xFFA3E635),
        previewDrawableRes = R.drawable.preview_theme_alpine_olive
    ),
    TAUPE_ASYMMETRIC(
        idStr = "taupe-asymmetric",
        displayName = "Taupe Asymmetric",
        subtitle = "Editorial diagonal-curved art card",
        isProOnly = true,
        previewTopColor = Color(0xFFD6CCC2),
        previewBottomColor = Color(0xFF8D7B74),
        previewAccentColor = Color(0xFF3A261E),
        previewDrawableRes = R.drawable.preview_theme_taupe_asymmetric
    ),
    LIQUID_CHROME(
        idStr = "liquid-chrome",
        displayName = "Liquid Chrome",
        subtitle = "Iridescent foil & crisp white glass",
        isProOnly = true,
        previewTopColor = Color(0xFFF4A7C6),
        previewBottomColor = Color(0xFF5D70B8),
        previewAccentColor = Color(0xFF111827),
        previewDrawableRes = R.drawable.preview_theme_liquid_chrome
    ),
    BLUSH_ARCH(
        idStr = "blush-arch",
        displayName = "Blush Arch",
        subtitle = "Pastel rose card with circular crest",
        isProOnly = true,
        previewTopColor = Color(0xFFF9D5DB),
        previewBottomColor = Color(0xFFD4A7AC),
        previewAccentColor = Color(0xFFFFFFFF),
        previewDrawableRes = R.drawable.preview_theme_blush_arch
    ),
    SYNTHWAVE_RING(
        idStr = "synthwave-ring",
        displayName = "Synthwave Ring",
        subtitle = "Neon spectrum halo & vinyl ring",
        isProOnly = true,
        previewTopColor = Color(0xFFE11D48),
        previewBottomColor = Color(0xFF311042),
        previewAccentColor = Color(0xFFF43F5E),
        previewDrawableRes = R.drawable.preview_theme_synthwave_ring
    ),
    PAMPAS_CREAM(
        idStr = "pampas-cream",
        displayName = "Pampas Cream",
        subtitle = "Sunlit serif card & warm linen",
        isProOnly = true,
        previewTopColor = Color(0xFFF5ECD7),
        previewBottomColor = Color(0xFFD2B48C),
        previewAccentColor = Color(0xFF8B5E2B),
        previewDrawableRes = R.drawable.preview_theme_pampas_cream
    );

    companion object {
        fun fromId(id: String?): PlayerTheme {
            return entries.firstOrNull { it.idStr == id } ?: CLASSIC
        }
    }
}
