package app.phrases.daily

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
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.acknowledgePurchase
import com.android.billingclient.api.queryProductDetails
import com.android.billingclient.api.queryPurchasesAsync
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine

/** Um plano como a loja oferece para esta pessoa. */
data class Offer(val plan: Plan, val details: ProductDetails, val token: String, val price: String, val trial: String?)

class Billing(
    context: Context,
    private val scope: CoroutineScope,
    private val repository: QuotesRepository,
    private val onResult: (error: String?) -> Unit,
) {
    private val client = BillingClient.newBuilder(context)
        .setListener { result, purchases ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                scope.launch { purchases.orEmpty().forEach { confirm(it) } }
            }
        }
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .build()

    private suspend fun connect(): Boolean = client.isReady || suspendCancellableCoroutine { continuation ->
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (continuation.isActive) continuation.resume(result.responseCode == BillingClient.BillingResponseCode.OK)
            }

            override fun onBillingServiceDisconnected() {}
        })
    }

    suspend fun offers(): List<Offer> {
        if (!connect()) return emptyList()
        val products = Plans.all.map {
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(it.id).setProductType(BillingClient.ProductType.SUBS).build()
        }
        val found = client.queryProductDetails(QueryProductDetailsParams.newBuilder().setProductList(products).build())
            .productDetailsList.orEmpty()
        return Plans.all.mapNotNull { plan ->
            val details = found.find { it.productId == plan.id } ?: return@mapNotNull null
            // O Google só devolve a oferta de teste grátis para quem ainda tem direito.
            val offers = details.subscriptionOfferDetails.orEmpty()
            val offer = offers.find { o -> o.pricingPhases.pricingPhaseList.any { it.priceAmountMicros == 0L } }
                ?: offers.firstOrNull() ?: return@mapNotNull null
            val phases = offer.pricingPhases.pricingPhaseList
            val paid = phases.last()
            val trial = phases.find { it.priceAmountMicros == 0L }?.let { period(it.billingPeriod) }
            Offer(plan, details, offer.offerToken, "${paid.formattedPrice} por ${period(paid.billingPeriod)}", trial)
        }
    }

    fun buy(activity: Activity, offer: Offer) {
        val product = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(offer.details).setOfferToken(offer.token).build()
        client.launchBillingFlow(activity, BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(product)).build())
    }

    /** Reenvia as assinaturas ativas ao servidor: renova a validade e serve para "Restaurar compras". */
    suspend fun restore(): Int {
        if (!connect()) return 0
        val params = QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build()
        val purchases = client.queryPurchasesAsync(params).purchasesList
        purchases.forEach { confirm(it) }
        return purchases.size
    }

    private suspend fun confirm(purchase: Purchase) {
        if (purchase.purchaseState != Purchase.PurchaseState.PURCHASED) return
        val error = repository.activateGoogle(purchase.products.first(), purchase.purchaseToken)
        // Só confirmamos o que o servidor validou; sem isso o Google devolve o dinheiro em 3 dias.
        if (error == null && !purchase.isAcknowledged) {
            client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build())
        }
        onResult(error)
    }

    fun close() = client.endConnection()
}

/** "P1W" -> "1 semana". */
private fun period(iso: String): String {
    val match = Regex("P(\\d+)([DWMY])").matchEntire(iso) ?: return iso
    val count = match.groupValues[1].toInt()
    val (one, many) = when (match.groupValues[2]) {
        "D" -> "dia" to "dias"
        "W" -> "semana" to "semanas"
        "M" -> "mês" to "meses"
        else -> "ano" to "anos"
    }
    return "$count ${if (count == 1) one else many}"
}
