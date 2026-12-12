package com.sonance.musicplayer.model

import kotlinx.serialization.Serializable

@Serializable
data class UserSubscription(
    val isPro: Boolean = false,
    val plan: String = "free", // "free", "monthly", "yearly", "lifetime"
    val price: String = "",    // "$0.65/mo", "$1.99/yr", or "$4.99"
    val userEmail: String = "",
    val userName: String = "",
    val authProvider: String = "guest", // "guest", "google", "email"
    val purchaseTimestamp: Long = 0L,
    val expiryTimestamp: Long = 0L,     // 0 for lifetime or free, unix timestamp for monthly/yearly
    val syncStatus: String = "Guest (No sign-in required)",
    val lastSyncedAt: Long = 0L,
    val orderId: String = "",
    val purchaseToken: String = "",
    val productId: String = ""
) {
    val isGuest: Boolean get() = userEmail.isBlank()
    val isMonthly: Boolean get() = plan.equals("monthly", ignoreCase = true)
    val isYearly: Boolean get() = plan.equals("yearly", ignoreCase = true)
    val isLifetime: Boolean get() = plan.equals("lifetime", ignoreCase = true)
}
