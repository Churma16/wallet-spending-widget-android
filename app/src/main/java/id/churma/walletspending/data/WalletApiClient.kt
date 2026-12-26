package id.churma.walletspending.data

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import okhttp3.OkHttpClient
import okhttp3.Request
import java.time.LocalDate
import java.util.concurrent.TimeUnit

class WalletApiClient(
    private val baseUrl: String = DEFAULT_API_URL,
    private val httpClient: OkHttpClient = defaultHttpClient(),
) {
    fun fetchCurrentMonth(
        rawToken: String,
        currencyOverride: String? = null,
        today: LocalDate = LocalDate.now(),
    ): FetchResult {
        val token = TokenStore.cleanToken(rawToken)
        if (token.isEmpty()) return FetchResult.AuthError

        val fixedCur = ExpenseAggregator.normalizeCurrency(currencyOverride)
        val (from, to) = ExpenseAggregator.monthWindow(today)
        val period = ExpenseAggregator.currentPeriod(today)
        val tailA = "&isTransfer=false&convertTo=${fixedCur ?: "base"}&limit=200"
        val tailB = "&limit=20"
        val base = "$baseUrl?recordDate=gte.$from"

        var tail = tailA
        var triedB = false
        var offset = 0
        var reqs = 0
        val collected = ArrayList<WalletRecord>()

        try {
            while (true) {
                if (reqs >= MAX_REQ) {
                    return FetchResult.NetworkError(status = 200, detail = "too many pages")
                }
                reqs++
                val url = base + tail + if (offset > 0) "&offset=$offset" else ""
                val request = Request.Builder()
                    .url(url)
                    .header("Authorization", "Bearer $token")
                    .get()
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    val code = response.code
                    val body = response.body?.string().orEmpty()

                    if (code == 400 && !triedB && offset == 0) {
                        tail = tailB
                        triedB = true
                        return@use
                    }
                    if (code == 401 || code == 403) return FetchResult.AuthError
                    if (code == 409) return FetchResult.SyncError
                    if (code == 429) return FetchResult.RateLimited
                    if (code != 200) {
                        return FetchResult.NetworkError(status = code, detail = extractError(body))
                    }

                    val json = JsonParser.parseString(body).asJsonObject
                    val arr = json.getAsJsonArray("records") ?: return FetchResult.NetworkError()
                    for (el in arr) {
                        if (el.isJsonObject) parseRecord(el.asJsonObject)?.let(collected::add)
                    }

                    val nextOffsetEl = json.get("nextOffset")
                    val nextOffset = nextOffsetEl
                        ?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }
                        ?.asInt
                    if (nextOffset != null && nextOffset > offset) {
                        offset = nextOffset
                    } else {
                        val cache = ExpenseAggregator.aggregate(
                            records = collected,
                            from = from,
                            to = to,
                            fixedCurrency = fixedCur,
                            period = period,
                        )
                        return FetchResult.Ok(cache)
                    }
                }
            }
        } catch (_: Exception) {
            return FetchResult.NetworkError()
        }
    }

    private fun parseRecord(obj: JsonObject): WalletRecord? {
        val catObj = obj.getAsJsonObjectOrNull("category")
        val groupObj = catObj?.getAsJsonObjectOrNull("group")
        val groupId = groupObj?.getStringOrNull("id")
        val category = catObj?.let {
            CategoryRef(
                id = it.getStringOrNull("id"),
                group = if (groupId != null) CategoryGroupRef(groupId, groupObj.getStringOrNull("name")) else null,
            )
        }

        return WalletRecord(
            id = obj.getStringOrNull("id"),
            recordDate = obj.getStringOrNull("recordDate"),
            recordState = obj.getStringOrNull("recordState"),
            transfer = obj.get("transfer")?.takeIf { !it.isJsonNull }?.let {
                if (it.isJsonPrimitive && it.asJsonPrimitive.isBoolean) it.asBoolean else true
            } ?: false,
            category = category,
            amount = obj.getMoneyOrNull("amount"),
            convertedAmount = obj.getMoneyOrNull("convertedAmount"),
        )
    }

    private fun extractError(body: String): String = runCatching {
        val obj = JsonParser.parseString(body).asJsonObject
        val err = obj.get("error") ?: return ""
        val msg = when {
            err.isJsonObject -> err.asJsonObject.getStringOrNull("message")
            err.isJsonPrimitive -> err.asString
            else -> null
        }
        msg?.replace(Regex("\\s+"), " ")?.trim()?.take(80).orEmpty()
    }.getOrDefault("")

    private fun JsonObject.getStringOrNull(key: String): String? =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString

    private fun JsonObject.getAsJsonObjectOrNull(key: String): JsonObject? =
        get(key)?.takeIf { it.isJsonObject }?.asJsonObject

    private fun JsonObject.getMoneyOrNull(key: String): MoneyValue? {
        val obj = getAsJsonObjectOrNull(key) ?: return null
        val valueEl = obj.get("value")?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber } ?: return null
        val cur = obj.getStringOrNull("currencyCode") ?: return null
        return MoneyValue(valueEl.asDouble, cur)
    }

    companion object {
        const val DEFAULT_API_URL = "https://rest.budgetbakers.com/wallet/v1/api/records"
        const val MAX_REQ = 15

        private val sharedHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .build()
        }

        fun defaultHttpClient(): OkHttpClient = sharedHttpClient
    }
}
