package id.dosa.app.ui.components

import android.animation.ValueAnimator
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.dosa.app.R
import id.dosa.app.domain.model.WalletType
import id.dosa.app.ui.theme.LocalDosaColors

@DrawableRes
fun walletTypeIconRes(type: WalletType): Int = when (type) {
    WalletType.CASH -> R.drawable.ic_wallet_cash
    WalletType.BANK -> R.drawable.ic_wallet_bank
    WalletType.EWALLET -> R.drawable.ic_wallet_ewallet
    WalletType.SAVINGS -> R.drawable.ic_wallet_savings
}

@Composable
fun LedgerSurfaceGroup(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val extended = LocalDosaColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, extended.hairline),
    ) {
        Column(content = content)
    }
}

@Composable
fun <T> SegmentedControl(
    options: List<T>,
    selectedOption: T,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extended = LocalDosaColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, extended.hairline),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            options.forEach { option ->
                val isSelected = option == selectedOption
                val bgColor = if (isSelected) {
                    MaterialTheme.colorScheme.surface
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                }
                val textColor = if (isSelected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
                val itemBorder = if (isSelected) {
                    BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                } else {
                    null
                }

                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .semantics { selected = isSelected }
                        .clickable(
                            role = Role.Tab,
                            onClick = { onSelect(option) },
                        ),
                    shape = RoundedCornerShape(8.dp),
                    color = bgColor,
                    border = itemBorder,
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = optionLabel(option),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = textColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyStateSection(
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    LedgerSurfaceGroup(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(14.dp))
                OutlinedButton(
                    onClick = onAction,
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> SelectorDropdown(
    label: String,
    items: List<T>,
    selectedItem: T?,
    itemLabel: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Pilih...",
    enabled: Boolean = true,
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded && enabled && items.isNotEmpty(),
        onExpandedChange = {
            if (enabled && items.isNotEmpty()) {
                expanded = !expanded
            }
        },
        modifier = modifier,
    ) {
        OutlinedTextField(
            value = selectedItem?.let(itemLabel) ?: "",
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            label = { Text(label) },
            placeholder = { Text(placeholder) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(
            expanded = expanded && enabled && items.isNotEmpty(),
            onDismissRequest = { expanded = false },
        ) {
            items.forEach { item ->
                DropdownMenuItem(
                    text = { Text(itemLabel(item)) },
                    onClick = {
                        onSelect(item)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
fun ConfirmActionDialog(
    title: String,
    message: String,
    confirmText: String,
    isDestructive: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = confirmText,
                    color = if (isDestructive) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        },
    )
}

/**
 * Menjalankan animasi wipe-in dari bawah ke atas tepat 1x ketika menu pertama kali dibuka
 * dalam sesi ini. Pada kunjungan berikutnya, konten langsung tampil tanpa animasi ulang.
 */
@Composable
fun FirstVisitWipeIn(
    routeKey: String,
    visitedRoutes: MutableSet<String>,
    content: @Composable () -> Unit,
) {
    val shouldAnimate = remember(routeKey) {
        val isFirstVisit = routeKey !in visitedRoutes
        if (isFirstVisit) {
            visitedRoutes.add(routeKey)
        }
        isFirstVisit && ValueAnimator.areAnimatorsEnabled()
    }
    val revealProgress = remember(routeKey) {
        Animatable(if (shouldAnimate) 0f else 1f)
    }

    LaunchedEffect(routeKey, shouldAnimate) {
        if (shouldAnimate) {
            revealProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawWithContent {
                val progress = revealProgress.value
                if (progress >= 1f) {
                    drawContent()
                } else {
                    val clipTop = size.height * (1f - progress)
                    clipRect(
                        left = 0f,
                        top = clipTop,
                        right = size.width,
                        bottom = size.height,
                    ) {
                        this@drawWithContent.drawContent()
                    }
                }
            },
    ) {
        content()
    }
}

private const val MAX_RUPIAH_INPUT_DIGITS = 18

/**
 * Hanya menyimpan digit 0-9 (maksimal 18 digit agar aman dalam batas Long).
 * Pemisah ribuan titik ditampilkan otomatis melalui [RupiahVisualTransformation].
 */
fun filterRupiahDigitsInput(raw: String): String =
    raw.filter { it in '0'..'9' }.take(MAX_RUPIAH_INPUT_DIGITS)

/**
 * Menampilkan pemisah ribuan titik secara otomatis saat pengguna mengetik nominal Rupiah
 * (misal "11000000" -> "11.000.000") dengan pemetaan kursor yang presisi.
 */
class RupiahVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val original = text.text
        val n = original.length
        if (n <= 3 || original.any { it !in '0'..'9' }) {
            return TransformedText(text, OffsetMapping.Identity)
        }

        val firstGroup = ((n - 1) % 3) + 1
        val formatted = buildString(n + (n - 1) / 3) {
            for (i in 0 until n) {
                if (i > 0 && (n - i) % 3 == 0) {
                    append('.')
                }
                append(original[i])
            }
        }

        val offsetMapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val clamped = offset.coerceIn(0, n)
                if (clamped <= firstGroup) return clamped
                val dotsBefore = ((clamped - firstGroup - 1) / 3) + 1
                return (clamped + dotsBefore).coerceIn(0, formatted.length)
            }

            override fun transformedToOriginal(offset: Int): Int {
                val clamped = offset.coerceIn(0, formatted.length)
                var dotsBefore = 0
                for (i in 0 until clamped) {
                    if (formatted[i] == '.') dotsBefore++
                }
                return (clamped - dotsBefore).coerceIn(0, n)
            }
        }

        return TransformedText(AnnotatedString(formatted), offsetMapping)
    }

    override fun equals(other: Any?): Boolean = other is RupiahVisualTransformation
    override fun hashCode(): Int = javaClass.hashCode()
}
