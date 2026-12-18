package com.sonance.musicplayer.ui.screens

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sonance.musicplayer.R
import com.sonance.musicplayer.billing.GooglePlayBillingManager
import com.sonance.musicplayer.model.ThemeConfig
import com.sonance.musicplayer.model.UserSubscription
import kotlinx.coroutines.delay

@Composable
fun ProUpgradeDialog(
    isOpen: Boolean,
    onClose: () -> Unit,
    subscription: UserSubscription,
    onSubscribe: (plan: String, price: String, email: String, provider: String) -> Unit,
    onRestorePurchases: ((Boolean, String) -> Unit) -> Unit = {},
    theme: ThemeConfig,
    defaultMonthlyPrice: String = "$0.65",
    defaultYearlyPrice: String = "$1.99",
    defaultOneTimePrice: String = "$4.99"
) {
    if (!isOpen) return

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val billingManager = remember { GooglePlayBillingManager.getInstance(context) }
    val isBillingConnected by billingManager.isConnected.collectAsState()
    val queriedProducts by billingManager.products.collectAsState()

    // 0: Monthly ($0.65/mo), 1: Yearly ($1.99/yr), 2: One-Time Lifetime ($4.99)
    var selectedPlanIndex by remember { mutableIntStateOf(1) }
    var isRestoring by remember { mutableStateOf(false) }
    var isProcessing by remember { mutableStateOf(false) }
    var showPlansForActivePro by remember { mutableStateOf(false) }

    // Auto-dismiss ONLY if we were actively processing a purchase flow that just succeeded
    LaunchedEffect(subscription.isPro, isProcessing) {
        if (isProcessing && subscription.isPro) {
            isProcessing = false
            Toast.makeText(context, "Music Player PRO VIP Activated! All ads removed.", Toast.LENGTH_LONG).show()
            onClose()
        }
    }

    // Safety timeout so UI never hangs on PROCESSING
    LaunchedEffect(isProcessing) {
        if (isProcessing) {
            delay(12000L)
            if (isProcessing) {
                isProcessing = false
            }
        }
    }

    // Listen to billing failures or cancellations to release UI
    DisposableEffect(billingManager) {
        billingManager.onPurchaseFailed = { msg ->
            isProcessing = false
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
        onDispose {
            billingManager.onPurchaseFailed = null
        }
    }

    val goldAccent = Color(0xFFF3C78B)
    val goldDark = Color(0xFFE5B56E)
    val goldBorder = Color(0xFFE8BC78)
    val bgDark = Color(0xFF0C0B0E)
    val cardBg = Color(0xFF1B1A1E)
    val cardUnselectedBg = Color(0xFF141316)
    val textMuted = Color(0xFF8F8B83)

    // Dynamic Google Play billing prices for Monthly (sonance_monthly), Yearly (sonance_yearly), and Lifetime (sonance_lifetime)
    val monthlyProduct = queriedProducts[GooglePlayBillingManager.PRODUCT_MONTHLY]
        ?: queriedProducts.values.firstOrNull { prod ->
            prod.productType == com.android.billingclient.api.BillingClient.ProductType.SUBS &&
                (prod.productId.contains("month", ignoreCase = true) ||
                    prod.subscriptionOfferDetails?.any {
                        it.basePlanId == GooglePlayBillingManager.BASE_PLAN_MONTHLY
                    } == true)
        }

    val monthlyOffer = monthlyProduct?.subscriptionOfferDetails?.find {
        it.basePlanId == GooglePlayBillingManager.BASE_PLAN_MONTHLY
    } ?: monthlyProduct?.subscriptionOfferDetails?.find {
        it.basePlanId.contains("month", ignoreCase = true)
    } ?: monthlyProduct?.subscriptionOfferDetails?.firstOrNull()

    val monthlyPrice = monthlyOffer?.pricingPhases?.pricingPhaseList?.firstOrNull()?.formattedPrice
        ?: defaultMonthlyPrice

    val yearlyProduct = queriedProducts[GooglePlayBillingManager.PRODUCT_YEARLY]
        ?: queriedProducts.values.firstOrNull { prod ->
            prod.productType == com.android.billingclient.api.BillingClient.ProductType.SUBS &&
                (prod.productId.contains("year", ignoreCase = true) ||
                    prod.subscriptionOfferDetails?.any {
                        it.basePlanId == GooglePlayBillingManager.BASE_PLAN_YEARLY
                    } == true)
        }

    val yearlyOffer = yearlyProduct?.subscriptionOfferDetails?.find {
        it.basePlanId == GooglePlayBillingManager.BASE_PLAN_YEARLY
    } ?: yearlyProduct?.subscriptionOfferDetails?.find {
        it.basePlanId.contains("year", ignoreCase = true)
    } ?: yearlyProduct?.subscriptionOfferDetails?.firstOrNull()

    val yearlyPrice = yearlyOffer?.pricingPhases?.pricingPhaseList?.firstOrNull()?.formattedPrice
        ?: defaultYearlyPrice

    val oneTimeProduct = GooglePlayBillingManager.INAPP_CANDIDATE_IDS.firstNotNullOfOrNull { queriedProducts[it] }
        ?: queriedProducts.values.firstOrNull { it.productType == com.android.billingclient.api.BillingClient.ProductType.INAPP }

    val oneTimePrice = oneTimeProduct?.let { prod ->
        prod.oneTimePurchaseOfferDetails?.formattedPrice
    } ?: defaultOneTimePrice

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .testTag("dialog_pro_upgrade"),
            color = bgDark
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF0C0B0E))
            ) {
                // Full-bleed Payment Screen Background Image (Image 10)
                Image(
                    painter = painterResource(id = R.drawable.img_payment_pro_bg),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier
                        .fillMaxSize()
                        .scale(1.08f)
                )

                // Dark scrim fading downward so the portrait shines at top & payment controls stay razor-sharp
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Black.copy(alpha = 0.24f),
                                0.34f to Color(0xFF0C0B0E).copy(alpha = 0.62f),
                                0.68f to Color(0xFF0C0B0E).copy(alpha = 0.88f),
                                1.0f to Color(0xFF0C0B0E).copy(alpha = 0.96f)
                            )
                        )
                )

                // Scrollable main content
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .widthIn(max = 640.dp)
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    // Top Bar: [X] Close button & [Restore] action
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("btn_close_pro")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        TextButton(
                            onClick = {
                                if (!isRestoring) {
                                    isRestoring = true
                                    onRestorePurchases { success, msg ->
                                        isRestoring = false
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        if (success) onClose()
                                    }
                                }
                            },
                            modifier = Modifier.testTag("btn_restore_pro")
                        ) {
                            Text(
                                text = if (isRestoring) "Restoring..." else "Restore Purchases",
                                color = Color.White.copy(alpha = 0.75f),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    // Brand: MUSIC PLAYER [PRO]
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    ) {
                        Text(
                            text = "MUSIC PLAYER",
                            color = Color.White,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.sp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .border(1.2.dp, goldDark, RoundedCornerShape(6.dp))
                                .background(goldDark.copy(alpha = 0.15f), RoundedCornerShape(6.dp))
                                .clip(RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "PRO",
                                color = goldDark,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.5.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Check if User already has PRO and is not requesting to switch/view plans
                    if (subscription.isPro && !showPlansForActivePro) {
                        // --- PRO ACTIVE SCREEN ---
                        Text(
                            text = "Music Player PRO VIP Active",
                            color = Color(0xFFF7F3EB),
                            fontSize = 32.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = "You have full VIP access. Advertisements are removed, all themes are unlocked, and audio is set to lossless studio quality.",
                            color = textMuted,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )

                        Spacer(modifier = Modifier.height(28.dp))

                        // Active Benefits Card
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .border(1.dp, goldBorder.copy(alpha = 0.4f), RoundedCornerShape(18.dp)),
                            color = cardBg
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Current Status",
                                        color = textMuted,
                                        fontSize = 13.sp
                                    )
                                    Surface(
                                        color = goldDark.copy(alpha = 0.2f),
                                        shape = RoundedCornerShape(6.dp),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, goldDark)
                                    ) {
                                        Text(
                                            text = "ACTIVE VIP",
                                            color = goldDark,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }

                                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                                ProBenefitRow(
                                    icon = {
                                        Icon(Icons.Default.Block, contentDescription = null, tint = goldAccent, modifier = Modifier.size(22.dp))
                                    },
                                    title = "All Ads Removed Forever"
                                )

                                ProBenefitRow(
                                    icon = {
                                        Icon(
                                            painter = painterResource(id = R.drawable.ic_theme_shirt),
                                            contentDescription = null,
                                            tint = goldAccent,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    },
                                    title = "All VIP Themes Unlocked"
                                )

                                ProBenefitRow(
                                    icon = {
                                        Icon(Icons.Default.GraphicEq, contentDescription = null, tint = goldAccent, modifier = Modifier.size(22.dp))
                                    },
                                    title = "Lossless 32-bit Studio Audio"
                                )

                                ProBenefitRow(
                                    icon = {
                                        Icon(Icons.Default.Diamond, contentDescription = null, tint = goldAccent, modifier = Modifier.size(22.dp))
                                    },
                                    title = "Lifetime Future Updates & Features"
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(32.dp))

                        // Action 1: Manage Google Play Subscription
                        Button(
                            onClick = {
                                try {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/account/subscriptions"))
                                    context.startActivity(intent)
                                } catch (_: Throwable) {
                                    Toast.makeText(context, "Open Google Play > Subscriptions to manage your plan", Toast.LENGTH_LONG).show()
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("btn_manage_google_play_subscriptions"),
                            shape = RoundedCornerShape(26.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = goldAccent)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ShoppingCart,
                                contentDescription = null,
                                tint = Color(0xFF1E170A),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Manage on Google Play",
                                color = Color(0xFF1E170A),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }



                        // Action 2: Close
                        OutlinedButton(
                            onClick = onClose,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(24.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
                        ) {
                            Text(
                                text = "Close",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            TextButton(onClick = { showPlansForActivePro = true }) {
                                Text(
                                    text = "View Subscription Plans & Pricing",
                                    color = goldAccent.copy(alpha = 0.7f),
                                    fontSize = 12.sp
                                )
                            }
                        }
                    } else {
                        // --- PRO UPGRADE & PURCHASE SCREEN ---
                        Text(
                            text = "Join PRO",
                            color = Color(0xFFF7F3EB),
                            fontSize = 38.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )

                        Spacer(modifier = Modifier.height(30.dp))

                        // Features Checklist with checkmarks on the right
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(20.dp)
                        ) {
                            ProBenefitRow(
                                icon = {
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .border(1.5.dp, Color(0xFFF3C78B), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "AD",
                                            color = Color(0xFFF3C78B),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Black
                                        )
                                    }
                                },
                                title = "Remove all ads"
                            )

                            ProBenefitRow(
                                icon = {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_theme_shirt),
                                        contentDescription = null,
                                        tint = Color(0xFFF3C78B),
                                        modifier = Modifier.size(24.dp)
                                    )
                                },
                                title = "Unlock all themes"
                            )

                            ProBenefitRow(
                                icon = {
                                    Icon(
                                        imageVector = Icons.Default.Diamond,
                                        contentDescription = null,
                                        tint = Color(0xFFF3C78B),
                                        modifier = Modifier.size(24.dp)
                                    )
                                },
                                title = "Enjoy all features"
                            )
                        }

                        Spacer(modifier = Modifier.height(38.dp))

                        // Plan selection cards: [Monthly - $0.65] | [Yearly - $1.99] | [One-Time - $4.99]
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Monthly Card ($0.65/mo)
                            val isMonthlySelected = selectedPlanIndex == 0
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(top = 10.dp)
                            ) {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(18.dp))
                                        .border(
                                            width = if (isMonthlySelected) 2.dp else 1.dp,
                                            color = if (isMonthlySelected) goldBorder else Color(0xFF28272C),
                                            shape = RoundedCornerShape(18.dp)
                                        )
                                        .clickable { selectedPlanIndex = 0 }
                                        .testTag("plan_card_monthly"),
                                    color = if (isMonthlySelected) cardBg else cardUnselectedBg
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 20.dp, horizontal = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = "Monthly",
                                            color = Color(0xFFDCD8D0),
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1
                                        )
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Text(
                                            text = monthlyPrice,
                                            color = Color.White,
                                            fontSize = 17.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1
                                        )
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Text(
                                            text = "per month",
                                            color = textMuted,
                                            fontSize = 11.sp,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            // Yearly Card ($1.99/yr) with Best Value badge
                            val isYearlySelected = selectedPlanIndex == 1
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(top = 10.dp)
                            ) {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(18.dp))
                                        .border(
                                            width = if (isYearlySelected) 2.dp else 1.dp,
                                            color = if (isYearlySelected) goldBorder else Color(0xFF28272C),
                                            shape = RoundedCornerShape(18.dp)
                                        )
                                        .clickable { selectedPlanIndex = 1 }
                                        .testTag("plan_card_yearly"),
                                    color = if (isYearlySelected) cardBg else cardUnselectedBg
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 20.dp, horizontal = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = "Yearly",
                                            color = Color(0xFFDCD8D0),
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1
                                        )
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Text(
                                            text = yearlyPrice,
                                            color = Color.White,
                                            fontSize = 17.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1
                                        )
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Text(
                                            text = "per year",
                                            color = textMuted,
                                            fontSize = 11.sp,
                                            maxLines = 1
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .offset(y = (-10).dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFF10B981))
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "SAVE 74%",
                                        color = Color.White,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Black,
                                        maxLines = 1
                                    )
                                }
                            }

                            // One-Time Lifetime Card ($4.99) with badge
                            val isOneTimeSelected = selectedPlanIndex == 2
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(top = 10.dp)
                            ) {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(18.dp))
                                        .border(
                                            width = if (isOneTimeSelected) 2.dp else 1.dp,
                                            color = if (isOneTimeSelected) goldBorder else Color(0xFF28272C),
                                            shape = RoundedCornerShape(18.dp)
                                        )
                                        .clickable { selectedPlanIndex = 2 }
                                        .testTag("plan_card_lifetime"),
                                    color = if (isOneTimeSelected) cardBg else cardUnselectedBg
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 20.dp, horizontal = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = "One-Time",
                                            color = Color(0xFFDCD8D0),
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1
                                        )
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Text(
                                            text = oneTimePrice,
                                            color = Color.White,
                                            fontSize = 17.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1
                                        )
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Text(
                                            text = "one-time",
                                            color = textMuted,
                                            fontSize = 11.sp,
                                            maxLines = 1
                                        )
                                    }
                                }

                                // LIFETIME badge
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .offset(y = (-10).dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFFF3C78B))
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "LIFETIME",
                                        color = Color(0xFF201607),
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Black,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(34.dp))

                        // SUBSCRIBE NOW Button (Connected directly to Google Play Billing)
                        Button(
                            onClick = {
                                if (isProcessing) return@Button

                                // Verify user network connection (data or Wi-Fi) before calling Google Billing
                                if (!com.sonance.musicplayer.util.NetworkHelper.isNetworkAvailable(context)) {
                                    Toast.makeText(context, "No internet connection. Please turn on Wi-Fi or mobile data to proceed with payment.", Toast.LENGTH_LONG).show()
                                    return@Button
                                }

                                isProcessing = true
                                val selectedPlan = when (selectedPlanIndex) {
                                    0 -> "monthly"
                                    1 -> "yearly"
                                    else -> "lifetime"
                                }

                                val activity = context as? Activity
                                if (activity != null) {
                                    billingManager.launchPurchaseFlow(
                                        activity = activity,
                                        plan = selectedPlan,
                                        onFallbackSimulation = null
                                    )
                                } else {
                                    isProcessing = false
                                    Toast.makeText(context, "Cannot find parent activity for Google Play Billing", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .testTag("btn_subscribe_now"),
                            shape = RoundedCornerShape(28.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = goldAccent),
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                if (isProcessing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = Color(0xFF1E170A),
                                        strokeWidth = 2.5.dp
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "CONNECTING GOOGLE PLAY...",
                                        color = Color(0xFF1E170A),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Black,
                                        letterSpacing = 0.5.sp
                                    )
                                } else {
                                    Text(
                                        text = "SUBSCRIBE NOW",
                                        color = Color(0xFF1E170A),
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Black,
                                        letterSpacing = 0.6.sp
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = null,
                                        tint = Color(0xFF1E170A),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }



                        if (showPlansForActivePro) {
                            Spacer(modifier = Modifier.height(10.dp))
                            TextButton(
                                onClick = { showPlansForActivePro = false },
                                modifier = Modifier.align(Alignment.CenterHorizontally)
                            ) {
                                Text("Back to VIP Status", color = textMuted, fontSize = 13.sp)
                            }
                        }

                        Spacer(modifier = Modifier.height(24.dp))

                        // Legal disclaimers for Google Play subscriptions
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "1. If you do not cancel your subscription 24 hours before the end of the current period, it will automatically renew.",
                                color = Color(0xFF6E6A63),
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp
                            )
                            Text(
                                text = "2. Once the purchase is confirmed, payment will be charged to your Google Play account.",
                                color = Color(0xFF6E6A63),
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp
                            )
                            Text(
                                text = "3. Subscriptions can be managed or canceled anytime via Google Play Store > Payments & subscriptions.",
                                color = Color(0xFF6E6A63),
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp
                            )
                        }

                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ProBenefitRow(
    icon: @Composable () -> Unit,
    title: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier.size(28.dp),
                contentAlignment = Alignment.Center
            ) {
                icon()
            }
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                text = title,
                color = Color(0xFFFAF7F2),
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        Icon(
            imageVector = Icons.Default.Check,
            contentDescription = "Included",
            tint = Color(0xFFF3C78B),
            modifier = Modifier.size(22.dp)
        )
    }
}
