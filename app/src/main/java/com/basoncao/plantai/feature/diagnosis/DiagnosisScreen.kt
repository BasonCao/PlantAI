package com.basoncao.plantai.feature.diagnosis

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.basoncao.plantai.ai.DiseaseTriage
import com.basoncao.plantai.ai.ModelManager
import com.basoncao.plantai.ai.TriageOutcome
import com.basoncao.plantai.feature.identification.ImageProcessor
import com.basoncao.plantai.ui.components.BotanicalArt
import com.basoncao.plantai.ui.components.ScreenTitle
import kotlinx.coroutines.launch
import java.io.File

/** Saves the triage result across fold/unfold and process death. */
private val TriageOutcomeSaver = mapSaver<TriageOutcome?>(
    save = { outcome ->
        when (outcome) {
            null -> emptyMap()
            is TriageOutcome.Uncertain -> mapOf("kind" to "uncertain", "reason" to outcome.reason)
            is TriageOutcome.Preliminary -> mapOf(
                "kind" to "preliminary", "label" to outcome.label,
                "confidence" to outcome.confidence.toString(),
                "modelId" to outcome.modelId, "modelVersion" to outcome.modelVersion
            )
        }
    },
    restore = { saved ->
        when (saved["kind"]) {
            "uncertain" -> TriageOutcome.Uncertain(saved["reason"] as? String ?: "")
            "preliminary" -> TriageOutcome.Preliminary(
                label = saved["label"] as? String ?: "",
                confidence = (saved["confidence"] as? String)?.toDoubleOrNull() ?: 0.0,
                modelId = saved["modelId"] as? String ?: "",
                modelVersion = saved["modelVersion"] as? String ?: ""
            )
            else -> null
        }
    }
)

@Composable
fun DiagnosisScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val triage = remember { DiseaseTriage(ModelManager(context)) }
    var imagePath by rememberSaveable { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var outcome by rememberSaveable(stateSaver = TriageOutcomeSaver) {
        mutableStateOf<TriageOutcome?>(null)
    }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            loading = true
            error = null
            outcome = null
            scope.launch {
                runCatching { ImageProcessor.processUri(context, uri) }
                    .onSuccess { imagePath = it.absolutePath }
                    .onFailure { error = it.message ?: "Không xử lý được ảnh đã chọn." }
                loading = false
            }
        }
    }

    LazyColumn(
        state = rememberLazyListState(),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Outlined.ArrowBack, contentDescription = "Quay lại")
                }
                ScreenTitle(
                    title = "Kiểm tra bệnh",
                    subtitle = "Sàng lọc dấu hiệu bệnh trên lá bằng mô hình trên thiết bị."
                )
            }
        }

        item {
            if (imagePath != null) {
                AsyncImage(
                    model = File(imagePath!!),
                    contentDescription = "Ảnh lá đã chọn",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().height(280.dp)
                        .clip(RoundedCornerShape(24.dp))
                )
            } else {
                BotanicalArt(
                    Modifier.fillMaxWidth().height(280.dp).clip(RoundedCornerShape(24.dp))
                )
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = {
                        photoPicker.launch(
                            PickVisualMediaRequest(
                                ActivityResultContracts.PickVisualMedia.ImageOnly
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Outlined.PhotoLibrary, contentDescription = null)
                    Text("  Chọn ảnh lá từ thư viện")
                }
                Button(
                    onClick = {
                        val path = imagePath ?: return@Button
                        loading = true
                        error = null
                        scope.launch {
                            outcome = triage.analyze(File(path))
                            loading = false
                        }
                    },
                    enabled = imagePath != null && !loading,
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    if (loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Text("  Đang sàng lọc…")
                    } else {
                        Icon(Icons.Outlined.HealthAndSafety, contentDescription = null)
                        Text("  Sàng lọc bệnh")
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

        outcome?.let { result ->
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                ) {
                    Column(
                        Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        when (result) {
                            is TriageOutcome.Uncertain -> {
                                Text(
                                    "Chưa thể kết luận",
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Text(
                                    result.reason,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            is TriageOutcome.Preliminary -> {
                                Text(
                                    "Sàng lọc sơ bộ: ${result.label}",
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Text(
                                    "Độ tin cậy ${(result.confidence * 100).toInt()}% · mô hình ${result.modelId} v${result.modelVersion}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    "Đây chỉ là sàng lọc hình ảnh sơ bộ, không phải chẩn đoán xác định và không thay thế tư vấn chuyên gia. PlantAI không đưa khuyến nghị điều trị khi bằng chứng chưa đủ.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                "Mẹo chụp: rõ một lá có dấu hiệu bất thường, ánh sáng tự nhiên, tránh mờ và cháy sáng. Ảnh sàng lọc bệnh chỉ xử lý trên thiết bị.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
