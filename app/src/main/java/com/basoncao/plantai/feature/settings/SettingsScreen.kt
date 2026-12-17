package com.basoncao.plantai.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.basoncao.plantai.BuildConfig
import com.basoncao.plantai.data.AppSettings
import com.basoncao.plantai.data.SettingsStore
import com.basoncao.plantai.ui.components.InfoDialog
import com.basoncao.plantai.ui.components.ScreenTitle
import com.basoncao.plantai.ui.components.SectionHeader
import com.basoncao.plantai.feature.update.UpdateController
import com.basoncao.plantai.feature.update.UpdateSection
import kotlinx.coroutines.launch

private data class DialogContent(val title: String, val body: String)

@Composable
fun SettingsScreen(
    settingsStore: SettingsStore,
    repository: com.basoncao.plantai.data.PlantRepository,
    darkTheme: Boolean,
    onDarkThemeChange: (Boolean) -> Unit,
    onHistory: () -> Unit,
    updateController: UpdateController? = null,
    onReplayOnboarding: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val settings by settingsStore.settings.collectAsState(initial = AppSettings())
    var dialog by remember { mutableStateOf<DialogContent?>(null) }
    var keyInput by remember { mutableStateOf("") }
    var proxyInput by remember(settings.plantNetProxyUrl) {
        mutableStateOf(settings.plantNetProxyUrl)
    }
    val scope = rememberCoroutineScope()
    val notificationPermission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { }
    val backupManager = remember { com.basoncao.plantai.data.BackupManager(repository) }
    val context = androidx.compose.ui.platform.LocalContext.current
    var backupMessage by remember { mutableStateOf<String?>(null) }
    val exportLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val text = backupManager.exportJson(
                        repository.identificationsSnapshot(),
                        repository.gardenSnapshot(),
                        repository.favoritesSnapshot()
                    )
                    context.contentResolver.openOutputStream(uri)?.use {
                        it.write(text.toByteArray(Charsets.UTF_8))
                    } ?: error("Không mở được file đích.")
                }.onSuccess {
                    backupMessage = "Đã xuất bản sao lưu JSON (không kèm API key)."
                }.onFailure {
                    backupMessage = "Sao lưu thất bại: ${it.message ?: "lỗi không rõ"}"
                }
            }
        }
    }
    val importLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val text = context.contentResolver.openInputStream(uri)
                        ?.use { it.readBytes().toString(Charsets.UTF_8) }
                        ?: error("Không đọc được file sao lưu.")
                    backupManager.importJson(text)
                }.onSuccess { (ids, plants, favs) ->
                    backupMessage =
                        "Đã khôi phục: $ids lịch sử, $plants cây vườn, $favs yêu thích."
                }.onFailure {
                    backupMessage = "Khôi phục thất bại: ${it.message ?: "lỗi không rõ"}"
                }
            }
        }
    }
    fun setCareNotifications(enabled: Boolean) {
        if (enabled && android.os.Build.VERSION.SDK_INT >= 33) {
            notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        scope.launch { settingsStore.setCareNotifications(enabled) }
    }

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            ScreenTitle(
                title = "Settings",
                subtitle = "Tùy chỉnh giao diện, nhận diện, model AI và dữ liệu."
            )
        }

        item { SectionHeader(title = "General") }
        item {
            SettingsGroup {
                SettingRow(
                    Icons.Outlined.Language, "Ngôn ngữ", "Tiếng Việt",
                    onClick = {
                        dialog = DialogContent(
                            "Ngôn ngữ",
                            "PlantAI hiện hỗ trợ tiếng Việt. Các ngôn ngữ khác sẽ được bổ sung sau."
                        )
                    }
                )
                Divider()
                SettingRow(
                    Icons.Outlined.DarkMode, "Giao diện tối",
                    if (darkTheme) "Đang bật" else "Đang tắt",
                    trailing = {
                        Switch(checked = darkTheme, onCheckedChange = onDarkThemeChange)
                    }
                )
                Divider()
                SettingRow(
                    Icons.Outlined.NotificationsNone, "Nhắc chăm sóc cây",
                    if (settings.careNotifications) "Đang bật" else "Đang tắt",
                    trailing = {
                        Switch(
                            checked = settings.careNotifications,
                            onCheckedChange = { enabled -> setCareNotifications(enabled) }
                        )
                    }
                )
            }
        }

        item { SectionHeader(title = "Nhận diện Pl@ntNet") }
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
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
                            Icons.Outlined.Key, contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text("API key của bạn", style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (settings.hasPlantNetKey)
                                    "Đã lưu trên thiết bị (mã hóa bằng Android Keystore)"
                                else
                                    "Chưa có key — nhận diện trực tuyến chưa hoạt động",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    OutlinedTextField(
                        value = keyInput,
                        onValueChange = { keyInput = it },
                        label = { Text("Dán API key Pl@ntNet") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            enabled = keyInput.isNotBlank(),
                            onClick = {
                                scope.launch {
                                    settingsStore.setPlantNetKey(keyInput)
                                    keyInput = ""
                                }
                            },
                            shape = RoundedCornerShape(999.dp)
                        ) { Text("Lưu key") }
                        if (settings.hasPlantNetKey) {
                            OutlinedButton(
                                onClick = { scope.launch { settingsStore.setPlantNetKey("") } },
                                shape = RoundedCornerShape(999.dp)
                            ) { Text("Xóa key") }
                        }
                    }
                    OutlinedTextField(
                        value = proxyInput,
                        onValueChange = { proxyInput = it },
                        label = { Text("URL máy chủ nhận diện mặc định (Worker)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = {
                            scope.launch { settingsStore.setPlantNetProxyUrl(proxyInput) }
                        },
                        shape = RoundedCornerShape(999.dp)
                    ) { Text("Lưu URL máy chủ") }
                    Text(
                        "Nếu chưa nhập key riêng, PlantAI gọi qua máy chủ mặc định này (key nằm phía máy chủ). Máy chủ chưa triển khai thì hãy nhập key riêng. Tạo key miễn phí tại my.plantnet.org; key chỉ nằm trên thiết bị của bạn, không đưa vào mã nguồn hay bản sao lưu.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item { SectionHeader(title = "AI & Models") }
        item { com.basoncao.plantai.ai.ModelManagerSection(settingsStore) }

        item { SectionHeader(title = "Data") }
        item {
            SettingsGroup {
                SettingRow(
                    Icons.Outlined.History, "Lịch sử nhận diện",
                    "Kết quả đã lưu trên thiết bị", onClick = onHistory
                )
                Divider()
                SettingRow(
                    Icons.Outlined.Backup, "Sao lưu dữ liệu",
                    backupMessage ?: "Xuất JSON vườn cây, lịch sử và yêu thích (không kèm API key)",
                    onClick = { exportLauncher.launch("plantai-backup.json") }
                )
                Divider()
                SettingRow(
                    Icons.Outlined.Restore, "Khôi phục dữ liệu",
                    "Nhập và gộp từ bản sao lưu JSON",
                    onClick = {
                        importLauncher.launch(arrayOf("application/json", "text/plain"))
                    }
                )
            }
        }

        item { SectionHeader(title = "Cập nhật") }
        if (updateController != null) {
            item { UpdateSection(controller = updateController, scope = scope) }
        }

        item { SectionHeader(title = "About") }
        item {
            SettingsGroup {
                SettingRow(
                    Icons.Outlined.Info, "Phiên bản ứng dụng",
                    "${BuildConfig.VERSION_NAME} (versionCode ${BuildConfig.VERSION_CODE})"
                )
                Divider()
                SettingRow(
                    Icons.Outlined.PlayCircleOutline, "Xem lại giới thiệu",
                    "Màn chào Plant identification / care / disease check",
                    onClick = onReplayOnboarding
                )
                Divider()
                SettingRow(
                    Icons.Outlined.Description, "Giấy phép mã nguồn", "Apache License 2.0",
                    onClick = {
                        dialog = DialogContent(
                            "Giấy phép mã nguồn",
                            "Mã nguồn gốc của PlantAI được phát hành theo Apache License 2.0. Thư viện, dữ liệu, hình ảnh và model của bên thứ ba tuân theo giấy phép riêng của chúng."
                        )
                    }
                )
                Divider()
                SettingRow(
                    Icons.Outlined.Lock, "Chính sách quyền riêng tư",
                    "Ảnh chỉ tải lên khi bạn chủ động nhận diện",
                    onClick = {
                        dialog = DialogContent(
                            "Chính sách quyền riêng tư",
                            "PlantAI không yêu cầu tài khoản cho các tính năng cục bộ. Ảnh cây chỉ được tải lên khi bạn chủ động bắt đầu nhận diện trực tuyến, và ứng dụng cho biết nhà cung cấp nào nhận ảnh. API key được mã hóa bằng Android Keystore và không nằm trong bản sao lưu."
                        )
                    }
                )
            }
        }
    }

    dialog?.let { InfoDialog(it.title, it.body) { dialog = null } }
}

@Composable
private fun SettingsGroup(content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(vertical = 6.dp)) { content() }
    }
}

@Composable
private fun Divider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 64.dp),
        color = MaterialTheme.colorScheme.outline
    )
}

@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        Modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            icon, contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp)
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        trailing?.invoke()
    }
}
