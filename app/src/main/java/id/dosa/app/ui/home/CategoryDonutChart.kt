package id.dosa.app.ui.home

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.dosa.app.domain.logic.RupiahFormatter
import id.dosa.app.domain.model.CategoryBreakdown
import id.dosa.app.domain.model.CategoryBreakdownItem
import id.dosa.app.domain.model.CategoryType
import id.dosa.app.domain.model.ChartPeriod
import id.dosa.app.ui.components.LedgerSurfaceGroup
import id.dosa.app.ui.components.SegmentedControl
import id.dosa.app.ui.theme.DosaExtendedColors
import id.dosa.app.ui.theme.LocalDosaColors
import id.dosa.app.ui.theme.tabularNumbers

@Composable
fun CategoryBreakdownSection(
    breakdown: CategoryBreakdown,
    onSelectType: (CategoryType) -> Unit,
    onSelectPeriod: (ChartPeriod) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extended = LocalDosaColors.current
    val heading = if (breakdown.categoryType == CategoryType.EXPENSE) {
        "Porsi Pengeluaran"
    } else {
        "Porsi Pemasukan"
    }
    val periodSubtitle = if (breakdown.period == ChartPeriod.THIS_MONTH) {
        "Bulan berjalan"
    } else {
        "Hari ini"
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = heading,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = periodSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        LedgerSurfaceGroup {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SegmentedControl(
                    options = listOf(CategoryType.EXPENSE, CategoryType.INCOME),
                    selectedOption = breakdown.categoryType,
                    optionLabel = { it.label },
                    onSelect = onSelectType,
                )

                SegmentedControl(
                    options = listOf(ChartPeriod.THIS_MONTH, ChartPeriod.TODAY),
                    selectedOption = breakdown.period,
                    optionLabel = { it.label },
                    onSelect = onSelectPeriod,
                )

                if (breakdown.items.isEmpty() || breakdown.total <= 0L) {
                    EmptyChartState(
                        categoryType = breakdown.categoryType,
                        period = breakdown.period,
                    )
                } else {
                    val coloredItems = remember(breakdown.items, extended) {
                        assignSliceColors(breakdown.items, extended)
                    }

                    DonutChartCanvas(
                        total = breakdown.total,
                        centerLabel = if (breakdown.categoryType == CategoryType.EXPENSE) {
                            "Total Keluar"
                        } else {
                            "Total Masuk"
                        },
                        slices = coloredItems,
                        animationKey = "${breakdown.categoryType.name}_${breakdown.period.name}_${breakdown.total}_${breakdown.items.size}",
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(vertical = 8.dp),
                    )

                    HorizontalDivider(color = extended.hairline)

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        coloredItems.forEachIndexed { index, slice ->
                            CategoryBreakdownRow(
                                slice = slice,
                                total = breakdown.total,
                            )
                            if (index < coloredItems.lastIndex) {
                                HorizontalDivider(color = extended.hairline.copy(alpha = 0.65f))
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class ColoredSlice(
    val item: CategoryBreakdownItem,
    val color: Color,
)

private fun assignSliceColors(
    items: List<CategoryBreakdownItem>,
    colors: DosaExtendedColors,
): List<ColoredSlice> {
    var regularIndex = 0
    return items.map { item ->
        val sliceColor = if (item.isTransferFee) {
            colors.chartTransferFee
        } else {
            val paletteColor = colors.chartPalette[regularIndex % colors.chartPalette.size]
            regularIndex += 1
            paletteColor
        }
        ColoredSlice(item = item, color = sliceColor)
    }
}

@Composable
private fun DonutChartCanvas(
    total: Long,
    centerLabel: String,
    slices: List<ColoredSlice>,
    animationKey: String,
    modifier: Modifier = Modifier,
) {
    val progress = remember { Animatable(1f) }
    var previousKey by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(animationKey) {
        val isChangeAfterInitial = previousKey != null && previousKey != animationKey
        previousKey = animationKey
        if (isChangeAfterInitial && ValueAnimator.areAnimatorsEnabled()) {
            progress.snapTo(0.25f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
            )
        } else {
            progress.snapTo(1f)
        }
    }

    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val totalText = RupiahFormatter.format(total)

    Box(
        modifier = modifier
            .size(204.dp)
            .semantics {
                contentDescription = "$centerLabel $totalText"
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(204.dp)) {
            val strokePx = 26.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            val topLeft = Offset(inset, inset)
            val stroke = Stroke(width = strokePx, cap = StrokeCap.Butt)

            // Ring latar halus sebagai panduan saat animasi transisi singkat
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = stroke,
            )

            val animFactor = progress.value
            if (slices.size == 1) {
                // Tanpa gap untuk 1 item agar lingkaran penuh 100% tidak tampak terpotong
                drawArc(
                    color = slices[0].color,
                    startAngle = -90f,
                    sweepAngle = 360f * animFactor,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = stroke,
                )
            } else {
                val gapDegrees = 2.4f
                val totalFloat = total.toFloat()
                var currentStart = -90f

                for (slice in slices) {
                    val rawSweep = (slice.item.amount.toFloat() / totalFloat) * 360f
                    val animatedRaw = rawSweep * animFactor
                    if (animatedRaw <= 0f) {
                        currentStart += animatedRaw
                        continue
                    }

                    val effectiveGap = if (animatedRaw > gapDegrees + 1.5f) {
                        gapDegrees
                    } else {
                        animatedRaw * 0.25f
                    }
                    val drawSweep = (animatedRaw - effectiveGap).coerceAtLeast(
                        minOf(animatedRaw, 1.0f),
                    )
                    val drawStart = currentStart + ((animatedRaw - drawSweep) / 2f)

                    drawArc(
                        color = slice.color,
                        startAngle = drawStart,
                        sweepAngle = drawSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = stroke,
                    )
                    currentStart += animatedRaw
                }
            }
        }

        Column(
            modifier = Modifier
                .width(136.dp)
                .padding(horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = centerLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = totalText,
                style = MaterialTheme.typography.titleMedium.tabularNumbers(),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CategoryBreakdownRow(
    slice: ColoredSlice,
    total: Long,
) {
    val percentage = RupiahFormatter.formatPercentage(slice.item.amount, total)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(slice.color),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = slice.item.label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = percentage,
                style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = RupiahFormatter.format(slice.item.amount),
            style = MaterialTheme.typography.titleSmall.tabularNumbers(),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun EmptyChartState(
    categoryType: CategoryType,
    period: ChartPeriod,
) {
    val typeLabel = if (categoryType == CategoryType.EXPENSE) "pengeluaran" else "pemasukan"
    val periodLabel = if (period == ChartPeriod.THIS_MONTH) "bulan ini" else "hari ini"
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 18.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Belum ada $typeLabel $periodLabel",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Catat transaksi melalui tombol Catat Cepat untuk melihat komposisi kategori.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
