package com.civicos.core.designsystem

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import com.civicos.core.model.DataSourceType

val CardShape = RoundedCornerShape(16.dp)

@Composable
fun CivicCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    padding: Dp = 16.dp,
    accent: Color? = null,
    /** Orilla encendida: sólo en los paneles de Inicio. */
    neon: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = CivicTheme.colors
    Column(
        modifier = modifier
            .glassPanel(colors, neon = neon)
            .then(if (accent != null) Modifier.border(2.dp, accent, CardShape) else Modifier)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding),
        content = content,
    )
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleLarge,
            color = CivicTheme.colors.text,
            modifier = Modifier.weight(1f),
        )
        trailing()
    }
}

@Composable
fun StatusPill(text: String, color: Color, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.18f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(text, color = color, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
fun StatusDot(color: Color, modifier: Modifier = Modifier, size: Dp = 8.dp) {
    Box(modifier.size(size).clip(CircleShape).background(color))
}

/** Origen de los datos. «DATOS SIMULADOS» y «DATOS OBSOLETOS» nunca se ocultan. */
@Composable
fun DataSourceBadge(source: DataSourceType, stale: Boolean, modifier: Modifier = Modifier) {
    val colors = CivicTheme.colors
    when {
        source == DataSourceType.NONE -> StatusPill("Sin conexión con el auto", colors.secondaryText, modifier)
        stale -> StatusPill("DATOS OBSOLETOS", colors.danger, modifier)
        source.isSimulated -> StatusPill("DATOS SIMULADOS", colors.warning, modifier)
        else -> StatusPill("Auto conectado", colors.success, modifier)
    }
}

@Composable
fun MetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    unit: String? = null,
    icon: ImageVector? = null,
    valueColor: Color = CivicTheme.colors.text,
    caption: String? = null,
) {
    val colors = CivicTheme.colors
    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = colors.secondaryText, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(label, style = MaterialTheme.typography.labelMedium, color = colors.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, style = MaterialTheme.typography.headlineMedium, color = valueColor, maxLines = 1)
            if (unit != null && value != "N/D") {
                Spacer(Modifier.width(4.dp))
                Text(unit, style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText, modifier = Modifier.padding(bottom = 3.dp))
            }
        }
        if (caption != null) {
            Text(caption, style = MaterialTheme.typography.labelSmall, color = colors.secondaryText, maxLines = 2)
        }
    }
}

/** Barra horizontal animada. [fraction] nulo = N/D (barra vacía y gris). */
@Composable
fun LinearMeter(fraction: Float?, color: Color, modifier: Modifier = Modifier, height: Dp = 8.dp) {
    val colors = CivicTheme.colors
    val animated by animateFloatAsState(targetValue = (fraction ?: 0f).coerceIn(0f, 1f), animationSpec = tween(400), label = "meter")
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(50))
            .background(colors.outline.copy(alpha = 0.5f)),
    ) {
        if (fraction != null) {
            Box(
                Modifier
                    .fillMaxWidth(animated)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(50))
                    .background(color),
            )
        }
    }
}

/** Selector de opciones grande, apto para pantalla táctil. */
@Composable
fun <T> OptionSelector(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = CivicTheme.colors
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surface)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { option ->
            val isSelected = option == selected
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isSelected) colors.primary else Color.Transparent)
                    .clickable(enabled = enabled) { onSelect(option) }
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label(option),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isSelected) contentOn(colors.primary) else if (enabled) colors.text else colors.secondaryText,
                )
            }
        }
    }
}

@Composable
fun SettingRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    content: @Composable () -> Unit,
) {
    Row(modifier = modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = CivicTheme.colors.text)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = CivicTheme.colors.secondaryText)
            }
        }
        content()
    }
}

@Composable
fun SwitchRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, subtitle: String? = null, enabled: Boolean = true) {
    val colors = CivicTheme.colors
    SettingRow(title = title, subtitle = subtitle) {
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(checkedTrackColor = colors.primary, uncheckedTrackColor = colors.surface, uncheckedThumbColor = colors.secondaryText, uncheckedBorderColor = colors.outline,
                checkedThumbColor = contentOn(colors.primary)),
        )
    }
}

@Composable
fun CivicButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    color: Color = CivicTheme.colors.primary,
    outlined: Boolean = false,
) {
    val colors = CivicTheme.colors
    val shape = RoundedCornerShape(10.dp)
    val content = if (enabled) color else colors.secondaryText
    Row(
        modifier = modifier
            .clip(shape)
            .background(if (!enabled) Color.Transparent else if (outlined) colors.cardElevated else color)
            .then(if (enabled) Modifier else Modifier.border(1.dp, colors.outline, shape))
            .clickable(enabled = enabled, onClick = onClick)
            .heightIn(min = 60.dp)
            .padding(horizontal = 22.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        val textColor = if (outlined || !enabled) content else contentOn(color)
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = textColor, modifier = Modifier.size(26.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(text, color = textColor, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun InfoBanner(text: String, color: Color, icon: ImageVector, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(color.copy(alpha = 0.14f))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = CivicTheme.colors.text)
    }
}
