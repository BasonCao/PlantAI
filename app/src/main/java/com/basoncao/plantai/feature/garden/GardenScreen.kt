package com.basoncao.plantai.feature.garden

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.Yard
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.basoncao.plantai.data.CareTaskEntity
import com.basoncao.plantai.feature.encyclopedia.VietnameseNames
import com.basoncao.plantai.data.GardenPlantEntity
import com.basoncao.plantai.data.PlantRepository
import com.basoncao.plantai.feature.care.CareScheduler
import com.basoncao.plantai.ui.components.BotanicalArt
import com.basoncao.plantai.ui.components.ChipRow
import com.basoncao.plantai.ui.components.EmptyStateCard
import com.basoncao.plantai.ui.components.LazyKeys
import com.basoncao.plantai.ui.components.ScreenTitle
import com.basoncao.plantai.ui.theme.ScientificNameStyle
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@Composable
fun GardenScreen(
    repository: PlantRepository,
    onOpenSpecies: (String?, Long?) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val plants by repository.gardenPlants.collectAsState(initial = emptyList())
    val tasks by repository.pendingCareTasks.collectAsState(initial = emptyList())
    var filterIndex by rememberSaveable { mutableIntStateOf(0) }
    var showAdd by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    val scope = rememberCoroutineScope()
    val now = System.currentTimeMillis()
    val dueTasks = tasks.filter { it.dueAt <= now }
    val visiblePlants = if (filterIndex == 1) {
        val duePlantIds = dueTasks.map { it.plantId }.toSet()
        plants.filter { it.id in duePlantIds }
    } else plants

    LazyColumn(
        state = rememberLazyListState(),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            ScreenTitle(
                title = "Vườn của tôi",
                subtitle = "Những cây bạn đang chăm sóc, kèm lịch tưới nước và bón phân."
            )
        }

        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(20.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Column(
                        Modifier.weight(1.1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("${plants.size} cây", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            "đang được chăm sóc trong vườn của bạn",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            if (dueTasks.isEmpty()) "Không có việc chăm sóc đến hạn"
                            else "${dueTasks.size} việc chăm sóc đến hạn",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    BotanicalArt(
                        Modifier.weight(0.9f).height(130.dp).clip(RoundedCornerShape(20.dp))
                    )
                }
            }
        }

        item {
            ChipRow(
                options = listOf("Tất cả", "Nhắc việc"),
                selectedIndex = filterIndex,
                onSelect = { filterIndex = it }
            )
        }

        if (visiblePlants.isEmpty()) {
            item {
                BoxWithConstraints {
                    if (maxWidth >= 600.dp && filterIndex == 0) {
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            EmptyStateCard(
                                icon = Icons.Outlined.Yard,
                                title = "Vườn đang trống",
                                subtitle = "Thêm cây đầu tiên để bắt đầu theo dõi lịch chăm sóc.",
                                modifier = Modifier.weight(1f)
                            )
                            EmptyStateCard(
                                icon = Icons.Outlined.WaterDrop,
                                title = "Chưa có lịch chăm sóc",
                                subtitle = "Lịch tưới nước và bón phân sẽ hiện theo từng cây.",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    } else {
                        EmptyStateCard(
                            icon = Icons.Outlined.Yard,
                            title = if (filterIndex == 1) "Không có cây đến hạn chăm sóc"
                            else "Vườn đang trống",
                            subtitle = if (filterIndex == 1)
                                "Mọi cây đều đang đúng lịch. Việc đến hạn sẽ xuất hiện tại đây."
                            else
                                "Thêm cây đầu tiên, hoặc lưu cây từ kết quả nhận diện."
                        )
                    }
                }
            }
        } else {
            val plantKeys = LazyKeys.unique("garden-plant", visiblePlants.map { it.id })
            itemsIndexed(visiblePlants, key = { index, _ -> plantKeys[index] }) { _, plant ->
                PlantCard(
                    plant = plant,
                    onOpenDetail = {
                        onOpenSpecies(plant.scientificName ?: plant.name, null)
                    },
                    tasks = tasks.filter { it.plantId == plant.id },
                    onEdit = { editing = plant.id },
                    onDelete = { scope.launch { repository.deleteGardenPlant(plant) } },
                    onCompleteTask = { task ->
                        scope.launch { repository.completeCareTask(task, plant) }
                    }
                )
            }
        }

        item {
            Button(
                onClick = { showAdd = true },
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null)
                Text("  Thêm cây")
            }
        }
    }

    if (showAdd) {
        PlantEditorDialog(
            initial = null,
            onDismiss = { showAdd = false },
            onSave = { plant ->
                scope.launch { repository.addGardenPlant(plant) }
                showAdd = false
            }
        )
    }
    editing?.let { id ->
        plants.firstOrNull { it.id == id }?.let { plant ->
            PlantEditorDialog(
                initial = plant,
                onDismiss = { editing = null },
                onSave = { updated ->
                    scope.launch { repository.updateGardenPlant(updated) }
                    editing = null
                }
            )
        }
    }
}

@Composable
private fun PlantCard(
    plant: GardenPlantEntity,
    tasks: List<CareTaskEntity>,
    onOpenDetail: () -> Unit = {},
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onCompleteTask: (CareTaskEntity) -> Unit
) {
    val now = System.currentTimeMillis()
    Card(
        onClick = onOpenDetail,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(Modifier.weight(1f)) {
                    Text(plant.name, style = MaterialTheme.typography.titleLarge)
                    plant.scientificName?.let { scientific ->
                        VietnameseNames.fromDictionary(listOf(scientific))
                            ?.name
                            ?.takeIf { it != plant.name }
                            ?.let { vietnameseName ->
                                Text(
                                    vietnameseName,
                                    style = MaterialTheme.typography
                                        .titleMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                    }
                    plant.scientificName?.takeIf { it.isNotBlank() }?.let {
                        Text(
                            it, style = ScientificNameStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    plant.location?.takeIf { it.isNotBlank() }?.let {
                        Text(
                            it, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Outlined.DeleteOutline, contentDescription = "Xóa cây",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                "Thêm vào vườn: " + DateFormat.getDateInstance(DateFormat.MEDIUM)
                    .format(Date(plant.addedAt)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            tasks.sortedBy { it.dueAt }.forEach { task ->
                val days = CareScheduler.daysUntil(task.dueAt, now)
                val label = if (task.type == "water") "Tưới nước" else "Bón phân"
                val whenText = when {
                    days < 0 -> "quá hạn ${-days} ngày"
                    days == 0L -> "đến hạn hôm nay"
                    else -> "còn $days ngày"
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "$label · $whenText",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (task.dueAt <= now) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface
                    )
                    OutlinedButton(
                        onClick = { onCompleteTask(task) },
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("Đã chăm") }
                }
            }
            TextButton(onClick = onEdit) { Text("Chỉnh sửa") }
        }
    }
}

@Composable
private fun PlantEditorDialog(
    initial: GardenPlantEntity?,
    onDismiss: () -> Unit,
    onSave: (GardenPlantEntity) -> Unit
) {
    var name by rememberSaveable(initial?.id) { mutableStateOf(initial?.name ?: "") }
    var scientific by rememberSaveable(initial?.id) {
        mutableStateOf(initial?.scientificName ?: "")
    }
    var location by rememberSaveable(initial?.id) { mutableStateOf(initial?.location ?: "") }
    var waterDays by rememberSaveable(initial?.id) {
        mutableStateOf((initial?.waterIntervalDays ?: 3).toString())
    }
    var fertilizeDays by rememberSaveable(initial?.id) {
        mutableStateOf((initial?.fertilizeIntervalDays ?: 30).toString())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Thêm cây" else "Chỉnh sửa cây") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text("Tên cây *") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = scientific, onValueChange = { scientific = it },
                    label = { Text("Tên khoa học") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = location, onValueChange = { location = it },
                    label = { Text("Vị trí trồng") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = waterDays, onValueChange = { waterDays = it.filter(Char::isDigit) },
                        label = { Text("Tưới mỗi (ngày)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = fertilizeDays,
                        onValueChange = { fertilizeDays = it.filter(Char::isDigit) },
                        label = { Text("Bón mỗi (ngày)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    val base = initial ?: GardenPlantEntity(
                        name = name.trim(), addedAt = System.currentTimeMillis()
                    )
                    onSave(
                        base.copy(
                            name = name.trim(),
                            scientificName = scientific.trim().ifBlank { null },
                            location = location.trim().ifBlank { null },
                            waterIntervalDays = waterDays.toIntOrNull()?.coerceIn(1, 365) ?: 3,
                            fertilizeIntervalDays =
                                fertilizeDays.toIntOrNull()?.coerceIn(1, 365) ?: 30
                        )
                    )
                }
            ) { Text("Lưu") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } },
        shape = RoundedCornerShape(24.dp)
    )
}
