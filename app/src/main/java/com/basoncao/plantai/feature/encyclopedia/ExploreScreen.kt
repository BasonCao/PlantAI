package com.basoncao.plantai.feature.encyclopedia

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.basoncao.plantai.data.GardenPlantEntity
import com.basoncao.plantai.data.PlantRepository
import com.basoncao.plantai.network.GbifOutcome
import com.basoncao.plantai.network.GbifRepository
import com.basoncao.plantai.network.GbifSpecies
import com.basoncao.plantai.network.SpeciesDetail
import com.basoncao.plantai.ui.components.BotanicalArt
import com.basoncao.plantai.ui.components.CareMetric
import com.basoncao.plantai.ui.components.CareMetricRow
import com.basoncao.plantai.ui.components.ChipRow
import com.basoncao.plantai.ui.components.CircleIconButton
import com.basoncao.plantai.ui.components.ComingSoonTag
import com.basoncao.plantai.ui.components.PrimaryPillButton
import com.basoncao.plantai.ui.components.EmptyStateCard
import com.basoncao.plantai.ui.components.PlantSearchBar
import com.basoncao.plantai.ui.components.ScreenTitle
import com.basoncao.plantai.ui.components.SectionHeader
import com.basoncao.plantai.ui.theme.ScientificNameStyle
import kotlinx.coroutines.launch

@Composable
fun ExploreScreen(
    repository: PlantRepository,
    modifier: Modifier = Modifier
) {
    val gbif = remember { GbifRepository() }
    val scope = rememberCoroutineScope()
    val favorites by repository.favorites.collectAsState(initial = emptyList())
    val favoriteNames = favorites.map { it.scientificName }.toSet()
    var query by rememberSaveable { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<GbifSpecies>>(emptyList()) }
    var searched by rememberSaveable { mutableStateOf(false) }
    var detail by remember { mutableStateOf<SpeciesDetail?>(null) }
    var detailLoading by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }

    fun search(term: String) {
        if (term.isBlank()) return
        loading = true
        error = null
        searched = true
        scope.launch {
            when (val outcome = gbif.search(term)) {
                is GbifOutcome.Success -> results = outcome.value
                is GbifOutcome.Failure -> {
                    results = emptyList()
                    error = outcome.message
                }
            }
            loading = false
        }
    }

    fun openDetail(species: GbifSpecies) {
        val key = species.id ?: return
        detailLoading = true
        error = null
        scope.launch {
            when (val outcome = gbif.detail(key)) {
                is GbifOutcome.Success -> detail = outcome.value
                is GbifOutcome.Failure -> error = outcome.message
            }
            detailLoading = false
        }
    }

    val currentDetail = detail
    if (currentDetail != null) {
        SpeciesDetailScreen(
            detail = currentDetail,
            isFavorite = currentDetail.species.displayName in favoriteNames,
            onBack = { detail = null },
            onToggleFavorite = { makeFavorite ->
                scope.launch {
                    repository.toggleFavorite(
                        currentDetail.species.displayName,
                        currentDetail.vernacularNames.firstOrNull()?.vernacularName,
                        currentDetail.species.family.ifBlank { null },
                        currentDetail.species.id,
                        makeFavorite
                    )
                }
            },
            onAddToGarden = {
                scope.launch {
                    repository.addGardenPlant(
                        GardenPlantEntity(
                            name = currentDetail.vernacularNames
                                .firstOrNull()?.vernacularName
                                ?: currentDetail.species.displayName,
                            scientificName = currentDetail.species.displayName,
                            addedAt = System.currentTimeMillis()
                        )
                    )
                    notice = "Đã lưu cây vào My Garden."
                }
            },
            notice = notice,
            modifier = modifier
        )
        return
    }

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            ScreenTitle(
                title = "Explore",
                subtitle = "Bách khoa thực vật từ GBIF: tra cứu theo tên khoa học, họ hoặc chi."
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PlantSearchBar(
                    query = query,
                    onQueryChange = { query = it },
                    placeholder = "Ví dụ: Monstera, Ficus, Orchidaceae…"
                )
                Button(
                    onClick = { search(query) },
                    enabled = query.isNotBlank() && !loading,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    if (loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Text("  Đang tra GBIF…")
                    } else {
                        Icon(Icons.Outlined.Search, contentDescription = null)
                        Text("  Tìm trên GBIF")
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = "Gợi ý tra cứu")
                ChipRow(
                    options = listOf("Monstera", "Ficus", "Orchidaceae", "Cactaceae", "Rosa"),
                    selectedIndex = -1,
                    onSelect = { index ->
                        val term = listOf(
                            "Monstera", "Ficus", "Orchidaceae", "Cactaceae", "Rosa"
                        )[index]
                        query = term
                        search(term)
                    },
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                )
            }
        }

        error?.let { message ->
            item {
                Text(
                    message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
        if (detailLoading) {
            item { CircularProgressIndicator() }
        }

        if (searched && !loading && results.isEmpty() && error == null) {
            item {
                EmptyStateCard(
                    icon = Icons.Outlined.Explore,
                    title = "Không tìm thấy loài phù hợp",
                    subtitle = "GBIF tra theo tên khoa học. Hãy thử tên chi hoặc họ, ví dụ Ficus hoặc Orchidaceae."
                )
            }
        }

        if (results.isNotEmpty()) {
            item { SectionHeader(title = "Kết quả GBIF (${results.size})") }
            items(results, key = { it.id ?: it.scientificName.hashCode().toLong() }) { species ->
                SpeciesRow(
                    species = species,
                    isFavorite = species.displayName in favoriteNames,
                    onClick = { openDetail(species) },
                    onToggleFavorite = { makeFavorite ->
                        scope.launch {
                            repository.toggleFavorite(
                                species.displayName, null,
                                species.family.ifBlank { null }, species.id, makeFavorite
                            )
                        }
                    }
                )
            }
        }

        item { SectionHeader(title = "Yêu thích") }
        if (favorites.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Outlined.Explore,
                    title = "Chưa có cây yêu thích",
                    subtitle = "Đánh dấu yêu thích từ kết quả tra cứu, chi tiết loài hoặc lịch sử nhận diện."
                )
            }
        } else {
            items(favorites, key = { it.scientificName }) { fav ->
                Card(
                    onClick = {
                        fav.gbifKey?.let { key ->
                            openDetail(GbifSpecies(key = key, canonicalName = fav.scientificName))
                        }
                    },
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
                            fav.commonName ?: fav.scientificName,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            fav.scientificName, style = ScientificNameStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        fav.family?.let {
                            Text(
                                it, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        item {
            Text(
                "Dữ liệu phân loại từ GBIF (api.gbif.org). Ảnh cây thật chỉ dùng từ nguồn có giấy phép rõ ràng; hình hiện tại là placeholder vector.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SpeciesRow(
    species: GbifSpecies,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: (Boolean) -> Unit
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.Top
        ) {
            BotanicalArt(
                Modifier.size(64.dp).clip(RoundedCornerShape(16.dp))
            )
            Column(
                Modifier.weight(1f).padding(start = 14.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(species.displayName, style = ScientificNameStyle)
                Text(
                    listOf(species.family, species.genus, species.rank)
                        .filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (species.taxonomicStatus.isNotBlank()) {
                    Text(
                        species.taxonomicStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            IconButton(onClick = { onToggleFavorite(!isFavorite) }) {
                Icon(
                    if (isFavorite) Icons.Filled.Favorite
                    else Icons.Outlined.FavoriteBorder,
                    contentDescription = "Yêu thích",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun SpeciesDetailScreen(
    detail: SpeciesDetail,
    isFavorite: Boolean,
    onBack: () -> Unit,
    onToggleFavorite: (Boolean) -> Unit,
    onAddToGarden: () -> Unit,
    notice: String?,
    modifier: Modifier = Modifier
) {
    val species = detail.species
    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircleIconButton(
                    icon = Icons.Outlined.ArrowBack,
                    contentDescription = "Quay lại",
                    onClick = onBack
                )
                Text("Details", style = MaterialTheme.typography.titleLarge)
                CircleIconButton(
                    icon = Icons.Outlined.MoreVert,
                    contentDescription = "Yêu thích",
                    onClick = { onToggleFavorite(!isFavorite) }
                )
            }
        }
        item {
            // Mint hero area; vector placeholder until licensed photos exist.
            Box(
                Modifier.fillMaxWidth().height(250.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                BotanicalArt(Modifier.fillMaxSize())
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        detail.vernacularNames.firstOrNull()?.vernacularName
                            ?: species.displayName,
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        species.scientificName.ifBlank { species.displayName },
                        style = ScientificNameStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (species.family.isNotBlank()) {
                        Text(
                            "Họ ${species.family}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Outlined.SmartToy,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Text("AI Chat", style = MaterialTheme.typography.labelLarge)
                    }
                    ComingSoonTag()
                }
            }
        }
        item {
            // Care stat pills in the reference style. GBIF carries no care
            // data, so values stay "—" instead of invented numbers.
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                        .copy(alpha = 0.45f)
                )
            ) {
                Column(
                    Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CareMetricRow(
                        listOf(
                            CareMetric(Icons.Outlined.WbSunny, "—", "Ánh sáng"),
                            CareMetric(Icons.Outlined.Thermostat, "—", "Nhiệt độ"),
                            CareMetric(Icons.Outlined.WaterDrop, "—", "Độ ẩm")
                        )
                    )
                    Text(
                        "Ánh sáng · Nhiệt độ · Độ ẩm: chưa có dữ liệu chăm sóc " +
                            "thật cho loài này trong nguồn hiện tại.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        item { SectionHeader(title = "Photo Gallery") }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    repeat(3) {
                        BotanicalArt(
                            Modifier.weight(1f).height(92.dp)
                                .clip(RoundedCornerShape(18.dp))
                        )
                    }
                }
                Text(
                    "Chưa có ảnh loài có giấy phép rõ ràng; hình trên là " +
                        "minh họa vector, không phải ảnh thật.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        item { SectionHeader(title = "General Information") }
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            ) {
                Column(
                    Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TaxonomyRow("Giới", species.kingdom)
                    TaxonomyRow("Ngành", species.phylum)
                    TaxonomyRow("Lớp", species.`class`)
                    TaxonomyRow("Bộ", species.order)
                    TaxonomyRow("Họ", species.family)
                    TaxonomyRow("Chi", species.genus)
                    TaxonomyRow("Bậc phân loại", species.rank)
                    TaxonomyRow("Trạng thái", species.taxonomicStatus)
                    species.id?.let { TaxonomyRow("GBIF key", it.toString()) }
                }
            }
        }
        if (detail.vernacularNames.isNotEmpty()) {
            item { SectionHeader(title = "Tên thường gọi") }
            item {
                Text(
                    detail.vernacularNames
                        .map { name ->
                            if (name.language.isBlank()) name.vernacularName
                            else "${name.vernacularName} (${name.language})"
                        }
                        .distinct().take(20).joinToString(", "),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
        if (detail.synonyms.isNotEmpty()) {
            item { SectionHeader(title = "Tên đồng nghĩa (${detail.synonyms.size})") }
            items(detail.synonyms.take(30), key = { it.id ?: it.scientificName.hashCode().toLong() }) { synonym ->
                Text(
                    synonym.scientificName.ifBlank { synonym.displayName },
                    style = ScientificNameStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = { onToggleFavorite(!isFavorite) },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.fillMaxWidth().height(52.dp)
                ) {
                    Icon(
                        if (isFavorite) Icons.Filled.Favorite
                        else Icons.Outlined.FavoriteBorder,
                        contentDescription = null, modifier = Modifier.size(18.dp)
                    )
                    Text(if (isFavorite) "  Đã yêu thích" else "  Yêu thích")
                }
                PrimaryPillButton(
                    text = "+  Add to garden",
                    onClick = onAddToGarden
                )
            }
        }
        notice?.let { message ->
            item {
                Text(
                    message, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        item {
            Text(
                "Đặc điểm nhận dạng, phân bố và hướng dẫn chăm sóc chi tiết chưa có trong dữ liệu GBIF trả về; PlantAI không tự bịa nội dung này.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TaxonomyRow(label: String, value: String) {
    if (value.isBlank()) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            label, style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}
