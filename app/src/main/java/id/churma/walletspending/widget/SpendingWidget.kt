package id.churma.walletspending.widget

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import id.churma.walletspending.MainActivity
import id.churma.walletspending.data.CacheStore
import id.churma.walletspending.data.CategoryGroupTotal
import id.churma.walletspending.data.ExpenseAggregator
import id.churma.walletspending.data.MoneyFormatter
import id.churma.walletspending.data.SpendingCache
import id.churma.walletspending.data.TokenStore
import id.churma.walletspending.worker.SpendingRefreshWorker
import java.util.Date

class SpendingWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(SMALL_SIZE, MEDIUM_SIZE, LARGE_SIZE)
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val tokenStore = TokenStore(context)
        val cacheStore = CacheStore(context)
        val hasToken = !tokenStore.readToken().isNullOrBlank()
        val cache = cacheStore.load()
        val lastError = tokenStore.readLastError()
        val timeFmt = DateFormat.getTimeFormat(context)
        val isStale = cache != null && (lastError != null || (System.currentTimeMillis() - cache.fetchedAt > 3 * 3600_000L))
        val barBitmap = cache?.let { StackedBarRenderer.render(it.groups, muted = isStale) }

        provideContent {
            val size = LocalSize.current
            WidgetContent(
                hasToken = hasToken,
                cache = cache,
                lastError = lastError,
                isStale = isStale,
                barBitmap = barBitmap,
                size = size,
                formatTime = { ms -> timeFmt.format(Date(ms)) },
            )
        }
    }

    @Composable
    private fun WidgetContent(
        hasToken: Boolean,
        cache: SpendingCache?,
        lastError: String?,
        isStale: Boolean,
        barBitmap: android.graphics.Bitmap?,
        size: DpSize,
        formatTime: (Long) -> String,
    ) {
        val cardColor = Color(ExpenseAggregator.COLOR_CARD)
        val labelColor = Color(ExpenseAggregator.COLOR_LABEL)
        val white = Color.White
        val red = Color(ExpenseAggregator.COLOR_RED)
        val amber = Color(ExpenseAggregator.COLOR_AMBER)

        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(cardColor)
                .cornerRadius(20.dp)
                .padding(14.dp)
                .clickable(actionStartActivity<MainActivity>()),
        ) {
            if (!hasToken) {
                Column(
                    modifier = GlanceModifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "Wallet Spending",
                        style = TextStyle(color = ColorProvider(white), fontSize = 15.sp, fontWeight = FontWeight.Bold),
                    )
                    Spacer(GlanceModifier.height(6.dp))
                    Text(
                        text = "Tap to set BudgetBakers API token",
                        style = TextStyle(color = ColorProvider(labelColor), fontSize = 12.sp),
                    )
                }
                return@Box
            }

            if (cache == null) {
                Column(
                    modifier = GlanceModifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = lastError ?: "Loading spending…",
                        style = TextStyle(
                            color = ColorProvider(if (lastError != null) amber else labelColor),
                            fontSize = 12.sp,
                        ),
                    )
                    Spacer(GlanceModifier.height(8.dp))
                    Text(
                        text = "Tap to refresh",
                        modifier = GlanceModifier.clickable(actionRunCallback<RefreshWidgetAction>()),
                        style = TextStyle(color = ColorProvider(white), fontSize = 12.sp, fontWeight = FontWeight.Medium),
                    )
                }
                return@Box
            }

            val isSmall = size.width < 200.dp
            val isLarge = size.height >= 220.dp
            val totalCents = cache.totalCents
            val avgDays = ExpenseAggregator.avgDays(cache.period)
            val avgCents = totalCents / avgDays
            val asterisk = if (cache.skipped > 0) "*" else ""
            val maxItems = when {
                isSmall -> 3
                isLarge -> 8
                else -> 4
            }
            val visibleGroups = cache.groups.take(maxItems)

            Column(modifier = GlanceModifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = ExpenseAggregator.monthLabel(cache.period),
                        style = TextStyle(color = ColorProvider(labelColor), fontSize = 10.sp, fontWeight = FontWeight.Bold),
                        modifier = GlanceModifier.defaultWeight(),
                    )
                    Text(
                        text = if (isSmall) "↻" else "${ExpenseAggregator.daysLeftText()}  ↻",
                        modifier = GlanceModifier.clickable(actionRunCallback<RefreshWidgetAction>()),
                        style = TextStyle(color = ColorProvider(labelColor), fontSize = 10.sp, fontWeight = FontWeight.Medium),
                    )
                }

                Spacer(GlanceModifier.height(2.dp))

                // Total + daily average
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text(
                        text = MoneyFormatter.formatCents(totalCents, cache.currency, compact = isSmall) + asterisk,
                        style = TextStyle(
                            color = ColorProvider(if (isStale) labelColor else white),
                            fontSize = if (isSmall) 19.sp else 22.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                    )
                    if (!isSmall) {
                        Spacer(GlanceModifier.width(8.dp))
                        Text(
                            text = "${MoneyFormatter.formatCents(avgCents, cache.currency, compact = true)}/day",
                            style = TextStyle(color = ColorProvider(labelColor), fontSize = 11.sp),
                            maxLines = 1,
                        )
                    }
                }

                Spacer(GlanceModifier.height(8.dp))

                // Stacked bar
                if (barBitmap != null) {
                    Image(
                        provider = ImageProvider(barBitmap),
                        contentDescription = "Spending by category",
                        modifier = GlanceModifier.fillMaxWidth().height(if (isLarge) 12.dp else 9.dp),
                    )
                }

                Spacer(GlanceModifier.height(10.dp))

                // Category rows/grid
                if (isSmall) {
                    visibleGroups.forEach { g ->
                        CategoryRow(g, cache.currency, isStale, compact = true)
                        Spacer(GlanceModifier.height(3.dp))
                    }
                } else {
                    visibleGroups.chunked(2).forEach { pair ->
                        Row(modifier = GlanceModifier.fillMaxWidth()) {
                            Box(modifier = GlanceModifier.defaultWeight()) {
                                CategoryRow(pair[0], cache.currency, isStale, compact = false)
                            }
                            Spacer(GlanceModifier.width(10.dp))
                            Box(modifier = GlanceModifier.defaultWeight()) {
                                if (pair.size > 1) {
                                    CategoryRow(pair[1], cache.currency, isStale, compact = false)
                                }
                            }
                        }
                        Spacer(GlanceModifier.height(4.dp))
                    }
                }

                Spacer(GlanceModifier.defaultWeight())

                // Footer
                Text(
                    text = if (lastError != null) {
                        "$lastError · ${formatTime(cache.fetchedAt)}"
                    } else {
                        "Updated ${formatTime(cache.fetchedAt)}"
                    },
                    style = TextStyle(
                        color = ColorProvider(if (lastError != null) red else Color(ExpenseAggregator.COLOR_GREY)),
                        fontSize = 9.sp,
                    ),
                    maxLines = 1,
                )
            }
        }
    }

    @Composable
    private fun CategoryRow(
        group: CategoryGroupTotal,
        currency: String,
        muted: Boolean,
        compact: Boolean,
    ) {
        val dotColor = Color(ExpenseAggregator.groupColor(group.id, muted = muted))
        val textColor = if (muted) Color(ExpenseAggregator.COLOR_LABEL) else Color.White
        val amountColor = if (group.cents < 0) Color(ExpenseAggregator.COLOR_GREEN) else textColor

        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = GlanceModifier
                    .size(7.dp)
                    .background(dotColor)
                    .cornerRadius(4.dp),
            ) {}
            Spacer(GlanceModifier.width(5.dp))
            Text(
                text = group.name,
                style = TextStyle(color = ColorProvider(Color(ExpenseAggregator.COLOR_LABEL)), fontSize = 11.sp),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight(),
            )
            Spacer(GlanceModifier.width(4.dp))
            Text(
                text = MoneyFormatter.formatCents(group.cents, currency, compact = compact || kotlin.math.abs(group.cents) >= 100_000_000L),
                style = TextStyle(color = ColorProvider(amountColor), fontSize = 11.sp, fontWeight = FontWeight.Medium),
                maxLines = 1,
            )
        }
    }

    companion object {
        private val SMALL_SIZE = DpSize(120.dp, 120.dp)
        private val MEDIUM_SIZE = DpSize(250.dp, 120.dp)
        private val LARGE_SIZE = DpSize(250.dp, 250.dp)
    }
}

class RefreshWidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        SpendingRefreshWorker.enqueueNow(context)
    }
}

class SpendingWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SpendingWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        SpendingRefreshWorker.schedulePeriodic(context)
    }
}
