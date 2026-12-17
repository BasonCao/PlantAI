package com.basoncao.plantai.feature.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.basoncao.plantai.ui.components.BotanicalArt
import com.basoncao.plantai.ui.components.PrimaryPillButton
import com.basoncao.plantai.ui.components.ScanCornerFrame
import com.basoncao.plantai.ui.theme.PlantPastel

private data class OnboardingPage(val title: String, val body: String)

private val Pages = listOf(
    OnboardingPage(
        title = "Plant\nidentification",
        body = "Chụp ảnh cây của bạn\nvà nhận diện chúng."
    ),
    OnboardingPage(
        title = "Plant\ncare",
        body = "Lưu cây vào vườn và nhận\nnhắc tưới nước, bón phân."
    ),
    OnboardingPage(
        title = "Disease\ncheck",
        body = "Kiểm tra lá cây và theo dõi\nsức khỏe khu vườn của bạn."
    )
)

/**
 * First-launch onboarding in the iOS reference style: teal title, vector
 * plant illustration inside a mint circle, orange scan corners, page dots
 * and a big teal Continue pill. Shown once; the flag lives in DataStore.
 */
@Composable
fun OnboardingScreen(onDone: () -> Unit, modifier: Modifier = Modifier) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    // Back returns to the previous onboarding page; on page 0 it exits.
    BackHandler(enabled = page > 0) { page-- }
    val current = Pages[page]
    val isLast = page == Pages.lastIndex

    Box(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxSize()
                .padding(horizontal = 28.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDone) {
                    Text(
                        "Bỏ qua",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(28.dp))
            Text(
                current.title,
                color = PlantPastel.Teal,
                fontSize = 40.sp,
                lineHeight = 46.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(36.dp))
            Box(
                Modifier.size(300.dp),
                contentAlignment = Alignment.Center
            ) {
                // Faint outer corners, then the mint circle, then orange corners.
                ScanCornerFrame(
                    Modifier.fillMaxSize(),
                    color = PlantPastel.ScanOrange.copy(alpha = 0.35f),
                    cornerLengthFraction = 0.20f
                )
                Box(
                    Modifier.size(238.dp).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    BotanicalArt(Modifier.size(190.dp))
                }
                ScanCornerFrame(
                    Modifier.size(252.dp),
                    color = PlantPastel.ScanOrange,
                    cornerLengthFraction = 0.18f
                )
            }
            Spacer(Modifier.height(36.dp))
            Text(
                current.body,
                color = PlantPastel.Teal,
                fontSize = 19.sp,
                lineHeight = 28.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(22.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pages.indices.forEach { index ->
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (index == page) PlantPastel.Teal
                        else MaterialTheme.colorScheme.outline,
                        modifier = Modifier
                            .width(if (index == page) 30.dp else 9.dp)
                            .height(9.dp)
                    ) {}
                }
            }
            Spacer(Modifier.weight(1f))
            PrimaryPillButton(
                text = if (isLast) "Bắt đầu  →" else "Tiếp tục  →",
                onClick = { if (isLast) onDone() else page += 1 },
                containerColor = PlantPastel.Teal,
                contentColor = androidx.compose.ui.graphics.Color.White
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}
