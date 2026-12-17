package com.basoncao.plantai.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Eco
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.Yard
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.basoncao.plantai.data.IdentificationEntity
import com.basoncao.plantai.data.PlantRepository
import com.basoncao.plantai.ui.components.BotanicalArt
import com.basoncao.plantai.ui.components.EmptyStateCard
import com.basoncao.plantai.ui.components.InfoDialog
import com.basoncao.plantai.ui.components.PlantSearchBar
import com.basoncao.plantai.ui.components.SectionHeader
import com.basoncao.plantai.ui.theme.ScientificNameStyle
import java.text.DateFormat
import java.util.Date

@Composable
fun HomeScreen(
    repository: PlantRepository,
    onIdentify: () -> Unit,
    onGarden: () -> Unit,
    onExplore: () -> Unit,
    onDiagnosis: () -> Unit,
    onHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    var query by rememberSaveable { mutableStateOf("") }
    var showNotifications by rememberSaveable { mutableStateOf(false) }
    val recent by repository.recentIdentifications.collectAsState(initial = emptyList())
    val pendingTasks by repository.pendingCareTasks.collectAsState(initial = emptyList())
    val dueCount = pendingTasks.count { it.dueAt <= System.currentTimeMillis() }

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        item {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant) {
                        Icon(
                            Icons.Outlined.Eco, contentDescription = "PlantAI",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(12.dp).size(24.dp)
                        )
                    }
                    Column {
                        Text(
                            "Xin chào",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "PlantAI", style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface) {
                    IconButton(onClick = { showNotifications = true }) {
                        Icon(Icons.Outlined.NotificationsNone, contentDescription = "Thông báo")
                    }
                }
            }
        }

        item { Text("Hôm nay mình\ntrồng gì?", style = MaterialTheme.typography.headlineLarge) }

        item {
            PlantSearchBar(
                query = query,
                onQueryChange = { query = it },
                placeholder = "Tìm cây hoặc vấn đề trên cây…",
                onScanClick = onIdentify
            )
        }

        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(20.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        Modifier.weight(1.15f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("AI Plant Scan", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Nhận diện cây chỉ trong vài giây từ một bức ảnh rõ nét.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(onClick = onIdentify, shape = RoundedCornerShape(16.dp)) {
                            Text("Quét ngay")
                        }
                    }
                    BotanicalArt(
                        Modifier.weight(0.85f).height(150.dp).clip(RoundedCornerShape(20.dp))
                    )
                }
            }
        }

        if (dueCount > 0) {
            item {
                Card(
                    onClick = onGarden,
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            Icons.Outlined.WaterDrop, contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            "Có $dueCount việc chăm sóc đến hạn trong My Garden",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            }
        }

        item {
            SectionHeader(
                title = "Nhận diện gần đây",
                actionLabel = "Xem tất cả",
                onAction = onHistory
            )
        }
        if (recent.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Outlined.History,
                    title = "Chưa có lần nhận diện nào",
                    subtitle = "Cây đầu tiên bạn nhận diện sẽ xuất hiện tại đây, kèm tên thường gọi và tên khoa học."
                )
            }
        } else {
            items(recent, key = { it.id }) { item -> RecentRow(item) }
        }

        item { SectionHeader(title = "Khám phá nhanh") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                QuickCard(
                    Icons.Outlined.Yard, "My Garden", "Cây đang chăm sóc",
                    Modifier.weight(1f), onGarden
                )
                QuickCard(
                    Icons.Outlined.WaterDrop, "Plant Care", "Lịch tưới & bón phân",
                    Modifier.weight(1f), onGarden
                )
                QuickCard(
                    Icons.Outlined.HealthAndSafety, "Disease Check", "Kiểm tra lá cây",
                    Modifier.weight(1f), onDiagnosis
                )
            }
        }
    }

    if (showNotifications) {
        InfoDialog(
            title = "Thông báo",
            body = if (dueCount > 0)
                "Bạn có $dueCount việc chăm sóc cây đến hạn. Mở My Garden để xem và đánh dấu đã chăm."
            else
                "Chưa có thông báo nào. Nhắc chăm sóc cây sẽ xuất hiện tại đây.",
            onDismiss = { showNotifications = false }
        )
    }
}

@Composable
private fun RecentRow(item: IdentificationEntity) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                item.topCommonName ?: item.topScientificName,
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                item.topScientificName,
                style = ScientificNameStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                    .format(Date(item.createdAt)) +
                    " · ${(item.confidence * 100).toInt()}% · ${item.provider}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun QuickCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                icon, contentDescription = null,
                tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp)
            )
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
