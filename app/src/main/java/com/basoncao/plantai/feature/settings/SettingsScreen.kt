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
import androidx.compose.material.icons.outlined.SmartToy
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
import com.basoncao.plantai.ui.components.ComingSoonTag
import com.basoncao.plantai.ui.components.InfoDialog
import com.basoncao.plantai.ui.components.ScreenTitle
import com.basoncao.plantai.ui.components.SectionHeader
import kotlinx.coroutines.launch

private data class DialogContent(val title: String, val body: String)

@Composable
fun SettingsScreen(
    settingsStore: SettingsStore,
    darkTheme: Boolean,
    onDarkThemeChange: (Boolean) -> Unit,
    onHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val settings by settingsStore.settings.collectAsState(initial = AppSettings())
    var dialog by remember { mutableStateOf<DialogContent?>(null) }
    var keyInput by remember { mutableStateOf("") }
    var manifestInput by remember(settings.modelManifestUrl) {
        mutableStateOf(settings.modelManifestUrl)
    }
    val scope = rememberCoroutineScope()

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
                            onCheckedChange = { enabled ->
                                scope.launch { settingsStore.setCareNotifications(enabled) }
                            }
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
                            shape = RoundedCornerShape(14.dp)
                        ) { Text("Lưu key") }
                        if (settings.hasPlantNetKey) {
                            OutlinedButton(
                                onClick = { scope.launch { settingsStore.setPlantNetKey("") } },
                                shape = RoundedCornerShape(14.dp)
                            ) { Text("Xóa key") }
                        }
                    }
                    Text(
                        "Tạo key miễn phí tại my.plantnet.org. Key chỉ nằm trên thiết bị của bạn, không đưa vào mã nguồn hay bản sao lưu.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item { SectionHeader(title = "AI & Models") }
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
                            Icons.Outlined.SmartToy, contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                "Model AI offline",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                "Tải theo yêu cầu từ manifest, kiểm tra SHA-256 và giấy phép",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    OutlinedTextField(
                        value = manifestInput,
                        onValueChange = { manifestInput = it },
                        label = { Text("URL manifest model (JSON)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            scope.launch { settingsStore.setModelManifestUrl(manifestInput) }
                        },
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("Lưu URL manifest") }
                }
            }
        }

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
                    "Xuất vườn cây, lịch sử và yêu thích",
                    trailing = { ComingSoonTag() }
                )
                Divider()
                SettingRow(
                    Icons.Outlined.Restore, "Khôi phục dữ liệu",
                    "Nhập từ bản sao lưu JSON",
                    trailing = { ComingSoonTag() }
                )
            }
        }

        item { SectionHeader(title = "About") }
        item {
            SettingsGroup {
                SettingRow(
                    Icons.Outlined.Info, "Phiên bản ứng dụng", BuildConfig.VERSION_NAME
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
