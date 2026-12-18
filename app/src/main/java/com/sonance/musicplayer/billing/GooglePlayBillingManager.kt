package com.sonance.musicplayer.billing

import android.app.Activity
import android.content.Context
import android.util.Log
import com.android.billingclient.api.*
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Manages Google Play In-App Billing for Sonance Music Player.
 * Supports:
 * - One-time In-App Purchase: "sonance_lifetime" / legacy aliases
 * - Auto-renewing Subscription: "sonance_yearly" / "sonance_monthly"
 *
 * Implements Google Play Billing Library 7.x/8.x with synchronized single-flight
 * connections, product detail querying, UI-safe purchase flow launching,
 * purchase acknowledgment, and purchase restoration.
 */
class GooglePlayBillingManager private constructor(private val context: Context) : PurchasesUpdatedListener {

    companion object {
        private const val TAG = "GooglePlayBilling"

        // Google Play Console Product IDs & Base Plan IDs
        const val PRODUCT_LIFETIME = "sonance_lifetime"
        const val PRODUCT_YEARLY = "sonance_yearly"
        const val BASE_PLAN_YEARLY = "sonance-yearly-access"
        const val PRODUCT_MONTHLY = "sonance_monthly"
        const val BASE_PLAN_MONTHLY = "sonance-monthly-access"

        const val DEFAULT_MONTHLY_PRICE = "$0.65"
        const val DEFAULT_YEARLY_PRICE = "$1.99"
        const val DEFAULT_LIFETIME_PRICE = "$4.99"

        // Candidate IDs to match whatever the developer named their products in Google Play Console
        val INAPP_CANDIDATE_IDS = listOf(
            PRODUCT_LIFETIME,
            "sonance_pro_lifetime",
            "sonance_lifetime_pro",
            "sonance_pro",
            "gee_music_lifetime",
            "pro_lifetime",
            "lifetime"
        )
        val SUBS_CANDIDATE_IDS = listOf(
            PRODUCT_MONTHLY,
            "sonance_pro_monthly",
            "sonance_monthly_pro",
            "gee_music_monthly",
            "pro_monthly",
            "monthly",
            PRODUCT_YEARLY,
            "sonance_pro_yearly",
            "sonance_yearly_pro",
            "sonance_pro",
            "gee_music_yearly",
            "pro_yearly",
            "yearly"
        )

        fun normalizePlanName(plan: String): String {
            val lower = plan.trim().lowercase()
            return when {
                lower.contains("month") -> "monthly"
                lower.contains("year") -> "yearly"
                else -> "lifetime"
            }
        }

        fun resolveProductIdForPlan(plan: String): String {
            return when (normalizePlanName(plan)) {
                "monthly" -> PRODUCT_MONTHLY
                "yearly" -> PRODUCT_YEARLY
                else -> PRODUCT_LIFETIME
            }
        }

        fun resolveBasePlanIdForPlan(plan: String): String? {
            return when (normalizePlanName(plan)) {
                "monthly" -> BASE_PLAN_MONTHLY
                "yearly" -> BASE_PLAN_YEARLY
                else -> null
            }
        }

        fun computeExpiryTimestamp(plan: String, nowMs: Long): Long {
            return when (normalizePlanName(plan)) {
                "monthly" -> nowMs + 30L * 24 * 60 * 60 * 1000L
                "yearly" -> nowMs + 365L * 24 * 60 * 60 * 1000L
                else -> 0L
            }
        }

        fun defaultFallbackPriceForPlan(plan: String): String {
            return when (normalizePlanName(plan)) {
                "monthly" -> "$DEFAULT_MONTHLY_PRICE/mo"
                "yearly" -> "$DEFAULT_YEARLY_PRICE/yr"
                else -> DEFAULT_LIFETIME_PRICE
            }
        }

        @Volatile
        private var instance: GooglePlayBillingManager? = null

        fun getInstance(context: Context): GooglePlayBillingManager {
            return instance ?: synchronized(this) {
                instance ?: GooglePlayBillingManager(context.applicationContext).also { instance = it }
            }
        }
    }

    private val coroutineExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e(TAG, "Unhandled billing coroutine error safely intercepted: ${throwable.message}", throwable)
    }
    private val coroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + coroutineExceptionHandler)

    private var billingClient: BillingClient? = null
    private val connectionLock = Any()
    @Volatile
    private var isConnecting = false
    private val pendingConnectionCallbacks = mutableListOf<() -> Unit>()

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _isPremium = MutableStateFlow(false)
    val isPremium: StateFlow<Boolean> = _isPremium.asStateFlow()

    private val _activePlan = MutableStateFlow<String?>("free")
    val activePlan: StateFlow<String?> = _activePlan.asStateFlow()

    private val productsLock = Any()
    private val _products = MutableStateFlow<Map<String, ProductDetails>>(emptyMap())
    val products: StateFlow<Map<String, ProductDetails>> = _products.asStateFlow()

    private val _statusMessage = MutableStateFlow("Google Play Billing Ready")
    val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

    // Callback when a purchase succeeds and is verified
    var onPurchaseCompleted: ((plan: String, price: String, orderId: String, purchaseToken: String) -> Unit)? = null
    var onPurchaseFailed: ((reason: String) -> Unit)? = null
    var onNoPurchasesFound: (() -> Unit)? = null
    var onPurchasesRestored: ((success: Boolean, message: String) -> Unit)? = null

    init {
        initBillingClient()
    }

    private fun initBillingClient() {
        try {
            val pendingParams = PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .build()

            billingClient = BillingClient.newBuilder(context)
                .setListener(this)
                .enablePendingPurchases(pendingParams)
                .enableAutoServiceReconnection()
                .build()

            // Defer network observation slightly off startup and settle cellular handoffs before connecting
            coroutineScope.launch {
                delay(450L)
                try {
                    com.sonance.musicplayer.util.NetworkHelper.observeNetwork(context).collect { isOnline ->
                        if (isOnline) {
                            delay(2_000L)
                            if (com.sonance.musicplayer.util.NetworkHelper.isNetworkAvailable(context)) {
                                Log.i(TAG, "Network connection detected. Connecting to Google Play Billing...")
                                startConnection()
                            }
                        } else {
                            Log.i(TAG, "Device is offline. Google Play Billing postponed.")
                            _isConnected.value = false
                            _statusMessage.value = "Offline: Connect to Wi-Fi or mobile data for Google Play"
                        }
                    }
                } catch (t: Throwable) {
                    Log.w(TAG, "Network observer stopped safely: ${t.message}")
                }
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Error creating BillingClient", t)
            _statusMessage.value = "Billing Init Error: ${t.message}"
        }
    }

    fun startConnection(onConnected: (() -> Unit)? = null) {
        val client = billingClient ?: return
        val shouldQueryNow: Boolean
        val shouldStartNow: Boolean
        synchronized(connectionLock) {
            if (client.isReady) {
                _isConnected.value = true
                shouldQueryNow = true
                shouldStartNow = false
            } else {
                shouldQueryNow = false
                if (onConnected != null) {
                    pendingConnectionCallbacks.add(onConnected)
                }
                if (isConnecting || client.connectionState == BillingClient.ConnectionState.CONNECTING) {
                    Log.d(TAG, "BillingClient connection already in progress")
                    return
                }
                if (!com.sonance.musicplayer.util.NetworkHelper.isNetworkAvailable(context)) {
                    Log.i(TAG, "Cannot start Google Play connection: No internet connection.")
                    _isConnected.value = false
                    _statusMessage.value = "Offline: Waiting for internet connection"
                    pendingConnectionCallbacks.clear()
                    return
                }
                isConnecting = true
                shouldStartNow = true
            }
        }

        if (shouldQueryNow) {
            onConnected?.let { cb -> runCatching { cb.invoke() } }
            queryProducts()
            return
        }
        if (!shouldStartNow) return

        try {
            client.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(billingResult: BillingResult) {
                    val callbacksToRun: List<() -> Unit>
                    synchronized(connectionLock) {
                        isConnecting = false
                        callbacksToRun = ArrayList(pendingConnectionCallbacks)
                        pendingConnectionCallbacks.clear()
                    }
                    if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                        Log.d(TAG, "BillingClient connected successfully")
                        _isConnected.value = true
                        _statusMessage.value = "Connected to Google Play Billing"
                        queryProducts()
                        queryExistingPurchases()
                        callbacksToRun.forEach { cb -> runCatching { cb.invoke() } }
                    } else {
                        Log.w(TAG, "BillingClient setup failed with code: ${billingResult.responseCode}, ${billingResult.debugMessage}")
                        _isConnected.value = false
                        _statusMessage.value = "Google Play setup: ${billingResult.debugMessage.ifBlank { "Code ${billingResult.responseCode}" }}"
                    }
                }

                override fun onBillingServiceDisconnected() {
                    synchronized(connectionLock) {
                        isConnecting = false
                    }
                    Log.w(TAG, "Billing service disconnected")
                    _isConnected.value = false
                    _statusMessage.value = "Google Play Billing disconnected"
                }
            })
        } catch (t: Throwable) {
            synchronized(connectionLock) {
                isConnecting = false
                pendingConnectionCallbacks.clear()
            }
            Log.e(TAG, "Error initiating BillingClient connection", t)
            _isConnected.value = false
            _statusMessage.value = "Billing connection error: ${t.message}"
        }
    }

    /**
     * Query product details from Google Play Console for lifetime (INAPP) and yearly (SUBS)
     */
    fun queryProducts() {
        val client = billingClient ?: return
        if (!client.isReady) {
            startConnection()
            return
        }

        coroutineScope.launch {
            try {
                if (!client.isReady) return@launch

                // 1. Query lifetime (INAPP) candidates
                val inAppProductList = INAPP_CANDIDATE_IDS.distinct().map { id ->
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(id)
                        .setProductType(BillingClient.ProductType.INAPP)
                        .build()
                }
                val inAppParams = QueryProductDetailsParams.newBuilder()
                    .setProductList(inAppProductList)
                    .build()

                runCatching {
                    client.queryProductDetailsAsync(inAppParams) { billingResult, queryProductDetailsResult ->
                        runCatching {
                            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                                val list = queryProductDetailsResult.productDetailsList ?: emptyList()
                                synchronized(productsLock) {
                                    val current = _products.value.toMutableMap()
                                    list.forEach { current[it.productId] = it }
                                    _products.value = current
                                }
                                Log.d(TAG, "INAPP products queried successfully: ${list.map { it.productId }}")
                            } else {
                                Log.w(TAG, "queryProductDetailsAsync (INAPP) code: ${billingResult.responseCode}, msg: ${billingResult.debugMessage}")
                            }
                        }.onFailure { err ->
                            Log.e(TAG, "Safe catch inside INAPP queryProductDetailsAsync callback", err)
                        }
                    }
                }

                // 2. Query monthly & yearly (SUBS) candidates
                val subsProductList = SUBS_CANDIDATE_IDS.distinct().map { id ->
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(id)
                        .setProductType(BillingClient.ProductType.SUBS)
                        .build()
                }
                val subsParams = QueryProductDetailsParams.newBuilder()
                    .setProductList(subsProductList)
                    .build()

                runCatching {
                    client.queryProductDetailsAsync(subsParams) { billingResult, queryProductDetailsResult ->
                        runCatching {
                            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                                val list = queryProductDetailsResult.productDetailsList ?: emptyList()
                                synchronized(productsLock) {
                                    val current = _products.value.toMutableMap()
                                    list.forEach { current[it.productId] = it }
                                    _products.value = current
                                }
                                Log.d(TAG, "SUBS products queried successfully: ${list.map { it.productId }}")
                            } else {
                                Log.w(TAG, "queryProductDetailsAsync (SUBS) code: ${billingResult.responseCode}, msg: ${billingResult.debugMessage}")
                            }
                        }.onFailure { err ->
                            Log.e(TAG, "Safe catch inside SUBS queryProductDetailsAsync callback", err)
                        }
                    }
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Safe catch during queryProducts", t)
            }
        }
    }

    /**
     * Launch the native Google Play purchase sheet for selected plan ("monthly", "yearly", or "lifetime")
     */
    fun launchPurchaseFlow(
        activity: Activity,
        plan: String = "yearly",
        onFallbackSimulation: (() -> Unit)? = null
    ) {
        if (activity.isFinishing || activity.isDestroyed) return

        // 1. Verify user network connectivity (Wi-Fi or Mobile Data) before calling Google Billing
        if (!com.sonance.musicplayer.util.NetworkHelper.isNetworkAvailable(context)) {
            Log.w(TAG, "Cannot initiate payment: No network connection.")
            activity.runOnUiThread {
                onPurchaseFailed?.invoke("No internet connection. Please turn on Wi-Fi or mobile data to proceed with payment.")
            }
            return
        }

        val client = billingClient
        val normalizedPlan = normalizePlanName(plan)
        val isSubscription = normalizedPlan == "monthly" || normalizedPlan == "yearly"
        val targetProductId = resolveProductIdForPlan(normalizedPlan)
        val targetBasePlanId = resolveBasePlanIdForPlan(normalizedPlan)

        fun pickMatchingProduct(candidates: Collection<ProductDetails>): ProductDetails? {
            return candidates.find { it.productId == targetProductId }
                ?: if (isSubscription) {
                    val subs = candidates.filter { it.productType == BillingClient.ProductType.SUBS }
                    subs.find { prod ->
                        prod.subscriptionOfferDetails?.any { offer ->
                            offer.basePlanId == targetBasePlanId
                        } == true
                    } ?: subs.find { prod ->
                        if (normalizedPlan == "monthly") {
                            prod.productId.contains("month", ignoreCase = true)
                        } else {
                            prod.productId.contains("year", ignoreCase = true)
                        }
                    } ?: subs.firstOrNull { prod ->
                        prod.productId.contains("pro", ignoreCase = true) &&
                            !prod.productId.contains("year", ignoreCase = true) &&
                            !prod.productId.contains("month", ignoreCase = true)
                    }
                } else {
                    val inApps = candidates.filter { it.productType == BillingClient.ProductType.INAPP }
                    inApps.find { it.productId.contains("life", ignoreCase = true) }
                        ?: inApps.firstOrNull()
                }
        }

        val productDetails = _products.value[targetProductId]
            ?: pickMatchingProduct(_products.value.values)

        if (client != null && client.isReady && productDetails != null) {
            launchBillingFlowWithProduct(activity, client, productDetails, normalizedPlan)
        } else if (client != null && client.isReady) {
            // Client is ready but product was not in cache - perform immediate on-demand query to Google Play
            coroutineScope.launch {
                try {
                    val candidateIds = if (isSubscription) SUBS_CANDIDATE_IDS else INAPP_CANDIDATE_IDS
                    val prodType = if (isSubscription) BillingClient.ProductType.SUBS else BillingClient.ProductType.INAPP
                    val queryList = candidateIds.distinct().map { id ->
                        QueryProductDetailsParams.Product.newBuilder()
                            .setProductId(id)
                            .setProductType(prodType)
                            .build()
                    }
                    val queryParams = QueryProductDetailsParams.newBuilder().setProductList(queryList).build()
                    client.queryProductDetailsAsync(queryParams) { res, resultList ->
                        val fetched = resultList.productDetailsList ?: emptyList()
                        val prod = pickMatchingProduct(fetched) ?: fetched.firstOrNull()
                        if (res.responseCode == BillingClient.BillingResponseCode.OK && prod != null) {
                            val current = _products.value.toMutableMap()
                            fetched.forEach { current[it.productId] = it }
                            _products.value = current
                            launchBillingFlowWithProduct(activity, client, prod, normalizedPlan)
                        } else {
                            Log.w(TAG, "Google Play product not found in console on-demand (${res.debugMessage})")
                            activity.runOnUiThread {
                                if (!activity.isFinishing && !activity.isDestroyed) {
                                    onPurchaseFailed?.invoke("Product unavailable on Google Play Console (${res.debugMessage.ifBlank { "code ${res.responseCode}" }}). Please check Play Store configuration.")
                                }
                            }
                        }
                    }
                } catch (t: Throwable) {
                    Log.e(TAG, "Error querying on-demand product details", t)
                    activity.runOnUiThread {
                        if (!activity.isFinishing && !activity.isDestroyed) {
                            onPurchaseFailed?.invoke("Payment preparation error: ${t.message}")
                        }
                    }
                }
            }
        } else {
            // Billing client reconnecting
            startConnection()
            activity.runOnUiThread {
                if (!activity.isFinishing && !activity.isDestroyed) {
                    onPurchaseFailed?.invoke("Connecting to Google Play. Please ensure internet is active and try again.")
                }
            }
        }
    }

    private fun launchBillingFlowWithProduct(
        activity: Activity,
        client: BillingClient,
        productDetails: ProductDetails,
        targetPlan: String = "yearly"
    ) {
        activity.runOnUiThread {
            if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
            if (!client.isReady) {
                startConnection()
                onPurchaseFailed?.invoke("Connecting to Google Play. Please try again.")
                return@runOnUiThread
            }
            try {
                val productDetailsParamsBuilder = BillingFlowParams.ProductDetailsParams.newBuilder()
                    .setProductDetails(productDetails)

                // For subscriptions, select the offer token matching the requested basePlanId
                if (productDetails.productType == BillingClient.ProductType.SUBS) {
                    val expectedBasePlan = resolveBasePlanIdForPlan(targetPlan)
                    val isMonthlyTarget = normalizePlanName(targetPlan) == "monthly"
                    val matchingOffer = productDetails.subscriptionOfferDetails?.find {
                        it.basePlanId == expectedBasePlan
                    } ?: productDetails.subscriptionOfferDetails?.find {
                        if (isMonthlyTarget) it.basePlanId.contains("month", ignoreCase = true)
                        else it.basePlanId.contains("year", ignoreCase = true)
                    } ?: productDetails.subscriptionOfferDetails?.firstOrNull()
                    val offerToken = matchingOffer?.offerToken
                    if (!offerToken.isNullOrBlank()) {
                        productDetailsParamsBuilder.setOfferToken(offerToken)
                    }
                }

                val flowParams = BillingFlowParams.newBuilder()
                    .setProductDetailsParamsList(listOf(productDetailsParamsBuilder.build()))
                    .build()

                val result = client.launchBillingFlow(activity, flowParams)
                if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                    Log.w(TAG, "launchBillingFlow returned code: ${result.responseCode}, ${result.debugMessage}")
                    onPurchaseFailed?.invoke("Google Play error: ${result.debugMessage.ifBlank { "Code ${result.responseCode}" }}")
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Exception launching billing flow", t)
                onPurchaseFailed?.invoke("Payment error: ${t.message}")
            }
        }
    }

    /**
     * Overload for backward compatibility with boolean isYearly
     */
    fun launchPurchaseFlow(
        activity: Activity,
        isYearly: Boolean,
        onFallbackSimulation: (() -> Unit)? = null
    ) {
        launchPurchaseFlow(activity, if (isYearly) "yearly" else "lifetime", onFallbackSimulation)
    }

    override fun onPurchasesUpdated(billingResult: BillingResult, purchases: MutableList<Purchase>?) {
        when (billingResult.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                if (purchases != null) {
                    for (purchase in purchases) {
                        handlePurchase(purchase)
                    }
                }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                Log.d(TAG, "User canceled the purchase")
                _statusMessage.value = "Purchase canceled"
                coroutineScope.launch(Dispatchers.Main) {
                    onPurchaseFailed?.invoke("Purchase canceled")
                }
            }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                Log.d(TAG, "Item already owned, querying purchases")
                _statusMessage.value = "Item already owned. Restoring access..."
                coroutineScope.launch(Dispatchers.Main) {
                    onPurchaseFailed?.invoke("Item already owned. Restoring access...")
                }
                queryExistingPurchases()
            }
            else -> {
                Log.w(TAG, "Purchase failed: ${billingResult.debugMessage}")
                _statusMessage.value = "Payment result: ${billingResult.debugMessage.ifBlank { "Code ${billingResult.responseCode}" }}"
                coroutineScope.launch(Dispatchers.Main) {
                    onPurchaseFailed?.invoke(billingResult.debugMessage.ifBlank { "Purchase failed (code ${billingResult.responseCode})" })
                }
            }
        }
    }

    private fun handlePurchase(purchase: Purchase) {
        if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED) {
            val isYearly = purchase.products.any { it.contains("year", ignoreCase = true) }
            val isMonthly = purchase.products.any { it.contains("month", ignoreCase = true) }
            val plan = if (isYearly) "yearly" else if (isMonthly) "monthly" else "lifetime"
            val matchedProduct = purchase.products.firstNotNullOfOrNull { _products.value[it] }
            val liveFormattedPrice = when (plan) {
                "monthly" -> matchedProduct?.subscriptionOfferDetails
                    ?.find { it.basePlanId == BASE_PLAN_MONTHLY || it.basePlanId.contains("month", ignoreCase = true) }
                    ?.pricingPhases?.pricingPhaseList?.firstOrNull()?.formattedPrice
                "yearly" -> matchedProduct?.subscriptionOfferDetails
                    ?.find { it.basePlanId == BASE_PLAN_YEARLY || it.basePlanId.contains("year", ignoreCase = true) }
                    ?.pricingPhases?.pricingPhaseList?.firstOrNull()?.formattedPrice
                else -> matchedProduct?.oneTimePurchaseOfferDetails?.formattedPrice
            }
            val price = liveFormattedPrice ?: defaultFallbackPriceForPlan(plan)
            val orderId = purchase.orderId ?: "GPA.${System.currentTimeMillis()}"
            val token = purchase.purchaseToken

            _isPremium.value = true
            _activePlan.value = plan

            // Acknowledge the purchase if not already acknowledged
            if (!purchase.isAcknowledged) {
                val acknowledgePurchaseParams = AcknowledgePurchaseParams.newBuilder()
                    .setPurchaseToken(purchase.purchaseToken)
                    .build()

                coroutineScope.launch {
                    try {
                        val client = billingClient ?: return@launch
                        if (!client.isReady) return@launch
                        client.acknowledgePurchase(acknowledgePurchaseParams) { ackResult ->
                            if (ackResult.responseCode == BillingClient.BillingResponseCode.OK) {
                                Log.d(TAG, "Purchase successfully acknowledged: ${purchase.orderId}")
                                coroutineScope.launch(Dispatchers.Main) {
                                    onPurchaseCompleted?.invoke(plan, price, orderId, token)
                                }
                            } else {
                                Log.w(TAG, "Acknowledge failed: ${ackResult.debugMessage}")
                            }
                        }
                    } catch (t: Throwable) {
                        Log.e(TAG, "Error acknowledging purchase", t)
                    }
                }
            } else {
                coroutineScope.launch(Dispatchers.Main) {
                    onPurchaseCompleted?.invoke(plan, price, orderId, token)
                }
            }
        }
    }

    /**
     * Restores existing purchases for user
     */
    fun queryExistingPurchases(onResult: ((Boolean, String) -> Unit)? = null) {
        val client = billingClient ?: run {
            onResult?.invoke(false, "Billing not initialized")
            return
        }
        if (!client.isReady) {
            if (!com.sonance.musicplayer.util.NetworkHelper.isNetworkAvailable(context)) {
                onResult?.invoke(false, "No internet connection. Please connect and try again.")
                return
            }
            startConnection {
                queryExistingPurchases(onResult)
            }
            return
        }

        coroutineScope.launch {
            try {
                if (!client.isReady) {
                    coroutineScope.launch(Dispatchers.Main) {
                        onResult?.invoke(false, "Google Play Billing not connected")
                    }
                    return@launch
                }

                var foundPro = false
                var detectedPlan = "free"
                var details = "No active Google Play purchases found"

                // Check In-App (Lifetime)
                val inAppParams = QueryPurchasesParams.newBuilder()
                    .setProductType(BillingClient.ProductType.INAPP)
                    .build()

                client.queryPurchasesAsync(inAppParams) { res, purchases ->
                    runCatching {
                        if (res.responseCode == BillingClient.BillingResponseCode.OK) {
                            val valid = purchases.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
                            val lifetime = valid.find { p ->
                                p.products.any { prodId ->
                                    prodId.contains("life", ignoreCase = true) ||
                                            prodId.contains("pro", ignoreCase = true) ||
                                            INAPP_CANDIDATE_IDS.contains(prodId)
                                }
                            }
                            if (lifetime != null) {
                                foundPro = true
                                detectedPlan = "lifetime"
                                details = "Restored Lifetime Pro license"
                                handlePurchase(lifetime)
                            }
                        }

                        // Check Subs (Yearly/Monthly)
                        if (!client.isReady) {
                            coroutineScope.launch(Dispatchers.Main) {
                                if (!foundPro) onNoPurchasesFound?.invoke()
                                onResult?.invoke(foundPro, details)
                                onPurchasesRestored?.invoke(foundPro, details)
                            }
                            return@queryPurchasesAsync
                        }
                        val subsParams = QueryPurchasesParams.newBuilder()
                            .setProductType(BillingClient.ProductType.SUBS)
                            .build()

                        runCatching {
                            client.queryPurchasesAsync(subsParams) { subRes, subPurchases ->
                                runCatching {
                                    if (subRes.responseCode == BillingClient.BillingResponseCode.OK) {
                                        val validSubs = subPurchases.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
                                        val subItem = validSubs.find { p ->
                                            p.products.any { prodId ->
                                                prodId.contains("year", ignoreCase = true) ||
                                                        prodId.contains("month", ignoreCase = true) ||
                                                        SUBS_CANDIDATE_IDS.contains(prodId)
                                            }
                                        }
                                        if (subItem != null) {
                                            foundPro = true
                                            val isMonthly = subItem.products.any { it.contains("month", ignoreCase = true) }
                                            detectedPlan = if (isMonthly) "monthly" else "yearly"
                                            details = "Restored Pro subscription"
                                            handlePurchase(subItem)
                                        }
                                    }

                                    if (foundPro) {
                                        _isPremium.value = true
                                        _activePlan.value = detectedPlan
                                        _statusMessage.value = "Active Google Play Premium: $detectedPlan"
                                    } else {
                                        _statusMessage.value = "No active Google Play purchases found"
                                    }

                                    coroutineScope.launch(Dispatchers.Main) {
                                        if (!foundPro) {
                                            onNoPurchasesFound?.invoke()
                                        }
                                        onResult?.invoke(foundPro, details)
                                        onPurchasesRestored?.invoke(foundPro, details)
                                    }
                                }.onFailure { err ->
                                    Log.e(TAG, "Safe catch inside SUBS queryPurchasesAsync callback", err)
                                    coroutineScope.launch(Dispatchers.Main) {
                                        onResult?.invoke(foundPro, if (foundPro) details else "Error restoring subscriptions")
                                    }
                                }
                            }
                        }.onFailure { t ->
                            Log.e(TAG, "Error querying SUBS purchases", t)
                            coroutineScope.launch(Dispatchers.Main) {
                                onResult?.invoke(foundPro, if (foundPro) details else "Error querying subscriptions")
                            }
                        }
                    }.onFailure { err ->
                        Log.e(TAG, "Safe catch inside INAPP queryPurchasesAsync callback", err)
                        coroutineScope.launch(Dispatchers.Main) {
                            onResult?.invoke(false, "Error restoring purchases")
                        }
                    }
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Safe catch during queryExistingPurchases", t)
                coroutineScope.launch(Dispatchers.Main) {
                    onResult?.invoke(false, "Error restoring purchases: ${t.message}")
                }
            }
        }
    }
}
