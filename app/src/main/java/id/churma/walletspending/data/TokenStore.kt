package id.churma.walletspending.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

class TokenStore(context: Context) {
    private val prefs: SharedPreferences = EncryptedSharedPreferences.create(
        context.applicationContext,
        PREFS_NAME,
        MasterKey.Builder(context.applicationContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )

    fun readToken(): String? = prefs.getString(KEY_TOKEN, null)?.takeIf { it.isNotBlank() }

    fun saveToken(raw: String) {
        val cleaned = cleanToken(raw)
        prefs.edit().putString(KEY_TOKEN, cleaned).apply()
    }

    fun clearToken() {
        prefs.edit().remove(KEY_TOKEN).apply()
    }

    fun readCurrency(): String = prefs.getString(KEY_CURRENCY, "auto").orEmpty().ifBlank { "auto" }

    fun saveCurrency(raw: String) {
        val trimmed = raw.trim()
        val value = ExpenseAggregator.normalizeCurrency(trimmed) ?: "auto"
        prefs.edit().putString(KEY_CURRENCY, value).apply()
    }

    fun readLastError(): String? = prefs.getString(KEY_LAST_ERROR, null)?.takeIf { it.isNotBlank() }

    fun saveLastError(message: String?) {
        if (message.isNullOrBlank()) {
            prefs.edit().remove(KEY_LAST_ERROR).apply()
        } else {
            prefs.edit().putString(KEY_LAST_ERROR, message).apply()
        }
    }

    companion object {
        private const val PREFS_NAME = "wallet_spending_secure"
        private const val KEY_TOKEN = "api_token"
        private const val KEY_CURRENCY = "currency_override"
        private const val KEY_LAST_ERROR = "last_error"

        fun cleanToken(raw: String?): String = raw
            .orEmpty()
            .trim()
            .replace(Regex("^Bearer(\\s+|$)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+"), "")
    }
}
