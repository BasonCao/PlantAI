package com.basoncao.plantai.feature.encyclopedia

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import androidx.compose.ui.unit.dp
import com.basoncao.plantai.data.GardenPlantEntity
import com.basoncao.plantai.data.PlantRepository
import com.basoncao.plantai.data.SettingsStore
import com.basoncao.plantai.network.GeminiOutcome
import com.basoncao.plantai.network.GeminiTranslation
import com.basoncao.plantai.network.GeminiTranslator
import com.basoncao.plantai.network.GbifOutcome
import com.basoncao.plantai.network.GbifRepository
import com.basoncao.plantai.network.GbifSpecies
import com.basoncao.plantai.network.InatOutcome
import com.basoncao.plantai.network.InatRepository
import com.basoncao.plantai.network.PerenualCare
import com.basoncao.plantai.network.PerenualGuideOutcome
import com.basoncao.plantai.network.PerenualOutcome
import com.basoncao.plantai.network.PerenualRepository
import com.basoncao.plantai.network.PowoOutcome
import com.basoncao.plantai.network.PowoRepository
import com.basoncao.plantai.network.SpeciesDetail
import com.basoncao.plantai.network.WikipediaOutcome
import com.basoncao.plantai.network.WikipediaRepository
import com.basoncao.plantai.ui.components.ApiKeyLinks
import com.basoncao.plantai.ui.components.BotanicalArt
import com.basoncao.plantai.ui.components.openExternalUrl
import com.basoncao.plantai.ui.components.PhotoViewerDialog
import com.basoncao.plantai.ui.components.ViewerPhoto
import com.basoncao.plantai.ui.components.plantImageRequest
import com.basoncao.plantai.ui.components.CareMetric
import com.basoncao.plantai.ui.components.CareMetricRow
import com.basoncao.plantai.ui.components.ChipRow
import com.basoncao.plantai.ui.components.CircleIconButton
import com.basoncao.plantai.ui.components.ComingSoonTag
import com.basoncao.plantai.ui.components.PrimaryPillButton
import com.basoncao.plantai.ui.components.EmptyStateCard
import com.basoncao.plantai.ui.components.LazyKeys
import com.basoncao.plantai.ui.components.PlantSearchBar
import com.basoncao.plantai.ui.components.ScreenTitle
import com.basoncao.plantai.ui.components.SectionHeader
import com.basoncao.plantai.ui.theme.ScientificNameStyle
import kotlinx.coroutines.launch

/** Pure routing guards for opening a species detail from any tab. */
object SpeciesDetailRouting {
    /** A detail can open when we have a valid GBIF key or a name to search. */
    fun canOpen(scientificName: String?, gbifKey: Long?): Boolean =
        (gbifKey != null && gbifKey > 0) || !scientificName.isNullOrBlank()

    /** Prefer an exact scientific-name match; never guess another species. */
    fun pickExactMatch(
        results: List<GbifSpecies>,
        scientificName: String
    ): GbifSpecies? {
        val target = scientificName.trim()
        if (target.isBlank()) return null
        return results.firstOrNull {
            it.displayName.equals(target, ignoreCase = true) ||
                it.scientificName.equals(target, ignoreCase = true)
        }
    }
}

/**
 * Species detail opened from identification candidates, Home Discover and
 * My Garden cards. Loads by GBIF key when known, otherwise searches GBIF
 * by scientific name and only opens an exact match. Missing data shows a
 * gentle message with a way back instead of crashing.
 */
@Composable
fun SpeciesDetailHost(
    scientificName: String,
    gbifKey: Long?,
    repository: PlantRepository,
    settingsStore: SettingsStore,
    onOpenSettings: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val gbif = remember { GbifRepository() }
    val scope = rememberCoroutineScope()
    val favorites by repository.favorites.collectAsState(initial = emptyList())
    val favoriteNames = favorites.map { it.scientificName }.toSet()
    var detail by remember(scientificName, gbifKey) {
        mutableStateOf<SpeciesDetail?>(null)
    }
    var loading by remember(scientificName, gbifKey) { mutableStateOf(true) }
    var error by remember(scientificName, gbifKey) { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var reloadTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(scientificName, gbifKey, reloadTick) {
        loading = true
        error = null
        val key = gbifKey?.takeIf { it > 0 }
        val resolvedKey: Long? = when {
            key != null -> key
            scientificName.isBlank() -> null
            else -> when (val outcome = gbif.search(scientificName)) {
                is GbifOutcome.Success ->
                    SpeciesDetailRouting.pickExactMatch(
                        outcome.value, scientificName
                    )?.id
                is GbifOutcome.Failure -> {
                    error = outcome.message
                    com.basoncao.plantai.data.ErrorLog.logEvent(
                        "GBIF", outcome.message
                    )
                    null
                }
            }
        }
        if (resolvedKey == null) {
            if (error == null) {
                error = "Chưa tìm thấy loài này trên GBIF để mở chi tiết."
            }
            loading = false
            return@LaunchedEffect
        }
        when (val outcome = gbif.detail(resolvedKey)) {
            is GbifOutcome.Success -> detail = outcome.value
            is GbifOutcome.Failure -> {
                error = outcome.message
                com.basoncao.plantai.data.ErrorLog.logEvent(
                    "GBIF", outcome.message
                )
            }
        }
        loading = false
    }

    val currentDetail = detail
    if (currentDetail != null) {
        SpeciesDetailScreen(
            detail = currentDetail,
            settingsStore = settingsStore,
            onOpenSettings = onOpenSettings,
            isFavorite = currentDetail.species.displayName in favoriteNames,
            onBack = onBack,
            onToggleFavorite = { makeFavorite, vietnameseName ->
                scope.launch {
                    repository.toggleFavorite(
                        currentDetail.species.displayName,
                        vietnameseName,
                        currentDetail.species.family.ifBlank { null },
                        currentDetail.species.id,
                        makeFavorite
                    )
                }
            },
            onAddToGarden = { vietnameseName ->
                scope.launch {
                    repository.addGardenPlant(
                        GardenPlantEntity(
                            name = vietnameseName
                                ?: currentDetail.species.displayName,
                            scientificName = currentDetail.species.displayName,
                            addedAt = System.currentTimeMillis()
                        )
                    )
                    notice = "Đã lưu cây vào Vườn của tôi."
                }
            },
            notice = notice,
            modifier = modifier
        )
        return
    }

    Column(
        modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircleIconButton(
                icon = Icons.Outlined.ArrowBack,
                contentDescription = "Quay lại",
                onClick = onBack
            )
            Text(
                scientificName.ifBlank { "Chi tiết loài" },
                style = ScientificNameStyle,
                modifier = Modifier.padding(start = 12.dp)
            )
        }
        when {
            loading -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(Modifier.size(20.dp))
                Text(
                    "Đang tải chi tiết loài từ GBIF…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            else -> {
                Text(
                    error ?: "Chưa tải được chi tiết loài.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { reloadTick++ },
                        shape = RoundedCornerShape(999.dp)
                    ) { Text("Thử lại") }
                    OutlinedButton(
                        onClick = onBack,
                        shape = RoundedCornerShape(999.dp)
                    ) { Text("Quay lại") }
                }
            }
        }
    }
}

@Composable
fun ExploreScreen(
    repository: PlantRepository,
    settingsStore: SettingsStore,
    onOpenSettings: () -> Unit = {},
    onChildBackStateChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val gbif = remember { GbifRepository() }
    val scope = rememberCoroutineScope()
    val favorites by repository.favorites.collectAsState(initial = emptyList())
    val favoriteNames = favorites.map { it.scientificName }.toSet()
    var query by rememberSaveable { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<GbifSpecies>>(emptyList()) }
    var searched by rememberSaveable { mutableStateOf(false) }
    var detail by remember { mutableStateOf<SpeciesDetail?>(null) }
    // Saved so fold/unfold or process death reopens the same species detail.
    var detailKey by rememberSaveable { mutableStateOf<Long?>(null) }
    var detailLoading by remember { mutableStateOf(false) }
    var notice by rememberSaveable { mutableStateOf<String?>(null) }
    // "Lưỡi hổ → Dracaena trifasciata" labels when the dictionary
    // understood a Vietnamese common name in the last search.
    var matchedLabels by rememberSaveable { mutableStateOf("") }

    // Back from species detail returns to the Explore list, not the app exit.
    BackHandler(enabled = detail != null) {
        detail = null
        detailKey = null
    }
    LaunchedEffect(detail != null) { onChildBackStateChange(detail != null) }
    DisposableEffect(Unit) { onDispose { onChildBackStateChange(false) } }

    fun search(term: String) {
        if (term.isBlank()) return
        loading = true
        error = null
        searched = true
        scope.launch {
            // Vietnamese common names ("lưỡi hổ") are not indexed by
            // GBIF, so resolve them through the bundled dictionary to
            // scientific names first, then also search the raw query
            // (scientific / English names keep working). Dictionary
            // results come first; duplicates are dropped by GBIF key.
            val matches = CommonNames.match(term)
            matchedLabels = matches.joinToString("\n") { match ->
                "${match.entry.commonName} → " +
                    match.entry.scientificNames.joinToString(", ")
            }
            val dictionaryNames = matches
                .flatMap { it.entry.scientificNames }
                .distinct()
                .take(6)
            val merged = mutableListOf<GbifSpecies>()
            val seen = mutableSetOf<String>()
            var firstFailure: String? = null
            var anySuccess = false
            suspend fun collect(query: String) {
                when (val outcome = gbif.search(query)) {
                    is GbifOutcome.Success -> {
                        anySuccess = true
                        for (species in outcome.value) {
                            val key = species.id?.toString()
                                ?: species.displayName.lowercase()
                            if (seen.add(key)) merged.add(species)
                        }
                    }
                    is GbifOutcome.Failure -> {
                        if (firstFailure == null) firstFailure = outcome.message
                    }
                }
            }
            for (name in dictionaryNames) collect(name)
            if (dictionaryNames.none {
                    it.equals(term.trim(), ignoreCase = true)
                }
            ) {
                collect(term)
            }
            results = merged
            error = if (anySuccess) null else firstFailure
            loading = false
        }
    }

    fun loadDetail(key: Long) {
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

    fun openDetail(species: GbifSpecies) {
        val key = species.id
        if (key != null && key > 0) {
            detailKey = key
            loadDetail(key)
        } else if (species.displayName.isNotBlank()) {
            // No stored GBIF key: resolve by exact scientific name.
            detailLoading = true
            error = null
            scope.launch {
                when (val outcome = gbif.search(species.displayName)) {
                    is GbifOutcome.Success -> {
                        val match = SpeciesDetailRouting.pickExactMatch(
                            outcome.value, species.displayName
                        )
                        val matchKey = match?.id
                        if (matchKey != null && matchKey > 0) {
                            detailKey = matchKey
                            loadDetail(matchKey)
                        } else {
                            error = "Chưa tìm thấy loài này trên GBIF " +
                                "để mở chi tiết."
                            detailLoading = false
                        }
                    }
                    is GbifOutcome.Failure -> {
                        error = outcome.message
                        detailLoading = false
                    }
                }
            }
        }
    }

    // Restore after fold/unfold recreation or process death: reopen the
    // saved detail and re-run the saved search so nothing typed is lost.
    LaunchedEffect(Unit) {
        val key = detailKey
        if (key != null && detail == null && !detailLoading) loadDetail(key)
        if (searched && query.isNotBlank() && results.isEmpty() && error == null) {
            search(query)
        }
    }

    val currentDetail = detail
    if (currentDetail != null) {
        SpeciesDetailScreen(
            detail = currentDetail,
            settingsStore = settingsStore,
            onOpenSettings = onOpenSettings,
            isFavorite = currentDetail.species.displayName in favoriteNames,
            onBack = { detail = null; detailKey = null },
            onToggleFavorite = { makeFavorite, vietnameseName ->
                scope.launch {
                    repository.toggleFavorite(
                        currentDetail.species.displayName,
                        vietnameseName,
                        currentDetail.species.family.ifBlank { null },
                        currentDetail.species.id,
                        makeFavorite
                    )
                }
            },
            onAddToGarden = { vietnameseName ->
                scope.launch {
                    repository.addGardenPlant(
                        GardenPlantEntity(
                            name = vietnameseName
                                ?: currentDetail.species.displayName,
                            scientificName = currentDetail.species.displayName,
                            addedAt = System.currentTimeMillis()
                        )
                    )
                    notice = "Đã lưu cây vào Vườn của tôi."
                }
            },
            notice = notice,
            modifier = modifier
        )
        return
    }


    LazyColumn(
        state = rememberLazyListState(),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            ScreenTitle(
                title = "Khám phá",
                subtitle = "Bách khoa thực vật từ GBIF: tra cứu theo tên thông thường, tên khoa học, họ hoặc chi."
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PlantSearchBar(
                    query = query,
                    onQueryChange = { query = it },
                    placeholder = "Ví dụ: lưỡi hổ, kim tiền, Monstera…"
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
                    options = listOf(
                        "Lưỡi hổ", "Kim tiền", "Trầu bà", "Lan hồ điệp",
                        "Monstera", "Ficus", "Orchidaceae"
                    ),
                    selectedIndex = -1,
                    onSelect = { index ->
                        val term = listOf(
                            "Lưỡi hổ", "Kim tiền", "Trầu bà", "Lan hồ điệp",
                            "Monstera", "Ficus", "Orchidaceae"
                        )[index]
                        query = term
                        search(term)
                    },
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                )
            }
        }

        if (matchedLabels.isNotBlank() && (loading || results.isNotEmpty())) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Đã hiểu tên thông thường:",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    matchedLabels.split("\n").take(3).forEach { label ->
                        Text(
                            label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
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
                    subtitle = "Hãy thử tên thông thường khác (ví dụ lưỡi hổ, kim tiền), " +
                            "tên khoa học, tên chi hoặc họ (ví dụ Ficus, Orchidaceae)."
                )
            }
        }

        if (results.isNotEmpty()) {
            item { SectionHeader(title = "Kết quả GBIF (${results.size})") }
            val resultKeys = LazyKeys.unique(
                "explore-result",
                results.map { it.id?.toString() ?: it.scientificName }
            )
            itemsIndexed(results, key = { index, _ -> resultKeys[index] }) { _, species ->
                SpeciesRow(
                    species = species,
                    isFavorite = species.displayName in favoriteNames,
                    onClick = { openDetail(species) },
                    onToggleFavorite = { makeFavorite ->
                        scope.launch {
                            repository.toggleFavorite(
                                species.displayName,
                                VietnameseNames.fromDictionary(
                                    listOf(species.displayName)
                                )?.name,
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
            val favoriteKeys = LazyKeys.unique(
                "explore-favorite", favorites.map { it.scientificName }
            )
            itemsIndexed(favorites, key = { index, _ -> favoriteKeys[index] }) { _, fav ->
                Card(
                    onClick = {
                        openDetail(
                            GbifSpecies(
                                key = fav.gbifKey,
                                canonicalName = fav.scientificName
                            )
                        )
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
                            VietnameseNames.fromDictionary(
                                listOf(fav.scientificName)
                            )?.name ?: fav.commonName ?: fav.scientificName,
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
                "Phân loại từ GBIF; mô tả/ảnh bổ sung từ Wikipedia, Wikimedia Commons, Kew POWO và iNaturalist với ghi công từng nguồn. Ảnh không rõ giấy phép sẽ không hiển thị.",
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
                val vietnameseName = VietnameseNames
                    .fromDictionary(listOf(species.displayName))?.name
                if (vietnameseName != null) {
                    Text(
                        vietnameseName,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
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
    settingsStore: SettingsStore,
    onOpenSettings: () -> Unit,
    isFavorite: Boolean,
    onBack: () -> Unit,
    onToggleFavorite: (Boolean, String?) -> Unit,
    onAddToGarden: (String?) -> Unit,
    notice: String?,
    modifier: Modifier = Modifier
) {
    val species = detail.species
    val context = LocalContext.current
    fun openUrl(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }
    // Enrichment sources load independently; one failing never hides
    // the others or the GBIF taxonomy. Repositories cache per species,
    // so fold/unfold and back-and-forth do not refetch.
    val lookupNames = remember(species.displayName) {
        (listOf(species.displayName) +
            detail.synonyms.map { it.displayName }).distinct()
    }
    var wiki by remember(species.displayName) {
        mutableStateOf<WikipediaOutcome?>(null)
    }
    var powo by remember(species.displayName) {
        mutableStateOf<PowoOutcome?>(null)
    }
    var inat by remember(species.displayName) {
        mutableStateOf<InatOutcome?>(null)
    }
    // Perenual care data needs the user's own key; null outcome with
    // perenualNoKey=false means still loading.
    var perenual by remember(species.displayName) {
        mutableStateOf<PerenualOutcome?>(null)
    }
    var perenualNoKey by remember(species.displayName) {
        mutableStateOf(false)
    }
    LaunchedEffect(species.displayName) {
        wiki = WikipediaRepository.lookup(lookupNames)
        (wiki as? WikipediaOutcome.Failure)?.let {
            com.basoncao.plantai.data.ErrorLog.logEvent("Wikipedia", it.message)
        }
    }
    LaunchedEffect(species.displayName) {
        powo = PowoRepository.lookup(lookupNames)
        (powo as? PowoOutcome.Failure)?.let {
            com.basoncao.plantai.data.ErrorLog.logEvent("POWO", it.message)
        }
    }
    LaunchedEffect(species.displayName) {
        inat = InatRepository.lookup(lookupNames)
        (inat as? InatOutcome.Failure)?.let {
            com.basoncao.plantai.data.ErrorLog.logEvent("iNaturalist", it.message)
        }
    }
    LaunchedEffect(species.displayName) {
        val key = settingsStore.perenualKey()
        if (key.isNullOrBlank()) {
            perenualNoKey = true
        } else {
            perenual = PerenualRepository.lookup(lookupNames, key)
            // Record the saved key's health for Settings. Found and
            // NotFound both mean the key itself worked.
            settingsStore.recordPerenualKeyStatus(
                (perenual as? PerenualOutcome.Failure)?.kind
                    ?: com.basoncao.plantai.data.KeyStatusKind.OK
            )
            (perenual as? PerenualOutcome.Failure)?.let {
                com.basoncao.plantai.data.ErrorLog.logEvent("Perenual", it.message)
            }
        }
    }
    val wikiInfo = (wiki as? WikipediaOutcome.Found)?.info
    // Vietnamese common name: dictionary -> GBIF (vi) -> Wikipedia vi
    // title. Cached per scientific name once Wikipedia has settled.
    val vietnameseName = VietnameseNames.cached(species.displayName)
        ?: VietnameseNames.resolve(
            scientificNames = lookupNames,
            gbifVernacularNames = detail.vernacularNames,
            wikipediaLanguage = wikiInfo?.language,
            wikipediaTitle = wikiInfo?.title
        )
    LaunchedEffect(species.displayName, wiki, vietnameseName) {
        if (wiki != null && vietnameseName != null) {
            VietnameseNames.cache(species.displayName, vietnameseName)
        }
    }
    val heroPhoto = wikiInfo?.photo
    var menuExpanded by remember(species.displayName) { mutableStateOf(false) }
    var viewerIndex by remember(species.displayName) {
        mutableStateOf<Int?>(null)
    }
    var heroLoadFailed by remember(species.displayName) {
        mutableStateOf(false)
    }
    // All viewable photos: Commons hero first, then iNaturalist gallery.
    val viewerPhotos = buildList {
        heroPhoto?.let {
            add(
                ViewerPhoto(
                    imageUrl = it.imageUrl,
                    attribution = it.attribution,
                    sourceLabel = "Wikimedia Commons",
                    sourceUrl = it.filePageUrl
                )
            )
        }
        (inat as? InatOutcome.Found)?.photos.orEmpty().forEach { photo ->
            add(
                ViewerPhoto(
                    imageUrl = photo.imageUrl,
                    attribution = "${photo.attribution} · ${photo.license} · iNaturalist",
                    sourceLabel = "iNaturalist",
                    sourceUrl = photo.observationUrl
                )
            )
        }
    }
    val heroViewerIndex = if (heroPhoto != null) 0 else null
    fun galleryViewerIndex(photoIndex: Int): Int =
        photoIndex + if (heroPhoto != null) 1 else 0
    // Gemini translation of the English Wikipedia extract. The result
    // itself is cached in GeminiTranslator, so fold/unfold and coming
    // back to this species do not spend quota again.
    val detailScope = rememberCoroutineScope()
    var translatedText by remember(species.displayName) {
        mutableStateOf<String?>(null)
    }
    var showTranslated by remember(species.displayName) {
        mutableStateOf(false)
    }
    var translating by remember(species.displayName) {
        mutableStateOf(false)
    }
    var translateStatus by remember(species.displayName) {
        mutableStateOf<String?>(null)
    }
    var translateError by remember(species.displayName) {
        mutableStateOf<String?>(null)
    }
    fun startTranslation(extract: String) {
        if (translating) return
        GeminiTranslator.cached(species.displayName, extract)?.let {
            translatedText = it
            showTranslated = true
            translateError = null
            return
        }
        translating = true
        translateError = null
        translateStatus = "Đang dịch bằng Gemini…"
        detailScope.launch {
            val keys = settingsStore.geminiKeys()
            if (keys.isEmpty()) {
                translating = false
                translateStatus = null
                translateError =
                    "Chưa có API key Gemini. Thêm key trong Cài đặt " +
                        "để dịch sang tiếng Việt."
                return@launch
            }
            val outcome = GeminiTranslator.translate(
                apiKeys = keys,
                startKeyIndex = settingsStore.geminiLastGoodKeyIndex(),
                speciesName = species.displayName,
                sourceText = extract,
                onProgress = { attempt, total ->
                    translateStatus = if (total > 1) {
                        "Đang dịch bằng Gemini (thử key $attempt/$total)…"
                    } else {
                        "Đang dịch bằng Gemini…"
                    }
                },
                onKeyResult = { keyIndex, kind ->
                    detailScope.launch {
                        settingsStore.recordGeminiKeyStatus(keyIndex, kind)
                    }
                }
            )
            translating = false
            translateStatus = null
            when (outcome) {
                is GeminiOutcome.Success -> {
                    translatedText = outcome.text
                    showTranslated = true
                    settingsStore.setGeminiLastGoodKeyIndex(
                        outcome.usedKeyIndex
                    )
                }
                is GeminiOutcome.Failure -> {
                    translateError = outcome.message
                    com.basoncao.plantai.data.ErrorLog.logEvent(
                        "Dịch Gemini", outcome.message
                    )
                }
            }
        }
    }
    // Perenual long-form care guide, loaded only on tap to save the
    // free daily quota; translated with the same Gemini mechanism.
    var guideOutcome by remember(species.displayName) {
        mutableStateOf<PerenualGuideOutcome?>(null)
    }
    var guideLoading by remember(species.displayName) {
        mutableStateOf(false)
    }
    var guideTranslated by remember(species.displayName) {
        mutableStateOf<String?>(null)
    }
    var guideShowTranslated by remember(species.displayName) {
        mutableStateOf(false)
    }
    var guideTranslating by remember(species.displayName) {
        mutableStateOf(false)
    }
    var guideTranslateError by remember(species.displayName) {
        mutableStateOf<String?>(null)
    }
    fun loadGuide(speciesId: Int) {
        if (guideLoading || guideOutcome != null) return
        guideLoading = true
        detailScope.launch {
            val key = settingsStore.perenualKey()
            guideOutcome = if (key.isNullOrBlank()) {
                PerenualGuideOutcome.Failure(
                    "Chưa có API key Perenual. Thêm key trong Cài đặt."
                )
            } else {
                PerenualRepository.guide(speciesId, key).also { outcome ->
                    settingsStore.recordPerenualKeyStatus(
                        (outcome as? PerenualGuideOutcome.Failure)?.kind
                            ?: com.basoncao.plantai.data.KeyStatusKind.OK
                    )
                }
            }
            guideLoading = false
        }
    }
    fun translateGuide(text: String) {
        if (guideTranslating) return
        GeminiTranslator.cached(species.displayName, text)?.let {
            guideTranslated = it
            guideShowTranslated = true
            guideTranslateError = null
            return
        }
        guideTranslating = true
        guideTranslateError = null
        detailScope.launch {
            val keys = settingsStore.geminiKeys()
            if (keys.isEmpty()) {
                guideTranslating = false
                guideTranslateError =
                    "Chưa có API key Gemini. Thêm key trong Cài đặt " +
                        "để dịch sang tiếng Việt."
                return@launch
            }
            val outcome = GeminiTranslator.translate(
                apiKeys = keys,
                startKeyIndex = settingsStore.geminiLastGoodKeyIndex(),
                speciesName = species.displayName,
                sourceText = text,
                onKeyResult = { keyIndex, kind ->
                    detailScope.launch {
                        settingsStore.recordGeminiKeyStatus(keyIndex, kind)
                    }
                }
            )
            guideTranslating = false
            when (outcome) {
                is GeminiOutcome.Success -> {
                    guideTranslated = outcome.text
                    guideShowTranslated = true
                    settingsStore.setGeminiLastGoodKeyIndex(
                        outcome.usedKeyIndex
                    )
                }
                is GeminiOutcome.Failure -> {
                    guideTranslateError = outcome.message
                    com.basoncao.plantai.data.ErrorLog.logEvent(
                        "Dịch Gemini", outcome.message
                    )
                }
            }
        }
    }
    LazyColumn(
        state = rememberLazyListState(),
        modifier = modifier.fillMaxSize(),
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
                Text("Chi tiết", style = MaterialTheme.typography.titleLarge)
                Box {
                    CircleIconButton(
                        icon = Icons.Outlined.MoreVert,
                        contentDescription = "Tùy chọn loài",
                        onClick = { menuExpanded = true }
                    )
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Chia sẻ loài") },
                            onClick = {
                                menuExpanded = false
                                val shareText = buildString {
                                    append(
                                        vietnameseName?.name
                                            ?: species.displayName
                                    )
                                    append(" (")
                                    append(
                                        species.scientificName
                                            .ifBlank { species.displayName }
                                    )
                                    append(")")
                                    wikiInfo?.articleUrl?.let {
                                        append("\nWikipedia: ").append(it)
                                    }
                                    species.id?.let {
                                        append("\nGBIF: https://www.gbif.org/species/")
                                            .append(it)
                                    }
                                }
                                runCatching {
                                    context.startActivity(
                                        Intent.createChooser(
                                            Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(
                                                    Intent.EXTRA_TEXT, shareText
                                                )
                                            },
                                            "Chia sẻ loài"
                                        )
                                    )
                                }
                            }
                        )
                        if (wikiInfo != null) {
                            DropdownMenuItem(
                                text = { Text("Mở bài Wikipedia") },
                                onClick = {
                                    menuExpanded = false
                                    openUrl(wikiInfo.articleUrl)
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (isFavorite) "Bỏ yêu thích"
                                    else "Thêm vào yêu thích"
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onToggleFavorite(!isFavorite, vietnameseName?.name)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Thêm vào vườn") },
                            onClick = {
                                menuExpanded = false
                                onAddToGarden(vietnameseName?.name)
                            }
                        )
                    }
                }
            }
        }
        item {
            // Real licensed photo (Wikipedia/Commons) when available,
            // otherwise the mint vector placeholder.
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    Modifier.fillMaxWidth().height(250.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    if (heroPhoto != null && !heroLoadFailed) {
                        SubcomposeAsyncImage(
                            model = plantImageRequest(
                                context, heroPhoto.imageUrl
                            ),
                            contentDescription = species.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clickable {
                                viewerIndex = heroViewerIndex
                            },
                            loading = {
                                Box(
                                    Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    BotanicalArt(Modifier.fillMaxSize())
                                    CircularProgressIndicator(
                                        Modifier.size(28.dp)
                                    )
                                }
                            },
                            error = {
                                LaunchedEffect(heroPhoto.imageUrl) {
                                    com.basoncao.plantai.data.ErrorLog
                                        .logEvent(
                                            "Ảnh hero Commons",
                                            "Không tải được ảnh loài " +
                                                species.displayName
                                        )
                                    heroLoadFailed = true
                                }
                                BotanicalArt(Modifier.fillMaxSize())
                            }
                        )
                    } else {
                        BotanicalArt(Modifier.fillMaxSize())
                    }
                }
                if (heroPhoto != null) {
                    Text(
                        heroPhoto.attribution,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable {
                            viewerIndex = heroViewerIndex
                        }
                    )
                    if (heroLoadFailed) {
                        Text(
                            "Ảnh thật chưa tải được (kiểm tra kết nối); " +
                                "hình trên là minh họa vector. Bấm ghi " +
                                "công để xem ảnh trong app.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme
                                .onSurfaceVariant
                        )
                    }
                }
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
                        vietnameseName?.name ?: species.displayName,
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        species.scientificName.ifBlank { species.displayName },
                        style = ScientificNameStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (vietnameseName != null) {
                        Text(
                            "Tên thường gọi tiếng Việt · nguồn: " +
                                vietnameseName.source.label,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else if (wiki == null) {
                        Text(
                            "Đang tra tên thường gọi tiếng Việt…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme
                                .onSurfaceVariant
                        )
                    } else {
                        Text(
                            "Chưa có tên thường gọi tiếng Việt " +
                                "trong nguồn",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme
                                .onSurfaceVariant
                        )
                    }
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
                        Text("Trò chuyện AI", style = MaterialTheme.typography.labelLarge)
                    }
                    ComingSoonTag()
                }
            }
        }
        item {
            // Care stat pills in the reference style, filled from
            // Perenual when real data exists; "—" otherwise, never
            // invented numbers. Perenual has no temperature field on
            // the free plan, so hardiness zone stands in for climate.
            val care = (perenual as? PerenualOutcome.Found)?.info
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
                            CareMetric(
                                Icons.Outlined.WbSunny,
                                care?.sunlight?.firstOrNull()
                                    ?.let { PerenualCare.sunlightVi(it) }
                                    ?: "—",
                                "Ánh sáng"
                            ),
                            CareMetric(
                                Icons.Outlined.Thermostat,
                                care?.hardinessLabel ?: "—",
                                if (care?.hardinessLabel != null) {
                                    "Chịu lạnh"
                                } else {
                                    "Nhiệt độ"
                                }
                            ),
                            CareMetric(
                                Icons.Outlined.WaterDrop,
                                PerenualCare.wateringVi(care?.watering)
                                    ?: "—",
                                "Tưới nước"
                            )
                        )
                    )
                    Text(
                        when {
                            care != null ->
                                "Dữ liệu chăm sóc từ Perenual; chi " +
                                    "tiết ở mục Chăm sóc (Perenual) " +
                                    "phía dưới."
                            perenualNoKey ->
                                "Thêm API key Perenual trong Cài đặt " +
                                    "để xem ánh sáng, tưới nước, đất " +
                                    "và vùng chịu lạnh của loài này."
                            perenual == null ->
                                "Đang tải dữ liệu chăm sóc Perenual…"
                            else ->
                                "Chưa có dữ liệu chăm sóc thật cho " +
                                    "loài này trong nguồn hiện tại."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        item { SectionHeader(title = "Thư viện ảnh") }
        item {
            val inatPhotos = (inat as? InatOutcome.Found)?.photos.orEmpty()
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    inat == null -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(Modifier.size(18.dp))
                        Text(
                            "Đang tải ảnh quan sát iNaturalist…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    inatPhotos.isNotEmpty() -> {
                        inatPhotos.chunked(3).forEachIndexed { rowIndex, rowPhotos ->
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                rowPhotos.forEachIndexed { colIndex, photo ->
                                    Column(
                                        Modifier.weight(1f),
                                        verticalArrangement =
                                            Arrangement.spacedBy(4.dp)
                                    ) {
                                        AsyncImage(
                                            model = plantImageRequest(
                                                context, photo.imageUrl
                                            ),
                                            contentDescription =
                                                species.displayName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxWidth()
                                                .height(92.dp)
                                                .clip(RoundedCornerShape(18.dp))
                                                .clickable {
                                                    viewerIndex =
                                                        galleryViewerIndex(
                                                            rowIndex * 3 +
                                                                colIndex
                                                        )
                                                }
                                        )
                                        Text(
                                            "${photo.attribution} · " +
                                                "${photo.license} · iNaturalist",
                                            style = MaterialTheme
                                                .typography.bodySmall,
                                            color = MaterialTheme.colorScheme
                                                .onSurfaceVariant,
                                            modifier = Modifier.clickable {
                                                viewerIndex =
                                                    galleryViewerIndex(
                                                        rowIndex * 3 +
                                                            colIndex
                                                    )
                                            }
                                        )
                                    }
                                }
                                repeat(3 - rowPhotos.size) {
                                    Box(Modifier.weight(1f))
                                }
                            }
                        }
                        Text(
                            "Ảnh quan sát đạt chuẩn nghiên cứu trên iNaturalist, " +
                                "chỉ dùng giấy phép mở CC0/CC BY/CC BY-SA; " +
                                "bấm ảnh để xem ngay trong app.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    heroPhoto != null -> Text(
                        "Ảnh chính phía trên lấy từ Wikimedia Commons " +
                            "kèm ghi công và giấy phép. Chưa có thêm ảnh " +
                            "quan sát iNaturalist giấy phép mở cho loài này.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    else -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            repeat(3) {
                                BotanicalArt(
                                    Modifier.weight(1f).height(92.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                )
                            }
                        }
                        Text(
                            (inat as? InatOutcome.Failure)?.message
                                ?: "Chưa có ảnh loài có giấy phép rõ ràng; " +
                                "hình trên là minh họa vector, không phải " +
                                "ảnh thật.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        item { SectionHeader(title = "Thông tin chung") }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (val outcome = wiki) {
                    null -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(Modifier.size(18.dp))
                        Text(
                            "Đang tải mô tả Wikipedia…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    is WikipediaOutcome.Found -> {
                        val showingTranslation =
                            showTranslated && translatedText != null
                        Text(
                            if (showingTranslation) translatedText ?: outcome.info.extract
                            else outcome.info.extract,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (showingTranslation) {
                            Text(
                                "Bản dịch máy bằng Gemini",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (!GeminiTranslation.shouldOffer(
                                outcome.info.language
                            )
                        ) {
                            Text(
                                "Mô tả đã là tiếng Việt (Wikipedia vi), " +
                                    "không cần dịch.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (GeminiTranslation.shouldOffer(
                                outcome.info.language
                            )
                        ) {
                            Row(
                                horizontalArrangement =
                                    Arrangement.spacedBy(10.dp),
                                verticalAlignment =
                                    Alignment.CenterVertically
                            ) {
                                when {
                                    translating -> {
                                        CircularProgressIndicator(
                                            Modifier.size(18.dp)
                                        )
                                        Text(
                                            translateStatus
                                                ?: "Đang dịch bằng Gemini…",
                                            style = MaterialTheme
                                                .typography.bodySmall,
                                            color = MaterialTheme
                                                .colorScheme.onSurfaceVariant
                                        )
                                    }
                                    showingTranslation -> OutlinedButton(
                                        onClick = {
                                            showTranslated = false
                                        },
                                        shape = RoundedCornerShape(999.dp)
                                    ) { Text("Xem bản gốc") }
                                    translatedText != null ->
                                        OutlinedButton(
                                            onClick = {
                                                showTranslated = true
                                            },
                                            shape =
                                                RoundedCornerShape(999.dp)
                                        ) { Text("Xem bản dịch") }
                                    else -> Button(
                                        onClick = {
                                            startTranslation(
                                                outcome.info.extract
                                            )
                                        },
                                        shape = RoundedCornerShape(999.dp)
                                    ) { Text("Dịch sang tiếng Việt") }
                                }
                            }
                            translateError?.let { message ->
                                Text(
                                    message,
                                    style = MaterialTheme
                                        .typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                                if (message.startsWith("Chưa có API key")) {
                                    OutlinedButton(
                                        onClick = onOpenSettings,
                                        shape = RoundedCornerShape(999.dp)
                                    ) { Text("Mở Cài đặt") }
                                    OutlinedButton(
                                        onClick = {
                                            openExternalUrl(
                                                context, ApiKeyLinks.GEMINI
                                            )
                                        },
                                        shape = RoundedCornerShape(999.dp)
                                    ) { Text("Lấy key Gemini miễn phí") }
                                }
                            }
                        }
                        Text(
                            "Đọc thêm trên Wikipedia (${outcome.info.language})",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable {
                                openUrl(outcome.info.articleUrl)
                            }
                        )
                        Text(
                            "Mô tả từ Wikipedia, giấy phép CC BY-SA.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    is WikipediaOutcome.NotFound -> Text(
                        "Chưa có bài Wikipedia cho loài này; phần dưới là " +
                            "phân loại từ GBIF.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    is WikipediaOutcome.Failure -> Text(
                        outcome.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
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
                    species.id?.let { TaxonomyRow("Mã GBIF", it.toString()) }
                }
            }
        }
        item { SectionHeader(title = "Chăm sóc (Perenual)") }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    perenualNoKey -> {
                        Text(
                            "Nhập API key Perenual miễn phí trong " +
                                "Settings để xem dữ liệu chăm sóc: " +
                                "ánh sáng, tưới nước, đất, vùng chịu " +
                                "lạnh, mức chăm sóc và độc tính.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme
                                .onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = onOpenSettings,
                            shape = RoundedCornerShape(999.dp)
                        ) { Text("Mở Cài đặt") }
                        OutlinedButton(
                            onClick = {
                                openExternalUrl(
                                    context, ApiKeyLinks.PERENUAL_SIGNUP
                                )
                            },
                            shape = RoundedCornerShape(999.dp)
                        ) { Text("Lấy key Perenual miễn phí") }
                    }
                    perenual == null -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(Modifier.size(18.dp))
                        Text(
                            "Đang tải dữ liệu chăm sóc Perenual…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme
                                .onSurfaceVariant
                        )
                    }
                    perenual is PerenualOutcome.NotFound -> Text(
                        "Perenual chưa có dữ liệu chăm sóc khớp đúng " +
                            "loài này; PlantAI không lấy dữ liệu của " +
                            "loài gần giống hay giống trồng (cultivar) " +
                            "thay thế.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    perenual is PerenualOutcome.Failure -> Text(
                        (perenual as PerenualOutcome.Failure).message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    perenual is PerenualOutcome.Found -> {
                        val care =
                            (perenual as PerenualOutcome.Found).info
                        Card(
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(
                                containerColor =
                                    MaterialTheme.colorScheme.surface
                            )
                        ) {
                            Column(
                                Modifier.padding(18.dp),
                                verticalArrangement =
                                    Arrangement.spacedBy(10.dp)
                            ) {
                                care.hardinessLabel?.let {
                                    TaxonomyRow(
                                        "Khí hậu / vùng chịu lạnh", it
                                    )
                                }
                                if (care.sunlight.isNotEmpty()) {
                                    TaxonomyRow(
                                        "Ánh sáng",
                                        care.sunlight.mapNotNull {
                                            PerenualCare.sunlightVi(it)
                                        }.joinToString(", ")
                                    )
                                }
                                PerenualCare.wateringVi(care.watering)
                                    ?.let { watering ->
                                        TaxonomyRow(
                                            "Tưới nước",
                                            listOfNotNull(
                                                watering,
                                                care.wateringBenchmark
                                            ).joinToString(" · ")
                                        )
                                    }
                                if (care.soil.isNotEmpty()) {
                                    TaxonomyRow(
                                        "Đất",
                                        care.soil.mapNotNull {
                                            PerenualCare.soilVi(it)
                                        }.joinToString(", ")
                                    )
                                }
                                PerenualCare.careLevelVi(care.careLevel)
                                    ?.let {
                                        TaxonomyRow("Mức chăm sóc", it)
                                    }
                                PerenualCare.maintenanceVi(
                                    care.maintenance
                                )?.let {
                                    TaxonomyRow("Bảo dưỡng", it)
                                }
                                PerenualCare.cycleVi(care.cycle)?.let {
                                    TaxonomyRow("Chu kỳ sống", it)
                                }
                                PerenualCare.growthRateVi(
                                    care.growthRate
                                )?.let {
                                    TaxonomyRow("Tốc độ sinh trưởng", it)
                                }
                                care.droughtTolerant?.let {
                                    TaxonomyRow(
                                        "Chịu hạn",
                                        if (it) "Có" else "Không"
                                    )
                                }
                                care.indoor?.let {
                                    TaxonomyRow(
                                        "Trồng trong nhà",
                                        if (it) "Được" else "Không"
                                    )
                                }
                                care.poisonousToHumans?.let {
                                    TaxonomyRow(
                                        "Độc với người",
                                        if (it) "Có" else "Không"
                                    )
                                }
                                care.poisonousToPets?.let {
                                    TaxonomyRow(
                                        "Độc với thú cưng",
                                        if (it) "Có" else "Không"
                                    )
                                }
                            }
                        }
                        // Long-form guide, loaded on tap (extra quota).
                        when (val guide = guideOutcome) {
                            null -> if (guideLoading) {
                                Row(
                                    verticalAlignment =
                                        Alignment.CenterVertically,
                                    horizontalArrangement =
                                        Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(
                                        Modifier.size(18.dp)
                                    )
                                    Text(
                                        "Đang tải hướng dẫn chăm sóc…",
                                        style = MaterialTheme
                                            .typography.bodySmall,
                                        color = MaterialTheme
                                            .colorScheme.onSurfaceVariant
                                    )
                                }
                            } else {
                                OutlinedButton(
                                    onClick = {
                                        loadGuide(care.speciesId)
                                    },
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Text(
                                        "Xem hướng dẫn chăm sóc chi tiết"
                                    )
                                }
                            }
                            is PerenualGuideOutcome.Failure -> Text(
                                guide.message,
                                style = MaterialTheme
                                    .typography.bodySmall,
                                color = MaterialTheme.colorScheme
                                    .onSurfaceVariant
                            )
                            is PerenualGuideOutcome.Found -> {
                                val guideText = guide.sections
                                    .joinToString("\n\n") { section ->
                                        PerenualCare.guideSectionVi(
                                            section.type
                                        ) + ": " + section.description
                                    }
                                val showingGuideTranslation =
                                    guideShowTranslated &&
                                        guideTranslated != null
                                Text(
                                    if (showingGuideTranslation) {
                                        guideTranslated ?: guideText
                                    } else {
                                        guideText
                                    },
                                    style = MaterialTheme
                                        .typography.bodyMedium
                                )
                                if (showingGuideTranslation) {
                                    Text(
                                        "Bản dịch máy bằng Gemini",
                                        style = MaterialTheme
                                            .typography.bodySmall,
                                        color = MaterialTheme
                                            .colorScheme.primary
                                    )
                                }
                                Row(
                                    horizontalArrangement =
                                        Arrangement.spacedBy(10.dp),
                                    verticalAlignment =
                                        Alignment.CenterVertically
                                ) {
                                    when {
                                        guideTranslating -> {
                                            CircularProgressIndicator(
                                                Modifier.size(18.dp)
                                            )
                                            Text(
                                                "Đang dịch bằng Gemini…",
                                                style = MaterialTheme
                                                    .typography.bodySmall,
                                                color = MaterialTheme
                                                    .colorScheme
                                                    .onSurfaceVariant
                                            )
                                        }
                                        showingGuideTranslation ->
                                            OutlinedButton(
                                                onClick = {
                                                    guideShowTranslated =
                                                        false
                                                },
                                                shape =
                                                    RoundedCornerShape(
                                                        999.dp
                                                    )
                                            ) { Text("Xem bản gốc") }
                                        guideTranslated != null ->
                                            OutlinedButton(
                                                onClick = {
                                                    guideShowTranslated =
                                                        true
                                                },
                                                shape =
                                                    RoundedCornerShape(
                                                        999.dp
                                                    )
                                            ) { Text("Xem bản dịch") }
                                        else -> Button(
                                            onClick = {
                                                translateGuide(guideText)
                                            },
                                            shape =
                                                RoundedCornerShape(999.dp)
                                        ) {
                                            Text("Dịch sang tiếng Việt")
                                        }
                                    }
                                }
                                guideTranslateError?.let { message ->
                                    Text(
                                        message,
                                        style = MaterialTheme
                                            .typography.bodySmall,
                                        color = MaterialTheme
                                            .colorScheme.error
                                    )
                                    if (message.startsWith(
                                            "Chưa có API key"
                                        )
                                    ) {
                                        OutlinedButton(
                                            onClick = onOpenSettings,
                                            shape =
                                                RoundedCornerShape(999.dp)
                                        ) { Text("Mở Cài đặt") }
                                        OutlinedButton(
                                            onClick = {
                                                openExternalUrl(
                                                    context, ApiKeyLinks.GEMINI
                                                )
                                            },
                                            shape = RoundedCornerShape(999.dp)
                                        ) { Text("Lấy key Gemini miễn phí") }
                                    }
                                }
                            }
                        }
                    }
                }
                Text(
                    "Nguồn: Perenual (perenual.com), dữ liệu chăm sóc " +
                        "bằng key của bạn; trường nào nguồn không trả " +
                        "thì để trống, không tự suy diễn.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        item { SectionHeader(title = "Phân bố & đặc điểm (POWO)") }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (val outcome = powo) {
                    null -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(Modifier.size(18.dp))
                        Text(
                            "Đang tải dữ liệu Kew POWO…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    is PowoOutcome.Found -> {
                        val info = outcome.info
                        Text(
                            listOfNotNull(
                                info.name,
                                info.authors,
                                info.status?.let { "($it)" }
                            ).joinToString(" "),
                            style = ScientificNameStyle
                        )
                        info.acceptedName?.let {
                            Text(
                                "Tên được chấp nhận theo POWO: $it",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        if (info.nativeRegions.isNotEmpty()) {
                            Text(
                                "Phân bố tự nhiên: " +
                                    info.nativeRegions.joinToString(", "),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        if (info.introducedRegions.isNotEmpty()) {
                            Text(
                                "Du nhập: " +
                                    info.introducedRegions.joinToString(", "),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        info.traits.forEach { trait ->
                            Text(
                                trait,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        if (info.nativeRegions.isEmpty() &&
                            info.introducedRegions.isEmpty() &&
                            info.traits.isEmpty()
                        ) {
                            Text(
                                "POWO chưa trả dữ liệu phân bố/đặc điểm " +
                                    "cho loài này qua API.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme
                                    .onSurfaceVariant
                            )
                        }
                        Text(
                            "Xem loài trên Kew POWO",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable {
                                openUrl(info.taxonUrl)
                            }
                        )
                    }
                    is PowoOutcome.NotFound -> {
                        Text(
                            "Chưa tìm thấy loài này trên Kew POWO.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "Tra cứu trên Kew POWO",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable {
                                openUrl(
                                    PowoRepository.searchUrl(
                                        species.displayName
                                    )
                                )
                            }
                        )
                    }
                    is PowoOutcome.Failure -> {
                        Text(
                            outcome.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "Tra cứu trên Kew POWO",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable {
                                openUrl(
                                    PowoRepository.searchUrl(
                                        species.displayName
                                    )
                                )
                            }
                        )
                    }
                }
                Text(
                    "Nguồn: Plants of the World Online, Royal Botanic " +
                        "Gardens, Kew.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
            val shownSynonyms = detail.synonyms.take(30)
            val synonymKeys = LazyKeys.unique(
                "detail-synonym",
                shownSynonyms.map { it.id?.toString() ?: it.scientificName }
            )
            itemsIndexed(shownSynonyms, key = { index, _ -> synonymKeys[index] }) { _, synonym ->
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
                    onClick = { onToggleFavorite(!isFavorite, vietnameseName?.name) },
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
                    text = "+  Thêm vào vườn",
                    onClick = { onAddToGarden(vietnameseName?.name) }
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
                "Dữ liệu chăm sóc lấy từ Perenual khi có; phần nào " +
                    "nguồn chưa có, PlantAI để trống thay vì tự bịa " +
                    "nội dung.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    viewerIndex?.let { index ->
        PhotoViewerDialog(
            photos = viewerPhotos,
            initialIndex = index,
            onDismiss = { viewerIndex = null }
        )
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
