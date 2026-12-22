package com.basoncao.plantai.feature.identification

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.FlipCameraAndroid
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.basoncao.plantai.data.GardenPlantEntity
import com.basoncao.plantai.data.IdentificationEntity
import com.basoncao.plantai.data.PlantRepository
import com.basoncao.plantai.data.SettingsStore
import com.basoncao.plantai.feature.encyclopedia.VietnameseNames
import com.basoncao.plantai.network.IdentifyOutcome
import com.basoncao.plantai.network.PlantCandidate
import com.basoncao.plantai.network.PlantNetRepository
import com.basoncao.plantai.ui.components.ApiKeyLinks
import com.basoncao.plantai.ui.components.BotanicalArt
import com.basoncao.plantai.ui.components.openExternalUrl
import com.basoncao.plantai.ui.components.ChipRow
import com.basoncao.plantai.ui.components.CircleIconButton
import com.basoncao.plantai.ui.components.InfoDialog
import com.basoncao.plantai.ui.components.LazyKeys
import com.basoncao.plantai.ui.components.PrimaryPillButton
import com.basoncao.plantai.ui.components.ScanCornerFrame
import com.basoncao.plantai.ui.components.SegmentedPill
import com.basoncao.plantai.ui.components.ScreenTitle
import com.basoncao.plantai.ui.theme.ScientificNameStyle
import kotlinx.coroutines.launch
import java.io.File

private val Organs = listOf(
    "Lá" to "leaf",
    "Hoa" to "flower",
    "Quả" to "fruit",
    "Vỏ / thân" to "bark",
    "Toàn cây" to "auto"
)

/** Saves identification candidates across fold/unfold and process death. */
private val PlantCandidateListSaver = listSaver<List<PlantCandidate>, String>(
    save = { list ->
        list.map { c ->
            listOf(
                c.scientificName, c.commonName ?: "", c.family ?: "",
                c.genus ?: "", c.score.toString(), c.gbifId ?: ""
            ).joinToString("\u001F")
        }
    },
    restore = { saved ->
        saved.map { row ->
            val f = row.split("\u001F")
            PlantCandidate(
                scientificName = f.getOrElse(0) { "" },
                commonName = f.getOrNull(1)?.ifBlank { null },
                family = f.getOrNull(2)?.ifBlank { null },
                genus = f.getOrNull(3)?.ifBlank { null },
                score = f.getOrNull(4)?.toDoubleOrNull() ?: 0.0,
                gbifId = f.getOrNull(5)?.ifBlank { null }
            )
        }
    }
)

@Composable
fun IdentifyScreen(
    repository: PlantRepository,
    settingsStore: SettingsStore,
    onOpenSettings: () -> Unit,
    onGarden: () -> Unit = {},
    onDiagnosis: () -> Unit = {},
    onChildBackStateChange: (Boolean) -> Unit = {},
    onOpenSpecies: (String?, Long?) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val plantNet = remember { PlantNetRepository() }
    var organIndex by rememberSaveable { mutableIntStateOf(0) }
    var imagePath by rememberSaveable { mutableStateOf<String?>(null) }
    var showCamera by rememberSaveable { mutableStateOf(false) }
    var startFrontCamera by rememberSaveable { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var processing by remember { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var candidates by rememberSaveable(stateSaver = PlantCandidateListSaver) {
        mutableStateOf<List<PlantCandidate>>(emptyList())
    }
    var remaining by rememberSaveable { mutableStateOf<Int?>(null) }
    var notice by rememberSaveable { mutableStateOf<String?>(null) }

    // Back while the camera is open closes the camera, not the app; report
    // ownership so the parent tab-level handler stays out of the way.
    BackHandler(enabled = showCamera) { showCamera = false }
    LaunchedEffect(showCamera) { onChildBackStateChange(showCamera) }
    DisposableEffect(Unit) { onDispose { onChildBackStateChange(false) } }
    val favorites by repository.favorites.collectAsState(initial = emptyList())
    val favoriteNames = favorites.map { it.scientificName }.toSet()

    fun acceptProcessed(file: File) {
        imagePath = file.absolutePath
        candidates = emptyList()
        error = null
        notice = null
    }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            processing = true
            error = null
            scope.launch {
                runCatching { ImageProcessor.processUri(context, uri) }
                    .onSuccess { acceptProcessed(it) }
                    .onFailure {
                        error = it.message ?: "Không xử lý được ảnh đã chọn."
                    }
                processing = false
            }
        }
    }

    val cameraPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) showCamera = true
        else error = "PlantAI chưa được cấp quyền camera. Bạn vẫn có thể chọn ảnh từ thư viện."
    }

    fun openCamera(front: Boolean = false) {
        startFrontCamera = front
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) showCamera = true
        else cameraPermission.launch(Manifest.permission.CAMERA)
    }

    fun runIdentify() {
        val path = imagePath ?: return
        loading = true
        error = null
        notice = null
        scope.launch {
            val key = settingsStore.plantNetKey()
            val proxyUrl = settingsStore.plantNetProxyUrl()
            val organ = Organs[organIndex.coerceIn(Organs.indices)].second
            val outcome = plantNet.identify(key, proxyUrl, File(path), organ)
            // Record the saved key's health for Settings; calls via
            // the default proxy do not touch the user's own key.
            if (!key.isNullOrBlank()) {
                settingsStore.recordPlantNetKeyStatus(
                    when (outcome) {
                        is IdentifyOutcome.Success ->
                            com.basoncao.plantai.data.KeyStatusKind.OK
                        is IdentifyOutcome.Failure -> when (outcome.kind) {
                            IdentifyOutcome.Kind.RATE_LIMITED ->
                                com.basoncao.plantai.data.KeyStatusKind
                                    .RATE_LIMITED
                            IdentifyOutcome.Kind.INVALID_KEY ->
                                com.basoncao.plantai.data.KeyStatusKind
                                    .INVALID
                            IdentifyOutcome.Kind.OFFLINE,
                            IdentifyOutcome.Kind.TIMEOUT ->
                                com.basoncao.plantai.data.KeyStatusKind
                                    .NETWORK
                            IdentifyOutcome.Kind.SERVER ->
                                com.basoncao.plantai.data.KeyStatusKind
                                    .SERVER
                            // The API answered (not-a-plant / bad
                            // image), so the key itself works.
                            IdentifyOutcome.Kind.NOT_PLANT,
                            IdentifyOutcome.Kind.BAD_REQUEST ->
                                com.basoncao.plantai.data.KeyStatusKind.OK
                            else ->
                                com.basoncao.plantai.data.KeyStatusKind
                                    .OTHER
                        }
                    }
                )
            }
            when (outcome) {
                is IdentifyOutcome.Success -> {
                    candidates = outcome.candidates
                    remaining = outcome.remainingRequests
                    val top = outcome.candidates.firstOrNull()
                    if (top == null) {
                        error = "Pl@ntNet chưa trả ứng viên nào cho ảnh này."
                        loading = false
                        return@launch
                    }
                    val savedPath = runCatching {
                        ImageProcessor.persistForHistory(context, File(path))
                    }.getOrNull()
                    repository.saveIdentification(
                        IdentificationEntity(
                            createdAt = System.currentTimeMillis(),
                            organ = organ,
                            imagePath = savedPath,
                            topScientificName = top.scientificName,
                            topCommonName = VietnameseNames
                                .fromDictionary(listOf(top.scientificName))
                                ?.name ?: top.commonName,
                            family = top.family,
                            genus = top.genus,
                            confidence = top.score,
                            provider = "Pl@ntNet",
                            candidatesJson = outcome.candidatesJson
                        )
                    )
                    notice = "Đã lưu kết quả vào lịch sử nhận diện."
                }
                is IdentifyOutcome.Failure -> {
                    candidates = emptyList()
                    error = outcome.message
                    com.basoncao.plantai.data.ErrorLog.logEvent(
                        "Nhận diện", outcome.message
                    )
                }
            }
            loading = false
        }
    }

    LazyColumn(
        state = rememberLazyListState(),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            ScreenTitle(
                title = "Nhận diện",
                subtitle = "Chụp hoặc chọn một ảnh rõ nét, ưu tiên một bộ phận cây ở khoảng cách gần."
            )
        }

        item {
            when {
                showCamera -> CameraCapture(
                    initialFrontCamera = startFrontCamera,
                    onCaptured = { file ->
                        showCamera = false
                        processing = true
                        scope.launch {
                            runCatching { ImageProcessor.processFile(context, file) }
                                .onSuccess { acceptProcessed(it) }
                                .onFailure {
                                    error = it.message ?: "Không xử lý được ảnh chụp."
                                }
                            processing = false
                        }
                    },
                    onError = { message ->
                        showCamera = false
                        error = message
                    },
                    onCancel = { showCamera = false },
                    onPickGallery = {
                        showCamera = false
                        photoPicker.launch(
                            PickVisualMediaRequest(
                                ActivityResultContracts.PickVisualMedia.ImageOnly
                            )
                        )
                    }
                )
                else -> Box(
                    Modifier.fillMaxWidth().height(340.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    if (imagePath != null) {
                        AsyncImage(
                            model = File(imagePath.orEmpty()),
                            contentDescription = "Ảnh cây đã chọn",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        BotanicalArt(Modifier.fillMaxSize())
                    }
                    ScanCornerFrame(
                        Modifier.fillMaxSize().padding(18.dp)
                    )
                    if (imagePath != null) {
                        CircleIconButton(
                            icon = Icons.Outlined.Close,
                            contentDescription = "Bỏ ảnh đã chọn",
                            onClick = {
                                imagePath = null
                                candidates = emptyList()
                            },
                            modifier = Modifier.align(Alignment.TopStart).padding(14.dp)
                        )
                    }
                }
            }
        }

        item {
            SegmentedPill(
                options = listOf("Nhận diện", "Chăm sóc", "Chẩn đoán"),
                selectedIndex = 0,
                onSelect = { index ->
                    when (index) {
                        1 -> onGarden()
                        2 -> onDiagnosis()
                    }
                }
            )
        }

        if (!showCamera) {
            item {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircleIconButton(
                        icon = Icons.Outlined.PhotoLibrary,
                        contentDescription = "Chọn từ thư viện",
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(
                                    ActivityResultContracts.PickVisualMedia.ImageOnly
                                )
                            )
                        }
                    )
                    // Big round shutter, like the iOS reference.
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 4.dp,
                        modifier = Modifier.size(74.dp)
                            .border(
                                5.dp,
                                MaterialTheme.colorScheme.outline,
                                CircleShape
                            )
                            .clickable { openCamera() }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Outlined.PhotoCamera,
                                contentDescription = "Chụp ảnh",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                    CircleIconButton(
                        icon = Icons.Outlined.FlipCameraAndroid,
                        contentDescription = "Camera trước",
                        onClick = { openCamera(front = true) }
                    )
                }
            }
        }

        if (processing) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(
                        "Đang xử lý ảnh (xoay theo EXIF, thu nhỏ, nén JPEG)…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Bộ phận chụp", style = MaterialTheme.typography.titleMedium)
                ChipRow(
                    options = Organs.map { it.first },
                    selectedIndex = organIndex,
                    onSelect = { organIndex = it },
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                )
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
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    GuideRow(
                        Icons.Outlined.WbSunny, "Ánh sáng tự nhiên",
                        "Chụp ngoài trời hoặc gần cửa sổ, tránh bóng đổ gắt."
                    )
                    GuideRow(
                        Icons.Outlined.CenterFocusStrong, "Một bộ phận rõ nét",
                        "Đưa lá, hoa hoặc quả chiếm phần lớn khung hình."
                    )
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { openCamera() },
                        modifier = Modifier.weight(1f).height(54.dp),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Icon(
                            Icons.Outlined.PhotoCamera, contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Text("  Chụp ảnh")
                    }
                    OutlinedButton(
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(
                                    ActivityResultContracts.PickVisualMedia.ImageOnly
                                )
                            )
                        },
                        modifier = Modifier.weight(1f).height(54.dp),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Icon(
                            Icons.Outlined.PhotoLibrary, contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Text("  Thư viện")
                    }
                }
                Button(
                    onClick = { runIdentify() },
                    enabled = imagePath != null && !loading && !processing,
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    if (loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Text("  Đang hỏi Pl@ntNet…")
                    } else {
                        Text("Nhận diện bằng Pl@ntNet")
                    }
                }
                Text(
                    "Ảnh chỉ được gửi đi khi bạn bấm nút nhận diện: bằng API key riêng của bạn, hoặc qua máy chủ mặc định của PlantAI nếu đã triển khai.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onOpenSettings,
                        shape = RoundedCornerShape(999.dp)
                    ) { Text("Nhập / kiểm tra API key") }
                    val context =
                        androidx.compose.ui.platform.LocalContext.current
                    OutlinedButton(
                        onClick = {
                            openExternalUrl(context, ApiKeyLinks.PLANTNET)
                        },
                        shape = RoundedCornerShape(999.dp)
                    ) { Text("Lấy key Pl@ntNet miễn phí") }
                }
            }
        }

        error?.let { message ->
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                ) {
                    Text(
                        message,
                        Modifier.padding(18.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
        notice?.let { message ->
            item {
                Text(
                    message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        remaining?.let { left ->
            item {
                Text(
                    "Lượt nhận diện Pl@ntNet còn lại hôm nay: $left",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (candidates.isNotEmpty()) {
            item {
                Text("Ứng viên nhận diện", style = MaterialTheme.typography.titleLarge)
            }
            val candidateKeys = LazyKeys.unique(
                "identify-candidate", candidates.map { it.scientificName }
            )
            itemsIndexed(candidates, key = { index, _ -> candidateKeys[index] }) { _, candidate ->
                val isFavorite = candidate.scientificName in favoriteNames
                Card(
                    onClick = {
                        onOpenSpecies(
                            candidate.scientificName,
                            candidate.gbifId?.toLongOrNull()
                        )
                    },
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(Modifier.weight(1f)) {
                                val vietnameseName = VietnameseNames
                                    .fromDictionary(
                                        listOf(candidate.scientificName)
                                    )?.name
                                Text(
                                    vietnameseName
                                        ?: candidate.commonName
                                        ?: candidate.scientificName,
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Text(
                                    candidate.scientificName, style = ScientificNameStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (vietnameseName != null &&
                                    !candidate.commonName.isNullOrBlank() &&
                                    candidate.commonName != vietnameseName
                                ) {
                                    Text(
                                        candidate.commonName,
                                        style = MaterialTheme.typography
                                            .bodySmall,
                                        color = MaterialTheme.colorScheme
                                            .onSurfaceVariant
                                    )
                                }
                            }
                            Text(
                                "${(candidate.score * 100).toInt()}%",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            listOfNotNull(
                                candidate.family?.let { "Họ $it" },
                                candidate.genus?.let { "Chi $it" },
                                candidate.gbifId?.let { "GBIF $it" }
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LinearProgressIndicator(
                            progress = { candidate.score.toFloat().coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        repository.toggleFavorite(
                                            candidate.scientificName,
                                            VietnameseNames.fromDictionary(
                                                listOf(candidate.scientificName)
                                            )?.name ?: candidate.commonName,
                                            candidate.family,
                                            candidate.gbifId?.toLongOrNull(), !isFavorite
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Icon(
                                    if (isFavorite) Icons.Filled.Favorite
                                    else Icons.Outlined.FavoriteBorder,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(if (isFavorite) "  Đã yêu thích" else "  Yêu thích")
                            }
                        }
                        Text(
                            "Bấm vào thẻ để xem chi tiết loài.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        PrimaryPillButton(
                            text = "+  Thêm vào vườn",
                            onClick = {
                                scope.launch {
                                    repository.addGardenPlant(
                                        GardenPlantEntity(
                                            name = VietnameseNames
                                                .fromDictionary(
                                                    listOf(
                                                        candidate
                                                            .scientificName
                                                    )
                                                )?.name
                                                ?: candidate.commonName
                                                ?: candidate.scientificName,
                                            scientificName = candidate.scientificName,
                                            addedAt = System.currentTimeMillis(),
                                            photoPath = imagePath
                                        )
                                    )
                                    notice = "Đã lưu cây vào Vườn của tôi."
                                }
                            }
                        )
                    }
                }
            }
            item {
                Text(
                    "Độ tin cậy là điểm của Pl@ntNet, không phải xác suất tuyệt đối. Hãy đối chiếu đặc điểm cây trước khi kết luận.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun CameraCapture(
    initialFrontCamera: Boolean = false,
    onCaptured: (File) -> Unit,
    onError: (String) -> Unit,
    onCancel: () -> Unit,
    onPickGallery: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var frontCamera by rememberSaveable { mutableStateOf(initialFrontCamera) }
    var flashOn by rememberSaveable { mutableStateOf(false) }
    var showHelp by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(flashOn, imageCapture) {
        imageCapture?.flashMode =
            if (flashOn) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(
            Modifier.fillMaxWidth().height(420.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            key(frontCamera) {
                AndroidView(
                    factory = { ctx ->
                        val previewView = PreviewView(ctx)
                        val providerFuture = ProcessCameraProvider.getInstance(ctx)
                        providerFuture.addListener({
                            runCatching {
                                val provider = providerFuture.get()
                                val preview = Preview.Builder().build().also {
                                    it.setSurfaceProvider(previewView.surfaceProvider)
                                }
                                val capture = ImageCapture.Builder()
                                    .setCaptureMode(
                                        ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
                                    )
                                    .build()
                                imageCapture = capture
                                val selector = if (frontCamera) {
                                    CameraSelector.DEFAULT_FRONT_CAMERA
                                } else {
                                    CameraSelector.DEFAULT_BACK_CAMERA
                                }
                                provider.unbindAll()
                                provider.bindToLifecycle(
                                    lifecycleOwner,
                                    selector,
                                    preview,
                                    capture
                                )
                            }.onFailure {
                                onError(
                                    "Không mở được camera: " +
                                        (it.message ?: "lỗi không rõ")
                                )
                            }
                        }, ContextCompat.getMainExecutor(ctx))
                        previewView
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
            // Soft scan band across the middle, like the reference.
            Box(
                Modifier.fillMaxWidth().height(96.dp)
                    .align(Alignment.Center)
                    .padding(horizontal = 26.dp)
                    .background(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    )
            )
            ScanCornerFrame(Modifier.fillMaxSize().padding(18.dp))
            Row(
                Modifier.fillMaxWidth().padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircleIconButton(
                    icon = Icons.Outlined.Close,
                    contentDescription = "Đóng camera",
                    onClick = onCancel
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircleIconButton(
                        icon = if (flashOn) Icons.Outlined.FlashOn
                        else Icons.Outlined.FlashOff,
                        contentDescription = "Đèn flash",
                        onClick = { flashOn = !flashOn }
                    )
                    CircleIconButton(
                        icon = Icons.Outlined.HelpOutline,
                        contentDescription = "Hướng dẫn chụp",
                        onClick = { showHelp = true }
                    )
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircleIconButton(
                icon = Icons.Outlined.PhotoLibrary,
                contentDescription = "Chọn từ thư viện",
                onClick = onPickGallery
            )
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 4.dp,
                modifier = Modifier.size(74.dp)
                    .border(5.dp, MaterialTheme.colorScheme.outline, CircleShape)
                    .clickable {
                        val capture = imageCapture
                        if (capture == null) {
                            onError("Camera chưa sẵn sàng, hãy thử lại.")
                            return@clickable
                        }
                        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
                        val file = File(
                            dir, "capture_${System.currentTimeMillis()}.jpg"
                        )
                        val options =
                            ImageCapture.OutputFileOptions.Builder(file).build()
                        capture.takePicture(
                            options,
                            ContextCompat.getMainExecutor(context),
                            object : ImageCapture.OnImageSavedCallback {
                                override fun onImageSaved(
                                    output: ImageCapture.OutputFileResults
                                ) = onCaptured(file)

                                override fun onError(
                                    exception: ImageCaptureException
                                ) {
                                    onError(
                                        "Chụp ảnh thất bại: " +
                                            (exception.message ?: "lỗi camera")
                                    )
                                }
                            }
                        )
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Outlined.PhotoCamera,
                        contentDescription = "Chụp",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
            CircleIconButton(
                icon = Icons.Outlined.FlipCameraAndroid,
                contentDescription = "Lật camera",
                onClick = { frontCamera = !frontCamera }
            )
        }
    }
    if (showHelp) {
        InfoDialog(
            title = "Hướng dẫn chụp",
            body = "Đưa một bộ phận cây (lá, hoa hoặc quả) vào trong khung quét, " +
                "chụp nơi đủ sáng tự nhiên và giữ máy ổn định để ảnh rõ nét.",
            onDismiss = { showHelp = false }
        )
    }
}

@Composable
private fun GuideRow(icon: ImageVector, title: String, subtitle: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            icon, contentDescription = null,
            tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp)
        )
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
