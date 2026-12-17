package com.basoncao.plantai.feature.identification

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.basoncao.plantai.ui.components.BotanicalArt
import com.basoncao.plantai.ui.components.ChipRow
import com.basoncao.plantai.ui.components.ComingSoonTag
import com.basoncao.plantai.ui.components.ScreenTitle

@Composable
fun IdentifyScreen(modifier: Modifier = Modifier) {
    var organIndex by rememberSaveable { mutableIntStateOf(0) }
    val organs = listOf("Lá", "Hoa", "Quả", "Vỏ / thân", "Toàn cây")

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            ScreenTitle(
                title = "Nhận diện cây",
                subtitle = "Chụp hoặc chọn một ảnh rõ nét, ưu tiên một bộ phận cây ở khoảng cách gần."
            )
        }

        item {
            BotanicalArt(
                Modifier.fillMaxWidth().height(300.dp)
                    .clip(RoundedCornerShape(24.dp))
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Bộ phận chụp", style = MaterialTheme.typography.titleMedium)
                ChipRow(
                    options = organs,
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
                    GuideRow(Icons.Outlined.WbSunny, "Ánh sáng tự nhiên",
                        "Chụp ngoài trời hoặc gần cửa sổ, tránh bóng đổ gắt.")
                    GuideRow(Icons.Outlined.CenterFocusStrong, "Một bộ phận rõ nét",
                        "Đưa lá, hoa hoặc quả chiếm phần lớn khung hình.")
                    GuideRow(Icons.Outlined.PhotoCamera, "Tránh nền rối",
                        "Nền đơn giản giúp AI tách cây khỏi xung quanh tốt hơn.")
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = {},
                    enabled = false,
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Outlined.PhotoCamera, contentDescription = null,
                        modifier = Modifier.size(20.dp))
                    Text("  Chụp ảnh")
                }
                OutlinedButton(
                    onClick = {},
                    enabled = false,
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Outlined.PhotoLibrary, contentDescription = null,
                        modifier = Modifier.size(20.dp))
                    Text("  Chọn từ thư viện")
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ComingSoonTag()
                    Text(
                        "Camera, thư viện ảnh và AI nhận diện sẽ được kết nối ở milestone tiếp theo. PlantAI không tạo kết quả giả khi chưa có dữ liệu thật.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun GuideRow(icon: ImageVector, title: String, subtitle: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(icon, contentDescription = null,
            tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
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
