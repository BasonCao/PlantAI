package com.basoncao.plantai.feature.update

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.basoncao.plantai.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Holds the self-update state for the whole app so the Home banner and the
 * Settings section always agree. Created once in MainActivity.
 */
class UpdateController(context: Context) {
    private val updater = AppUpdater(context.applicationContext)

    var state: UpdateState by mutableStateOf(UpdateState.Idle)
        private set

    /** Silent check on launch: only an available update changes the UI. */
    fun checkSilently(scope: CoroutineScope) {
        if (state != UpdateState.Idle) return
        scope.launch {
            updater.checkLatest()
                .onSuccess { release ->
                    if (release != null) state = UpdateState.Available(release)
                }
                .onFailure { /* stay silent; Settings shows errors on demand */ }
        }
    }

    fun check(scope: CoroutineScope) {
        if (state is UpdateState.Checking || state is UpdateState.Downloading) return
        state = UpdateState.Checking
        scope.launch {
            updater.checkLatest()
                .onSuccess { release ->
                    state = if (release == null) {
                        UpdateState.UpToDate(BuildConfig.VERSION_NAME)
                    } else {
                        UpdateState.Available(release)
                    }
                }
                .onFailure { error ->
                    com.basoncao.plantai.data.ErrorLog.logEvent(
                        "Cập nhật",
                        error.message ?: "Không kiểm tra được cập nhật."
                    )
                    state = UpdateState.Error(
                        error.message ?: "Không kiểm tra được cập nhật."
                    )
                }
        }
    }

    fun downloadAndInstall(scope: CoroutineScope) {
        val release = when (val current = state) {
            is UpdateState.Available -> current.release
            is UpdateState.ReadyToInstall -> {
                install(current.release, current.file, current.checksumVerified)
                return
            }
            is UpdateState.NeedsInstallPermission -> {
                install(current.release, current.file, current.checksumVerified)
                return
            }
            else -> return
        }
        state = UpdateState.Downloading(release, 0f)
        scope.launch {
            updater.download(release) { progress ->
                state = UpdateState.Downloading(release, progress)
            }.onSuccess { (file, verified) ->
                install(release, file, verified)
            }.onFailure { error ->
                com.basoncao.plantai.data.ErrorLog.logEvent(
                    "Cập nhật",
                    error.message ?: "Tải bản cập nhật thất bại."
                )
                state = UpdateState.Error(
                    error.message ?: "Tải bản cập nhật thất bại."
                )
            }
        }
    }

    private fun install(
        release: ReleaseInfo,
        file: java.io.File,
        checksumVerified: Boolean
    ) {
        if (!updater.canInstallPackages()) {
            state = UpdateState.NeedsInstallPermission(release, file, checksumVerified)
            return
        }
        state = UpdateState.ReadyToInstall(release, file, checksumVerified)
        runCatching { updater.install(file) }
            .onFailure { error ->
                com.basoncao.plantai.data.ErrorLog.logEvent(
                    "Cập nhật",
                    "Không mở được trình cài đặt: ${error.message ?: "lỗi không rõ"}"
                )
                state = UpdateState.Error(
                    "Không mở được trình cài đặt: ${error.message ?: "lỗi không rõ"}"
                )
            }
    }

    fun openInstallPermissionSettings() = updater.openInstallPermissionSettings()
}

/** Light banner on Home, shown only when a newer release exists. */
@Composable
fun UpdateBanner(
    state: UpdateState,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val release = when (state) {
        is UpdateState.Available -> state.release
        is UpdateState.Downloading -> state.release
        is UpdateState.ReadyToInstall -> state.release
        is UpdateState.NeedsInstallPermission -> state.release
        else -> return
    }
    Card(
        onClick = onOpenSettings,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        )
    ) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                Icons.Outlined.SystemUpdate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Column(Modifier.weight(1f)) {
                Text(
                    "Có bản PlantAI mới: ${release.tag}",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    "Bấm để tải và cài đặt trực tiếp, không cần gỡ bản cũ.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** Full update controls for Settings / About. */
@Composable
fun UpdateSection(
    controller: UpdateController,
    scope: CoroutineScope,
    modifier: Modifier = Modifier
) {
    val state = controller.state
    Card(
        modifier = modifier.fillMaxWidth(),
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
                    Icons.Outlined.SystemUpdate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Text("Cập nhật ứng dụng", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Bản hiện tại: ${BuildConfig.VERSION_NAME} " +
                            "(versionCode ${BuildConfig.VERSION_CODE})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            when (state) {
                UpdateState.Idle -> Text(
                    "PlantAI kiểm tra bản mới trên GitHub Releases của BasonCao/PlantAI.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                UpdateState.Checking -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(Modifier.size(18.dp))
                    Text("Đang kiểm tra bản mới trên GitHub…")
                }
                is UpdateState.UpToDate -> Text(
                    "Bạn đang dùng bản mới nhất (${state.latestTag}).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                is UpdateState.Available -> Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        "Có bản mới: ${state.release.tag}" +
                            if (state.release.apkSizeBytes > 0) {
                                " · ${state.release.apkSizeBytes / (1024 * 1024)} MB"
                            } else "",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (state.release.notes.isNotBlank()) {
                        Text(
                            state.release.notes.take(400),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                is UpdateState.Downloading -> Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LinearProgressIndicator(
                        progress = { state.progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "Đang tải bản ${state.release.tag}: " +
                            "${(state.progress * 100).toInt()}%",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                is UpdateState.ReadyToInstall -> Text(
                    "Đã tải bản ${state.release.tag}" +
                        if (state.checksumVerified) {
                            " và kiểm chứng SHA-256 khớp bản phát hành."
                        } else {
                            " (bản phát hành không kèm file SHA-256 để kiểm chứng)."
                        } +
                        " Nếu trình cài đặt chưa mở, hãy bấm Cài đặt.",
                    style = MaterialTheme.typography.bodyMedium
                )
                is UpdateState.NeedsInstallPermission -> Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Đã tải xong bản ${state.release.tag}, nhưng Android chưa cho " +
                            "PlantAI cài ứng dụng. Hãy bật quyền \"Cài ứng dụng " +
                            "không rõ nguồn gốc\" cho PlantAI rồi quay lại bấm Cài đặt.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedButton(
                        onClick = { controller.openInstallPermissionSettings() },
                        shape = RoundedCornerShape(999.dp)
                    ) { Text("Mở cài đặt quyền cài đặt") }
                }
                is UpdateState.Error -> Text(
                    state.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { controller.check(scope) },
                    enabled = state !is UpdateState.Checking &&
                        state !is UpdateState.Downloading,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.height(48.dp)
                ) { Text("Kiểm tra cập nhật") }
                val canInstall = state is UpdateState.Available ||
                    state is UpdateState.ReadyToInstall ||
                    state is UpdateState.NeedsInstallPermission
                if (canInstall) {
                    Button(
                        onClick = { controller.downloadAndInstall(scope) },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text(
                            if (state is UpdateState.Available) "Tải & cài đặt"
                            else "Cài đặt"
                        )
                    }
                }
            }
            Text(
                "Bản mới cài đè trực tiếp khi cùng khóa ký cố định và versionCode " +
                    "cao hơn bản hiện tại; dữ liệu vườn và lịch sử được giữ nguyên.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
