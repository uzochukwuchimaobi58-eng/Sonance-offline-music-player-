package com.sonance.musicplayer.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.ProductDetails
import kotlinx.coroutines.flow.StateFlow

/**
 * Compatibility facade delegating to the unified [GooglePlayBillingManager] singleton
 * so only a single Play BillingClient connection is ever opened by the application.
 */
class BillingManager private constructor(context: Context) {

    companion object {
        const val PRODUCT_LIFETIME = GooglePlayBillingManager.PRODUCT_LIFETIME
        const val PRODUCT_YEARLY = GooglePlayBillingManager.PRODUCT_YEARLY
        const val BASE_PLAN_YEARLY = GooglePlayBillingManager.BASE_PLAN_YEARLY
        const val PRODUCT_MONTHLY = GooglePlayBillingManager.PRODUCT_MONTHLY
        const val BASE_PLAN_MONTHLY = GooglePlayBillingManager.BASE_PLAN_MONTHLY

        const val LEGACY_PRODUCT_LIFETIME = "sonance_pro_lifetime"
        const val LEGACY_PRODUCT_YEARLY = "sonance_pro_yearly"
        const val LEGACY_PRODUCT_MONTHLY = "sonance_pro_monthly"

        val INAPP_PRODUCT_IDS = GooglePlayBillingManager.INAPP_CANDIDATE_IDS
        val SUBS_PRODUCT_IDS = GooglePlayBillingManager.SUBS_CANDIDATE_IDS

        @Volatile
        private var instance: BillingManager? = null

        fun getInstance(context: Context): BillingManager {
            return instance ?: synchronized(this) {
                instance ?: BillingManager(context.applicationContext).also { instance = it }
            }
        }
    }

    private val delegate = GooglePlayBillingManager.getInstance(context)

    val isConnected: StateFlow<Boolean> get() = delegate.isConnected
    val isPremium: StateFlow<Boolean> get() = delegate.isPremium
    val products: StateFlow<Map<String, ProductDetails>> get() = delegate.products
    val statusMessage: StateFlow<String> get() = delegate.statusMessage
    val activePlan: StateFlow<String?> get() = delegate.activePlan

    var onPurchaseCompleted: ((plan: String, price: String, orderId: String, purchaseToken: String) -> Unit)?
        get() = delegate.onPurchaseCompleted
        set(value) { delegate.onPurchaseCompleted = value }

    var onPurchaseFailed: ((reason: String) -> Unit)?
        get() = delegate.onPurchaseFailed
        set(value) { delegate.onPurchaseFailed = value }

    var onPurchasesRestored: ((success: Boolean, message: String) -> Unit)?
        get() = delegate.onPurchasesRestored
        set(value) { delegate.onPurchasesRestored = value }

    fun startConnection(onConnected: (() -> Unit)? = null) = delegate.startConnection(onConnected)

    fun queryProductDetails() = delegate.queryProducts()

    fun launchPurchaseFlow(
        activity: Activity,
        productIdOrPlan: String,
        onFallbackSimulation: (() -> Unit)? = null
    ) = delegate.launchPurchaseFlow(activity, productIdOrPlan, onFallbackSimulation)

    fun queryPurchases(onComplete: ((Boolean, String) -> Unit)? = null) =
        delegate.queryExistingPurchases(onComplete)

    fun restorePurchases(onResult: (Boolean, String) -> Unit) =
        delegate.queryExistingPurchases(onResult)
}
