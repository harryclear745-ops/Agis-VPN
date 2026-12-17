package com.example.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.acknowledgePurchase
import com.android.billingclient.api.queryProductDetails
import com.android.billingclient.api.queryPurchasesAsync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class BillingUiState(
    val isPlayBillingAvailable: Boolean = false,
    val isConnecting: Boolean = false,
    val isPurchasing: Boolean = false,
    val formattedPrice: String? = null,
    val statusMessage: String? = null
)

class BillingManager(
    context: Context,
    private val onAdsRemovedUnlocked: suspend () -> Unit,
    private val onEventMessage: (String) -> Unit
) : PurchasesUpdatedListener {

    companion object {
        // Must match the One-Time Product ID configured in Google Play Console
        const val PRODUCT_REMOVE_ADS = "remove_ads_lifetime"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _billingState = MutableStateFlow(BillingUiState())
    val billingState: StateFlow<BillingUiState> = _billingState.asStateFlow()

    private var removeAdsProductDetails: ProductDetails? = null

    private val billingClient: BillingClient = BillingClient.newBuilder(context.applicationContext)
        .setListener(this)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .build()
        )
        .enableAutoServiceReconnection()
        .build()

    fun startConnection() {
        if (billingClient.isReady) {
            scope.launch {
                queryRemoveAdsProduct()
                queryActivePurchases()
            }
            return
        }
        if (_billingState.value.isConnecting) return

        _billingState.value = _billingState.value.copy(
            isConnecting = true,
            statusMessage = null
        )

        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(billingResult: BillingResult) {
                if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    _billingState.value = _billingState.value.copy(
                        isPlayBillingAvailable = true,
                        isConnecting = false,
                        statusMessage = null
                    )
                    scope.launch {
                        queryRemoveAdsProduct()
                        queryActivePurchases()
                    }
                } else {
                    _billingState.value = _billingState.value.copy(
                        isPlayBillingAvailable = false,
                        isConnecting = false,
                        statusMessage = "Google Play Billing unavailable (${billingResult.debugMessage.ifBlank { "Play Store required" }})"
                    )
                }
            }

            override fun onBillingServiceDisconnected() {
                _billingState.value = _billingState.value.copy(
                    isConnecting = false,
                    isPlayBillingAvailable = false
                )
            }
        })
    }

    fun refreshPurchases() {
        if (billingClient.isReady) {
            scope.launch {
                queryActivePurchases()
                if (removeAdsProductDetails == null) {
                    queryRemoveAdsProduct()
                }
            }
        } else {
            startConnection()
        }
    }

    fun launchRemoveAdsPurchase(activity: Activity) {
        if (!billingClient.isReady) {
            startConnection()
            onEventMessage("Google Play Store billing is required for in-app purchases. Connect to Play Store and try again.")
            return
        }

        val details = removeAdsProductDetails
        if (details == null) {
            scope.launch {
                queryRemoveAdsProduct()
                val refreshed = removeAdsProductDetails
                if (refreshed == null) {
                    onEventMessage(
                        "Product '$PRODUCT_REMOVE_ADS' not found on Google Play Console yet. Publish an Internal Testing build with this product ID."
                    )
                } else {
                    startFlow(activity, refreshed)
                }
            }
            return
        }

        startFlow(activity, details)
    }

    private fun startFlow(activity: Activity, details: ProductDetails) {
        val productParamsBuilder = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)

        val offerToken = details.oneTimePurchaseOfferDetailsList
            ?.firstOrNull()
            ?.offerToken
        if (!offerToken.isNullOrBlank()) {
            productParamsBuilder.setOfferToken(offerToken)
        }

        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productParamsBuilder.build()))
            .build()

        _billingState.value = _billingState.value.copy(isPurchasing = true)
        val result = billingClient.launchBillingFlow(activity, flowParams)
        if (result.responseCode != BillingClient.BillingResponseCode.OK) {
            _billingState.value = _billingState.value.copy(isPurchasing = false)
            onEventMessage("Unable to open Play purchase sheet: ${result.debugMessage}")
        }
    }

    override fun onPurchasesUpdated(billingResult: BillingResult, purchases: MutableList<Purchase>?) {
        _billingState.value = _billingState.value.copy(isPurchasing = false)
        when (billingResult.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                if (!purchases.isNullOrEmpty()) {
                    scope.launch {
                        handlePurchases(purchases, notifySuccess = true)
                    }
                }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                onEventMessage("Purchase canceled.")
            }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                scope.launch {
                    queryActivePurchases(notifyRestored = true)
                }
            }
            else -> {
                onEventMessage("Purchase failed: ${billingResult.debugMessage}")
            }
        }
    }

    private suspend fun queryRemoveAdsProduct() {
        val productList = listOf(
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(PRODUCT_REMOVE_ADS)
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        )
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(productList)
            .build()

        val result = billingClient.queryProductDetails(params)
        if (result.billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
            val details = result.productDetailsList?.firstOrNull { it.productId == PRODUCT_REMOVE_ADS }
            removeAdsProductDetails = details
            val price = details?.oneTimePurchaseOfferDetailsList?.firstOrNull()?.formattedPrice
                ?: details?.oneTimePurchaseOfferDetails?.formattedPrice
            _billingState.value = _billingState.value.copy(
                formattedPrice = price,
                statusMessage = if (details == null) {
                    "Product '$PRODUCT_REMOVE_ADS' not yet configured in Play Console"
                } else null
            )
        }
    }

    fun restorePurchases() {
        if (!billingClient.isReady) {
            startConnection()
            onEventMessage("Connecting to Google Play to check previous purchases...")
            return
        }
        scope.launch {
            val found = queryActivePurchases(notifyRestored = true)
            if (!found) {
                onEventMessage("No active 'Remove Ads' purchase found on this Google account.")
            }
        }
    }

    private suspend fun queryActivePurchases(notifyRestored: Boolean = false): Boolean {
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.INAPP)
            .build()
        val purchasesResult = billingClient.queryPurchasesAsync(params)
        if (purchasesResult.billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
            return handlePurchases(purchasesResult.purchasesList, notifySuccess = notifyRestored)
        }
        return false
    }

    private suspend fun handlePurchases(purchases: List<Purchase>, notifySuccess: Boolean): Boolean {
        var unlocked = false
        for (purchase in purchases) {
            if (!purchase.products.contains(PRODUCT_REMOVE_ADS)) continue
            when (purchase.purchaseState) {
                Purchase.PurchaseState.PURCHASED -> {
                    if (!purchase.isAcknowledged) {
                        val ackParams = AcknowledgePurchaseParams.newBuilder()
                            .setPurchaseToken(purchase.purchaseToken)
                            .build()
                        val ackResult = billingClient.acknowledgePurchase(ackParams)
                        if (ackResult.responseCode != BillingClient.BillingResponseCode.OK) {
                            onEventMessage("Purchase acknowledgment pending: ${ackResult.debugMessage}")
                            continue
                        }
                    }
                    unlocked = true
                }
                Purchase.PurchaseState.PENDING -> {
                    onEventMessage("Remove Ads purchase is pending payment confirmation.")
                }
            }
        }
        if (unlocked) {
            onAdsRemovedUnlocked()
            if (notifySuccess) {
                onEventMessage("Ad-Free Lifetime unlocked! All ads have been removed.")
            }
        }
        return unlocked
    }

    fun destroy() {
        runCatching { billingClient.endConnection() }
    }
}
