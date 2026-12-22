package com.basoncao.plantai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Yard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.basoncao.plantai.data.AppContainer
import com.basoncao.plantai.data.ErrorLog
import com.basoncao.plantai.data.AppSettings
import com.basoncao.plantai.feature.care.CareReminderWorker
import com.basoncao.plantai.feature.diagnosis.DiagnosisScreen
import com.basoncao.plantai.feature.encyclopedia.ExploreScreen
import com.basoncao.plantai.feature.encyclopedia.SpeciesDetailHost
import com.basoncao.plantai.feature.encyclopedia.SpeciesDetailRouting
import com.basoncao.plantai.feature.garden.GardenScreen
import com.basoncao.plantai.feature.history.HistoryScreen
import com.basoncao.plantai.feature.home.HomeScreen
import com.basoncao.plantai.feature.identification.IdentifyScreen
import com.basoncao.plantai.feature.onboarding.OnboardingScreen
import com.basoncao.plantai.feature.settings.SettingsScreen
import com.basoncao.plantai.feature.update.UpdateController
import com.basoncao.plantai.ui.theme.PlantAITheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Error journal first, so a crash anywhere later is recorded.
        ErrorLog.init(this)
        enableEdgeToEdge()
        setContent { PlantAiApp() }
    }
}

private data class TabItem(val index: Int, val title: String, val icon: ImageVector)

@Composable
fun PlantAiApp() {
    // Visual order: Home, My Garden, [raised scan = Identify], Explore, Settings.
    val tabs = listOf(
        TabItem(0, "Trang chủ", Icons.Outlined.Home),
        TabItem(2, "Vườn của tôi", Icons.Outlined.Yard),
        TabItem(1, "Nhận diện", Icons.Outlined.CenterFocusStrong),
        TabItem(3, "Khám phá", Icons.Outlined.Explore),
        TabItem(4, "Cài đặt", Icons.Outlined.Settings)
    )
    var selected by rememberSaveable { mutableIntStateOf(0) }
    var secondary by rememberSaveable { mutableStateOf<String?>(null) }
    // Species detail opened from Identify candidates / Home / My Garden.
    // The current tab stays untouched underneath, so Back returns to the
    // exact screen (and identification results) the user came from.
    var detailName by rememberSaveable { mutableStateOf<String?>(null) }
    var detailGbifKey by rememberSaveable { mutableStateOf<Long?>(null) }
    fun openSpecies(scientificName: String?, gbifKey: Long?) {
        if (!SpeciesDetailRouting.canOpen(scientificName, gbifKey)) return
        detailName = scientificName?.trim().orEmpty()
        detailGbifKey = gbifKey?.takeIf { it > 0 }
    }
    fun closeSpecies() {
        detailName = null
        detailGbifKey = null
    }
    // True while a child screen owns Back (camera open, species detail):
    // the child BackHandler closes that layer, this one stays disabled so
    // one Back press never pops two layers.
    var childOwnsBack by remember { mutableStateOf(false) }

    // Back hierarchy: secondary screen -> previous tab; other tab -> Home;
    // Home with nothing open -> default system exit (handler disabled).
    BackHandler(
        enabled = detailName == null && !childOwnsBack &&
            (secondary != null || selected != 0)
    ) {
        if (secondary != null) secondary = null else selected = 0
    }
    // Detail layer owns Back first: one press closes only the detail.
    BackHandler(enabled = detailName != null) { closeSpecies() }
    val context = LocalContext.current
    val container = remember { AppContainer(context) }
    val updateController = remember { UpdateController(context) }
    val settings by container.settings.settings.collectAsState(initial = AppSettings())
    val systemDark = isSystemInDarkTheme()
    val darkTheme = settings.darkTheme ?: systemDark
    val scope = rememberCoroutineScope()
    LaunchedEffect(settings.careNotifications) {
        if (settings.careNotifications) CareReminderWorker.schedule(context)
        else CareReminderWorker.cancel(context)
    }
    LaunchedEffect(Unit) { updateController.checkSilently(scope) }

    PlantAITheme(darkTheme = darkTheme) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            when (settings.onboardingDone) {
                null -> Box(Modifier.fillMaxSize()) // DataStore still loading.
                false -> OnboardingScreen(
                    onDone = {
                        scope.launch { container.settings.setOnboardingDone(true) }
                    }
                )
                true -> Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    bottomBar = {
                        FloatingPillNav(
                            tabs = tabs,
                            selected = selected,
                            onSelect = { index ->
                                selected = index.coerceIn(0, 4)
                                secondary = null
                                closeSpecies()
                            }
                        )
                    }
                ) { padding ->
                    Box(
                        Modifier.fillMaxSize().padding(padding),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        // Adaptive: content stays readable on unfolded foldables/tablets.
                        Box(Modifier.widthIn(max = 960.dp).fillMaxSize()) {
                          if (detailName != null) {
                            SpeciesDetailHost(
                                scientificName = detailName.orEmpty(),
                                gbifKey = detailGbifKey,
                                repository = container.repository,
                                settingsStore = container.settings,
                                onOpenSettings = {
                                    closeSpecies()
                                    selected = 4
                                },
                                onBack = { closeSpecies() }
                            )
                          } else {
                            AnimatedContent(
                                targetState = selected.coerceIn(0, 4),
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
                                        onHistory = { secondary = "history" },
                                        updateState = updateController.state,
                                        onOpenUpdate = { selected = 4 },
                                        onOpenSpecies = { name, key ->
                                            openSpecies(name, key)
                                        }
                                    )
                                    tab == 1 -> IdentifyScreen(
                                        repository = container.repository,
                                        settingsStore = container.settings,
                                        onOpenSettings = { selected = 4 },
                                        onGarden = { selected = 2 },
                                        onDiagnosis = { secondary = "diagnosis" },
                                        onChildBackStateChange = { childOwnsBack = it },
                                        onOpenSpecies = { name, key ->
                                            openSpecies(name, key)
                                        }
                                    )
                                    tab == 2 -> GardenScreen(
                                        container.repository,
                                        onOpenSpecies = { name, key ->
                                            openSpecies(name, key)
                                        }
                                    )
                                    tab == 3 -> ExploreScreen(
                                        container.repository,
                                        settingsStore = container.settings,
                                        onOpenSettings = { selected = 4 },
                                        onChildBackStateChange = { childOwnsBack = it }
                                    )
                                    else -> SettingsScreen(
                                        settingsStore = container.settings,
                                        repository = container.repository,
                                        darkTheme = darkTheme,
                                        onDarkThemeChange = { value ->
                                            scope.launch {
                                                container.settings.setDarkTheme(value)
                                            }
                                        },
                                        onHistory = { secondary = "history" },
                                        updateController = updateController,
                                        onReplayOnboarding = {
                                            scope.launch {
                                                container.settings.setOnboardingDone(false)
                                            }
                                        }
                                    )
                                }
                            }
                          }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Floating pill bottom navigation from the iOS reference: white rounded bar
 * with a raised green circular scan button in the center. All five
 * destinations (Home / My Garden / Identify / Explore / Settings) remain.
 */
@Composable
private fun FloatingPillNav(
    tabs: List<TabItem>,
    selected: Int,
    onSelect: (Int) -> Unit
) {
    Box(
        Modifier.fillMaxWidth().navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 12.dp)
            .height(84.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 10.dp,
            modifier = Modifier.fillMaxWidth().height(64.dp)
        ) {
            Row(
                Modifier.fillMaxSize().padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEach { tab ->
                    if (tab.index == 1) {
                        // Space reserved for the raised center scan button.
                        Box(Modifier.weight(1f))
                    } else {
                        val isSelected = selected == tab.index
                        Column(
                            Modifier.weight(1f)
                                .clickable { onSelect(tab.index) }
                                .padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Box(
                                Modifier
                                    .background(
                                        if (isSelected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            androidx.compose.ui.graphics.Color.Transparent
                                        },
                                        CircleShape
                                    )
                                    .padding(horizontal = 14.dp, vertical = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    tab.icon,
                                    contentDescription = tab.title,
                                    tint = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Text(
                                tab.title,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
        // Raised center scan button.
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            shadowElevation = 10.dp,
            modifier = Modifier.align(Alignment.TopCenter)
                .offset(y = 2.dp)
                .size(58.dp)
                .clickable { onSelect(1) }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Outlined.CenterFocusStrong,
                    contentDescription = "Nhận diện",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}
