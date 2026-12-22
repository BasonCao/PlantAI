package com.basoncao.plantai.feature.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.basoncao.plantai.data.PlantRepository
import com.basoncao.plantai.feature.encyclopedia.VietnameseNames
import com.basoncao.plantai.ui.components.EmptyStateCard
import com.basoncao.plantai.ui.components.LazyKeys
import com.basoncao.plantai.ui.components.ScreenTitle
import com.basoncao.plantai.ui.theme.ScientificNameStyle
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@Composable
fun HistoryScreen(
    repository: PlantRepository,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val items by repository.identifications.collectAsState(initial = emptyList())
    val favorites by repository.favorites.collectAsState(initial = emptyList())
    val favoriteNames = favorites.map { it.scientificName }.toSet()
    val scope = rememberCoroutineScope()

    LazyColumn(
        state = rememberLazyListState(),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Outlined.ArrowBack, contentDescription = "Quay lại")
                }
                ScreenTitle(
                    title = "Lịch sử nhận diện",
                    subtitle = "Kết quả đã lưu trên thiết bị này."
                )
            }
        }
        if (items.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Outlined.History,
                    title = "Chưa có lịch sử",
                    subtitle = "Sau lần nhận diện đầu tiên, kết quả sẽ được lưu tại đây."
                )
            }
        } else {
            val historyKeys = LazyKeys.unique("history-item", items.map { it.id })
            itemsIndexed(items, key = { index, _ -> historyKeys[index] }) { _, item ->
                val isFavorite = item.topScientificName in favoriteNames
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                VietnameseNames.fromDictionary(
                                    listOf(item.topScientificName)
                                )?.name ?: item.topCommonName
                                    ?: item.topScientificName,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                item.topScientificName, style = ScientificNameStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                listOfNotNull(item.family, item.genus).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                DateFormat.getDateTimeInstance(
                                    DateFormat.MEDIUM, DateFormat.SHORT
                                ).format(Date(item.createdAt)) +
                                    " · ${(item.confidence * 100).toInt()}% · ${item.provider}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = {
                            scope.launch {
                                repository.toggleFavorite(
                                    item.topScientificName,
                                    VietnameseNames.fromDictionary(
                                        listOf(item.topScientificName)
                                    )?.name ?: item.topCommonName,
                                    item.family, null, !isFavorite
                                )
                            }
                        }) {
                            Icon(
                                if (isFavorite) Icons.Filled.Favorite
                                else Icons.Outlined.FavoriteBorder,
                                contentDescription = "Yêu thích",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(onClick = {
                            scope.launch { repository.deleteIdentification(item) }
                        }) {
                            Icon(
                                Icons.Outlined.DeleteOutline, contentDescription = "Xóa",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
