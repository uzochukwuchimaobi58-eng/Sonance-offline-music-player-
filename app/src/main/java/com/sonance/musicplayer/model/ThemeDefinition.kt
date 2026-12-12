package com.sonance.musicplayer.model

import androidx.compose.ui.graphics.Color
import com.sonance.musicplayer.R

data class CardTheme(
    val bg: Color,
    val text: Color,
    val iconColor: Color
)

data class ThemeConfig(
    val theme: AppTheme,
    val isDark: Boolean,
    val accentColor: Color,
    val bgCanvas: Color,
    val headerBg: Color,
    val headerBorder: Color,
    val miniPlayerBg: Color,
    val miniPlayerBorder: Color,
    val sidebarBg: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val cardBorder: Color,
    val libraryCard: CardTheme,
    val folderCard: CardTheme,
    val favoriteCard: CardTheme,
    val recentPlayCard: CardTheme,
    val recentAddCard: CardTheme,
    val mostPlayCard: CardTheme,
    val shuffleFabBg: Color,
    val coverDrawableRes: Int? = null,
    val previewTag: String = "TEMPLATE",
    val styleDescription: String = ""
)

object ThemeRepository {
    private val darkAmoled = ThemeConfig(
        theme = AppTheme.DARK_AMOLED,
        isDark = true,
        accentColor = Color(0xFF22C55E),
        bgCanvas = Color(0xFF0F1014),
        headerBg = Color(0xFF14161C),
        headerBorder = Color(0xFF222630),
        miniPlayerBg = Color(0xFF14161C),
        miniPlayerBorder = Color(0xFF222630),
        sidebarBg = Color(0xFF14161C),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFFA1A1AA),
        cardBorder = Color.Transparent,
        libraryCard = CardTheme(Color(0xFF2555B4), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFF2E7D5B), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFBE2A56), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF2E7D5B), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF1A6B73), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF6B3A82), Color.White, Color.White),
        shuffleFabBg = Color(0xFF22C55E),
        coverDrawableRes = R.drawable.img_theme_dark_amoled_1790411841984,
        previewTag = "AMOLED DARK",
        styleDescription = "Deep obsidian black with ambient glowing amber acoustics"
    )

    private val darkSlate = ThemeConfig(
        theme = AppTheme.DARK_SLATE,
        isDark = true,
        accentColor = Color(0xFF06B6D4),
        bgCanvas = Color(0xFF0F172A),
        headerBg = Color(0xFF0F172A),
        headerBorder = Color(0xFF1E293B),
        miniPlayerBg = Color(0xFF0B1120),
        miniPlayerBorder = Color(0xFF1E293B),
        sidebarBg = Color(0xFF0F172A),
        textPrimary = Color(0xFFF8FAFC),
        textSecondary = Color(0xFF94A3B8),
        cardBorder = Color(0x2638BDF8),
        libraryCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFF0F766E), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFF0369A1), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0891B2), Color.White, Color(0xFF0891B2)),
        recentAddCard = CardTheme(Color(0xFF059669), Color.White, Color(0xFF059669)),
        mostPlayCard = CardTheme(Color(0xFF4F46E5), Color.White, Color.White),
        shuffleFabBg = Color(0xFF06B6D4)
    )

    private val cyberpunk = ThemeConfig(
        theme = AppTheme.CYBERPUNK,
        isDark = true,
        accentColor = Color(0xFFF43F5E),
        bgCanvas = Color(0xFF1A0826),
        headerBg = Color(0xFF1F092E),
        headerBorder = Color(0xFF3B0764),
        miniPlayerBg = Color(0xFF160522),
        miniPlayerBorder = Color(0xFF3B0764),
        sidebarBg = Color(0xFF1F092E),
        textPrimary = Color.White,
        textSecondary = Color(0xFFD8B4FE),
        cardBorder = Color(0x33F43F5E),
        libraryCard = CardTheme(Color(0xFFEC4899), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFD946EF), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFF43F5E), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF06B6D4), Color.White, Color(0xFF06B6D4)),
        recentAddCard = CardTheme(Color(0xFF10B981), Color.White, Color(0xFF10B981)),
        mostPlayCard = CardTheme(Color(0xFF8B5CF6), Color.White, Color.White),
        shuffleFabBg = Color(0xFFF43F5E)
    )

    private val midnightBlue = ThemeConfig(
        theme = AppTheme.MIDNIGHT_BLUE,
        isDark = true,
        accentColor = Color(0xFF38BDF8),
        bgCanvas = Color(0xFF071529),
        headerBg = Color(0xFF0A1D38),
        headerBorder = Color(0xFF1E3A8A),
        miniPlayerBg = Color(0xFF061324),
        miniPlayerBorder = Color(0xFF1E3A8A),
        sidebarBg = Color(0xFF0A1D38),
        textPrimary = Color.White,
        textSecondary = Color(0xFFBAE6FD),
        cardBorder = Color(0x3338BDF8),
        libraryCard = CardTheme(Color(0xFF2563EB), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFF3B82F6), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0EA5E9), Color.White, Color(0xFF0EA5E9)),
        recentAddCard = CardTheme(Color(0xFF06B6D4), Color.White, Color(0xFF06B6D4)),
        mostPlayCard = CardTheme(Color(0xFF6366F1), Color.White, Color.White),
        shuffleFabBg = Color(0xFF38BDF8)
    )

    private val sunsetWarm = ThemeConfig(
        theme = AppTheme.SUNSET_WARM,
        isDark = true,
        accentColor = Color(0xFFF97316),
        bgCanvas = Color(0xFF24140E),
        headerBg = Color(0xFF2C1810),
        headerBorder = Color(0xFF431407),
        miniPlayerBg = Color(0xFF1C0E08),
        miniPlayerBorder = Color(0xFF431407),
        sidebarBg = Color(0xFF2C1810),
        textPrimary = Color.White,
        textSecondary = Color(0xFFFED7AA),
        cardBorder = Color(0x33F97316),
        libraryCard = CardTheme(Color(0xFFEA580C), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFD97706), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFFC2410C), Color.White, Color(0xFFC2410C)),
        recentAddCard = CardTheme(Color(0xFFCA8A04), Color.White, Color(0xFFCA8A04)),
        mostPlayCard = CardTheme(Color(0xFFB45309), Color.White, Color.White),
        shuffleFabBg = Color(0xFFF97316)
    )

    private val emeraldForest = ThemeConfig(
        theme = AppTheme.EMERALD_FOREST,
        isDark = true,
        accentColor = Color(0xFF10B981),
        bgCanvas = Color(0xFF062217),
        headerBg = Color(0xFF092D1F),
        headerBorder = Color(0xFF064E3B),
        miniPlayerBg = Color(0xFF051F15),
        miniPlayerBorder = Color(0xFF064E3B),
        sidebarBg = Color(0xFF092D1F),
        textPrimary = Color.White,
        textSecondary = Color(0xFFA7F3D0),
        cardBorder = Color(0x3310B981),
        libraryCard = CardTheme(Color(0xFF059669), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFF15803D), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFF047857), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0D9488), Color.White, Color(0xFF0D9488)),
        recentAddCard = CardTheme(Color(0xFF16A34A), Color.White, Color(0xFF16A34A)),
        mostPlayCard = CardTheme(Color(0xFF0F766E), Color.White, Color.White),
        shuffleFabBg = Color(0xFF10B981)
    )

    private val crimsonRuby = ThemeConfig(
        theme = AppTheme.CRIMSON_RUBY,
        isDark = true,
        accentColor = Color(0xFFF43F5E),
        bgCanvas = Color(0xFF240914),
        headerBg = Color(0xFF2D0C19),
        headerBorder = Color(0xFF4C0519),
        miniPlayerBg = Color(0xFF1F0611),
        miniPlayerBorder = Color(0xFF4C0519),
        sidebarBg = Color(0xFF2D0C19),
        textPrimary = Color.White,
        textSecondary = Color(0xFFFECDD3),
        cardBorder = Color(0x33F43F5E),
        libraryCard = CardTheme(Color(0xFFBE123C), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFF9F1239), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF881337), Color.White, Color(0xFF881337)),
        recentAddCard = CardTheme(Color(0xFFDB2777), Color.White, Color(0xFFDB2777)),
        mostPlayCard = CardTheme(Color(0xFF9D174D), Color.White, Color.White),
        shuffleFabBg = Color(0xFFF43F5E)
    )

    private val goldenLuxury = ThemeConfig(
        theme = AppTheme.GOLDEN_LUXURY,
        isDark = true,
        accentColor = Color(0xFFFBBF24),
        bgCanvas = Color(0xFF1C180E),
        headerBg = Color(0xFF252012),
        headerBorder = Color(0xFF451A03),
        miniPlayerBg = Color(0xFF18150A),
        miniPlayerBorder = Color(0xFF451A03),
        sidebarBg = Color(0xFF252012),
        textPrimary = Color.White,
        textSecondary = Color(0xFFFEF08A),
        cardBorder = Color(0x33FBBF24),
        libraryCard = CardTheme(Color(0xFFCA8A04), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFB45309), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFD97706), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFFA16207), Color.White, Color(0xFFA16207)),
        recentAddCard = CardTheme(Color(0xFF854D0E), Color.White, Color(0xFF854D0E)),
        mostPlayCard = CardTheme(Color(0xFF713F12), Color.White, Color.White),
        shuffleFabBg = Color(0xFFFBBF24)
    )

    private val lightMinimal = ThemeConfig(
        theme = AppTheme.LIGHT_MINIMAL,
        isDark = false,
        accentColor = Color(0xFF2563EB),
        bgCanvas = Color(0xFFF4F5F8),
        headerBg = Color.White,
        headerBorder = Color(0xFFE2E8F0),
        miniPlayerBg = Color.White,
        miniPlayerBorder = Color(0xFFE2E8F0),
        sidebarBg = Color.White,
        textPrimary = Color(0xFF0F172A),
        textSecondary = Color(0xFF64748B),
        cardBorder = Color(0x0F000000),
        libraryCard = CardTheme(Color(0xFF3B82F6), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFF97316), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFF43F5E), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF06B6D4), Color.White, Color(0xFF06B6D4)),
        recentAddCard = CardTheme(Color(0xFF10B981), Color.White, Color(0xFF10B981)),
        mostPlayCard = CardTheme(Color(0xFF8B5CF6), Color.White, Color.White),
        shuffleFabBg = Color(0xFF2563EB)
    )

    private val royalAmethyst = ThemeConfig(
        theme = AppTheme.ROYAL_AMETHYST,
        isDark = true,
        accentColor = Color(0xFFD946EF),
        bgCanvas = Color(0xFF140722),
        headerBg = Color(0xFF1B0B2E),
        headerBorder = Color(0xFF38125E),
        miniPlayerBg = Color(0xFF120520),
        miniPlayerBorder = Color(0xFF38125E),
        sidebarBg = Color(0xFF1B0B2E),
        textPrimary = Color(0xFFFAF5FF),
        textSecondary = Color(0xFFD8B4FE),
        cardBorder = Color(0x33D946EF),
        libraryCard = CardTheme(Color(0xFF9333EA), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFC026D3), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE879F9), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFFA855F7), Color.White, Color(0xFFA855F7)),
        recentAddCard = CardTheme(Color(0xFF7E22CE), Color.White, Color(0xFF7E22CE)),
        mostPlayCard = CardTheme(Color(0xFFD946EF), Color.White, Color.White),
        shuffleFabBg = Color(0xFFD946EF)
    )

    private val auroraBorealis = ThemeConfig(
        theme = AppTheme.AURORA_BOREALIS,
        isDark = true,
        accentColor = Color(0xFF00F5D4),
        bgCanvas = Color(0xFF061521),
        headerBg = Color(0xFF0A2234),
        headerBorder = Color(0xFF13415C),
        miniPlayerBg = Color(0xFF05111B),
        miniPlayerBorder = Color(0xFF13415C),
        sidebarBg = Color(0xFF0A2234),
        textPrimary = Color(0xFFF0FDFA),
        textSecondary = Color(0xFF99F6E4),
        cardBorder = Color(0x3300F5D4),
        libraryCard = CardTheme(Color(0xFF0D9488), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFF14B8A6), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF06B6D4), Color.White, Color(0xFF06B6D4)),
        recentAddCard = CardTheme(Color(0xFF10B981), Color.White, Color(0xFF10B981)),
        mostPlayCard = CardTheme(Color(0xFF2DD4BF), Color.White, Color.White),
        shuffleFabBg = Color(0xFF00F5D4)
    )

    private val carbonTitanium = ThemeConfig(
        theme = AppTheme.CARBON_TITANIUM,
        isDark = true,
        accentColor = Color(0xFFF59E0B),
        bgCanvas = Color(0xFF111215),
        headerBg = Color(0xFF181A1F),
        headerBorder = Color(0xFF2C313A),
        miniPlayerBg = Color(0xFF0F1013),
        miniPlayerBorder = Color(0xFF2C313A),
        sidebarBg = Color(0xFF181A1F),
        textPrimary = Color(0xFFF1F5F9),
        textSecondary = Color(0xFF94A3B8),
        cardBorder = Color(0x33F59E0B),
        libraryCard = CardTheme(Color(0xFF475569), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFF334155), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFD97706), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF64748B), Color.White, Color(0xFF64748B)),
        recentAddCard = CardTheme(Color(0xFFF59E0B), Color.White, Color(0xFFF59E0B)),
        mostPlayCard = CardTheme(Color(0xFFB45309), Color.White, Color.White),
        shuffleFabBg = Color(0xFFF59E0B)
    )

    private val roseGoldLuxe = ThemeConfig(
        theme = AppTheme.ROSE_GOLD_LUXE,
        isDark = true,
        accentColor = Color(0xFFFB7185),
        bgCanvas = Color(0xFF1C0E14),
        headerBg = Color(0xFF28141D),
        headerBorder = Color(0xFF4C2033),
        miniPlayerBg = Color(0xFF170B10),
        miniPlayerBorder = Color(0xFF4C2033),
        sidebarBg = Color(0xFF28141D),
        textPrimary = Color(0xFFFFF1F2),
        textSecondary = Color(0xFFFECDD3),
        cardBorder = Color(0x33FB7185),
        libraryCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFBE123C), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFFB7185), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFFF43F5E), Color.White, Color(0xFFF43F5E)),
        recentAddCard = CardTheme(Color(0xFFFDA4AF), Color.Black, Color(0xFFFDA4AF)),
        mostPlayCard = CardTheme(Color(0xFF9F1239), Color.White, Color.White),
        shuffleFabBg = Color(0xFFFB7185)
    )

    private val neonMatrix = ThemeConfig(
        theme = AppTheme.NEON_MATRIX,
        isDark = true,
        accentColor = Color(0xFF22C55E),
        bgCanvas = Color(0xFF07110A),
        headerBg = Color(0xFF0D1C12),
        headerBorder = Color(0xFF163E24),
        miniPlayerBg = Color(0xFF050E07),
        miniPlayerBorder = Color(0xFF163E24),
        sidebarBg = Color(0xFF0D1C12),
        textPrimary = Color(0xFFDCFCE7),
        textSecondary = Color(0xFF86EFAC),
        cardBorder = Color(0x3322C55E),
        libraryCard = CardTheme(Color(0xFF15803D), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFF166534), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFF22C55E), Color.Black, Color.Black),
        recentPlayCard = CardTheme(Color(0xFF4ADE80), Color.Black, Color(0xFF4ADE80)),
        recentAddCard = CardTheme(Color(0xFF10B981), Color.White, Color(0xFF10B981)),
        mostPlayCard = CardTheme(Color(0xFF059669), Color.White, Color.White),
        shuffleFabBg = Color(0xFF22C55E)
    )

    private val frostedGlass = ThemeConfig(
        theme = AppTheme.FROSTED_GLASS,
        isDark = true,
        accentColor = Color(0xFFE2E8F0),
        bgCanvas = Color(0xFF1E2124),
        headerBg = Color(0xFF181A1D),
        headerBorder = Color(0x66FFFFFF),
        miniPlayerBg = Color(0xFF1A1C1E),
        miniPlayerBorder = Color(0x44FFFFFF),
        sidebarBg = Color(0xFF181A1D),
        textPrimary = Color.White,
        textSecondary = Color(0xFFA0AEC0),
        cardBorder = Color(0x44FFFFFF),
        libraryCard = CardTheme(Color(0xFF4A5568), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFF718096), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE2E8F0), Color.Black, Color.Black),
        recentPlayCard = CardTheme(Color(0xFF4A5568), Color.White, Color(0xFFE2E8F0)),
        recentAddCard = CardTheme(Color(0xFF2D3748), Color.White, Color(0xFFE2E8F0)),
        mostPlayCard = CardTheme(Color(0xFF4A5568), Color.White, Color.White),
        shuffleFabBg = Color(0xFFE2E8F0)
    )

    private val crimsonCountdown = ThemeConfig(
        theme = AppTheme.CRIMSON_COUNTDOWN,
        isDark = true,
        accentColor = Color(0xFFEF4444),
        bgCanvas = Color(0xFF1A0507),
        headerBg = Color(0xFF2B090E),
        headerBorder = Color(0xFF5B101D),
        miniPlayerBg = Color(0xFF180507),
        miniPlayerBorder = Color(0xFF5B101D),
        sidebarBg = Color(0xFF2B090E),
        textPrimary = Color(0xFFFFF1F2),
        textSecondary = Color(0xFFFECDD3),
        cardBorder = Color(0x33EF4444),
        libraryCard = CardTheme(Color(0xFFDC2626), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFB91C1C), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFEF4444), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF991B1B), Color.White, Color(0xFFEF4444)),
        recentAddCard = CardTheme(Color(0xFF7F1D1D), Color.White, Color(0xFFEF4444)),
        mostPlayCard = CardTheme(Color(0xFFDC2626), Color.White, Color.White),
        shuffleFabBg = Color(0xFFEF4444),
        coverDrawableRes = R.drawable.img_template_vinyl_retro,
        previewTag = "RED GRADIENT",
        styleDescription = "Deep crimson red gradient with analog vinyl grooves"
    )

    private val monochromeSpoke = ThemeConfig(
        theme = AppTheme.MONOCHROME_SPOKE,
        isDark = true,
        accentColor = Color(0xFF38BDF8),
        bgCanvas = Color(0xFF121316),
        headerBg = Color(0xFF181A1F),
        headerBorder = Color(0xFF2C3038),
        miniPlayerBg = Color(0xFF101114),
        miniPlayerBorder = Color(0xFF2C3038),
        sidebarBg = Color(0xFF181A1F),
        textPrimary = Color.White,
        textSecondary = Color(0xFF94A3B8),
        cardBorder = Color(0x3338BDF8),
        libraryCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFF334155), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFEF4444), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0369A1), Color.White, Color(0xFF38BDF8)),
        recentAddCard = CardTheme(Color(0xFF075985), Color.White, Color(0xFF38BDF8)),
        mostPlayCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        shuffleFabBg = Color(0xFF38BDF8)
    )

    private val emeraldArc = ThemeConfig(
        theme = AppTheme.EMERALD_ARC,
        isDark = true,
        accentColor = Color(0xFF10B981),
        bgCanvas = Color(0xFF06140E),
        headerBg = Color(0xFF0A2319),
        headerBorder = Color(0xFF134E36),
        miniPlayerBg = Color(0xFF040E0A),
        miniPlayerBorder = Color(0xFF134E36),
        sidebarBg = Color(0xFF0A2319),
        textPrimary = Color(0xFFECFDF5),
        textSecondary = Color(0xFF6EE7B7),
        cardBorder = Color(0x3310B981),
        libraryCard = CardTheme(Color(0xFF059669), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFF047857), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFF10B981), Color.Black, Color.Black),
        recentPlayCard = CardTheme(Color(0xFF065F46), Color.White, Color(0xFF10B981)),
        recentAddCard = CardTheme(Color(0xFF064E3B), Color.White, Color(0xFF10B981)),
        mostPlayCard = CardTheme(Color(0xFF059669), Color.White, Color.White),
        shuffleFabBg = Color(0xFF10B981)
    )

    private val studioPiano = ThemeConfig(
        theme = AppTheme.STUDIO_PIANO,
        isDark = true,
        accentColor = Color(0xFFF43F5E),
        bgCanvas = Color(0xFF18181B),
        headerBg = Color(0xFF27272A),
        headerBorder = Color(0xFF3F3F46),
        miniPlayerBg = Color(0xFF121214),
        miniPlayerBorder = Color(0xFF3F3F46),
        sidebarBg = Color(0xFF27272A),
        textPrimary = Color.White,
        textSecondary = Color(0xFFA1A1AA),
        cardBorder = Color(0x33F43F5E),
        libraryCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFF52525B), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFF43F5E), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFFBE123C), Color.White, Color(0xFFF43F5E)),
        recentAddCard = CardTheme(Color(0xFF9F1239), Color.White, Color(0xFFF43F5E)),
        mostPlayCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        shuffleFabBg = Color(0xFFF43F5E),
        coverDrawableRes = R.drawable.img_theme_studio_piano,
        previewTag = "ACOUSTIC PIANO",
        styleDescription = "Dancing Girl studio acoustic piano keys"
    )

    private val autumnBokeh = ThemeConfig(
        theme = AppTheme.AUTUMN_BOKEH,
        isDark = true,
        accentColor = Color(0xFFF59E0B),
        bgCanvas = Color(0xFF1C1308),
        headerBg = Color(0xFF2E1F0D),
        headerBorder = Color(0xFF573B18),
        miniPlayerBg = Color(0xFF160F06),
        miniPlayerBorder = Color(0xFF573B18),
        sidebarBg = Color(0xFF2E1F0D),
        textPrimary = Color(0xFFFEF3C7),
        textSecondary = Color(0xFFFDE68A),
        cardBorder = Color(0x33F59E0B),
        libraryCard = CardTheme(Color(0xFFD97706), Color.Black, Color.Black),
        folderCard = CardTheme(Color(0xFFB45309), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFF59E0B), Color.Black, Color.Black),
        recentPlayCard = CardTheme(Color(0xFF92400E), Color.White, Color(0xFFF59E0B)),
        recentAddCard = CardTheme(Color(0xFF78350F), Color.White, Color(0xFFF59E0B)),
        mostPlayCard = CardTheme(Color(0xFFD97706), Color.Black, Color.Black),
        shuffleFabBg = Color(0xFFF59E0B),
        coverDrawableRes = R.drawable.img_theme_autumn_leaves,
        previewTag = "AUTUMN LEAVES",
        styleDescription = "Golden autumn leaves and warm amber bokeh"
    )

    private val rockPlaylist = ThemeConfig(
        theme = AppTheme.ROCK_PLAYLIST,
        isDark = true,
        accentColor = Color(0xFFF8FAFC),
        bgCanvas = Color(0xFF0F0F12),
        headerBg = Color(0xFF18181D),
        headerBorder = Color(0xFF33333D),
        miniPlayerBg = Color(0xFF0A0A0D),
        miniPlayerBorder = Color(0xFF33333D),
        sidebarBg = Color(0xFF18181D),
        textPrimary = Color.White,
        textSecondary = Color(0xFF94A3B8),
        cardBorder = Color(0x44FFFFFF),
        libraryCard = CardTheme(Color(0xFF334155), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFF1E293B), Color.White, Color.White),
        favoriteCard = CardTheme(Color.White, Color.Black, Color.Black),
        recentPlayCard = CardTheme(Color(0xFF475569), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF0F172A), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF334155), Color.White, Color.White),
        shuffleFabBg = Color.White,
        coverDrawableRes = R.drawable.img_theme_rock_violin,
        previewTag = "ROCK VIOLIN",
        styleDescription = "Dark rock music stage with violin aesthetics"
    )

    private val mountainBlur = ThemeConfig(
        theme = AppTheme.MOUNTAIN_BLUR,
        isDark = true,
        accentColor = Color(0xFF94A3B8),
        bgCanvas = Color(0xFF1E2024),
        headerBg = Color(0xFF272A30),
        headerBorder = Color(0xFF3C414A),
        miniPlayerBg = Color(0xFF17191C),
        miniPlayerBorder = Color(0xFF3C414A),
        sidebarBg = Color(0xFF272A30),
        textPrimary = Color.White,
        textSecondary = Color(0xFF94A3B8),
        cardBorder = Color(0x3394A3B8),
        libraryCard = CardTheme(Color(0xFF475569), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFF334155), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFCBD5E1), Color.Black, Color.Black),
        recentPlayCard = CardTheme(Color(0xFF64748B), Color.White, Color(0xFF94A3B8)),
        recentAddCard = CardTheme(Color(0xFF1E293B), Color.White, Color(0xFF94A3B8)),
        mostPlayCard = CardTheme(Color(0xFF475569), Color.White, Color.White),
        shuffleFabBg = Color(0xFF94A3B8),
        coverDrawableRes = R.drawable.img_template_lofi_mountain,
        previewTag = "LO-FI MIST",
        styleDescription = "Starry night alpine mountains with serene moonlit tones"
    )

    private val weeklyBlue = ThemeConfig(
        theme = AppTheme.WEEKLY_BLUE,
        isDark = true,
        accentColor = Color(0xFF3B82F6),
        bgCanvas = Color(0xFF0B132B),
        headerBg = Color(0xFF1C2541),
        headerBorder = Color(0xFF2D3C66),
        miniPlayerBg = Color(0xFF080E20),
        miniPlayerBorder = Color(0xFF2D3C66),
        sidebarBg = Color(0xFF1C2541),
        textPrimary = Color.White,
        textSecondary = Color(0xFF93C5FD),
        cardBorder = Color(0x333B82F6),
        libraryCard = CardTheme(Color(0xFF2563EB), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFF1D4ED8), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFF3B82F6), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF1E40AF), Color.White, Color(0xFF3B82F6)),
        recentAddCard = CardTheme(Color(0xFF172554), Color.White, Color(0xFF3B82F6)),
        mostPlayCard = CardTheme(Color(0xFF2563EB), Color.White, Color.White),
        shuffleFabBg = Color(0xFF3B82F6)
    )

    private val tropicalDusk = ThemeConfig(
        theme = AppTheme.TROPICAL_DUSK,
        isDark = true,
        accentColor = Color(0xFF2DD4BF),
        bgCanvas = Color(0xFF131D20),
        headerBg = Color(0xFF1C2C30),
        headerBorder = Color(0xFF2C444B),
        miniPlayerBg = Color(0xFF0E1618),
        miniPlayerBorder = Color(0xFF2C444B),
        sidebarBg = Color(0xFF1C2C30),
        textPrimary = Color(0xFFF0FDFA),
        textSecondary = Color(0xFF99F6E4),
        cardBorder = Color(0x332DD4BF),
        libraryCard = CardTheme(Color(0xFF0D9488), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFF0F766E), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFF2DD4BF), Color.Black, Color.Black),
        recentPlayCard = CardTheme(Color(0xFF115E59), Color.White, Color(0xFF2DD4BF)),
        recentAddCard = CardTheme(Color(0xFF134E4A), Color.White, Color(0xFF2DD4BF)),
        mostPlayCard = CardTheme(Color(0xFF0D9488), Color.White, Color.White),
        shuffleFabBg = Color(0xFF2DD4BF)
    )

    private val campusSunshine = ThemeConfig(
        theme = AppTheme.CAMPUS_SUNSHINE,
        isDark = true,
        accentColor = Color(0xFFF59E0B),
        bgCanvas = Color(0xFF181B18),
        headerBg = Color(0xFF222922),
        headerBorder = Color(0xFF354235),
        miniPlayerBg = Color(0xFF121412),
        miniPlayerBorder = Color(0xFF354235),
        sidebarBg = Color(0xFF222922),
        textPrimary = Color.White,
        textSecondary = Color(0xFFA7F3D0),
        cardBorder = Color(0x33F59E0B),
        libraryCard = CardTheme(Color(0xFF15803D), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFB45309), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFEF4444), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFFD97706), Color.Black, Color(0xFFF59E0B)),
        recentAddCard = CardTheme(Color(0xFF166534), Color.White, Color(0xFFF59E0B)),
        mostPlayCard = CardTheme(Color(0xFF15803D), Color.White, Color.White),
        shuffleFabBg = Color(0xFFF59E0B)
    )

    private val skyBlossom = ThemeConfig(
        theme = AppTheme.SKY_BLOSSOM,
        isDark = true,
        accentColor = Color(0xFFF472B6),
        bgCanvas = Color(0xFF1F1218),
        headerBg = Color(0xFF331926),
        headerBorder = Color(0xFF5B2240),
        miniPlayerBg = Color(0xFF190C12),
        miniPlayerBorder = Color(0xFF5B2240),
        sidebarBg = Color(0xFF331926),
        textPrimary = Color(0xFFFDF2F8),
        textSecondary = Color(0xFFFBCFE8),
        cardBorder = Color(0x33F472B6),
        libraryCard = CardTheme(Color(0xFFEC4899), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFDB2777), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFF472B6), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFFBE185D), Color.White, Color(0xFFF472B6)),
        recentAddCard = CardTheme(Color(0xFF9D174D), Color.White, Color(0xFFF472B6)),
        mostPlayCard = CardTheme(Color(0xFFEC4899), Color.White, Color.White),
        shuffleFabBg = Color(0xFFF472B6),
        coverDrawableRes = R.drawable.img_theme_pink_pastel,
        previewTag = "PINK MINIMALIST",
        styleDescription = "Soft pastel pink minimalist aesthetic and clean typographic cards"
    )

    private val bohoPampas = ThemeConfig(
        theme = AppTheme.BOHO_PAMPAS,
        isDark = true,
        accentColor = Color(0xFFDB7093),
        bgCanvas = Color(0xFF20161B),
        headerBg = Color(0xFF332029),
        headerBorder = Color(0xFF543444),
        miniPlayerBg = Color(0xFF181014),
        miniPlayerBorder = Color(0xFF543444),
        sidebarBg = Color(0xFF332029),
        textPrimary = Color(0xFFFCE7F3),
        textSecondary = Color(0xFFFBCFE8),
        cardBorder = Color(0x33DB7093),
        libraryCard = CardTheme(Color(0xFFBE185D), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFF9D174D), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFDB7093), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF831843), Color.White, Color(0xFFDB7093)),
        recentAddCard = CardTheme(Color(0xFF500724), Color.White, Color(0xFFDB7093)),
        mostPlayCard = CardTheme(Color(0xFFBE185D), Color.White, Color.White),
        shuffleFabBg = Color(0xFFDB7093)
    )

    private val alpineLake = ThemeConfig(
        theme = AppTheme.ALPINE_LAKE,
        isDark = true,
        accentColor = Color(0xFF38BDF8),
        bgCanvas = Color(0xFF0F1E28),
        headerBg = Color(0xFF162D3D),
        headerBorder = Color(0xFF234760),
        miniPlayerBg = Color(0xFF0B171F),
        miniPlayerBorder = Color(0xFF234760),
        sidebarBg = Color(0xFF162D3D),
        textPrimary = Color.White,
        textSecondary = Color(0xFFBAE6FD),
        cardBorder = Color(0x3338BDF8),
        libraryCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFF0369A1), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFF38BDF8), Color.Black, Color.Black),
        recentPlayCard = CardTheme(Color(0xFF075985), Color.White, Color(0xFF38BDF8)),
        recentAddCard = CardTheme(Color(0xFF0C4A6E), Color.White, Color(0xFF38BDF8)),
        mostPlayCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        shuffleFabBg = Color(0xFF38BDF8)
    )

    private val synthwaveNeon = ThemeConfig(
        theme = AppTheme.SYNTHWAVE_NEON,
        isDark = true,
        accentColor = Color(0xFFEC4899),
        bgCanvas = Color(0xFF180A22),
        headerBg = Color(0xFF2A103D),
        headerBorder = Color(0xFF4C1D6F),
        miniPlayerBg = Color(0xFF12071A),
        miniPlayerBorder = Color(0xFF4C1D6F),
        sidebarBg = Color(0xFF2A103D),
        textPrimary = Color(0xFFFDF2F8),
        textSecondary = Color(0xFFF472B6),
        cardBorder = Color(0x33EC4899),
        libraryCard = CardTheme(Color(0xFFC026D3), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFF9333EA), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFEC4899), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFFA21CAF), Color.White, Color(0xFFEC4899)),
        recentAddCard = CardTheme(Color(0xFF701A75), Color.White, Color(0xFFEC4899)),
        mostPlayCard = CardTheme(Color(0xFFC026D3), Color.White, Color.White),
        shuffleFabBg = Color(0xFFEC4899),
        coverDrawableRes = R.drawable.img_template_synthwave,
        previewTag = "NEON GRID",
        styleDescription = "Retro 80s neon grid with laser audio waveforms"
    )

    private val sunsetOcean = ThemeConfig(
        theme = AppTheme.SUNSET_OCEAN,
        isDark = true,
        accentColor = Color(0xFFF97316),
        bgCanvas = Color(0xFF1E1015),
        headerBg = Color(0xFF311520),
        headerBorder = Color(0xFF562337),
        miniPlayerBg = Color(0xFF170C10),
        miniPlayerBorder = Color(0xFF562337),
        sidebarBg = Color(0xFF311520),
        textPrimary = Color(0xFFFFF7ED),
        textSecondary = Color(0xFFFED7AA),
        cardBorder = Color(0x33F97316),
        libraryCard = CardTheme(Color(0xFFEA580C), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFC2410C), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFF97316), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF9A3412), Color.White, Color(0xFFF97316)),
        recentAddCard = CardTheme(Color(0xFF7C2D12), Color.White, Color(0xFFF97316)),
        mostPlayCard = CardTheme(Color(0xFFEA580C), Color.White, Color.White),
        shuffleFabBg = Color(0xFFF97316),
        coverDrawableRes = R.drawable.img_template_sunset_chill,
        previewTag = "SUNSET CHILL",
        styleDescription = "Warm twilight gradient with coastal lo-fi ambiance"
    )

    private val liquidChrome = ThemeConfig(
        theme = AppTheme.LIQUID_CHROME,
        isDark = true,
        accentColor = Color(0xFFD946EF),
        bgCanvas = Color(0xFF140D24),
        headerBg = Color(0xFF22153D),
        headerBorder = Color(0xFF3F276D),
        miniPlayerBg = Color(0xFF0F091B),
        miniPlayerBorder = Color(0xFF3F276D),
        sidebarBg = Color(0xFF22153D),
        textPrimary = Color.White,
        textSecondary = Color(0xFFE9D5FF),
        cardBorder = Color(0x33D946EF),
        libraryCard = CardTheme(Color(0xFFC026D3), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFF7C3AED), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFD946EF), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFFA855F7), Color.White, Color(0xFFD946EF)),
        recentAddCard = CardTheme(Color(0xFF6B21A8), Color.White, Color(0xFFD946EF)),
        mostPlayCard = CardTheme(Color(0xFFC026D3), Color.White, Color.White),
        shuffleFabBg = Color(0xFFD946EF)
    )

    private val romanticDreams = ThemeConfig(
        theme = AppTheme.ROMANTIC_DREAMS,
        isDark = true,
        accentColor = Color(0xFFD4A373),
        bgCanvas = Color(0xFF1F1B18),
        headerBg = Color(0xFF2D2722),
        headerBorder = Color(0xFF473E36),
        miniPlayerBg = Color(0xFF181512),
        miniPlayerBorder = Color(0xFF473E36),
        sidebarBg = Color(0xFF2D2722),
        textPrimary = Color(0xFFFAEDCD),
        textSecondary = Color(0xFFD4A373),
        cardBorder = Color(0x33D4A373),
        libraryCard = CardTheme(Color(0xFF3F80C6), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFD18752), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFC6727C), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF5995B8), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF18AD75), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF986EBD), Color.White, Color.White),
        shuffleFabBg = Color(0xFFD4A373),
        coverDrawableRes = R.drawable.img_theme_beige_boho,
        previewTag = "BEIGE MINIMALIST",
        styleDescription = "Warm oat, beige & amber acoustics with cozy earthy vibe"
    )

    private val natureFlower = ThemeConfig(
        theme = AppTheme.NATURE_FLOWER,
        isDark = true,
        accentColor = Color(0xFF4ADE80),
        bgCanvas = Color(0xFF0D1F12),
        headerBg = Color(0xFF142E1C),
        headerBorder = Color(0xFF1E462B),
        miniPlayerBg = Color(0xFF0F2416),
        miniPlayerBorder = Color(0xFF1E462B),
        sidebarBg = Color(0xFF142E1C),
        textPrimary = Color(0xFFF0FDF4),
        textSecondary = Color(0xFF86EFAC),
        cardBorder = Color(0x334ADE80),
        libraryCard = CardTheme(Color(0xFF2563EB), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFD97706), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF16A34A), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF9333EA), Color.White, Color.White),
        shuffleFabBg = Color(0xFF4ADE80),
        coverDrawableRes = R.drawable.img_theme_nature_flower,
        previewTag = "NATURE",
        styleDescription = "Purple bellflowers in fresh dew morning meadow"
    )

    private val animalPets = ThemeConfig(
        theme = AppTheme.ANIMAL_PETS,
        isDark = true,
        accentColor = Color(0xFFFBBF24),
        bgCanvas = Color(0xFF1C1917),
        headerBg = Color(0xFF292524),
        headerBorder = Color(0xFF44403C),
        miniPlayerBg = Color(0xFF1C1917),
        miniPlayerBorder = Color(0xFF44403C),
        sidebarBg = Color(0xFF292524),
        textPrimary = Color(0xFFFEF3C7),
        textSecondary = Color(0xFFFDE68A),
        cardBorder = Color(0x33FBBF24),
        libraryCard = CardTheme(Color(0xFF2563EB), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFD97706), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF16A34A), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF9333EA), Color.White, Color.White),
        shuffleFabBg = Color(0xFFFBBF24),
        coverDrawableRes = R.drawable.img_theme_animal_pets,
        previewTag = "ANIMALS",
        styleDescription = "Playful golden puppy and kitten in sunny grass field"
    )

    private val dandelionSky = ThemeConfig(
        theme = AppTheme.DANDELION_SKY,
        isDark = true,
        accentColor = Color(0xFF38BDF8),
        bgCanvas = Color(0xFF0C1E2E),
        headerBg = Color(0xFF132D44),
        headerBorder = Color(0xFF1E4466),
        miniPlayerBg = Color(0xFF0F2538),
        miniPlayerBorder = Color(0xFF1E4466),
        sidebarBg = Color(0xFF132D44),
        textPrimary = Color(0xFFF0F9FF),
        textSecondary = Color(0xFFBAE6FD),
        cardBorder = Color(0x3338BDF8),
        libraryCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFD97706), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0EA5E9), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF10B981), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF8B5CF6), Color.White, Color.White),
        shuffleFabBg = Color(0xFF38BDF8),
        coverDrawableRes = R.drawable.img_theme_dandelion_sky,
        previewTag = "SKY",
        styleDescription = "Crisp cerulean blue sky with floating white dandelion seeds"
    )

    private val wheatCyan = ThemeConfig(
        theme = AppTheme.WHEAT_CYAN,
        isDark = true,
        accentColor = Color(0xFF22D3EE),
        bgCanvas = Color(0xFF0F2429),
        headerBg = Color(0xFF17353D),
        headerBorder = Color(0xFF244E59),
        miniPlayerBg = Color(0xFF122B31),
        miniPlayerBorder = Color(0xFF244E59),
        sidebarBg = Color(0xFF17353D),
        textPrimary = Color(0xFFECFEFF),
        textSecondary = Color(0xFFA5F3FC),
        cardBorder = Color(0x3322D3EE),
        libraryCard = CardTheme(Color(0xFF0891B2), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFD97706), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF16A34A), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF9333EA), Color.White, Color.White),
        shuffleFabBg = Color(0xFF22D3EE),
        coverDrawableRes = R.drawable.img_theme_wheat_cyan,
        previewTag = "NATURE",
        styleDescription = "Golden wheat stalks swaying gently under bright cyan sky"
    )

    private val marigoldTeal = ThemeConfig(
        theme = AppTheme.MARIGOLD_TEAL,
        isDark = true,
        accentColor = Color(0xFFFACC15),
        bgCanvas = Color(0xFF07232B),
        headerBg = Color(0xFF0B3440),
        headerBorder = Color(0xFF134E5E),
        miniPlayerBg = Color(0xFF092B34),
        miniPlayerBorder = Color(0xFF134E5E),
        sidebarBg = Color(0xFF0B3440),
        textPrimary = Color(0xFFFEFCE8),
        textSecondary = Color(0xFF99F6E4),
        cardBorder = Color(0x33FACC15),
        libraryCard = CardTheme(Color(0xFF0E7490), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFCA8A04), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF10B981), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF9333EA), Color.White, Color.White),
        shuffleFabBg = Color(0xFFFACC15),
        coverDrawableRes = R.drawable.img_theme_marigold_teal,
        previewTag = "BOTANICAL",
        styleDescription = "Dew-kissed golden marigold bloom set against deep ocean teal"
    )

    private val daisyTurquoise = ThemeConfig(
        theme = AppTheme.DAISY_TURQUOISE,
        isDark = true,
        accentColor = Color(0xFF2DD4BF),
        bgCanvas = Color(0xFF0B2421),
        headerBg = Color(0xFF113632),
        headerBorder = Color(0xFF1B524C),
        miniPlayerBg = Color(0xFF0E2C29),
        miniPlayerBorder = Color(0xFF1B524C),
        sidebarBg = Color(0xFF113632),
        textPrimary = Color(0xFFF0FDFA),
        textSecondary = Color(0xFF99F6E4),
        cardBorder = Color(0x332DD4BF),
        libraryCard = CardTheme(Color(0xFF0D9488), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFD97706), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF16A34A), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF9333EA), Color.White, Color.White),
        shuffleFabBg = Color(0xFF2DD4BF),
        coverDrawableRes = R.drawable.img_theme_daisy_turquoise,
        previewTag = "MEADOW",
        styleDescription = "Fresh white daisies nestled in dreamy turquoise meadow grass"
    )

    private val pinkRoses = ThemeConfig(
        theme = AppTheme.PINK_ROSES,
        isDark = true,
        accentColor = Color(0xFFF472B6),
        bgCanvas = Color(0xFF26121A),
        headerBg = Color(0xFF381A26),
        headerBorder = Color(0xFF522839),
        miniPlayerBg = Color(0xFF2E151F),
        miniPlayerBorder = Color(0xFF522839),
        sidebarBg = Color(0xFF381A26),
        textPrimary = Color(0xFFFDF2F8),
        textSecondary = Color(0xFFFBCFE8),
        cardBorder = Color(0x33F472B6),
        libraryCard = CardTheme(Color(0xFF2563EB), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFD97706), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFDB2777), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF16A34A), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF9333EA), Color.White, Color.White),
        shuffleFabBg = Color(0xFFF472B6),
        coverDrawableRes = R.drawable.img_theme_pink_roses,
        previewTag = "FLORAL",
        styleDescription = "Romantic blooming pink roses bathed in warm golden bokeh"
    )

    private val peachBranch = ThemeConfig(
        theme = AppTheme.PEACH_BRANCH,
        isDark = true,
        accentColor = Color(0xFFFB923C),
        bgCanvas = Color(0xFF2B1C14),
        headerBg = Color(0xFF3D281D),
        headerBorder = Color(0xFF593B2B),
        miniPlayerBg = Color(0xFF332117),
        miniPlayerBorder = Color(0xFF593B2B),
        sidebarBg = Color(0xFF3D281D),
        textPrimary = Color(0xFFFFF7ED),
        textSecondary = Color(0xFFFED7AA),
        cardBorder = Color(0x33FB923C),
        libraryCard = CardTheme(Color(0xFF2563EB), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFEA580C), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF16A34A), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF9333EA), Color.White, Color.White),
        shuffleFabBg = Color(0xFFFB923C),
        coverDrawableRes = R.drawable.img_theme_peach_branch,
        previewTag = "MINIMAL",
        styleDescription = "Warm terracotta peach canvas with delicate budding twig"
    )

    private val mistyLake = ThemeConfig(
        theme = AppTheme.MISTY_LAKE,
        isDark = true,
        accentColor = Color(0xFFE879F9),
        bgCanvas = Color(0xFF211A29),
        headerBg = Color(0xFF31263D),
        headerBorder = Color(0xFF473759),
        miniPlayerBg = Color(0xFF281F33),
        miniPlayerBorder = Color(0xFF473759),
        sidebarBg = Color(0xFF31263D),
        textPrimary = Color(0xFFFAF5FF),
        textSecondary = Color(0xFFE9D5FF),
        cardBorder = Color(0x33E879F9),
        libraryCard = CardTheme(Color(0xFF4F46E5), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFD97706), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF10B981), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFFA855F7), Color.White, Color.White),
        shuffleFabBg = Color(0xFFE879F9),
        coverDrawableRes = R.drawable.img_theme_misty_lake,
        previewTag = "SERENE",
        styleDescription = "Pastel lavender dawn over a misty alpine island chapel"
    )

    private val valleyRiver = ThemeConfig(
        theme = AppTheme.VALLEY_RIVER,
        isDark = true,
        accentColor = Color(0xFF34D399),
        bgCanvas = Color(0xFF0D2129),
        headerBg = Color(0xFF14323D),
        headerBorder = Color(0xFF1F4A59),
        miniPlayerBg = Color(0xFF102831),
        miniPlayerBorder = Color(0xFF1F4A59),
        sidebarBg = Color(0xFF14323D),
        textPrimary = Color(0xFFF0FDF4),
        textSecondary = Color(0xFFA7F3D0),
        cardBorder = Color(0x3334D399),
        libraryCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFD97706), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0EA5E9), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF22C55E), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF9333EA), Color.White, Color.White),
        shuffleFabBg = Color(0xFF34D399),
        coverDrawableRes = R.drawable.img_theme_valley_river,
        previewTag = "ILLUSTRATION",
        styleDescription = "Crisp illustrated alpine valley with winding river & clouds"
    )

    private val grassHeadphones = ThemeConfig(
        theme = AppTheme.GRASS_HEADPHONES,
        isDark = true,
        accentColor = Color(0xFF60A5FA),
        bgCanvas = Color(0xFF142411),
        headerBg = Color(0xFF1D3618),
        headerBorder = Color(0xFF2B5224),
        miniPlayerBg = Color(0xFF182C14),
        miniPlayerBorder = Color(0xFF2B5224),
        sidebarBg = Color(0xFF1D3618),
        textPrimary = Color(0xFFF7FEE7),
        textSecondary = Color(0xFFBEF264),
        cardBorder = Color(0x3360A5FA),
        libraryCard = CardTheme(Color(0xFF2563EB), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFD97706), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF65A30D), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF9333EA), Color.White, Color.White),
        shuffleFabBg = Color(0xFF60A5FA),
        coverDrawableRes = R.drawable.img_theme_grass_headphones,
        previewTag = "MUSIC GEAR",
        styleDescription = "Cobalt studio headphones resting in sunlit spring clover grass"
    )

    private val mossMushroom = ThemeConfig(
        theme = AppTheme.MOSS_MUSHROOM,
        isDark = true,
        accentColor = Color(0xFF84CC16),
        bgCanvas = Color(0xFF111F0D),
        headerBg = Color(0xFF1A2E14),
        headerBorder = Color(0xFF29471F),
        miniPlayerBg = Color(0xFF142410),
        miniPlayerBorder = Color(0xFF29471F),
        sidebarBg = Color(0xFF1A2E14),
        textPrimary = Color(0xFFECFCCB),
        textSecondary = Color(0xFFBEF264),
        cardBorder = Color(0x3384CC16),
        libraryCard = CardTheme(Color(0xFF2563EB), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFD97706), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF4D7C0F), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF9333EA), Color.White, Color.White),
        shuffleFabBg = Color(0xFF84CC16),
        coverDrawableRes = R.drawable.img_theme_moss_mushroom,
        previewTag = "FOREST",
        styleDescription = "Amber woodland chanterelle mushroom glowing on emerald moss"
    )

    private val sunsetPeaks = ThemeConfig(
        theme = AppTheme.SUNSET_PEAKS,
        isDark = true,
        accentColor = Color(0xFFFB7185),
        bgCanvas = Color(0xFF1D1324),
        headerBg = Color(0xFF2C1D36),
        headerBorder = Color(0xFF422B52),
        miniPlayerBg = Color(0xFF23172B),
        miniPlayerBorder = Color(0xFF422B52),
        sidebarBg = Color(0xFF2C1D36),
        textPrimary = Color(0xFFFFF1F2),
        textSecondary = Color(0xFFFDA4AF),
        cardBorder = Color(0x33FB7185),
        libraryCard = CardTheme(Color(0xFF4F46E5), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFEA580C), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF10B981), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF9333EA), Color.White, Color.White),
        shuffleFabBg = Color(0xFFFB7185),
        coverDrawableRes = R.drawable.img_theme_sunset_peaks,
        previewTag = "DRAMATIC",
        styleDescription = "Fiery coral & indigo dusk blazing behind jagged snow peaks"
    )

    private val grassPuppy = ThemeConfig(
        theme = AppTheme.GRASS_PUPPY,
        isDark = true,
        accentColor = Color(0xFFA3E635),
        bgCanvas = Color(0xFF1A240E),
        headerBg = Color(0xFF273615),
        headerBorder = Color(0xFF3B5220),
        miniPlayerBg = Color(0xFF1F2B11),
        miniPlayerBorder = Color(0xFF3B5220),
        sidebarBg = Color(0xFF273615),
        textPrimary = Color(0xFFF7FEE7),
        textSecondary = Color(0xFFD9F99D),
        cardBorder = Color(0x33A3E635),
        libraryCard = CardTheme(Color(0xFF2563EB), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFD97706), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF65A30D), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF9333EA), Color.White, Color.White),
        shuffleFabBg = Color(0xFFA3E635),
        coverDrawableRes = R.drawable.img_theme_grass_puppy,
        previewTag = "PETS",
        styleDescription = "Cheerful cream puppy relaxing in a bright green summer lawn"
    )

    private val goldenKitten = ThemeConfig(
        theme = AppTheme.GOLDEN_KITTEN,
        isDark = true,
        accentColor = Color(0xFFFBBF24),
        bgCanvas = Color(0xFF261E11),
        headerBg = Color(0xFF382D19),
        headerBorder = Color(0xFF544326),
        miniPlayerBg = Color(0xFF2E2414),
        miniPlayerBorder = Color(0xFF544326),
        sidebarBg = Color(0xFF382D19),
        textPrimary = Color(0xFFFFFBEB),
        textSecondary = Color(0xFFFDE68A),
        cardBorder = Color(0x33FBBF24),
        libraryCard = CardTheme(Color(0xFF2563EB), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFD97706), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF16A34A), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF9333EA), Color.White, Color.White),
        shuffleFabBg = Color(0xFFFBBF24),
        coverDrawableRes = R.drawable.img_theme_golden_kitten,
        previewTag = "PETS",
        styleDescription = "Curious blue-eyed kitten peeking through warm golden grass"
    )

    private val bisonSunset = ThemeConfig(
        theme = AppTheme.BISON_SUNSET,
        isDark = true,
        accentColor = Color(0xFFFB923C),
        bgCanvas = Color(0xFF21140E),
        headerBg = Color(0xFF311E15),
        headerBorder = Color(0xFF4D2F21),
        miniPlayerBg = Color(0xFF281911),
        miniPlayerBorder = Color(0xFF4D2F21),
        sidebarBg = Color(0xFF311E15),
        textPrimary = Color(0xFFFFF7ED),
        textSecondary = Color(0xFFFED7AA),
        cardBorder = Color(0x33FB923C),
        libraryCard = CardTheme(Color(0xFF2563EB), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFD97706), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF16A34A), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF9333EA), Color.White, Color.White),
        shuffleFabBg = Color(0xFFFB923C),
        coverDrawableRes = R.drawable.img_wallpaper_pro_bison,
        previewTag = "PRO WILD",
        styleDescription = "Prairie bison grazing beneath a fiery golden sunset sky"
    )

    private val giraffeSavannah = ThemeConfig(
        theme = AppTheme.GIRAFFE_SAVANNAH,
        isDark = true,
        accentColor = Color(0xFFFBBF24),
        bgCanvas = Color(0xFF241B0D),
        headerBg = Color(0xFF362914),
        headerBorder = Color(0xFF543F1F),
        miniPlayerBg = Color(0xFF2C2110),
        miniPlayerBorder = Color(0xFF543F1F),
        sidebarBg = Color(0xFF362914),
        textPrimary = Color(0xFFFFFBEB),
        textSecondary = Color(0xFFFDE68A),
        cardBorder = Color(0x33FBBF24),
        libraryCard = CardTheme(Color(0xFF2563EB), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFD97706), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF65A30D), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF9333EA), Color.White, Color.White),
        shuffleFabBg = Color(0xFFFBBF24),
        coverDrawableRes = R.drawable.img_wallpaper_pro_giraffe_savannah,
        previewTag = "PRO WILD",
        styleDescription = "Giraffe family standing in sunlit golden savannah grass"
    )

    private val foxMeadow = ThemeConfig(
        theme = AppTheme.FOX_MEADOW,
        isDark = true,
        accentColor = Color(0xFFF97316),
        bgCanvas = Color(0xFF1F170F),
        headerBg = Color(0xFF2E2216),
        headerBorder = Color(0xFF473522),
        miniPlayerBg = Color(0xFF261C12),
        miniPlayerBorder = Color(0xFF473522),
        sidebarBg = Color(0xFF2E2216),
        textPrimary = Color(0xFFFFF7ED),
        textSecondary = Color(0xFFFDBA74),
        cardBorder = Color(0x33F97316),
        libraryCard = CardTheme(Color(0xFF2563EB), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFEA580C), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF16A34A), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF9333EA), Color.White, Color.White),
        shuffleFabBg = Color(0xFFF97316),
        coverDrawableRes = R.drawable.img_wallpaper_pro_fox_meadow,
        previewTag = "PRO WILD",
        styleDescription = "Red fox portrait glowing in a tall golden sunset meadow"
    )

    private val deerForest = ThemeConfig(
        theme = AppTheme.DEER_FOREST,
        isDark = true,
        accentColor = Color(0xFFEAB308),
        bgCanvas = Color(0xFF141B12),
        headerBg = Color(0xFF1E291B),
        headerBorder = Color(0xFF2F402A),
        miniPlayerBg = Color(0xFF192217),
        miniPlayerBorder = Color(0xFF2F402A),
        sidebarBg = Color(0xFF1E291B),
        textPrimary = Color(0xFFFEFCE8),
        textSecondary = Color(0xFFFDE047),
        cardBorder = Color(0x33EAB308),
        libraryCard = CardTheme(Color(0xFF0D9488), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFD97706), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF16A34A), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF9333EA), Color.White, Color.White),
        shuffleFabBg = Color(0xFFEAB308),
        coverDrawableRes = R.drawable.img_wallpaper_pro_deer_forest,
        previewTag = "PRO WILD",
        styleDescription = "Gentle woodland deer amid sun-drenched amber forest foliage"
    )

    private val giraffeWaterfall = ThemeConfig(
        theme = AppTheme.GIRAFFE_WATERFALL,
        isDark = true,
        accentColor = Color(0xFF38BDF8),
        bgCanvas = Color(0xFF0E1D21),
        headerBg = Color(0xFF152C32),
        headerBorder = Color(0xFF21444D),
        miniPlayerBg = Color(0xFF112429),
        miniPlayerBorder = Color(0xFF21444D),
        sidebarBg = Color(0xFF152C32),
        textPrimary = Color(0xFFF0F9FF),
        textSecondary = Color(0xFFBAE6FD),
        cardBorder = Color(0x3338BDF8),
        libraryCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFD97706), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0EA5E9), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF10B981), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF9333EA), Color.White, Color.White),
        shuffleFabBg = Color(0xFF38BDF8),
        coverDrawableRes = R.drawable.img_wallpaper_pro_giraffe_waterfall,
        previewTag = "PRO WILD",
        styleDescription = "Majestic giraffe framed by lush green cliffs & waterfall mist"
    )

    private val highlandMoon = ThemeConfig(
        theme = AppTheme.HIGHLAND_MOON,
        isDark = true,
        accentColor = Color(0xFFF59E0B),
        bgCanvas = Color(0xFF141821),
        headerBg = Color(0xFF1E2432),
        headerBorder = Color(0xFF2E384D),
        miniPlayerBg = Color(0xFF191E29),
        miniPlayerBorder = Color(0xFF2E384D),
        sidebarBg = Color(0xFF1E2432),
        textPrimary = Color(0xFFF8FAFC),
        textSecondary = Color(0xFFCBD5E1),
        cardBorder = Color(0x33F59E0B),
        libraryCard = CardTheme(Color(0xFF2563EB), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFD97706), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF16A34A), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF9333EA), Color.White, Color.White),
        shuffleFabBg = Color(0xFFF59E0B),
        coverDrawableRes = R.drawable.img_wallpaper_pro_highland_moon,
        previewTag = "PRO WILD",
        styleDescription = "Noble highland stag beside a glowing full moon at dusk"
    )

    private val elephantLotus = ThemeConfig(
        theme = AppTheme.ELEPHANT_LOTUS,
        isDark = true,
        accentColor = Color(0xFF34D399),
        bgCanvas = Color(0xFF0D211A),
        headerBg = Color(0xFF143328),
        headerBorder = Color(0xFF1F4D3D),
        miniPlayerBg = Color(0xFF102A21),
        miniPlayerBorder = Color(0xFF1F4D3D),
        sidebarBg = Color(0xFF143328),
        textPrimary = Color(0xFFECFDF5),
        textSecondary = Color(0xFFA7F3D0),
        cardBorder = Color(0x3334D399),
        libraryCard = CardTheme(Color(0xFF0D9488), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFD97706), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFEC4899), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF10B981), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF9333EA), Color.White, Color.White),
        shuffleFabBg = Color(0xFF34D399),
        coverDrawableRes = R.drawable.img_wallpaper_pro_elephant_lotus,
        previewTag = "PRO WILD",
        styleDescription = "Royal elephant walking through tranquil pink lotus waters"
    )

    private val stagMagnolia = ThemeConfig(
        theme = AppTheme.STAG_MAGNOLIA,
        isDark = true,
        accentColor = Color(0xFFF472B6),
        bgCanvas = Color(0xFF161A26),
        headerBg = Color(0xFF212738),
        headerBorder = Color(0xFF333B54),
        miniPlayerBg = Color(0xFF1B202E),
        miniPlayerBorder = Color(0xFF333B54),
        sidebarBg = Color(0xFF212738),
        textPrimary = Color(0xFFFDF2F8),
        textSecondary = Color(0xFFFBCFE8),
        cardBorder = Color(0x33F472B6),
        libraryCard = CardTheme(Color(0xFF4F46E5), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFD97706), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFDB2777), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF16A34A), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF9333EA), Color.White, Color.White),
        shuffleFabBg = Color(0xFFF472B6),
        coverDrawableRes = R.drawable.img_wallpaper_pro_stag_magnolia,
        previewTag = "PRO WILD",
        styleDescription = "Twilight forest stag crowned with soft pink magnolia blooms"
    )

    private val foxMagnolia = ThemeConfig(
        theme = AppTheme.FOX_MAGNOLIA,
        isDark = true,
        accentColor = Color(0xFFFB7185),
        bgCanvas = Color(0xFF21161C),
        headerBg = Color(0xFF33212B),
        headerBorder = Color(0xFF4D3241),
        miniPlayerBg = Color(0xFF291B23),
        miniPlayerBorder = Color(0xFF4D3241),
        sidebarBg = Color(0xFF33212B),
        textPrimary = Color(0xFFFFF1F2),
        textSecondary = Color(0xFFFECDD3),
        cardBorder = Color(0x33FB7185),
        libraryCard = CardTheme(Color(0xFF2563EB), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFD97706), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF16A34A), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF9333EA), Color.White, Color.White),
        shuffleFabBg = Color(0xFFFB7185),
        coverDrawableRes = R.drawable.img_wallpaper_pro_fox_magnolia,
        previewTag = "PRO WILD",
        styleDescription = "Serene red fox framed by spring cherry blossoms"
    )

    private val cruiseNight = ThemeConfig(
        theme = AppTheme.CRUISE_NIGHT,
        isDark = true,
        accentColor = Color(0xFFFBBF24),
        bgCanvas = Color(0xFF0A1424),
        headerBg = Color(0xFF101F36),
        headerBorder = Color(0xFF1E3659),
        miniPlayerBg = Color(0xFF0C182B),
        miniPlayerBorder = Color(0xFF1E3659),
        sidebarBg = Color(0xFF101F36),
        textPrimary = Color(0xFFF8FAFC),
        textSecondary = Color(0xFFFDE68A),
        cardBorder = Color(0x33FBBF24),
        libraryCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFD97706), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0369A1), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF0D9488), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF4F46E5), Color.White, Color.White),
        shuffleFabBg = Color(0xFFFBBF24),
        coverDrawableRes = R.drawable.img_theme_cruise_night,
        previewTag = "HARBOR NIGHT",
        styleDescription = "Illuminated cruise liner gliding across deep midnight waters"
    )

    private val moonlitBridge = ThemeConfig(
        theme = AppTheme.MOONLIT_BRIDGE,
        isDark = true,
        accentColor = Color(0xFFF59E0B),
        bgCanvas = Color(0xFF0B1320),
        headerBg = Color(0xFF121E32),
        headerBorder = Color(0xFF1F3252),
        miniPlayerBg = Color(0xFF0E1726),
        miniPlayerBorder = Color(0xFF1F3252),
        sidebarBg = Color(0xFF121E32),
        textPrimary = Color(0xFFF8FAFC),
        textSecondary = Color(0xFFFED7AA),
        cardBorder = Color(0x33F59E0B),
        libraryCard = CardTheme(Color(0xFF2563EB), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFD97706), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF10B981), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF6366F1), Color.White, Color.White),
        shuffleFabBg = Color(0xFFF59E0B),
        coverDrawableRes = R.drawable.img_theme_moonlit_bridge,
        previewTag = "NIGHT LIGHTS",
        styleDescription = "Full moon above a glowing night suspension bridge & harbor"
    )

    private val stadiumNight = ThemeConfig(
        theme = AppTheme.STADIUM_NIGHT,
        isDark = true,
        accentColor = Color(0xFFF97316),
        bgCanvas = Color(0xFF10121C),
        headerBg = Color(0xFF181C2B),
        headerBorder = Color(0xFF2A314A),
        miniPlayerBg = Color(0xFF131622),
        miniPlayerBorder = Color(0xFF2A314A),
        sidebarBg = Color(0xFF181C2B),
        textPrimary = Color.White,
        textSecondary = Color(0xFFFDBA74),
        cardBorder = Color(0x33F97316),
        libraryCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFEA580C), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0EA5E9), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF16A34A), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF7C3AED), Color.White, Color.White),
        shuffleFabBg = Color(0xFFF97316),
        coverDrawableRes = R.drawable.img_theme_stadium_lights,
        previewTag = "CITY NIGHT",
        styleDescription = "Illuminated coastal stadium & golden avenues at midnight"
    )

    private val harborFireworks = ThemeConfig(
        theme = AppTheme.HARBOR_FIREWORKS,
        isDark = true,
        accentColor = Color(0xFFF43F5E),
        bgCanvas = Color(0xFF141129),
        headerBg = Color(0xFF1E1A3D),
        headerBorder = Color(0xFF332D66),
        miniPlayerBg = Color(0xFF181430),
        miniPlayerBorder = Color(0xFF332D66),
        sidebarBg = Color(0xFF1E1A3D),
        textPrimary = Color(0xFFFFF1F2),
        textSecondary = Color(0xFFFECDD3),
        cardBorder = Color(0x33F43F5E),
        libraryCard = CardTheme(Color(0xFF4F46E5), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFD97706), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFF43F5E), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF10B981), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF9333EA), Color.White, Color.White),
        shuffleFabBg = Color(0xFFF43F5E),
        coverDrawableRes = R.drawable.img_theme_harbor_fireworks,
        previewTag = "FESTIVAL",
        styleDescription = "Rose-gold fireworks bursting over a glowing coastal promenade"
    )

    private val twilightCoast = ThemeConfig(
        theme = AppTheme.TWILIGHT_COAST,
        isDark = true,
        accentColor = Color(0xFFFB923C),
        bgCanvas = Color(0xFF0E1624),
        headerBg = Color(0xFF152236),
        headerBorder = Color(0xFF233859),
        miniPlayerBg = Color(0xFF111B2B),
        miniPlayerBorder = Color(0xFF233859),
        sidebarBg = Color(0xFF152236),
        textPrimary = Color(0xFFFFF7ED),
        textSecondary = Color(0xFFFED7AA),
        cardBorder = Color(0x33FB923C),
        libraryCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFEA580C), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0EA5E9), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF059669), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF6366F1), Color.White, Color.White),
        shuffleFabBg = Color(0xFFFB923C),
        coverDrawableRes = R.drawable.img_theme_twilight_coast,
        previewTag = "TWILIGHT",
        styleDescription = "Aerial peach dusk sweeping across illuminated coastal bay"
    )

    private val aqueductAvenues = ThemeConfig(
        theme = AppTheme.AQUEDUCT_AVENUES,
        isDark = true,
        accentColor = Color(0xFFFBBF24),
        bgCanvas = Color(0xFF14161D),
        headerBg = Color(0xFF1E222D),
        headerBorder = Color(0xFF32384A),
        miniPlayerBg = Color(0xFF171A23),
        miniPlayerBorder = Color(0xFF32384A),
        sidebarBg = Color(0xFF1E222D),
        textPrimary = Color.White,
        textSecondary = Color(0xFFFDE68A),
        cardBorder = Color(0x33FBBF24),
        libraryCard = CardTheme(Color(0xFF2563EB), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFD97706), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF16A34A), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF9333EA), Color.White, Color.White),
        shuffleFabBg = Color(0xFFFBBF24),
        coverDrawableRes = R.drawable.img_theme_aqueduct_lights,
        previewTag = "CITY GLOW",
        styleDescription = "Historic stone arches spanning a glowing amber night boulevard"
    )

    private val crimsonTower = ThemeConfig(
        theme = AppTheme.CRIMSON_TOWER,
        isDark = true,
        accentColor = Color(0xFFEF4444),
        bgCanvas = Color(0xFF1A0F18),
        headerBg = Color(0xFF291725),
        headerBorder = Color(0xFF472740),
        miniPlayerBg = Color(0xFF20121D),
        miniPlayerBorder = Color(0xFF472740),
        sidebarBg = Color(0xFF291725),
        textPrimary = Color(0xFFFFF1F2),
        textSecondary = Color(0xFFFECDD3),
        cardBorder = Color(0x33EF4444),
        libraryCard = CardTheme(Color(0xFFDC2626), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFD97706), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF10B981), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF9333EA), Color.White, Color.White),
        shuffleFabBg = Color(0xFFEF4444),
        coverDrawableRes = R.drawable.img_theme_crimson_tower,
        previewTag = "DUSK BEACON",
        styleDescription = "Crimson sunset clouds above an island lighthouse beacon"
    )

    private val goldenHarborNight = ThemeConfig(
        theme = AppTheme.GOLDEN_HARBOR_NIGHT,
        isDark = true,
        accentColor = Color(0xFFF97316),
        bgCanvas = Color(0xFF16131A),
        headerBg = Color(0xFF231D29),
        headerBorder = Color(0xFF3C3147),
        miniPlayerBg = Color(0xFF1B1620),
        miniPlayerBorder = Color(0xFF3C3147),
        sidebarBg = Color(0xFF231D29),
        textPrimary = Color(0xFFFFF7ED),
        textSecondary = Color(0xFFFED7AA),
        cardBorder = Color(0x33F97316),
        libraryCard = CardTheme(Color(0xFF2563EB), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFEA580C), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF16A34A), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF9333EA), Color.White, Color.White),
        shuffleFabBg = Color(0xFFF97316),
        coverDrawableRes = R.drawable.img_theme_golden_mosque_night,
        previewTag = "HARBOR",
        styleDescription = "Warm amber harbor domes & shoreline lights beneath dusk sky"
    )

    private val sunsetStairway = ThemeConfig(
        theme = AppTheme.SUNSET_STAIRWAY,
        isDark = true,
        accentColor = Color(0xFFFB7185),
        bgCanvas = Color(0xFF1A161F),
        headerBg = Color(0xFF292230),
        headerBorder = Color(0xFF443850),
        miniPlayerBg = Color(0xFF201A26),
        miniPlayerBorder = Color(0xFF443850),
        sidebarBg = Color(0xFF292230),
        textPrimary = Color(0xFFFFF1F2),
        textSecondary = Color(0xFFFECDD3),
        cardBorder = Color(0x33FB7185),
        libraryCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFD97706), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFFB7185), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0D9488), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF16A34A), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF9333EA), Color.White, Color.White),
        shuffleFabBg = Color(0xFFFB7185),
        coverDrawableRes = R.drawable.img_theme_sunset_stairway,
        previewTag = "GARDEN VIEW",
        styleDescription = "Parkland wooden pathway overlooking pink sunset skyline"
    )

    private val galataEvening = ThemeConfig(
        theme = AppTheme.GALATA_EVENING,
        isDark = true,
        accentColor = Color(0xFFF472B6),
        bgCanvas = Color(0xFF1D1321),
        headerBg = Color(0xFF2E1E34),
        headerBorder = Color(0xFF4B3154),
        miniPlayerBg = Color(0xFF231728),
        miniPlayerBorder = Color(0xFF4B3154),
        sidebarBg = Color(0xFF2E1E34),
        textPrimary = Color(0xFFFDF2F8),
        textSecondary = Color(0xFFFBCFE8),
        cardBorder = Color(0x33F472B6),
        libraryCard = CardTheme(Color(0xFF2563EB), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFEA580C), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFEC4899), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF10B981), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF9333EA), Color.White, Color.White),
        shuffleFabBg = Color(0xFFF472B6),
        coverDrawableRes = R.drawable.img_theme_galata_street,
        previewTag = "OLD TOWN",
        styleDescription = "Warm lantern-lit cobblestone street leading to stone tower"
    )

    private val sunsetPromenade = ThemeConfig(
        theme = AppTheme.SUNSET_PROMENADE,
        isDark = true,
        accentColor = Color(0xFFF97316),
        bgCanvas = Color(0xFF211218),
        headerBg = Color(0xFF331B24),
        headerBorder = Color(0xFF542C3C),
        miniPlayerBg = Color(0xFF28151C),
        miniPlayerBorder = Color(0xFF542C3C),
        sidebarBg = Color(0xFF331B24),
        textPrimary = Color(0xFFFFF7ED),
        textSecondary = Color(0xFFFED7AA),
        cardBorder = Color(0x33F97316),
        libraryCard = CardTheme(Color(0xFF4F46E5), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFEA580C), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF10B981), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF9333EA), Color.White, Color.White),
        shuffleFabBg = Color(0xFFF97316),
        coverDrawableRes = R.drawable.img_theme_sunset_promenade,
        previewTag = "SUNSET BAY",
        styleDescription = "Curving bayside walkway glowing beneath fiery orange dusk"
    )

    private val pastelFerry = ThemeConfig(
        theme = AppTheme.PASTEL_FERRY,
        isDark = true,
        accentColor = Color(0xFFE879F9),
        bgCanvas = Color(0xFF1B1526),
        headerBg = Color(0xFF2A203B),
        headerBorder = Color(0xFF463561),
        miniPlayerBg = Color(0xFF21192E),
        miniPlayerBorder = Color(0xFF463561),
        sidebarBg = Color(0xFF2A203B),
        textPrimary = Color(0xFFFAF5FF),
        textSecondary = Color(0xFFE9D5FF),
        cardBorder = Color(0x33E879F9),
        libraryCard = CardTheme(Color(0xFF2563EB), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFD97706), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFEC4899), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF10B981), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFFA855F7), Color.White, Color.White),
        shuffleFabBg = Color(0xFFE879F9),
        coverDrawableRes = R.drawable.img_theme_pastel_ferry,
        previewTag = "PASTEL DUSK",
        styleDescription = "Lavender evening sky over waterfront ferry pier & city tram"
    )

    private val roseSkylineTram = ThemeConfig(
        theme = AppTheme.ROSE_SKYLINE_TRAM,
        isDark = true,
        accentColor = Color(0xFFFB7185),
        bgCanvas = Color(0xFF21141B),
        headerBg = Color(0xFF331E29),
        headerBorder = Color(0xFF543144),
        miniPlayerBg = Color(0xFF281820),
        miniPlayerBorder = Color(0xFF543144),
        sidebarBg = Color(0xFF331E29),
        textPrimary = Color(0xFFFFF1F2),
        textSecondary = Color(0xFFFECDD3),
        cardBorder = Color(0x33FB7185),
        libraryCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFEA580C), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0EA5E9), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF16A34A), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF9333EA), Color.White, Color.White),
        shuffleFabBg = Color(0xFFFB7185),
        coverDrawableRes = R.drawable.img_theme_rose_skyline_tram,
        previewTag = "CITY DUSK",
        styleDescription = "Rose-tinted sunset clouds drifting over bridges & city trams"
    )

    private val reedsTwilight = ThemeConfig(
        theme = AppTheme.REEDS_TWILIGHT,
        isDark = true,
        accentColor = Color(0xFFF59E0B),
        bgCanvas = Color(0xFF1F1B1D),
        headerBg = Color(0xFF2E282B),
        headerBorder = Color(0xFF4A4045),
        miniPlayerBg = Color(0xFF252023),
        miniPlayerBorder = Color(0xFF4A4045),
        sidebarBg = Color(0xFF2E282B),
        textPrimary = Color(0xFFFFFBEB),
        textSecondary = Color(0xFFFDE68A),
        cardBorder = Color(0x33F59E0B),
        libraryCard = CardTheme(Color(0xFF2563EB), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFD97706), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF10B981), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF9333EA), Color.White, Color.White),
        shuffleFabBg = Color(0xFFF59E0B),
        coverDrawableRes = R.drawable.img_wallpaper_pro_reeds_sky,
        previewTag = "PRO SCENIC",
        styleDescription = "Silhouetted meadow reeds swaying against soft pastel dusk"
    )

    private val openBookPages = ThemeConfig(
        theme = AppTheme.OPEN_BOOK_PAGES,
        isDark = true,
        accentColor = Color(0xFFD97706),
        bgCanvas = Color(0xFF1F1A17),
        headerBg = Color(0xFF2E2722),
        headerBorder = Color(0xFF4A3F37),
        miniPlayerBg = Color(0xFF26201C),
        miniPlayerBorder = Color(0xFF4A3F37),
        sidebarBg = Color(0xFF2E2722),
        textPrimary = Color(0xFFFAEDCD),
        textSecondary = Color(0xFFE6CCB2),
        cardBorder = Color(0x33D97706),
        libraryCard = CardTheme(Color(0xFF3F80C6), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFD97706), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF16A34A), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF9333EA), Color.White, Color.White),
        shuffleFabBg = Color(0xFFD97706),
        coverDrawableRes = R.drawable.img_wallpaper_pro_open_book,
        previewTag = "PRO STUDIO",
        styleDescription = "Warm close-up of turning open book pages in soft studio light"
    )

    private val sunlitEmbrace = ThemeConfig(
        theme = AppTheme.SUNLIT_EMBRACE,
        isDark = true,
        accentColor = Color(0xFFFB7185),
        bgCanvas = Color(0xFF241B19),
        headerBg = Color(0xFF362825),
        headerBorder = Color(0xFF57403B),
        miniPlayerBg = Color(0xFF2B201E),
        miniPlayerBorder = Color(0xFF57403B),
        sidebarBg = Color(0xFF362825),
        textPrimary = Color(0xFFFFF1F2),
        textSecondary = Color(0xFFFECDD3),
        cardBorder = Color(0x33FB7185),
        libraryCard = CardTheme(Color(0xFF2563EB), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFD97706), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFEC4899), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF10B981), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF9333EA), Color.White, Color.White),
        shuffleFabBg = Color(0xFFFB7185),
        coverDrawableRes = R.drawable.img_wallpaper_pro_sunlit_hands,
        previewTag = "PRO WARM",
        styleDescription = "Airy sunlit window portrait with gentle warm ivory tones"
    )

    private val sunlitWindow = ThemeConfig(
        theme = AppTheme.SUNLIT_WINDOW,
        isDark = true,
        accentColor = Color(0xFF10B981),
        bgCanvas = Color(0xFF121D1A),
        headerBg = Color(0xFF1B2C27),
        headerBorder = Color(0xFF2B473F),
        miniPlayerBg = Color(0xFF162420),
        miniPlayerBorder = Color(0xFF2B473F),
        sidebarBg = Color(0xFF1B2C27),
        textPrimary = Color(0xFFECFDF5),
        textSecondary = Color(0xFFA7F3D0),
        cardBorder = Color(0x3310B981),
        libraryCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFD97706), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0D9488), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF16A34A), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF9333EA), Color.White, Color.White),
        shuffleFabBg = Color(0xFF10B981),
        coverDrawableRes = R.drawable.img_wallpaper_pro_sunlit_window,
        previewTag = "PRO MORNING",
        styleDescription = "Bright sunlit window overlooking fresh tropical greenery"
    )

    private val alpineCloudDusk = ThemeConfig(
        theme = AppTheme.ALPINE_CLOUD_DUSK,
        isDark = true,
        accentColor = Color(0xFF38BDF8),
        bgCanvas = Color(0xFF0F1829),
        headerBg = Color(0xFF172540),
        headerBorder = Color(0xFF263D69),
        miniPlayerBg = Color(0xFF121D33),
        miniPlayerBorder = Color(0xFF263D69),
        sidebarBg = Color(0xFF172540),
        textPrimary = Color(0xFFF0F9FF),
        textSecondary = Color(0xFFBAE6FD),
        cardBorder = Color(0x3338BDF8),
        libraryCard = CardTheme(Color(0xFF2563EB), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFEA580C), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF10B981), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF6366F1), Color.White, Color.White),
        shuffleFabBg = Color(0xFF38BDF8),
        coverDrawableRes = R.drawable.img_wallpaper_pro_snow_clouds_dusk,
        previewTag = "PRO ALPINE",
        styleDescription = "Snow-draped pines rising above a sea of twilight clouds"
    )

    private val alpineGoldenDawn = ThemeConfig(
        theme = AppTheme.ALPINE_GOLDEN_DAWN,
        isDark = true,
        accentColor = Color(0xFFFBBF24),
        bgCanvas = Color(0xFF1B1612),
        headerBg = Color(0xFF29211B),
        headerBorder = Color(0xFF45372D),
        miniPlayerBg = Color(0xFF211B16),
        miniPlayerBorder = Color(0xFF45372D),
        sidebarBg = Color(0xFF29211B),
        textPrimary = Color(0xFFFFFBEB),
        textSecondary = Color(0xFFFDE68A),
        cardBorder = Color(0x33FBBF24),
        libraryCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFD97706), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0EA5E9), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF16A34A), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF9333EA), Color.White, Color.White),
        shuffleFabBg = Color(0xFFFBBF24),
        coverDrawableRes = R.drawable.img_wallpaper_pro_alpine_sunrise,
        previewTag = "PRO SUNRISE",
        styleDescription = "Golden sunbeams blazing across snowy peaks and cloud waves"
    )

    private val springBlossoms = ThemeConfig(
        theme = AppTheme.SPRING_BLOSSOMS,
        isDark = true,
        accentColor = Color(0xFF4ADE80),
        bgCanvas = Color(0xFF0E1F13),
        headerBg = Color(0xFF15301D),
        headerBorder = Color(0xFF224D2E),
        miniPlayerBg = Color(0xFF112617),
        miniPlayerBorder = Color(0xFF224D2E),
        sidebarBg = Color(0xFF15301D),
        textPrimary = Color(0xFFF0FDF4),
        textSecondary = Color(0xFFBBF7D0),
        cardBorder = Color(0x334ADE80),
        libraryCard = CardTheme(Color(0xFF2563EB), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFD97706), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF16A34A), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF9333EA), Color.White, Color.White),
        shuffleFabBg = Color(0xFF4ADE80),
        coverDrawableRes = R.drawable.img_wallpaper_pro_white_blossoms,
        previewTag = "PRO BLOSSOM",
        styleDescription = "Crisp white spring orchard blossoms over vibrant green grass"
    )

    private val morningKitchen = ThemeConfig(
        theme = AppTheme.MORNING_KITCHEN,
        isDark = true,
        accentColor = Color(0xFFF59E0B),
        bgCanvas = Color(0xFF1F1812),
        headerBg = Color(0xFF2E241B),
        headerBorder = Color(0xFF4A3A2B),
        miniPlayerBg = Color(0xFF261E16),
        miniPlayerBorder = Color(0xFF4A3A2B),
        sidebarBg = Color(0xFF2E241B),
        textPrimary = Color(0xFFFFFBEB),
        textSecondary = Color(0xFFFDE68A),
        cardBorder = Color(0x33F59E0B),
        libraryCard = CardTheme(Color(0xFF2563EB), Color.White, Color.White),
        folderCard = CardTheme(Color(0xFFD97706), Color.White, Color.White),
        favoriteCard = CardTheme(Color(0xFFE11D48), Color.White, Color.White),
        recentPlayCard = CardTheme(Color(0xFF0284C7), Color.White, Color.White),
        recentAddCard = CardTheme(Color(0xFF16A34A), Color.White, Color.White),
        mostPlayCard = CardTheme(Color(0xFF9333EA), Color.White, Color.White),
        shuffleFabBg = Color(0xFFF59E0B),
        coverDrawableRes = R.drawable.img_wallpaper_pro_morning_kitchen,
        previewTag = "PRO COZY",
        styleDescription = "Warm wooden breakfast nook beside sunlit garden window"
    )

    fun getTheme(theme: AppTheme): ThemeConfig {
        return when (theme) {
            AppTheme.NATURE_FLOWER -> natureFlower
            AppTheme.DANDELION_SKY -> dandelionSky
            AppTheme.WHEAT_CYAN -> wheatCyan
            AppTheme.MARIGOLD_TEAL -> marigoldTeal
            AppTheme.DAISY_TURQUOISE -> daisyTurquoise
            AppTheme.PINK_ROSES -> pinkRoses
            AppTheme.PEACH_BRANCH -> peachBranch
            AppTheme.MISTY_LAKE -> mistyLake
            AppTheme.VALLEY_RIVER -> valleyRiver
            AppTheme.GRASS_HEADPHONES -> grassHeadphones
            AppTheme.MOSS_MUSHROOM -> mossMushroom
            AppTheme.SUNSET_PEAKS -> sunsetPeaks
            AppTheme.GRASS_PUPPY -> grassPuppy
            AppTheme.GOLDEN_KITTEN -> goldenKitten
            AppTheme.ANIMAL_PETS -> animalPets
            AppTheme.DARK_AMOLED -> darkAmoled
            AppTheme.DARK_SLATE -> darkSlate
            AppTheme.FROSTED_GLASS -> frostedGlass
            AppTheme.CRIMSON_COUNTDOWN -> crimsonCountdown
            AppTheme.MONOCHROME_SPOKE -> monochromeSpoke
            AppTheme.EMERALD_ARC -> emeraldArc
            AppTheme.STUDIO_PIANO -> studioPiano
            AppTheme.AUTUMN_BOKEH -> autumnBokeh
            AppTheme.ROCK_PLAYLIST -> rockPlaylist
            AppTheme.MOUNTAIN_BLUR -> mountainBlur
            AppTheme.WEEKLY_BLUE -> weeklyBlue
            AppTheme.TROPICAL_DUSK -> tropicalDusk
            AppTheme.CAMPUS_SUNSHINE -> campusSunshine
            AppTheme.SKY_BLOSSOM -> skyBlossom
            AppTheme.BOHO_PAMPAS -> bohoPampas
            AppTheme.ALPINE_LAKE -> alpineLake
            AppTheme.SYNTHWAVE_NEON -> synthwaveNeon
            AppTheme.SUNSET_OCEAN -> sunsetOcean
            AppTheme.LIQUID_CHROME -> liquidChrome
            AppTheme.ROMANTIC_DREAMS -> romanticDreams
            AppTheme.CYBERPUNK -> cyberpunk
            AppTheme.MIDNIGHT_BLUE -> midnightBlue
            AppTheme.SUNSET_WARM -> sunsetWarm
            AppTheme.EMERALD_FOREST -> emeraldForest
            AppTheme.CRIMSON_RUBY -> crimsonRuby
            AppTheme.GOLDEN_LUXURY -> goldenLuxury
            AppTheme.LIGHT_MINIMAL -> lightMinimal
            AppTheme.ROYAL_AMETHYST -> royalAmethyst
            AppTheme.AURORA_BOREALIS -> auroraBorealis
            AppTheme.CARBON_TITANIUM -> carbonTitanium
            AppTheme.ROSE_GOLD_LUXE -> roseGoldLuxe
            AppTheme.NEON_MATRIX -> neonMatrix
            AppTheme.CRUISE_NIGHT -> cruiseNight
            AppTheme.MOONLIT_BRIDGE -> moonlitBridge
            AppTheme.STADIUM_NIGHT -> stadiumNight
            AppTheme.HARBOR_FIREWORKS -> harborFireworks
            AppTheme.TWILIGHT_COAST -> twilightCoast
            AppTheme.AQUEDUCT_AVENUES -> aqueductAvenues
            AppTheme.CRIMSON_TOWER -> crimsonTower
            AppTheme.GOLDEN_HARBOR_NIGHT -> goldenHarborNight
            AppTheme.SUNSET_STAIRWAY -> sunsetStairway
            AppTheme.GALATA_EVENING -> galataEvening
            AppTheme.SUNSET_PROMENADE -> sunsetPromenade
            AppTheme.PASTEL_FERRY -> pastelFerry
            AppTheme.ROSE_SKYLINE_TRAM -> roseSkylineTram
            AppTheme.REEDS_TWILIGHT -> reedsTwilight
            AppTheme.OPEN_BOOK_PAGES -> openBookPages
            AppTheme.SUNLIT_EMBRACE -> sunlitEmbrace
            AppTheme.SUNLIT_WINDOW -> sunlitWindow
            AppTheme.ALPINE_CLOUD_DUSK -> alpineCloudDusk
            AppTheme.ALPINE_GOLDEN_DAWN -> alpineGoldenDawn
            AppTheme.SPRING_BLOSSOMS -> springBlossoms
            AppTheme.MORNING_KITCHEN -> morningKitchen
            AppTheme.BISON_SUNSET -> bisonSunset
            AppTheme.GIRAFFE_SAVANNAH -> giraffeSavannah
            AppTheme.FOX_MEADOW -> foxMeadow
            AppTheme.DEER_FOREST -> deerForest
            AppTheme.GIRAFFE_WATERFALL -> giraffeWaterfall
            AppTheme.HIGHLAND_MOON -> highlandMoon
            AppTheme.ELEPHANT_LOTUS -> elephantLotus
            AppTheme.STAG_MAGNOLIA -> stagMagnolia
            AppTheme.FOX_MAGNOLIA -> foxMagnolia
        }
    }
}
