package id.churma.walletspending.data

import android.content.Context
import com.google.gson.Gson
import java.io.File

/**
 * Stores ONLY aggregated category totals in app cache dir (never token or individual records).
 */
class CacheStore(context: Context) {
    private val file = File(context.applicationContext.cacheDir, CACHE_FILE)
    private val gson = Gson()

    fun save(data: SpendingCache) {
        runCatching {
            file.writeText(gson.toJson(data))
        }
    }

    fun load(): SpendingCache? = runCatching {
        if (!file.exists()) return null
        val parsed = gson.fromJson(file.readText(), SpendingCache::class.java) ?: return null
        if (parsed.v != 1 || parsed.fetchedAt <= 0L || parsed.period.isBlank()) return null
        if (parsed.currency.isNotEmpty() && ExpenseAggregator.normalizeCurrency(parsed.currency) == null) return null
        parsed
    }.getOrNull()

    fun clear() {
        runCatching { file.delete() }
    }

    companion object {
        private const val CACHE_FILE = "wallet-spending-cache.json"
    }
}
