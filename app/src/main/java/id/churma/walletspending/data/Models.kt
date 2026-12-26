package id.churma.walletspending.data

data class MoneyValue(
    val value: Double,
    val currencyCode: String,
)

data class CategoryGroupRef(
    val id: String,
    val name: String? = null,
)

data class CategoryRef(
    val id: String? = null,
    val group: CategoryGroupRef? = null,
)

data class WalletRecord(
    val id: String? = null,
    val recordDate: String? = null,
    val recordState: String? = null,
    val transfer: Boolean = false,
    val category: CategoryRef? = null,
    val amount: MoneyValue? = null,
    val convertedAmount: MoneyValue? = null,
)

data class CategoryGroupTotal(
    val id: String,
    val name: String,
    val cents: Long,
)

data class SpendingCache(
    val v: Int = 1,
    val fetchedAt: Long,
    val period: String,
    val currency: String,
    val skipped: Int = 0,
    val groups: List<CategoryGroupTotal>,
) {
    val totalCents: Long get() = groups.sumOf { it.cents }
}

sealed interface FetchResult {
    data class Ok(val data: SpendingCache) : FetchResult
    data object AuthError : FetchResult
    data object SyncError : FetchResult
    data object RateLimited : FetchResult
    data class NetworkError(val status: Int? = null, val detail: String = "") : FetchResult

    fun userMessage(): String = when (this) {
        is Ok -> "Updated"
        AuthError -> "Invalid token (401/403)"
        SyncError -> "Wallet sync in progress (409)"
        RateLimited -> "Rate limited (429)"
        is NetworkError -> if (status != null) {
            "HTTP $status" + if (detail.isNotBlank()) ": $detail" else ""
        } else {
            "Network unavailable"
        }
    }
}
