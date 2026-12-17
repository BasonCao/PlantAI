package com.basoncao.plantai.feature.encyclopedia

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.LocalFlorist
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.basoncao.plantai.ui.components.BotanicalArt
import com.basoncao.plantai.ui.components.ChipRow
import com.basoncao.plantai.ui.components.EmptyStateCard
import com.basoncao.plantai.ui.components.PlantSearchBar
import com.basoncao.plantai.ui.components.ScreenTitle
import com.basoncao.plantai.ui.components.SectionHeader

@Composable
fun ExploreScreen(
    repository: com.basoncao.plantai.data.PlantRepository,
    modifier: Modifier = Modifier
) {
    val favorites by repository.favorites.collectAsState(initial = emptyList())
    var query by rememberSaveable { mutableStateOf("") }
    var categoryIndex by rememberSaveable { mutableIntStateOf(0) }
    val categories = listOf(
        "Tất cả", "Cây trong nhà", "Hoa", "Cây ăn quả",
        "Sen đá & xương rồng", "Cây thuốc", "Cây bóng mát"
    )

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            ScreenTitle(
                title = "Explore",
                subtitle = "Bách khoa thực vật: tra cứu theo tên tiếng Việt, tên khoa học hoặc họ thực vật."
            )
        }

        item {
            PlantSearchBar(
                query = query,
                onQueryChange = { query = it },
                placeholder = "Tìm tên cây, tên khoa học…"
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = "Categories")
                ChipRow(
                    options = categories,
                    selectedIndex = categoryIndex,
                    onSelect = { categoryIndex = it },
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                )
            }
        }

        item { SectionHeader(title = "Plant of the Day") }
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            ) {
                Column {
                    BotanicalArt(Modifier.fillMaxWidth().height(190.dp))
                    Column(
                        Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Chưa có cây của ngày hôm nay",
                            style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Khi dữ liệu bách khoa được kết nối, mỗi ngày PlantAI sẽ giới thiệu một loài cây kèm ảnh thật và thông tin chăm sóc.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item { SectionHeader(title = "New Plants") }
        item {
            BoxWithConstraints {
                // Two-column grid area on wide / unfolded screens.
                if (maxWidth >= 600.dp) {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        EmptyStateCard(
                            icon = Icons.Outlined.LocalFlorist,
                            title = "Chưa có dữ liệu loài",
                            subtitle = "Danh sách cây mới sẽ tải từ nguồn dữ liệu hợp pháp.",
                            modifier = Modifier.weight(1f)
                        )
                        EmptyStateCard(
                            icon = Icons.Outlined.Explore,
                            title = "Popular Plants",
                            subtitle = "Cây được tra cứu nhiều sẽ xuất hiện tại đây.",
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    EmptyStateCard(
                        icon = Icons.Outlined.LocalFlorist,
                        title = "Chưa có dữ liệu loài",
                        subtitle = "Danh sách cây mới và cây phổ biến sẽ tải từ nguồn dữ liệu hợp pháp, không dùng ảnh hay dữ liệu không rõ giấy phép."
                    )
                }
            }
        }

        item { SectionHeader(title = "Yêu thích") }
        if (favorites.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Outlined.Explore,
                    title = "Chưa có cây yêu thích",
                    subtitle = "Đánh dấu yêu thích từ lịch sử nhận diện hoặc trang chi tiết loài."
                )
            }
        } else {
            items(favorites, key = { it.scientificName }) { fav ->
                Card(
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
                            fav.commonName ?: fav.scientificName,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            fav.scientificName,
                            style = com.basoncao.plantai.ui.theme.ScientificNameStyle,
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
                "Ảnh cây thật chỉ được đóng gói hoặc tải về từ nguồn có giấy phép rõ ràng. Hình minh họa hiện tại là placeholder vector của PlantAI.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
