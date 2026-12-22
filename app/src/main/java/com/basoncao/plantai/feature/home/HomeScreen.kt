package com.basoncao.plantai.feature.home

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Eco
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.Yard
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.basoncao.plantai.data.FavoriteEntity
import com.basoncao.plantai.data.IdentificationEntity
import com.basoncao.plantai.data.PlantRepository
import com.basoncao.plantai.feature.encyclopedia.VietnameseNames
import com.basoncao.plantai.feature.update.UpdateBanner
import com.basoncao.plantai.feature.update.UpdateState
import com.basoncao.plantai.ui.components.BotanicalArt
import com.basoncao.plantai.ui.components.CareMetric
import com.basoncao.plantai.ui.components.ChipRow
import com.basoncao.plantai.ui.components.CircleIconButton
import com.basoncao.plantai.ui.components.EmptyStateCard
import com.basoncao.plantai.ui.components.LazyKeys
import com.basoncao.plantai.ui.components.InfoDialog
import com.basoncao.plantai.ui.components.PastelActionTile
import com.basoncao.plantai.ui.components.PlantGridCard
import com.basoncao.plantai.ui.components.PlantSearchBar
import com.basoncao.plantai.ui.components.SectionHeader
import com.basoncao.plantai.ui.theme.PlantPastel
import com.basoncao.plantai.ui.theme.ScientificNameStyle
import kotlinx.coroutines.launch

private val DiscoverCategories = listOf("Tất cả", "Trang trí", "An toàn thú cưng", "Đang ra hoa")

/** One Discover card, always backed by real local data. */
private data class DiscoverItem(
    val key: String,
    val title: String,
    val subtitle: String?,
    val imagePath: String?,
    val isFavorite: Boolean,
    val scientificName: String,
    val commonName: String?,
    val family: String?,
    val gbifKey: Long?
)

@Composable
fun HomeScreen(
    repository: PlantRepository,
    onIdentify: () -> Unit,
    onGarden: () -> Unit,
    onExplore: () -> Unit,
    onDiagnosis: () -> Unit,
    onHistory: () -> Unit,
    updateState: UpdateState = UpdateState.Idle,
    onOpenUpdate: () -> Unit = {},
    onOpenSpecies: (String?, Long?) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    var query by rememberSaveable { mutableStateOf("") }
    var categoryIndex by rememberSaveable { mutableIntStateOf(0) }
    var showNotifications by rememberSaveable { mutableStateOf(false) }
    var showAiChatSoon by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val recent by repository.recentIdentifications.collectAsState(initial = emptyList())
    val favorites by repository.favorites.collectAsState(initial = emptyList())
    val garden by repository.gardenPlants.collectAsState(initial = emptyList())
    val pendingTasks by repository.pendingCareTasks.collectAsState(initial = emptyList())
    val dueCount = pendingTasks.count { it.dueAt <= System.currentTimeMillis() }
    val favoriteNames = favorites.map { it.scientificName }.toSet()

    // Discover = favorites first, then recent identifications not already
    // favorited. No sample plants: empty data shows an empty state.
    val discoverItems = buildList {
        favorites.forEach { fav -> add(fav.toDiscoverItem()) }
        recent.filter { it.topScientificName !in favoriteNames }
            .forEach { item -> add(item.toDiscoverItem()) }
    }

    LazyColumn(
        state = rememberLazyListState(),
        modifier = modifier.fillMaxSize(),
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
                            "Khu vườn của bạn",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                CircleIconButton(
                    icon = Icons.Outlined.NotificationsNone,
                    contentDescription = "Thông báo",
                    onClick = { showNotifications = true }
                )
            }
        }

        item {
            UpdateBanner(state = updateState, onOpenSettings = onOpenUpdate)
        }

        item {
            PlantSearchBar(
                query = query,
                onQueryChange = { query = it },
                placeholder = "Tìm kiếm cây…",
                onScanClick = onIdentify
            )
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PastelActionTile(
                    icon = Icons.Outlined.PhotoCamera,
                    label = "Nhận diện",
                    container = PlantPastel.YellowContainer,
                    tint = PlantPastel.YellowTint,
                    modifier = Modifier.weight(1f),
                    onClick = onIdentify
                )
                PastelActionTile(
                    icon = Icons.Outlined.Yard,
                    label = "Chăm sóc",
                    container = PlantPastel.GreenContainer,
                    tint = PlantPastel.GreenTint,
                    modifier = Modifier.weight(1f),
                    onClick = onGarden
                )
                PastelActionTile(
                    icon = Icons.Outlined.HealthAndSafety,
                    label = "Chẩn đoán",
                    container = PlantPastel.PinkContainer,
                    tint = PlantPastel.PinkTint,
                    modifier = Modifier.weight(1f),
                    onClick = onDiagnosis
                )
                PastelActionTile(
                    icon = Icons.Outlined.SmartToy,
                    label = "Trò chuyện AI",
                    container = PlantPastel.BlueContainer,
                    tint = PlantPastel.BlueTint,
                    modifier = Modifier.weight(1f),
                    badge = "Sắp có",
                    onClick = { showAiChatSoon = true }
                )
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
                            "Có $dueCount việc chăm sóc đến hạn trong Vườn của tôi",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            }
        }

        item {
            SectionHeader(
                title = "Khám phá cây",
                actionLabel = "Xem tất cả",
                onAction = onExplore
            )
        }
        item {
            ChipRow(
                options = DiscoverCategories,
                selectedIndex = categoryIndex,
                onSelect = { categoryIndex = it },
                modifier = Modifier.horizontalScroll(rememberScrollState())
            )
        }
        when {
            categoryIndex != 0 -> item {
                EmptyStateCard(
                    icon = Icons.Outlined.FavoriteBorder,
                    title = "Chưa có dữ liệu phân loại \"${DiscoverCategories[categoryIndex.coerceIn(DiscoverCategories.indices)]}\"",
                    subtitle = "PlantAI chưa có nguồn dữ liệu chăm sóc/phân loại " +
                        "đáng tin cậy cho nhóm này nên không tự gán nhãn cho cây."
                )
            }
            discoverItems.isEmpty() -> item {
                EmptyStateCard(
                    icon = Icons.Outlined.History,
                    title = "Chưa có cây nào để khám phá",
                    subtitle = "Nhận diện cây đầu tiên hoặc đánh dấu yêu thích, " +
                        "cây sẽ xuất hiện tại đây kèm ảnh của bạn."
                )
            }
            else -> {
                val discoverRows = discoverItems.chunked(2)
                val discoverKeys = LazyKeys.unique(
                    "home-discover",
                    discoverRows.map { row -> row.joinToString("|") { it.key } }
                )
                itemsIndexed(
                    discoverRows,
                    key = { index, _ -> discoverKeys[index] }
                ) { _, rowItems ->
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        rowItems.forEach { item ->
                            PlantGridCard(
                                title = item.title,
                                subtitle = item.subtitle,
                                imagePath = item.imagePath,
                                isFavorite = item.isFavorite,
                                metrics = unknownCareMetrics(),
                                modifier = Modifier.weight(1f),
                                onToggleFavorite = {
                                    scope.launch {
                                        repository.toggleFavorite(
                                            item.scientificName,
                                            item.commonName,
                                            item.family,
                                            item.gbifKey,
                                            !item.isFavorite
                                        )
                                    }
                                },
                                onClick = { onOpenSpecies(item.scientificName, item.gbifKey) }
                            )
                        }
                        if (rowItems.size == 1) {
                            androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                        }
                    }
                }
                item {
                    Text(
                        "Chỉ số nước / ánh sáng / nhiệt độ hiển thị \"—\" khi chưa có " +
                            "dữ liệu chăm sóc thật cho loài; PlantAI không tự bịa số liệu.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            SectionHeader(
                title = "Cây dễ chăm sóc",
                actionLabel = "Xem tất cả",
                onAction = onGarden
            )
        }
        if (garden.isEmpty()) {
            item {
                EasyCareRow(
                    title = "Chưa có cây trong vườn",
                    subtitle = "Lưu cây từ kết quả nhận diện để bắt đầu chăm sóc",
                    imagePath = null,
                    onAdd = onIdentify
                )
            }
        } else {
            val easyCarePlants = garden.take(5)
            val easyCareKeys = LazyKeys.unique("home-garden", easyCarePlants.map { it.id })
            itemsIndexed(easyCarePlants, key = { index, _ -> easyCareKeys[index] }) { _, plant ->
                EasyCareRow(
                    title = plant.scientificName?.let {
                        VietnameseNames.fromDictionary(listOf(it))?.name
                    } ?: plant.name,
                    subtitle = "Tưới mỗi ${plant.waterIntervalDays} ngày · " +
                        "bón phân mỗi ${plant.fertilizeIntervalDays} ngày",
                    imagePath = plant.photoPath,
                    onAdd = onGarden,
                    onClick = {
                        onOpenSpecies(plant.scientificName ?: plant.name, null)
                    }
                )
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
                    subtitle = "Cây đầu tiên bạn nhận diện sẽ xuất hiện tại đây, " +
                        "kèm tên thường gọi và tên khoa học."
                )
            }
        } else {
            val recentKeys = LazyKeys.unique("home-recent", recent.map { it.id })
            itemsIndexed(recent, key = { index, _ -> recentKeys[index] }) { _, item ->
                Card(
                    onClick = { onOpenSpecies(item.topScientificName, null) },
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(16.dp),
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
                            item.topScientificName,
                            style = ScientificNameStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "Độ tin cậy ${(item.confidence * 100).toInt()}% · ${item.provider}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (showNotifications) {
        InfoDialog(
            title = "Thông báo",
            body = if (dueCount > 0)
                "Bạn có $dueCount việc chăm sóc cây đến hạn. Mở Vườn của tôi để xem và đánh dấu đã chăm."
            else
                "Chưa có thông báo nào. Nhắc chăm sóc cây sẽ xuất hiện tại đây.",
            onDismiss = { showNotifications = false }
        )
    }
    if (showAiChatSoon) {
        InfoDialog(
            title = "Trò chuyện AI — Sắp có",
            body = "Trò chuyện với AI về cây chưa được triển khai. Hiện bạn có thể " +
                "nhận diện cây, tra bách khoa GBIF và quản lý vườn chăm sóc.",
            onDismiss = { showAiChatSoon = false }
        )
    }
}

@Composable
private fun EasyCareRow(
    title: String,
    subtitle: String,
    imagePath: String?,
    onAdd: () -> Unit,
    onClick: (() -> Unit)? = null
) {
    Card(
        onClick = { onClick?.invoke() },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(
            1.dp, MaterialTheme.colorScheme.outline
        )
    ) {
        Row(
            Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (!imagePath.isNullOrBlank()) {
                coil.compose.AsyncImage(
                    model = java.io.File(imagePath),
                    contentDescription = title,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.size(52.dp).clip(RoundedCornerShape(14.dp))
                )
            } else {
                BotanicalArt(Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedIconButton(onClick = onAdd, shape = CircleShape) {
                Icon(
                    Icons.Outlined.Add,
                    contentDescription = "Thêm / mở vườn",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

/** Care metrics are unknown until a real care-data source exists. */
private fun unknownCareMetrics(): List<CareMetric> = listOf(
    CareMetric(Icons.Outlined.WaterDrop, "—", "Nước"),
    CareMetric(Icons.Outlined.WbSunny, "—", "Ánh sáng"),
    CareMetric(Icons.Outlined.Thermostat, "—", "Nhiệt độ")
)

private fun FavoriteEntity.toDiscoverItem(): DiscoverItem = DiscoverItem(
    key = "fav:$scientificName",
    title = VietnameseNames.fromDictionary(listOf(scientificName))?.name
        ?: commonName ?: scientificName,
    subtitle = scientificName,
    imagePath = null,
    isFavorite = true,
    scientificName = scientificName,
    commonName = commonName,
    family = family,
    gbifKey = gbifKey
)

private fun IdentificationEntity.toDiscoverItem(): DiscoverItem = DiscoverItem(
    key = "id:$id",
    title = VietnameseNames.fromDictionary(listOf(topScientificName))?.name
        ?: topCommonName ?: topScientificName,
    subtitle = topScientificName,
    imagePath = imagePath,
    isFavorite = false,
    scientificName = topScientificName,
    commonName = topCommonName,
    family = family,
    gbifKey = null
)
