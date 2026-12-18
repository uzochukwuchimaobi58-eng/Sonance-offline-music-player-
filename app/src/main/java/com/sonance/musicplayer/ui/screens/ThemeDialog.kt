package com.sonance.musicplayer.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.animation.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.sonance.musicplayer.MusicApplication
import com.sonance.musicplayer.model.AppTheme
import com.sonance.musicplayer.model.ThemeConfig
import com.sonance.musicplayer.model.ThemeRepository
import com.sonance.musicplayer.ui.components.AdMobBanner
import com.sonance.musicplayer.ui.components.PRODUCTION_REWARDED_UNIT_ID
import com.sonance.musicplayer.ui.components.RewardedAdController

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun ThemeDialog(
    isOpen: Boolean,
    onClose: () -> Unit,
    currentTheme: AppTheme,
    onSelectTheme: (AppTheme) -> Unit,
    theme: ThemeConfig,
    isPro: Boolean = false,
    admobEnabled: Boolean = true,
    onOpenProUpgrade: () -> Unit = {},
    unlockedThemeIds: Set<String> = emptySet(),
    onUnlockThemeByAd: (AppTheme) -> Unit = {},
    customWallpaperUri: String? = null,
    onSetCustomWallpaperUri: (String?) -> Unit = {},
    rewardedAdUnitId: String = PRODUCTION_REWARDED_UNIT_ID,
    monthlyPriceLabel: String = "$0.65"
) {
    if (!isOpen) return

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showAccentColorDialog by remember { mutableStateOf(false) }
    var showProWallpapersDialog by remember { mutableStateOf(false) }
    var pendingUnlockWallpaper by remember { mutableStateOf<AppTheme?>(null) }

    val isAdsReady by MusicApplication.isAdsInitialized.collectAsState()
    LaunchedEffect(isOpen, isPro, admobEnabled, isAdsReady) {
        if (isOpen && !isPro && admobEnabled && isAdsReady && !RewardedAdController.hasReachedSessionAdLimit()) {
            RewardedAdController.loadRewardedAd(context.applicationContext, rewardedAdUnitId)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val persistedUriString = withContext(Dispatchers.IO) {
                    try {
                        context.contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    } catch (_: Throwable) {}
                    try {
                        val destFile = java.io.File(context.filesDir, "custom_wallpaper_${System.currentTimeMillis()}.jpg")
                        // Remove previous cached custom wallpaper files to save storage
                        context.filesDir.listFiles()?.filter { it.name.startsWith("custom_wallpaper_") }?.forEach { it.delete() }
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            destFile.outputStream().use { output ->
                                input.copyTo(output)
                            }
                        }
                        if (destFile.exists() && destFile.length() > 0L) {
                            Uri.fromFile(destFile).toString()
                        } else {
                            uri.toString()
                        }
                    } catch (_: Throwable) {
                        uri.toString()
                    }
                }
                onSetCustomWallpaperUri(persistedUriString)
                Toast.makeText(context, "Custom wallpaper applied across the app!", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val allThemes = remember {
        listOf(
            // Top Row matching Images 2 & 3 (Album is item 0, then Dandelion Sky [Ad/Pro], Nature Flower [Free])
            AppTheme.DANDELION_SKY,
            AppTheme.NATURE_FLOWER,
            // Newly added Free Cityscape & Twilight Wallpapers
            AppTheme.CRUISE_NIGHT,
            AppTheme.MOONLIT_BRIDGE,
            AppTheme.STADIUM_NIGHT,
            AppTheme.HARBOR_FIREWORKS,
            AppTheme.TWILIGHT_COAST,
            AppTheme.AQUEDUCT_AVENUES,
            AppTheme.CRIMSON_TOWER,
            AppTheme.GOLDEN_HARBOR_NIGHT,
            AppTheme.SUNSET_STAIRWAY,
            AppTheme.GALATA_EVENING,
            AppTheme.SUNSET_PROMENADE,
            AppTheme.PASTEL_FERRY,
            AppTheme.ROSE_SKYLINE_TRAM,
            AppTheme.WHEAT_CYAN,
            AppTheme.MARIGOLD_TEAL,
            AppTheme.DAISY_TURQUOISE,
            AppTheme.PINK_ROSES,
            AppTheme.PEACH_BRANCH,
            AppTheme.MISTY_LAKE,
            AppTheme.VALLEY_RIVER,
            AppTheme.GRASS_HEADPHONES,
            AppTheme.MOSS_MUSHROOM,
            AppTheme.SUNSET_PEAKS,
            AppTheme.GRASS_PUPPY,
            AppTheme.GOLDEN_KITTEN,

            // Free Classic Theme
            AppTheme.DARK_AMOLED,

            // Photographic & Visual Themes (Pro or Watch Ad)
            AppTheme.ANIMAL_PETS,
            AppTheme.CRIMSON_COUNTDOWN,
            AppTheme.SKY_BLOSSOM,
            AppTheme.ROMANTIC_DREAMS,
            AppTheme.SYNTHWAVE_NEON,
            AppTheme.SUNSET_OCEAN,
            AppTheme.MOUNTAIN_BLUR,
            AppTheme.STUDIO_PIANO,
            AppTheme.AUTUMN_BOKEH,
            AppTheme.ROCK_PLAYLIST,
            AppTheme.DARK_SLATE,
            AppTheme.FROSTED_GLASS,
            AppTheme.MONOCHROME_SPOKE,
            AppTheme.EMERALD_ARC,
            AppTheme.WEEKLY_BLUE,
            AppTheme.TROPICAL_DUSK,
            AppTheme.CAMPUS_SUNSHINE,
            AppTheme.BOHO_PAMPAS,
            AppTheme.ALPINE_LAKE,
            AppTheme.LIQUID_CHROME,

            // Classic & VIP Themes
            AppTheme.CYBERPUNK,
            AppTheme.MIDNIGHT_BLUE,
            AppTheme.SUNSET_WARM,
            AppTheme.EMERALD_FOREST,
            AppTheme.CRIMSON_RUBY,
            AppTheme.GOLDEN_LUXURY,
            AppTheme.LIGHT_MINIMAL,
            AppTheme.ROYAL_AMETHYST,
            AppTheme.AURORA_BOREALIS,
            AppTheme.CARBON_TITANIUM,
            AppTheme.ROSE_GOLD_LUXE,
            AppTheme.NEON_MATRIX
        )
    }

    val proWildlifeThemes = remember {
        listOf(
            // Newly added PRO Wallpapers
            AppTheme.REEDS_TWILIGHT,
            AppTheme.OPEN_BOOK_PAGES,
            AppTheme.SUNLIT_EMBRACE,
            AppTheme.SUNLIT_WINDOW,
            AppTheme.ALPINE_CLOUD_DUSK,
            AppTheme.ALPINE_GOLDEN_DAWN,
            AppTheme.SPRING_BLOSSOMS,
            AppTheme.MORNING_KITCHEN,
            // Existing PRO Wildlife Wallpapers
            AppTheme.BISON_SUNSET,
            AppTheme.GIRAFFE_SAVANNAH,
            AppTheme.FOX_MEADOW,
            AppTheme.DEER_FOREST,
            AppTheme.GIRAFFE_WATERFALL,
            AppTheme.HIGHLAND_MOON,
            AppTheme.ELEPHANT_LOTUS,
            AppTheme.STAG_MAGNOLIA,
            AppTheme.FOX_MAGNOLIA
        )
    }

    fun isThemeUnlocked(item: AppTheme): Boolean {
        return !item.isProOnly || isPro || unlockedThemeIds.contains(item.idStr)
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(theme.bgCanvas)
                .testTag("themes_screen")
        ) {
            // Live Background Wallpaper shining behind the Themes screen
            if (customWallpaperUri != null) {
                AsyncImage(
                    model = customWallpaperUri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.50f)))
            } else if (theme.coverDrawableRes != null) {
                Image(
                    painter = painterResource(id = theme.coverDrawableRes),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().scale(1.06f)
                )
                Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.50f)))
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Top Header Bar: Back Arrow | Wallpapers | Accent Color & PRO Wallpapers beside it
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("btn_close_themes")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(2.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Wallpapers",
                                color = Color.White,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "All app wallpapers unlocked free",
                                color = Color(0xFF86EFAC),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    // Top icons: Color Picker + PRO Wildlife Wallpapers Pack beside it (never pushed off-screen)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(
                            onClick = { showAccentColorDialog = true },
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("btn_theme_color_picker")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(theme.accentColor)
                                    .border(2.dp, Color.White, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ColorLens,
                                    contentDescription = "Accent Colors",
                                    tint = Color.Black,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        // PRO Wallpaper Pack icon directly beside the color icon
                        IconButton(
                            onClick = { showProWallpapersDialog = true },
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("btn_wallpaper_pro_pack")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.linearGradient(
                                            listOf(Color(0xFFFFD700), Color(0xFFF59E0B))
                                        )
                                    )
                                    .border(2.dp, Color.White, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WorkspacePremium,
                                    contentDescription = "PRO Wallpapers",
                                    tint = Color(0xFF1F1606),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Responsive Wallpaper Cards Grid (3 columns on phones, adapts cleanly on tablets)
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 104.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 10.dp)
                ) {
                    // First item is the "↑ Album" custom wallpaper upload card
                    item {
                        AlbumUploadCard(
                            isActive = customWallpaperUri != null,
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onClear = {
                                onSetCustomWallpaperUri(null)
                                Toast.makeText(context, "Custom wallpaper cleared", Toast.LENGTH_SHORT).show()
                            }
                        )
                    }

                    items(allThemes, key = { it.idStr }, contentType = { "theme_card" }) { item ->
                        val cfg = ThemeRepository.getTheme(item)
                        val isCurrentlyActive = (item == currentTheme && customWallpaperUri == null)

                        ThemeWallpaperCard(
                            theme = item,
                            cfg = cfg,
                            isActive = isCurrentlyActive,
                            isUnlocked = true,
                            onClick = {
                                if (customWallpaperUri != null) {
                                    onSetCustomWallpaperUri(null)
                                }
                                onSelectTheme(item)
                                Toast.makeText(context, "${item.displayName} wallpaper applied!", Toast.LENGTH_SHORT).show()
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    // Accent Color Picker Dialog from Settings
    if (showAccentColorDialog) {
        val accentOptions = listOf(
            Triple("Emerald Forest", Color(0xFF18AD75), AppTheme.EMERALD_FOREST),
            Triple("Golden Luxury", Color(0xFFF9BE39), AppTheme.GOLDEN_LUXURY),
            Triple("Dark Slate", Color(0xFF06B6D4), AppTheme.DARK_SLATE),
            Triple("Cyberpunk", Color(0xFFA855F7), AppTheme.CYBERPUNK),
            Triple("Sunset Warm", Color(0xFFF97316), AppTheme.SUNSET_WARM),
            Triple("Crimson Ruby", Color(0xFFEF4444), AppTheme.CRIMSON_RUBY),
            Triple("Dark AMOLED", Color(0xFFF9BE39), AppTheme.DARK_AMOLED),
            Triple("Light Minimal", Color(0xFF2563EB), AppTheme.LIGHT_MINIMAL),
            // Pro VIP Accents
            Triple("Royal Amethyst", Color(0xFFD946EF), AppTheme.ROYAL_AMETHYST),
            Triple("Aurora Cyan", Color(0xFF00F5D4), AppTheme.AURORA_BOREALIS),
            Triple("Titanium Gold", Color(0xFFF59E0B), AppTheme.CARBON_TITANIUM),
            Triple("Rose Gold Luxe", Color(0xFFFB7185), AppTheme.ROSE_GOLD_LUXE),
            Triple("Neon Matrix", Color(0xFF22C55E), AppTheme.NEON_MATRIX)
        )

        AlertDialog(
            onDismissRequest = { showAccentColorDialog = false },
            containerColor = theme.sidebarBg,
            title = {
                Text("Select Accent Color", color = theme.textPrimary, fontWeight = FontWeight.Bold)
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    accentOptions.forEach { (name, color, appTheme) ->
                        val isSelected = currentTheme == appTheme

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) theme.accentColor.copy(alpha = 0.15f) else Color.Transparent)
                                .clickable {
                                    onSelectTheme(appTheme)
                                    showAccentColorDialog = false
                                    Toast.makeText(context, "$name accent color applied!", Toast.LENGTH_SHORT).show()
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(color)
                                    .border(2.dp, if (isSelected) Color.White else Color.Transparent, CircleShape)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Text(
                                text = name,
                                color = if (isSelected) theme.accentColor else theme.textPrimary,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 15.sp,
                                modifier = Modifier.weight(1f)
                            )
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Selected",
                                    tint = theme.accentColor,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAccentColorDialog = false }) {
                    Text("Done", color = theme.accentColor)
                }
            }
        )
    }

    // PRO Wildlife Wallpapers Selector Dialog (Images 1–9)
    if (showProWallpapersDialog) {
        val goldColor = Color(0xFFFFD700)
        Dialog(
            onDismissRequest = { showProWallpapersDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .widthIn(max = 560.dp)
                    .fillMaxHeight(0.84f)
                    .clip(RoundedCornerShape(22.dp))
                    .border(1.2.dp, goldColor.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
                    .testTag("dialog_pro_wallpapers"),
                color = Color(0xFF11151E)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(goldColor.copy(alpha = 0.18f))
                                    .border(1.dp, goldColor, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WorkspacePremium,
                                    contentDescription = null,
                                    tint = goldColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "PRO Wallpapers",
                                    color = Color.White,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isPro) {
                                        "${proWildlifeThemes.size} Exclusive PRO Wallpapers Unlocked"
                                    } else {
                                        "Tap any wallpaper to unlock 24h free or Go PRO"
                                    },
                                    color = goldColor,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        IconButton(
                            onClick = { showProWallpapersDialog = false },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = Color.White.copy(alpha = 0.8f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 96.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        items(proWildlifeThemes, key = { it.idStr }, contentType = { "pro_theme_card" }) { item ->
                            val cfg = ThemeRepository.getTheme(item)
                            val isCurrentlyActive = (item == currentTheme && customWallpaperUri == null)
                            val unlocked = isThemeUnlocked(item)
                            val isTrialPass = item.isProOnly && !isPro && unlocked

                            ThemeWallpaperCard(
                                theme = item,
                                cfg = cfg,
                                isActive = isCurrentlyActive,
                                isUnlocked = unlocked,
                                isTrialPass = isTrialPass,
                                onClick = {
                                    if (!unlocked) {
                                        pendingUnlockWallpaper = item
                                    } else {
                                        if (customWallpaperUri != null) {
                                            onSetCustomWallpaperUri(null)
                                        }
                                        onSelectTheme(item)
                                        showProWallpapersDialog = false
                                        Toast.makeText(context, "${item.displayName} wallpaper applied!", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            )
                        }
                    }

                    if (!isPro) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = {
                                showProWallpapersDialog = false
                                onOpenProUpgrade()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("btn_pro_wallpapers_unlock"),
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = goldColor)
                        ) {
                            Icon(
                                imageVector = Icons.Default.WorkspacePremium,
                                contentDescription = null,
                                tint = Color(0xFF1F1606),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Unlock All ${proWildlifeThemes.size} PRO Wallpapers • From $monthlyPriceLabel/mo",
                                color = Color(0xFF1F1606),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }

    val targetWallpaper = pendingUnlockWallpaper
    if (targetWallpaper != null) {
        val targetCfg = ThemeRepository.getTheme(targetWallpaper)
        val goldColor = Color(0xFFFFD700)
        AlertDialog(
            onDismissRequest = { pendingUnlockWallpaper = null },
            containerColor = Color(0xFF151923),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (targetCfg.coverDrawableRes != null) {
                        Image(
                            painter = painterResource(id = targetCfg.coverDrawableRes),
                            contentDescription = targetWallpaper.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, goldColor.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                        )
                    }
                    Column {
                        Text(
                            text = targetWallpaper.displayName,
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Try free for 24h or unlock all with PRO",
                            color = goldColor,
                            fontSize = 12.sp
                        )
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (admobEnabled) {
                        Button(
                            onClick = {
                                val activity = context.findActivity()
                                if (activity == null || activity.isFinishing || activity.isDestroyed) {
                                    Toast.makeText(context, RewardedAdController.unavailableMessage(), Toast.LENGTH_SHORT).show()
                                    return@Button
                                }
                                RewardedAdController.showRewardedAd(
                                    activity = activity,
                                    adUnitId = rewardedAdUnitId,
                                    onUserEarnedReward = {
                                        onUnlockThemeByAd(targetWallpaper)
                                        if (customWallpaperUri != null) {
                                            onSetCustomWallpaperUri(null)
                                        }
                                        onSelectTheme(targetWallpaper)
                                        pendingUnlockWallpaper = null
                                        showProWallpapersDialog = false
                                        Toast.makeText(
                                            context,
                                            "${targetWallpaper.displayName} unlocked for 24 hours!",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    onAdUnavailable = {
                                        Toast.makeText(
                                            context,
                                            RewardedAdController.unavailableMessage(),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_watch_ad_wallpaper_unlock"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayCircle,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Watch Short Ad • Unlock 24h Free",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            pendingUnlockWallpaper = null
                            showProWallpapersDialog = false
                            onOpenProUpgrade()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_pro_wallpaper_upgrade_choice"),
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.2.dp, goldColor)
                    ) {
                        Icon(
                            imageVector = Icons.Default.WorkspacePremium,
                            contentDescription = null,
                            tint = goldColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Go PRO Forever • From $monthlyPriceLabel/mo",
                            color = goldColor,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { pendingUnlockWallpaper = null }) {
                    Text("Not Now", color = Color.White.copy(alpha = 0.7f))
                }
            }
        )
    }
}

/**
 * The "↑ Album" card shown as the first card in Screenshot_20260926-085406.jpg
 */
@Composable
private fun AlbumUploadCard(
    isActive: Boolean,
    onClick: () -> Unit,
    onClear: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.68f)
            .clip(RoundedCornerShape(8.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF2C253B), Color(0xFF1E1929))
                )
            )
            .border(
                width = if (isActive) 2.dp else 1.dp,
                color = if (isActive) Color(0xFF10B981) else Color.White.copy(alpha = 0.15f),
                shape = RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .testTag("card_album_upload"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(62.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.25f)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.FileUpload,
                        contentDescription = "Upload from Album",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        text = "Album",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        if (isActive) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF10B981)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

/**
 * 3-Column Portrait Wallpaper Card matching Screenshot_20260926-085406.jpg
 */
@Composable
private fun ThemeWallpaperCard(
    theme: AppTheme,
    cfg: ThemeConfig,
    isActive: Boolean,
    isUnlocked: Boolean,
    isTrialPass: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.68f)
            .clip(RoundedCornerShape(8.dp))
            .border(
                width = if (isActive) 2.5.dp else 0.dp,
                color = if (isActive) Color.White else Color.Transparent,
                shape = RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .testTag("theme_card_${theme.name}")
    ) {
        // Full bleed background picture (slight scale crops screenshot edge borders cleanly)
        if (cfg.coverDrawableRes != null) {
            Image(
                painter = painterResource(id = cfg.coverDrawableRes),
                contentDescription = theme.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().scale(1.06f)
            )
        } else {
            // Elegant gradient composition for themes without a photographic asset
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                cfg.accentColor.copy(alpha = 0.85f),
                                cfg.headerBg,
                                cfg.bgCanvas
                            )
                        )
                    )
            ) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = theme.displayName,
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Active Checkmark Badge (Centered white circle with checkmark, exactly as in screenshot!)
        if (isActive) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Applied",
                    tint = Color(0xFF10B981),
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // Badge: PRO crown for PRO wallpapers, 24H when temporarily unlocked, FREE for free wallpapers
        val badgeBg = when {
            isTrialPass -> Color(0xFF10B981).copy(alpha = 0.94f)
            theme.isProOnly -> Color(0xFFFFD700).copy(alpha = 0.94f)
            else -> Color(0xFF10B981).copy(alpha = 0.90f)
        }
        val badgeTextColor = if (theme.isProOnly && !isTrialPass) Color(0xFF1F1606) else Color.White
        Surface(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(5.dp),
            shape = RoundedCornerShape(4.dp),
            color = badgeBg
        ) {
            Text(
                text = when {
                    isTrialPass -> "24H"
                    theme.isProOnly -> "PRO"
                    else -> "FREE"
                },
                color = badgeTextColor,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
            )
        }

        if (!isUnlocked) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(5.dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.65f))
                    .border(1.dp, Color(0xFFFFD700).copy(alpha = 0.8f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "PRO Locked",
                    tint = Color(0xFFFFD700),
                    modifier = Modifier.size(11.dp)
                )
            }
        }

        // Bottom Title Scrim
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                    )
                )
                .padding(horizontal = 4.dp, vertical = 4.dp)
        ) {
            Text(
                text = theme.displayName,
                color = Color.White,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
