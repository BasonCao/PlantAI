package com.basoncao.plantai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Yard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.basoncao.plantai.data.AppContainer
import com.basoncao.plantai.data.AppSettings
import com.basoncao.plantai.feature.care.CareReminderWorker
import com.basoncao.plantai.feature.diagnosis.DiagnosisScreen
import com.basoncao.plantai.feature.encyclopedia.ExploreScreen
import com.basoncao.plantai.feature.garden.GardenScreen
import com.basoncao.plantai.feature.history.HistoryScreen
import com.basoncao.plantai.feature.home.HomeScreen
import com.basoncao.plantai.feature.identification.IdentifyScreen
import com.basoncao.plantai.feature.settings.SettingsScreen
import com.basoncao.plantai.ui.theme.PlantAITheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { PlantAiApp() }
    }
}

private data class TabItem(val title: String, val icon: ImageVector)

@Composable
fun PlantAiApp() {
    val tabs = listOf(
        TabItem("Home", Icons.Outlined.Home),
        TabItem("Identify", Icons.Outlined.CenterFocusStrong),
        TabItem("My Garden", Icons.Outlined.Yard),
        TabItem("Explore", Icons.Outlined.Explore),
        TabItem("Settings", Icons.Outlined.Settings)
    )
    var selected by rememberSaveable { mutableIntStateOf(0) }
    var secondary by rememberSaveable { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val container = remember { AppContainer(context) }
    val settings by container.settings.settings.collectAsState(initial = AppSettings())
    val systemDark = isSystemInDarkTheme()
    val darkTheme = settings.darkTheme ?: systemDark
    val scope = rememberCoroutineScope()
    LaunchedEffect(settings.careNotifications) {
        if (settings.careNotifications) CareReminderWorker.schedule(context)
        else CareReminderWorker.cancel(context)
    }

    PlantAITheme(darkTheme = darkTheme) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                bottomBar = {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp
                    ) {
                        tabs.forEachIndexed { index, tab ->
                            NavigationBarItem(
                                selected = selected == index,
                                onClick = { selected = index; secondary = null },
                                icon = { Icon(tab.icon, contentDescription = tab.title) },
                                label = {
                                    Text(tab.title, style = MaterialTheme.typography.labelSmall)
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.surfaceVariant,
                                    unselectedIconColor =
                                        MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor =
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }
            ) { padding ->
                Box(
                    Modifier.fillMaxSize().padding(padding),
                    contentAlignment = Alignment.TopCenter
                ) {
                    // Adaptive: content stays readable on unfolded foldables/tablets.
                    Box(Modifier.widthIn(max = 960.dp).fillMaxSize()) {
                        AnimatedContent(
                            targetState = selected,
                            transitionSpec = {
                                (fadeIn() + slideInHorizontally { it / 12 }) togetherWith
                                    (fadeOut() + slideOutHorizontally { -it / 12 })
                            },
                            label = "tab-transition"
                        ) { tab ->
                            when {
                                secondary == "history" -> HistoryScreen(
                                    repository = container.repository,
                                    onBack = { secondary = null }
                                )
                                secondary == "diagnosis" -> DiagnosisScreen(
                                    onBack = { secondary = null }
                                )
                                tab == 0 -> HomeScreen(
                                    repository = container.repository,
                                    onIdentify = { selected = 1 },
                                    onGarden = { selected = 2 },
                                    onExplore = { selected = 3 },
                                    onDiagnosis = { secondary = "diagnosis" },
                                    onHistory = { secondary = "history" }
                                )
                                tab == 1 -> IdentifyScreen(
                                    repository = container.repository,
                                    settingsStore = container.settings,
                                    onOpenSettings = { selected = 4 }
                                )
                                tab == 2 -> GardenScreen(container.repository)
                                tab == 3 -> ExploreScreen(container.repository)
                                else -> SettingsScreen(
                                    settingsStore = container.settings,
                                    repository = container.repository,
                                    darkTheme = darkTheme,
                                    onDarkThemeChange = { value ->
                                        scope.launch {
                                            container.settings.setDarkTheme(value)
                                        }
                                    },
                                    onHistory = { secondary = "history" }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
