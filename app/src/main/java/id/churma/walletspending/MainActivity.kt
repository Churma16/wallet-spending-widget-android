package id.churma.walletspending

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.appwidget.updateAll
import id.churma.walletspending.data.CacheStore
import id.churma.walletspending.data.ExpenseAggregator
import id.churma.walletspending.data.FetchResult
import id.churma.walletspending.data.MoneyFormatter
import id.churma.walletspending.data.SpendingCache
import id.churma.walletspending.data.TokenStore
import id.churma.walletspending.data.WalletApiClient
import id.churma.walletspending.widget.SpendingWidget
import id.churma.walletspending.worker.SpendingRefreshWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val tokenStore = TokenStore(this)
        val cacheStore = CacheStore(this)
        SpendingRefreshWorker.schedulePeriodic(this)

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                SettingsScreen(tokenStore, cacheStore)
            }
        }
    }

    @Composable
    private fun SettingsScreen(tokenStore: TokenStore, cacheStore: CacheStore) {
        val scope = rememberCoroutineScope()
        var tokenInput by remember { mutableStateOf("") }
        var hasSavedToken by remember { mutableStateOf(!tokenStore.readToken().isNullOrBlank()) }
        var currencyInput by remember { mutableStateOf(tokenStore.readCurrency()) }
        var status by remember { mutableStateOf(tokenStore.readLastError() ?: if (hasSavedToken) "Token saved securely" else "No token set") }
        var busy by remember { mutableStateOf(false) }
        var cache by remember { mutableStateOf<SpendingCache?>(cacheStore.load()) }

        fun runRefresh() {
            val savedToken = tokenStore.readToken() ?: return
            busy = true
            status = "Refreshing from BudgetBakers…"
            scope.launch {
                val cur = tokenStore.readCurrency().takeUnless { it.equals("auto", ignoreCase = true) }
                val res = withContext(Dispatchers.IO) {
                    WalletApiClient().fetchCurrentMonth(savedToken, cur)
                }
                when (res) {
                    is FetchResult.Ok -> {
                        cacheStore.save(res.data)
                        tokenStore.saveLastError(null)
                        cache = res.data
                        status = "Updated (${res.data.groups.size} categories)"
                    }
                    else -> {
                        tokenStore.saveLastError(res.userMessage())
                        status = res.userMessage()
                    }
                }
                SpendingWidget().updateAll(this@MainActivity)
                busy = false
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF121214))
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Wallet Spending Widget",
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "Token stored encrypted in Android Keystore. Requests go directly from your phone to rest.budgetbakers.com.",
                color = Color(ExpenseAggregator.COLOR_LABEL),
                fontSize = 13.sp,
            )

            Spacer(Modifier.height(4.dp))

            OutlinedTextField(
                value = tokenInput,
                onValueChange = { tokenInput = it },
                label = { Text(if (hasSavedToken) "Replace API Token" else "BudgetBakers API Token") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = currencyInput,
                onValueChange = { currencyInput = it },
                label = { Text("Currency (auto or ISO e.g. IDR, USD)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    enabled = !busy,
                    onClick = {
                        val cleanedToken = TokenStore.cleanToken(tokenInput)
                        if (cleanedToken.isNotEmpty()) {
                            tokenStore.saveToken(cleanedToken)
                            tokenInput = ""
                            hasSavedToken = true
                        }
                        tokenStore.saveCurrency(currencyInput)
                        currencyInput = tokenStore.readCurrency()
                        if (hasSavedToken) runRefresh() else status = "Paste your API token first"
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF34C759)),
                ) {
                    Text("Save & Refresh", color = Color.Black, fontWeight = FontWeight.SemiBold)
                }

                OutlinedButton(
                    enabled = !busy && hasSavedToken,
                    onClick = {
                        tokenStore.clearToken()
                        tokenStore.saveLastError(null)
                        cacheStore.clear()
                        hasSavedToken = false
                        cache = null
                        status = "Token & cache cleared"
                        scope.launch { SpendingWidget().updateAll(this@MainActivity) }
                    },
                ) {
                    Text("Clear")
                }
            }

            Text(
                text = "Status: $status",
                color = Color(ExpenseAggregator.COLOR_LABEL),
                fontSize = 12.sp,
            )

            cache?.let { data ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(ExpenseAggregator.COLOR_CARD), RoundedCornerShape(16.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = ExpenseAggregator.monthLabel(data.period),
                        color = Color(ExpenseAggregator.COLOR_LABEL),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = MoneyFormatter.formatCents(data.totalCents, data.currency) +
                            if (data.skipped > 0) "*" else "",
                        color = Color.White,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(4.dp))
                    data.groups.forEach { g ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(g.name, color = Color(ExpenseAggregator.COLOR_LABEL), fontSize = 13.sp)
                            Text(
                                MoneyFormatter.formatCents(g.cents, data.currency),
                                color = if (g.cents < 0) Color(ExpenseAggregator.COLOR_GREEN) else Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Text(
                text = "Based on the original Scriptable widget by GrayNeel (u/Fun-Frosting-3057). Unofficial, not affiliated with BudgetBakers.",
                color = Color(ExpenseAggregator.COLOR_GREY),
                fontSize = 11.sp,
            )
        }
    }
}
