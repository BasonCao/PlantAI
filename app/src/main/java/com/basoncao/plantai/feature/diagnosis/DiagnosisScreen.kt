package com.basoncao.plantai.feature.diagnosis

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.basoncao.plantai.ui.components.EmptyStateCard
import com.basoncao.plantai.ui.components.ScreenTitle

/** Disease triage shell; honest uncertain state until a real model exists. */
@Composable
fun DiagnosisScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Outlined.ArrowBack, contentDescription = "Quay lại")
                }
                ScreenTitle(
                    title = "Disease Check",
                    subtitle = "Sàng lọc dấu hiệu bệnh trên lá bằng AI trên thiết bị."
                )
            }
        }
        item {
            EmptyStateCard(
                icon = Icons.Outlined.HealthAndSafety,
                title = "Chưa thể kết luận",
                subtitle = "Chưa có model chẩn đoán bệnh tương thích trên thiết bị, nên PlantAI không đưa ra kết quả. Hãy chụp rõ mặt lá, kiểm tra đất và độ ẩm, và hỏi chuyên gia nếu cây suy yếu nhanh."
            )
        }
    }
}
