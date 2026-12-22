package com.basoncao.plantai.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Share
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.basoncao.plantai.BuildConfig
import com.basoncao.plantai.data.AppSettings
import com.basoncao.plantai.data.ErrorLog
import com.basoncao.plantai.data.KeyStatus
import com.basoncao.plantai.data.KeyStatusKind
import com.basoncao.plantai.data.KeyStatusLogic
import com.basoncao.plantai.data.SettingsStore
import com.basoncao.plantai.ui.components.ApiKeyGuideBlock
import com.basoncao.plantai.ui.components.ApiKeyLinks
import com.basoncao.plantai.ui.components.InfoDialog
import com.basoncao.plantai.ui.components.openExternalUrl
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
    // Never rememberSaveable: API keys must not enter saved state.
    var geminiKeyInput by remember { mutableStateOf("") }
    var perenualKeyInput by remember { mutableStateOf("") }
    var proxyInput by rememberSaveable(settings.plantNetProxyUrl) {
        mutableStateOf(settings.plantNetProxyUrl)
    }
    val scope = rememberCoroutineScope()
    val notificationPermission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { }
    val backupManager = remember { com.basoncao.plantai.data.BackupManager(repository) }
    val context = androidx.compose.ui.platform.LocalContext.current
    var backupMessage by rememberSaveable { mutableStateOf<String?>(null) }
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
        state = rememberLazyListState(),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            ScreenTitle(
                title = "Cài đặt",
                subtitle = "Tùy chỉnh giao diện, nhận diện, mô hình AI và dữ liệu."
            )
        }

        item { SectionHeader(title = "Chung") }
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


        item { SectionHeader(title = "Hướng dẫn lấy API key") }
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
                    Text(
                        "PlantAI dùng API key miễn phí của chính bạn cho " +
                            "ba dịch vụ dưới đây. Key được mã hóa bằng " +
                            "Android Keystore và chỉ nằm trên thiết bị " +
                            "này: không đưa vào mã nguồn, bản sao lưu " +
                            "hay gửi qua chat. Bấm nút để mở trang lấy " +
                            "key chính thức, tạo key rồi dán vào mục " +
                            "tương ứng ngay bên dưới.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    ApiKeySummaryRow(
                        service = "Pl@ntNet — nhận diện cây từ ảnh",
                        status = KeyStatusLogic.summary(
                            keyCount =
                                if (settings.hasPlantNetKey) 1 else 0,
                            statuses =
                                listOf(settings.plantNetKeyStatus),
                            emptyText = "Chưa nhập key (hoặc dùng " +
                                "máy chủ mặc định)"
                        ),
                        statusIsError = settings.hasPlantNetKey &&
                            KeyStatusLogic.hasError(
                                listOf(settings.plantNetKeyStatus)
                            ),
                        buttonLabel = "Lấy key Pl@ntNet",
                        url = ApiKeyLinks.PLANTNET
                    )
                    ApiKeySummaryRow(
                        service = "Gemini — dịch bài tiếng Anh sang tiếng Việt",
                        status = KeyStatusLogic.summary(
                            keyCount = settings.geminiKeyMasks.size,
                            statuses = settings.geminiKeyStatuses,
                            emptyText = "Chưa nhập key"
                        ),
                        statusIsError = KeyStatusLogic.hasError(
                            settings.geminiKeyStatuses
                        ),
                        buttonLabel = "Lấy key Gemini",
                        url = ApiKeyLinks.GEMINI
                    )
                    ApiKeySummaryRow(
                        service = "Perenual — dữ liệu chăm sóc cây",
                        status = KeyStatusLogic.summary(
                            keyCount =
                                if (settings.perenualKeyMask != null) 1
                                else 0,
                            statuses =
                                listOf(settings.perenualKeyStatus),
                            emptyText = "Chưa nhập key"
                        ),
                        statusIsError =
                            settings.perenualKeyMask != null &&
                                KeyStatusLogic.hasError(
                                    listOf(settings.perenualKeyStatus)
                                ),
                        buttonLabel = "Lấy key Perenual",
                        url = ApiKeyLinks.PERENUAL_SIGNUP
                    )
                }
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
                    settings.plantNetKeyMask?.let { mask ->
                        SavedKeyRow(
                            index = 0,
                            mask = mask,
                            status = settings.plantNetKeyStatus,
                            onDelete = {
                                scope.launch {
                                    settingsStore.setPlantNetKey("")
                                }
                            }
                        )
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
                        "Nếu chưa nhập key riêng, PlantAI gọi qua máy chủ mặc định này (key nằm phía máy chủ). Máy chủ chưa triển khai thì hãy nhập key riêng ở trên.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    ApiKeyGuideBlock(
                        buttonLabel = "Mở trang lấy key Pl@ntNet",
                        url = ApiKeyLinks.PLANTNET,
                        steps = listOf(
                            "Bấm nút bên trái để mở my.plantnet.org, " +
                                "đăng ký tài khoản miễn phí và xác " +
                                "nhận email.",
                            "Đăng nhập rồi vào mục cài đặt API key " +
                                "(trang sẽ mở đúng chỗ này).",
                            "Bấm tạo/hiện API key, sao chép key.",
                            "Quay lại PlantAI, dán key vào ô ở trên " +
                                "và bấm Lưu key."
                        ),
                        note = "Gói miễn phí: 500 lượt nhận diện/ngày. " +
                            "Key lưu mã hóa trên máy này; đừng chia " +
                            "sẻ key hay gửi key qua chat."
                    )
                }
            }
        }


        item { SectionHeader(title = "Dịch tiếng Việt (Gemini)") }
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
                            Icons.Outlined.Language, contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                "API key Gemini của bạn",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                if (settings.geminiKeyMasks.isEmpty())
                                    "Chưa có key — chưa dịch được bài tiếng Anh"
                                else
                                    "Đã lưu ${settings.geminiKeyMasks.size} key " +
                                        "(mã hóa bằng Android Keystore)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    settings.geminiKeyMasks.forEachIndexed { index, mask ->
                        SavedKeyRow(
                            index = index,
                            mask = mask,
                            status = settings.geminiKeyStatuses
                                .getOrElse(index) { KeyStatus() },
                            onDelete = {
                                scope.launch {
                                    settingsStore.removeGeminiKey(index)
                                }
                            }
                        )
                    }
                    OutlinedTextField(
                        value = geminiKeyInput,
                        onValueChange = { geminiKeyInput = it },
                        label = { Text("Dán API key Gemini") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        enabled = geminiKeyInput.isNotBlank(),
                        onClick = {
                            scope.launch {
                                settingsStore.addGeminiKey(geminiKeyInput)
                                geminiKeyInput = ""
                            }
                        },
                        shape = RoundedCornerShape(999.dp)
                    ) { Text("Thêm key") }
                    ApiKeyGuideBlock(
                        buttonLabel = "Mở trang lấy key Gemini",
                        url = ApiKeyLinks.GEMINI,
                        steps = listOf(
                            "Bấm nút bên trái để mở Google AI Studio " +
                                "(aistudio.google.com/apikey) và đăng " +
                                "nhập tài khoản Google.",
                            "Chấp nhận điều khoản nếu được hỏi; người " +
                                "dùng mới được tạo sẵn dự án và key.",
                            "Bấm Create API key, chọn dự án, rồi sao " +
                                "chép key.",
                            "Quay lại PlantAI, dán key vào ô ở trên " +
                                "và bấm Thêm key. Có thể thêm nhiều " +
                                "key, app sẽ thử lần lượt."
                        ),
                        note = "Hạn mức miễn phí của Gemini Flash-Lite " +
                            "tính theo dự án và có thể thay đổi theo " +
                            "chính sách của Google: nhiều key trong " +
                            "cùng một dự án dùng chung hạn mức, nên " +
                            "hãy dùng key từ các dự án khác nhau mới " +
                            "tăng được lượt dịch. Key lưu mã hóa trên " +
                            "máy này; đừng chia sẻ key hay gửi key " +
                            "qua chat."
                    )
                }
            }
        }


        item { SectionHeader(title = "Chăm sóc cây (Perenual)") }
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
                            Text(
                                "API key Perenual của bạn",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                settings.perenualKeyMask?.let {
                                    "Đã lưu key $it (mã hóa bằng " +
                                        "Android Keystore)"
                                } ?: "Chưa có key — chưa có dữ liệu " +
                                    "chăm sóc ánh sáng, tưới nước, đất",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme
                                    .onSurfaceVariant
                            )
                        }
                    }
                    settings.perenualKeyMask?.let { mask ->
                        SavedKeyRow(
                            index = 0,
                            mask = mask,
                            status = settings.perenualKeyStatus,
                            onDelete = {
                                scope.launch {
                                    settingsStore.setPerenualKey("")
                                }
                            }
                        )
                    }
                    OutlinedTextField(
                        value = perenualKeyInput,
                        onValueChange = { perenualKeyInput = it },
                        label = { Text("Dán API key Perenual") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            enabled = perenualKeyInput.isNotBlank(),
                            onClick = {
                                scope.launch {
                                    settingsStore.setPerenualKey(
                                        perenualKeyInput
                                    )
                                    perenualKeyInput = ""
                                }
                            },
                            shape = RoundedCornerShape(999.dp)
                        ) { Text("Lưu key") }
                    }
                    ApiKeyGuideBlock(
                        buttonLabel = "Mở trang lấy key Perenual",
                        url = ApiKeyLinks.PERENUAL_SIGNUP,
                        steps = listOf(
                            "Bấm nút bên trái để mở trang gói dịch vụ " +
                                "của Perenual, chọn gói Personal " +
                                "(Free) và bấm Sign Up.",
                            "Đăng ký tài khoản miễn phí và đăng nhập.",
                            "Vào trang tài liệu API " +
                                "(perenual.com/docs/api) hoặc trang " +
                                "tài khoản để xem/sao chép API key " +
                                "của bạn.",
                            "Quay lại PlantAI, dán key vào ô ở trên " +
                                "và bấm Lưu key."
                        ),
                        note = "Gói miễn phí: 100 lượt/ngày, chỉ dùng " +
                            "cá nhân; dùng thương mại cần gói trả " +
                            "phí của Perenual. Mỗi loài xem chi tiết " +
                            "tốn khoảng 2 lượt, hướng dẫn dài tốn " +
                            "thêm 1 lượt khi bấm xem. Key lưu mã hóa " +
                            "trên máy này; đừng chia sẻ key hay gửi " +
                            "key qua chat."
                    )
                }
            }
        }

        item { SectionHeader(title = "AI và mô hình") }
        item { com.basoncao.plantai.ai.ModelManagerSection(settingsStore) }

        item { SectionHeader(title = "Dữ liệu") }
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

        item { SectionHeader(title = "Nhật ký lỗi") }
        item { ErrorLogSection() }

        item { SectionHeader(title = "Giới thiệu") }
        item {
            SettingsGroup {
                SettingRow(
                    Icons.Outlined.Info, "Phiên bản ứng dụng",
                    "${BuildConfig.VERSION_NAME} (versionCode ${BuildConfig.VERSION_CODE})"
                )
                Divider()
                SettingRow(
                    Icons.Outlined.PlayCircleOutline, "Xem lại giới thiệu",
                    "Màn chào nhận diện / chăm sóc / kiểm tra bệnh",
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

@Composable
private fun ApiKeySummaryRow(
    service: String,
    status: String,
    buttonLabel: String,
    url: String,
    statusIsError: Boolean = false
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(service, style = MaterialTheme.typography.titleSmall)
            Text(
                status,
                style = MaterialTheme.typography.bodySmall,
                color = if (statusIsError) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
        OutlinedButton(
            onClick = { openExternalUrl(context, url) },
            shape = RoundedCornerShape(999.dp)
        ) { Text(buttonLabel) }
    }
}


/** "HH:mm dd/MM" for key-status timestamps. */
private fun formatKeyStatusTime(atMillis: Long): String =
    java.text.SimpleDateFormat(
        "HH:mm dd/MM", java.util.Locale("vi", "VN")
    ).format(java.util.Date(atMillis))

/**
 * One saved API key: masked label (never the full key), its last
 * health status with time, and a per-key delete button.
 */
@Composable
private fun SavedKeyRow(
    index: Int,
    mask: String,
    status: KeyStatus,
    onDelete: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                "Key ${index + 1}: $mask",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                KeyStatusLogic.label(status, ::formatKeyStatusTime),
                style = MaterialTheme.typography.bodySmall,
                color = when (status.kind) {
                    KeyStatusKind.OK ->
                        MaterialTheme.colorScheme.primary
                    KeyStatusKind.RATE_LIMITED,
                    KeyStatusKind.INVALID ->
                        MaterialTheme.colorScheme.error
                    KeyStatusKind.NETWORK,
                    KeyStatusKind.SERVER,
                    KeyStatusKind.OTHER ->
                        MaterialTheme.colorScheme.tertiary
                    KeyStatusKind.UNUSED ->
                        MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
        OutlinedButton(
            onClick = onDelete,
            shape = RoundedCornerShape(999.dp)
        ) { Text("Xóa") }
    }
}

@Composable
private fun ErrorLogSection() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var refreshTick by remember { mutableStateOf(0) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val logText = remember(refreshTick, expanded) {
        if (expanded) ErrorLog.readRecent() else ""
    }
    val hasLogs = remember(refreshTick) { ErrorLog.hasLogs() }
    SettingsGroup {
        Column(
            Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Icon(
                    Icons.Outlined.BugReport, contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        "Nhật ký lỗi",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        when {
                            ErrorLog.hadCrashLastRun ->
                                "Lần trước app đã gặp lỗi. Mở nhật ký và " +
                                    "chia sẻ để được hỗ trợ sửa."
                            hasLogs ->
                                "Có lỗi đã ghi trên máy này."
                            else ->
                                "Chưa ghi lỗi nào. App tự ghi khi bị " +
                                    "văng hoặc gặp lỗi quan trọng."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (ErrorLog.hadCrashLastRun) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
            Text(
                "Nhật ký chỉ nằm trên máy này, không kèm API key và " +
                    "không tự gửi đi đâu. Chỉ chia sẻ khi bạn bấm nút.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        expanded = !expanded
                        if (expanded) ErrorLog.acknowledgeCrash()
                        refreshTick++
                    },
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(if (expanded) "Thu gọn" else "Xem nhật ký")
                }
                OutlinedButton(
                    onClick = {
                        val text = ErrorLog.readRecent()
                        if (text.isBlank()) {
                            message = "Chưa có nhật ký để sao chép."
                        } else {
                            clipboard.setText(AnnotatedString(text))
                            message = "Đã sao chép nhật ký lỗi."
                        }
                    },
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Icon(
                        Icons.Outlined.ContentCopy, contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(" Sao chép")
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        val file = ErrorLog.exportFile()
                        if (file == null) {
                            message = "Chưa có nhật ký để chia sẻ."
                        } else {
                            runCatching {
                                val uri = androidx.core.content.FileProvider
                                    .getUriForFile(
                                        context,
                                        context.packageName + ".fileprovider",
                                        file
                                    )
                                val intent = android.content.Intent(
                                    android.content.Intent.ACTION_SEND
                                ).apply {
                                    type = "text/plain"
                                    putExtra(
                                        android.content.Intent.EXTRA_STREAM, uri
                                    )
                                    putExtra(
                                        android.content.Intent.EXTRA_SUBJECT,
                                        "Nhật ký lỗi PlantAI"
                                    )
                                    addFlags(
                                        android.content.Intent
                                            .FLAG_GRANT_READ_URI_PERMISSION
                                    )
                                }
                                context.startActivity(
                                    android.content.Intent.createChooser(
                                        intent, "Chia sẻ nhật ký lỗi"
                                    )
                                )
                            }.onFailure {
                                message = "Không mở được chia sẻ: " +
                                    (it.message ?: "lỗi không rõ")
                            }
                        }
                    },
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Icon(
                        Icons.Outlined.Share, contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(" Chia sẻ nhật ký")
                }
                OutlinedButton(
                    onClick = {
                        ErrorLog.clear()
                        expanded = false
                        refreshTick++
                        message = "Đã xóa nhật ký lỗi."
                    },
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Icon(
                        Icons.Outlined.Delete, contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(" Xóa")
                }
            }
            message?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (expanded) {
                Text(
                    logText.ifBlank { "Nhật ký trống." },
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace
                    ),
                    modifier = Modifier.fillMaxWidth()
                        .height(320.dp)
                        .verticalScroll(rememberScrollState())
                        .horizontalScroll(rememberScrollState())
                )
            }
        }
    }
}
