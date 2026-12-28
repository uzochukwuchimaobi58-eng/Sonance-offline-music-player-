package com.sonance.musicplayer.model

import kotlinx.serialization.Serializable

@Serializable
enum class RepeatMode {
    OFF, ALL, ONE
}

@Serializable
enum class EqPreset(val displayName: String) {
    FLAT("Flat"),
    BASS_BOOST("Bass Boost"),
    VOCAL_BOOSTER("Vocal Booster"),
    ROCK("Rock"),
    ELECTRONIC("Electronic"),
    JAZZ("Jazz"),
    ACOUSTIC("Acoustic"),
    HIFI_MASTER("Hi-Fi Master"),
    CUSTOM("Custom")
}

@Serializable
enum class AppTheme(val idStr: String, val displayName: String, val isProOnly: Boolean = false) {
    // 46 Free Wallpapers
    NATURE_FLOWER("nature-flower", "Nature Bellflower Meadow", false),
    DARK_AMOLED("dark-amoled", "Classic Player (AMOLED)", false),

    DANDELION_SKY("dandelion-sky", "Dandelion Blue Sky", false),
    WHEAT_CYAN("wheat-cyan", "Golden Wheat & Sky", false),
    MARIGOLD_TEAL("marigold-teal", "Marigold Teal Glow", false),
    DAISY_TURQUOISE("daisy-turquoise", "Daisy Meadow Mist", false),
    PINK_ROSES("pink-roses", "Pink Rose Bokeh", false),
    PEACH_BRANCH("peach-branch", "Minimal Peach Blossom", false),
    MISTY_LAKE("misty-lake", "Misty Sunrise Lake", false),
    VALLEY_RIVER("valley-river", "Green Valley River", false),
    GRASS_HEADPHONES("grass-headphones", "Studio Grass Headphones", false),
    MOSS_MUSHROOM("moss-mushroom", "Forest Moss Mushroom", false),
    SUNSET_PEAKS("sunset-peaks", "Crimson Sunset Peaks", false),
    GRASS_PUPPY("grass-puppy", "Sunny Grass Puppy", false),
    GOLDEN_KITTEN("golden-kitten", "Golden Field Kitten", false),

    ANIMAL_PETS("animal-pets", "Meadow Puppy & Kitten", false),

    DARK_SLATE("dark-slate", "Modern Slate & Cyan", false),
    FROSTED_GLASS("frosted-glass", "Frosted Glass Studio", false),
    CRIMSON_COUNTDOWN("crimson-countdown", "Red Gradient & Vinyl Retro", false),
    MONOCHROME_SPOKE("monochrome-spoke", "Monochrome Spoke Turntable", false),
    EMERALD_ARC("emerald-arc", "Emerald Arc Hi-Fi", false),
    STUDIO_PIANO("studio-piano", "Studio Piano Acoustic", false),
    AUTUMN_BOKEH("autumn-bokeh", "Golden Autumn Vibes", false),
    ROCK_PLAYLIST("rock-playlist", "Rock Festival Stage", false),
    MOUNTAIN_BLUR("mountain-blur", "Mountain Serenity Lo-Fi", false),
    WEEKLY_BLUE("weekly-blue", "Weekly Blue Top Hits", false),
    TROPICAL_DUSK("tropical-dusk", "Tropical Sunset Chill", false),
    CAMPUS_SUNSHINE("campus-sunshine", "Sunshine Pop Beats", false),
    SKY_BLOSSOM("sky-blossom", "Pink Minimalist Pastel", false),
    BOHO_PAMPAS("boho-pampas", "Boho Acoustic Warmth", false),
    ALPINE_LAKE("alpine-lake", "Alpine Vista Soundscape", false),
    SYNTHWAVE_NEON("synthwave-neon", "Synthwave Neon Visualizer", false),
    SUNSET_OCEAN("sunset-ocean", "Sunset Ocean Synth & Chill", false),
    LIQUID_CHROME("liquid-chrome", "Holographic Liquid Chrome", false),
    ROMANTIC_DREAMS("romantic-dreams", "Beige Minimalist & Warm Boho", false),

    CYBERPUNK("cyberpunk", "Cyberpunk Neon & Violet", false),
    MIDNIGHT_BLUE("midnight-blue", "Midnight Sapphire Ocean", false),
    SUNSET_WARM("sunset-warm", "Warm Sunset & Amber", false),
    EMERALD_FOREST("emerald-forest", "Deep Emerald Forest", false),
    CRIMSON_RUBY("crimson-ruby", "Velvet Crimson Ruby", false),
    GOLDEN_LUXURY("golden-luxury", "Golden Royalty & Onyx", false),
    LIGHT_MINIMAL("light-minimal", "Clean Studio Minimal", false),
    ROYAL_AMETHYST("royal-amethyst", "Royal Velvet Amethyst", false),
    AURORA_BOREALIS("aurora-borealis", "Nordic Aurora Glow", false),
    CARBON_TITANIUM("carbon-titanium", "Stealth Carbon Titanium", false),
    ROSE_GOLD_LUXE("rose-gold-luxe", "Rose Gold Champagne", false),
    NEON_MATRIX("neon-matrix", "Neon Green Matrix", false),

    // 13 New Free Cityscape & Twilight Wallpapers
    CRUISE_NIGHT("cruise-night", "Midnight Harbor Cruise", false),
    MOONLIT_BRIDGE("moonlit-bridge", "Moonlit Bridge Lights", false),
    STADIUM_NIGHT("stadium-night", "Illuminated Arena Night", false),
    HARBOR_FIREWORKS("harbor-fireworks", "Pink Harbor Fireworks", false),
    TWILIGHT_COAST("twilight-coast", "Twilight Coastline Bay", false),
    AQUEDUCT_AVENUES("aqueduct-avenues", "Glowing Aqueduct Avenue", false),
    CRIMSON_TOWER("crimson-tower", "Crimson Dusk Beacon", false),
    GOLDEN_HARBOR_NIGHT("golden-harbor-night", "Golden Harbor Lights", false),
    SUNSET_STAIRWAY("sunset-stairway", "Sunset Garden Overlook", false),
    GALATA_EVENING("galata-evening", "Lantern Street Tower", false),
    SUNSET_PROMENADE("sunset-promenade", "Glowing Sunset Promenade", false),
    PASTEL_FERRY("pastel-ferry", "Pastel Dusk Ferry Pier", false),
    ROSE_SKYLINE_TRAM("rose-skyline-tram", "Rose Sky City Tramway", false),

    // 17 Exclusive PRO Wallpapers (accessible via PRO icon in Wallpaper dialog)
    REEDS_TWILIGHT("reeds-twilight", "Sunset Meadow Reeds", true),
    OPEN_BOOK_PAGES("open-book-pages", "Acoustic Reading Pages", true),
    SUNLIT_EMBRACE("sunlit-embrace", "Sunlit Soft Embrace", true),
    SUNLIT_WINDOW("sunlit-window", "Morning Window Breeze", true),
    ALPINE_CLOUD_DUSK("alpine-cloud-dusk", "Snowy Pines & Cloud Sea", true),
    ALPINE_GOLDEN_DAWN("alpine-golden-dawn", "Golden Alpine Sunrise", true),
    SPRING_BLOSSOMS("spring-blossoms", "White Spring Blossoms", true),
    MORNING_KITCHEN("morning-kitchen", "Cozy Morning Kitchen", true),
    BISON_SUNSET("bison-sunset", "Prairie Bison Sunset", true),
    GIRAFFE_SAVANNAH("giraffe-savannah", "Golden Savannah Giraffes", true),
    FOX_MEADOW("fox-meadow", "Sunlit Meadow Fox", true),
    DEER_FOREST("deer-forest", "Autumn Woodland Deer", true),
    GIRAFFE_WATERFALL("giraffe-waterfall", "Waterfall Mist Giraffe", true),
    HIGHLAND_MOON("highland-moon", "Highland Stag & Moon", true),
    ELEPHANT_LOTUS("elephant-lotus", "Emerald River Elephant", true),
    STAG_MAGNOLIA("stag-magnolia", "Magnolia Dusk Stag", true),
    FOX_MAGNOLIA("fox-magnolia", "Cherry Blossom Fox", true)
}

@Serializable
enum class ActiveView {
    HOME,
    LIBRARY,
    FOLDER,
    FAVORITE,
    RECENT_PLAY,
    RECENT_ADD,
    MOST_PLAY,
    PLAYLIST_DETAIL,
    DRIVE_MODE,
    LYRICS_MODE,
    VIDEOS
}

@Serializable
enum class TrendingAudioEffect(val label: String) {
    OFF("Normal"),
    BASS_BOOST("Super Bass"),
    SLOWED_REVERB("Slowed & Reverb"),
    NIGHTCORE("Nightcore (+Speed)"),
    HIFI_STUDIO("Lossless Studio")
}

@Serializable
data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "Music",
    val genre: String = "",
    val duration: Long = 0L, // in seconds
    val url: String = "",
    val coverArt: String = "",
    val folder: String = "Phone Storage",
    val isFavorite: Boolean = false,
    val playCount: Int = 0,
    val dateAdded: Long = 1672531200000L, // Jan 1, 2023 - built-in tracks default to past timestamp
    val lastPlayed: Long = 0L,
    val isOffline: Boolean = true,
    val lyrics: String = "",
    val bitrate: String = "320 kbps",
    val sampleRate: String = "44.1 kHz",
    val fileSize: String = "8.0 MB",
    val sourceType: String = "built-in"
) {
    val addedDate: Long get() = dateAdded
    val contentUri: String get() = url
    val durationMs: Long get() = duration * 1000L
}

@Serializable
data class Playlist(
    val id: String,
    val name: String,
    val color: String = "#38bdf8",
    val trackIds: List<String> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val isDefault: Boolean = false
)

@Serializable
data class EqualizerSettings(
    val enabled: Boolean = false,
    val preset: EqPreset = EqPreset.FLAT,
    val bands: Map<Int, Int> = mapOf(
        60 to 0,
        170 to 0,
        310 to 0,
        600 to 0,
        1000 to 0,
        3000 to 0,
        6000 to 0,
        12000 to 0,
        14000 to 0,
        16000 to 0
    ),
    val bassBoost: Int = 0, // 0..100
    val spatialReverb: Int = 0, // 0..100
    val trebleBoost: Int = 0 // 0..100
)

@Serializable
data class MusicBassSettings(
    val enabled: Boolean = false,
    val bassBoost: Int = 85,     // 0..100%
    val subBassRumble: Int = 80, // 0..100%
    val punchKick: Int = 75,     // 0..100%
    val clarityHighs: Int = 50,  // 0..100%
    val presetName: String = "Deep Bass",
    val virtualizerEnabled: Boolean = false,
    val virtualizerStrength: Int = 75, // 0..100%
    val soundBalanceEnabled: Boolean = false,
    val soundBalanceLeft: Float = 100f, // 0..100%
    val soundBalanceRight: Float = 100f // 0..100%
)

@Serializable
data class PlayerSettings(
    val use10BandsEqualizer: Boolean = true,
    val showHiddenFiles: Boolean = false,
    val showDirectories: Boolean = true,
    val keepScreenOn: Boolean = false,
    val forwardAndBackward: Boolean = true,
    val gaplessPlayback: Boolean = true,
    val accentColor: String = "emerald",

    // General
    val queueAfterSearching: String = "Search results",
    val showShuffleButton: Boolean = true,
    val libraryTabOrder: List<String> = listOf("Tracks", "Artists", "Albums", "Genres"),

    // Lyrics
    val desktopLyrics: Boolean = false,
    val carBluetoothLyrics: Boolean = true,
    val statusBarLyrics: String = "Off",

    // Audio
    val shakeToPlayNext: Boolean = false,
    val swipeToChangeSongs: Boolean = true,
    val allowOthersPlaying: Boolean = false,
    val playPauseFade: Boolean = false,
    val crossfadeSeconds: Int = 0,
    val openNowPlayingOnPlay: Boolean = false,
    val replayTheSong: Boolean = false,

    // ReplayGain
    val replayGainMode: String = "None",
    val replayGainPreamp: String = "0 dB",

    // Playlist
    val clickTracksAddToCurrentQueue: Boolean = false,
    val addMusicToPlaylistPosition: String = "Top",
    val smartPlaylistTrackLimit: String = "Past 6 months",

    // Notification
    val useNotificationBar: Boolean = true,
    val classicNotificationDesign: Boolean = false,
    val colorNotification: Boolean = false,

    // Lockscreen
    val lockScreenPlaying: Boolean = true,
    val lockScreenTimeFormat: String = "Auto",
    val lockScreenBackground: String = "Theme",

    // Headset
    val headsetPlayWhenInserted: Boolean = false,
    val headsetPauseWhenUnplugged: Boolean = true,
    val bluetoothAutostart: Boolean = false,

    // Others
    val useEnglishLanguage: Boolean = true,
    val hideUpdateReminder: Boolean = false
)
