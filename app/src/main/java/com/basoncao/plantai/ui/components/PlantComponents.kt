package com.basoncao.plantai.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.basoncao.plantai.ui.theme.PlantPastel
import java.io.File

/**
 * Botanical placeholder artwork drawn with vector shapes.
 * Used until licensed plant photography is available; it never pretends
 * to be a real plant photo.
 */
@Composable
fun BotanicalArt(modifier: Modifier = Modifier) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val accent = MaterialTheme.colorScheme.surfaceVariant
    Box(modifier.background(accent)) {
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            // Soft ground ellipse.
            drawOval(
                color = secondary.copy(alpha = 0.35f),
                topLeft = Offset(w * 0.18f, h * 0.80f),
                size = Size(w * 0.64f, h * 0.12f)
            )
            // Main stem.
            val stem = Path().apply {
                moveTo(w * 0.50f, h * 0.88f)
                quadraticBezierTo(w * 0.46f, h * 0.55f, w * 0.52f, h * 0.18f)
            }
            drawPath(stem, primary, style = Stroke(width = w * 0.022f, cap = StrokeCap.Round))
            // Leaves alternating along the stem.
            val leaves = listOf(
                Triple(0.30f, 0.68f, -38f),
                Triple(0.70f, 0.60f, 38f),
                Triple(0.32f, 0.46f, -42f),
                Triple(0.68f, 0.38f, 42f),
                Triple(0.40f, 0.27f, -30f),
                Triple(0.62f, 0.22f, 30f)
            )
            leaves.forEachIndexed { index, (cx, cy, angle) ->
                val center = Offset(w * cx, h * cy)
                withTransform({ rotate(angle, center) }) {
                    drawOval(
                        color = if (index % 2 == 0) primary.copy(alpha = 0.85f)
                        else secondary.copy(alpha = 0.9f),
                        topLeft = Offset(center.x - w * 0.16f, center.y - h * 0.055f),
                        size = Size(w * 0.32f, h * 0.11f)
                    )
                }
            }
            // Terracotta-style pot so the placeholder reads as a potted plant.
            val pot = Path().apply {
                moveTo(w * 0.34f, h * 0.80f)
                lineTo(w * 0.66f, h * 0.80f)
                lineTo(w * 0.61f, h * 0.96f)
                lineTo(w * 0.39f, h * 0.96f)
                close()
            }
            drawPath(pot, Color(0xFFD8CFC2))
            drawRect(
                color = Color(0xFFC9BDA9),
                topLeft = Offset(w * 0.34f, h * 0.80f),
                size = Size(w * 0.32f, h * 0.045f)
            )
            // Small bud at the top.
            drawCircle(secondary, radius = w * 0.045f, center = Offset(w * 0.52f, h * 0.15f))
        }
    }
}

@Composable
fun PlantSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    onScanClick: (() -> Unit)? = null
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = { Text(placeholder, color = MaterialTheme.colorScheme.onSurfaceVariant) },
        leadingIcon = {
            Icon(Icons.Outlined.Search, contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant)
        },
        trailingIcon = if (onScanClick != null) {
            {
                IconButton(onClick = onScanClick) {
                    Icon(Icons.Outlined.CenterFocusStrong, contentDescription = "Quét ảnh",
                        tint = MaterialTheme.colorScheme.primary)
                }
            }
        } else null,
        singleLine = true,
        shape = RoundedCornerShape(999.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            focusedBorderColor = Color.Transparent,
            unfocusedBorderColor = Color.Transparent
        )
    )
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        if (actionLabel != null && onAction != null) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.clickable(onClick = onAction)
            ) {
                Text(
                    actionLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant) {
                Icon(
                    icon, contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(14.dp).size(26.dp)
                )
            }
            Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun ChipRow(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { index, label ->
            FilterChip(
                selected = index == selectedIndex,
                onClick = { onSelect(index) },
                label = { Text(label) },
                shape = RoundedCornerShape(999.dp),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = index == selectedIndex,
                    borderColor = MaterialTheme.colorScheme.outline,
                    selectedBorderColor = MaterialTheme.colorScheme.primary
                )
            )
        }
    }
}

@Composable
fun ComingSoonTag() {
    Surface(shape = RoundedCornerShape(999.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
        Text(
            "Sắp có",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun InfoDialog(title: String, body: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.SemiBold) },
        text = { Text(body, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Đóng") } },
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface
    )
}

@Composable
fun ScreenTitle(title: String, subtitle: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium)
        if (subtitle != null) {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun IconBadge(icon: ImageVector, container: Color, tint: Color) {
    Surface(shape = CircleShape, color = container) {
        Icon(icon, contentDescription = null, tint = tint,
            modifier = Modifier.padding(10.dp).size(22.dp))
    }
}

@Composable
fun VerticalSpace(height: Int) {
    Spacer(Modifier.height(height.dp))
}

@Composable
fun HorizontalSpace(width: Int) {
    Spacer(Modifier.width(width.dp))
}

/** White circular icon button used in the iOS-style headers / camera screen. */
@Composable
fun CircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp,
        modifier = modifier.size(44.dp)
    ) {
        IconButton(onClick = onClick) {
            Icon(icon, contentDescription = contentDescription, tint = tint)
        }
    }
}

/** Pastel quick-action tile (Identify / Plant Care / Diagnose / AI Chat). */
@Composable
fun PastelActionTile(
    icon: ImageVector,
    label: String,
    container: Color,
    tint: Color,
    modifier: Modifier = Modifier,
    badge: String? = null,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = container)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 14.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(26.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = tint,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
            if (badge != null) {
                Text(
                    badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = tint.copy(alpha = 0.75f),
                    maxLines = 1
                )
            }
        }
    }
}

/** One pastel care metric (water / sun / temperature) under a plant card. */
data class CareMetric(val icon: ImageVector, val value: String, val label: String)

@Composable
fun CareMetricRow(metrics: List<CareMetric>, modifier: Modifier = Modifier) {
    val containers = listOf(
        PlantPastel.YellowContainer, PlantPastel.PinkContainer, PlantPastel.BlueContainer
    )
    val tints = listOf(PlantPastel.YellowTint, PlantPastel.PinkTint, PlantPastel.BlueTint)
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceAround
    ) {
        metrics.forEachIndexed { index, metric ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    shape = CircleShape,
                    color = containers[index % containers.size]
                ) {
                    Icon(
                        metric.icon, contentDescription = metric.label,
                        tint = tints[index % tints.size],
                        modifier = Modifier.padding(7.dp).size(16.dp)
                    )
                }
                Text(
                    metric.value,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

/**
 * Two-column Discover card: mint photo area (real user photo when present,
 * otherwise the vector placeholder), heart, name and care metrics.
 * Metric values must come from real data; pass "—" when unknown.
 */
@Composable
fun PlantGridCard(
    title: String,
    subtitle: String?,
    imagePath: String?,
    isFavorite: Boolean,
    metrics: List<CareMetric>,
    modifier: Modifier = Modifier,
    onToggleFavorite: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(
            1.dp, MaterialTheme.colorScheme.outline
        )
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.fillMaxWidth().aspectRatio(1.05f)
                    .clip(RoundedCornerShape(16.dp))
            ) {
                if (!imagePath.isNullOrBlank()) {
                    AsyncImage(
                        model = File(imagePath),
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize()
                    )
                } else {
                    BotanicalArt(Modifier.matchParentSize())
                }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.align(Alignment.TopEnd)
                        .padding(8.dp).size(28.dp)
                        .then(
                            if (onToggleFavorite != null) {
                                Modifier.clickable(onClick = onToggleFavorite)
                            } else Modifier
                        )
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            if (isFavorite) Icons.Filled.Favorite
                            else Icons.Outlined.FavoriteBorder,
                            contentDescription = "Yêu thích",
                            tint = PlantPastel.Heart,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (metrics.isNotEmpty()) CareMetricRow(metrics)
        }
    }
}

/** Green (or orange) scan-corner brackets drawn over a camera/hero area. */
@Composable
fun ScanCornerFrame(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    cornerLengthFraction: Float = 0.16f
) {
    Canvas(modifier) {
        val len = size.minDimension * cornerLengthFraction
        val stroke = size.minDimension * 0.012f + 2f
        val r = len * 0.35f
        fun corner(x: Float, y: Float, dx: Float, dy: Float) {
            val path = Path().apply {
                moveTo(x + dx * len, y)
                lineTo(x + dx * r, y)
                quadraticBezierTo(x, y, x, y + dy * r)
                lineTo(x, y + dy * len)
            }
            drawPath(path, color, style = Stroke(width = stroke, cap = StrokeCap.Round))
        }
        corner(0f, 0f, 1f, 1f)
        corner(size.width, 0f, -1f, 1f)
        corner(0f, size.height, 1f, -1f)
        corner(size.width, size.height, -1f, -1f)
    }
}

/** iOS-style segmented pill control (Identify / Plant Care / Diagnose). */
@Composable
fun SegmentedPill(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(4.dp)) {
            options.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (selected) MaterialTheme.colorScheme.primary
                    else Color.Transparent,
                    modifier = Modifier.weight(1f).clickable { onSelect(index) }
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 11.dp)
                    )
                }
            }
        }
    }
}

/** Full-width green pill button (Add to garden / Continue style). */
@Composable
fun PrimaryPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary
) {
    androidx.compose.material3.Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().height(56.dp),
        shape = RoundedCornerShape(999.dp),
        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor
        )
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}
