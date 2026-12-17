package com.basoncao.plantai.ai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.basoncao.plantai.data.AppSettings
import com.basoncao.plantai.data.SettingsStore
import kotlinx.coroutines.launch

fun formatBytes(bytes: Long): String = when {
    bytes <= 0 -> "0 MB"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    else -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
}

@Composable
fun ModelManagerSection(settingsStore: SettingsStore) {
    val context = LocalContext.current
    val manager = remember { ModelManager(context) }
    val settings by settingsStore.settings.collectAsState(initial = AppSettings())
    val scope = rememberCoroutineScope()
    var manifestInput by rememberSaveable(settings.modelManifestUrl) {
        mutableStateOf(settings.modelManifestUrl)
    }
    var available by remember { mutableStateOf<List<ModelManifestEntry>>(emptyList()) }
    var installed by remember { mutableStateOf(manager.installedModels()) }
    var busyId by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var message by rememberSaveable { mutableStateOf<String?>(null) }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    Icons.Outlined.SmartToy, contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Text("Model AI offline", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Đã cài ${installed.size} model · ${formatBytes(manager.totalSizeBytes())} trên thiết bị. Model không đóng gói trong APK.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Default open model, ready to download without any URL setup.
            run {
                val entry = DefaultModels.diseaseScreening
                val isInstalled = installed.any {
                    it.entry.id == entry.id && it.entry.version == entry.version
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        entry.name,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        "Sàng lọc lá khỏe / có dấu hiệu bất thường ngay trên máy, " +
                            "không cần mạng sau khi tải. Chưa xác định được tên bệnh cụ thể. " +
                            "Huấn luyện trên PlantVillage (lá chụp nền đơn giản) nên chỉ là sàng lọc sơ bộ, " +
                            "không thay chuyên gia.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "Dung lượng ${formatBytes(entry.sizeBytes)} · Giấy phép ${entry.license} · Nguồn Hugging Face",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isInstalled) {
                        Text(
                            "Đã cài — dùng trong mục Chẩn đoán",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Button(
                            enabled = busyId == null,
                            onClick = {
                                busyId = entry.id
                                progress = 0f
                                scope.launch {
                                    when (val outcome = manager.download(entry) { done, total ->
                                        progress = if (total > 0) done.toFloat() / total
                                        else null
                                    }) {
                                        is ModelOutcome.Success -> {
                                            installed = manager.installedModels()
                                            message = "Đã cài model sàng lọc, kiểm tra SHA-256 khớp."
                                        }
                                        is ModelOutcome.Failure -> message = outcome.message
                                    }
                                    busyId = null
                                    progress = null
                                }
                            },
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Outlined.Download, contentDescription = null)
                            Text("  Tải model mặc định (${formatBytes(entry.sizeBytes)})")
                        }
                    }
                }
            }

            var advancedOpen by rememberSaveable { mutableStateOf(false) }
            TextButton(onClick = { advancedOpen = !advancedOpen }) {
                Text(if (advancedOpen) "Ẩn nâng cao (manifest tùy chỉnh)" else "Nâng cao: manifest model tùy chỉnh")
            }
            if (advancedOpen) {
            OutlinedTextField(
                value = manifestInput,
                onValueChange = { manifestInput = it },
                label = { Text("URL manifest model (JSON)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = {
                        scope.launch {
                            settingsStore.setModelManifestUrl(manifestInput)
                            message = "Đã lưu URL manifest."
                        }
                    },
                    shape = RoundedCornerShape(14.dp)
                ) { Text("Lưu URL") }
                OutlinedButton(
                    enabled = busyId == null,
                    onClick = {
                        busyId = "manifest"
                        scope.launch {
                            settingsStore.setModelManifestUrl(manifestInput)
                            when (val outcome = manager.fetchManifest(manifestInput)) {
                                is ModelOutcome.Success -> {
                                    available = outcome.value
                                    message = if (outcome.value.isEmpty())
                                        "Manifest không có model nào."
                                    else "Manifest có ${outcome.value.size} model."
                                }
                                is ModelOutcome.Failure -> message = outcome.message
                            }
                            busyId = null
                        }
                    },
                    shape = RoundedCornerShape(14.dp)
                ) { Text("Kiểm tra manifest") }
            }

            }

            progress?.let { value ->
                LinearProgressIndicator(
                    progress = { value.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            message?.let {
                Text(
                    it, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            available.forEach { entry ->
                val isInstalled = installed.any {
                    it.entry.id == entry.id && it.entry.version == entry.version
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                entry.name.ifBlank { entry.id },
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                "v${entry.version} · ${entry.task} · ${formatBytes(entry.sizeBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "Giấy phép: ${entry.license.ifBlank { "chưa khai" }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isInstalled) {
                            Text(
                                "Đã cài",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            OutlinedButton(
                                enabled = busyId == null,
                                onClick = {
                                    busyId = entry.id
                                    progress = 0f
                                    scope.launch {
                                        when (val outcome = manager.download(entry) { done, total ->
                                            progress = if (total > 0) done.toFloat() / total
                                            else null
                                        }) {
                                            is ModelOutcome.Success -> {
                                                installed = manager.installedModels()
                                                message =
                                                    "Đã cài model ${entry.id} v${entry.version}, SHA-256 khớp manifest."
                                            }
                                            is ModelOutcome.Failure ->
                                                message = outcome.message
                                        }
                                        busyId = null
                                        progress = null
                                    }
                                },
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Outlined.Download, contentDescription = null)
                                Text("  Tải")
                            }
                        }
                    }
                }
            }

            installed.forEach { model ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "${model.entry.name.ifBlank { model.entry.id }} v${model.entry.version}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            "${model.entry.task} · ${formatBytes(model.sizeBytes)} · ${model.entry.license}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = {
                        manager.delete(model)
                        installed = manager.installedModels()
                        message = "Đã xóa model ${model.entry.id}."
                    }) {
                        Icon(
                            Icons.Outlined.DeleteOutline, contentDescription = "Xóa model",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
