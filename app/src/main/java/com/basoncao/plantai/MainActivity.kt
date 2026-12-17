package com.basoncao.plantai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Forest = Color(0xFF246B49)
private val Leaf = Color(0xFFEAF3EC)
private val Ink = Color(0xFF17251D)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { PlantAiApp() }
    }
}

private data class TabItem(val title: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

@Composable
fun PlantAiApp() {
    val tabs = listOf(
        TabItem("Trang chủ", Icons.Default.Home),
        TabItem("Nhận diện", Icons.Default.CenterFocusStrong),
        TabItem("Vườn cây", Icons.Default.Yard),
        TabItem("Khám phá", Icons.Default.Explore),
        TabItem("Cài đặt", Icons.Default.Settings)
    )
    var selected by remember { mutableIntStateOf(0) }
    MaterialTheme(
        colorScheme = lightColorScheme(primary = Forest, secondary = Color(0xFF7AA889), background = Color(0xFFF7F8F5), surface = Color.White)
    ) {
        Scaffold(
            containerColor = Color(0xFFF7F8F5),
            bottomBar = {
                NavigationBar(containerColor = Color.White) {
                    tabs.forEachIndexed { index, tab ->
                        NavigationBarItem(
                            selected = selected == index,
                            onClick = { selected = index },
                            icon = { Icon(tab.icon, contentDescription = tab.title) },
                            label = { Text(tab.title, fontSize = 10.sp) }
                        )
                    }
                }
            }
        ) { padding ->
            when (selected) {
                0 -> HomeScreen(Modifier.padding(padding), onIdentify = { selected = 1 })
                1 -> IdentifyScreen(Modifier.padding(padding))
                2 -> SimpleScreen(Modifier.padding(padding), "Vườn của tôi", "Những cây anh lưu sẽ xuất hiện tại đây.", Icons.Default.Yard)
                3 -> SimpleScreen(Modifier.padding(padding), "Khám phá thực vật", "Tra cứu cây theo tên tiếng Việt, tên khoa học hoặc họ thực vật.", Icons.Default.Explore)
                else -> SimpleScreen(Modifier.padding(padding), "Cài đặt", "Ngôn ngữ · Giao diện · AI Models · Sao lưu dữ liệu · Giới thiệu", Icons.Default.Settings)
            }
        }
    }
}

@Composable
private fun HomeScreen(modifier: Modifier = Modifier, onIdentify: () -> Unit) {
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("PLANTAI", color = Forest, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp, fontSize = 13.sp)
                    Text("Chào mừng đến khu vườn", color = Ink, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                }
                Surface(shape = RoundedCornerShape(50), color = Leaf) { Icon(Icons.Default.Eco, null, tint = Forest, modifier = Modifier.padding(12.dp)) }
            }
        }
        item {
            Surface(shape = RoundedCornerShape(28.dp), color = Forest, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Khám phá thế giới thực vật", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("Chụp ảnh để tìm tên cây, tìm hiểu đặc điểm và cách chăm sóc.", color = Color(0xFFE1F0E5))
                    Button(onClick = onIdentify, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Forest)) {
                        Icon(Icons.Default.PhotoCamera, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Nhận diện cây ngay")
                    }
                }
            }
        }
        item { SectionTitle("Khám phá nhanh") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                QuickCard("Nhận diện cây", "Tìm tên loài", Icons.Default.Search, Modifier.weight(1f), onIdentify)
                QuickCard("Bệnh cây", "Kiểm tra lá", Icons.Default.HealthAndSafety, Modifier.weight(1f)) { }
            }
        }
        item { SectionTitle("Công cụ của bạn") }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FeatureRow(Icons.Default.MenuBook, "Bách khoa thực vật", "Thông tin và đặc điểm các loài")
                FeatureRow(Icons.Default.WaterDrop, "Lịch chăm sóc", "Theo dõi tưới nước và bón phân")
                FeatureRow(Icons.Default.CollectionsBookmark, "Lịch sử nhận diện", "Xem lại những cây đã tra cứu")
            }
        }
        item {
            Text("PlantAI đang ở giai đoạn Alpha. Các tính năng AI và dữ liệu trực tuyến sẽ được tích hợp trong những milestone tiếp theo.", color = Color.Gray, fontSize = 12.sp)
        }
    }
}

@Composable
private fun IdentifyScreen(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Nhận diện thực vật", fontSize = 25.sp, fontWeight = FontWeight.Bold, color = Ink)
        Text("Chọn ảnh rõ nét, ưu tiên chụp một bộ phận cây ở khoảng cách gần.", color = Color.Gray)
        Surface(color = Leaf, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth().weight(1f)) {
            Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(Icons.Default.PhotoCamera, null, tint = Forest, modifier = Modifier.size(64.dp))
                Spacer(Modifier.height(14.dp))
                Text("Sẵn sàng nhận diện cây", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Ink)
                Text("Camera và bộ chọn ảnh sẽ được kết nối ở milestone nhận diện.", color = Color.Gray)
            }
        }
        Button(onClick = {}, modifier = Modifier.fillMaxWidth(), enabled = false) { Text("Chụp ảnh") }
        OutlinedButton(onClick = {}, modifier = Modifier.fillMaxWidth(), enabled = false) { Text("Chọn từ thư viện") }
    }
}

@Composable
private fun SimpleScreen(modifier: Modifier, title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Column(modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(title, fontSize = 25.sp, fontWeight = FontWeight.Bold, color = Ink)
        Surface(color = Leaf, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(icon, null, tint = Forest, modifier = Modifier.size(48.dp))
                Text(subtitle, color = Color.DarkGray)
                Text("Đang trong kế hoạch phát triển", color = Forest, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String) { Text(title, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold) }

@Composable
private fun QuickCard(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = modifier, colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, null, tint = Forest, modifier = Modifier.size(28.dp))
            Text(title, fontWeight = FontWeight.Bold, color = Ink)
            Text(subtitle, color = Color.Gray, fontSize = 12.sp)
        }
    }
}

@Composable
private fun FeatureRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String) {
    Row(Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(16.dp)).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Forest, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(12.dp))
        Column { Text(title, color = Ink, fontWeight = FontWeight.SemiBold); Text(subtitle, color = Color.Gray, fontSize = 12.sp) }
    }
}
