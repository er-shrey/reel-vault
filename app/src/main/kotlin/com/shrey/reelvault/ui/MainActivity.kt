package com.shrey.reelvault.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument

class Nav(val controller: NavHostController)

private data class TabDef(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    TabDef(Routes.FEED, "Feed", Icons.Filled.PlayCircle),
    TabDef(Routes.LIBRARY, "Library", Icons.Filled.VideoLibrary),
    TabDef(Routes.CREATORS, "Creators", Icons.Filled.People),
    TabDef(Routes.INSIGHTS, "Insights", Icons.Filled.Insights),
    TabDef(Routes.SETTINGS, "Settings", Icons.Filled.Settings),
)

class MainActivity : ComponentActivity() {
    private var openReelId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        // Dark-first app: light bar icons even when the phone is in light mode.
        enableEdgeToEdge(
            statusBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        openReelId = intent?.getStringExtra(EXTRA_REEL_ID)
        setContent { ReelVaultTheme { AppRoot(openReelId) { openReelId = null } } }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        openReelId = intent.getStringExtra(EXTRA_REEL_ID)
    }

    companion object { const val EXTRA_REEL_ID = "reel_id" }
}

@Composable
private fun AppRoot(openReelId: String?, onOpened: () -> Unit) {
    val controller = rememberNavController()
    val nav = remember(controller) { Nav(controller) }
    val entry by controller.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val showBar = tabs.any { it.route == route }
    val onFeed = route == Routes.FEED

    LaunchedEffect(openReelId) {
        openReelId?.let { controller.openReel(it); onOpened() }
    }

    Scaffold(
        containerColor = Palette.bg,
        bottomBar = {
            if (showBar) NavigationBar(containerColor = if (onFeed) Color.Black else Palette.surface) {
                tabs.forEach { t ->
                    NavigationBarItem(
                        selected = route == t.route,
                        onClick = {
                            controller.navigate(t.route) {
                                popUpTo(controller.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true; restoreState = true
                            }
                        },
                        icon = { Icon(t.icon, t.label) }, label = { Text(t.label) },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = Palette.accent.copy(alpha = 0.25f)),
                    )
                }
            }
        },
    ) { pad ->
        // Feed and player draw edge to edge; other screens respect the bars.
        val bottom = PaddingValues(bottom = pad.calculateBottomPadding())
        Box(Modifier.fillMaxSize().padding(bottom).consumeWindowInsets(bottom)) {
            NavHost(controller, startDestination = Routes.FEED) {
                composable(Routes.FEED) { FeedTab(nav) }
                composable(Routes.LIBRARY) { LibraryTab(nav) }
                composable(Routes.CREATORS) { CreatorsTab(nav) }
                composable(Routes.INSIGHTS) { InsightsTab(nav) }
                composable(Routes.SETTINGS) { SettingsTab(nav) }
                composable(Routes.PLAYER, listOf(
                    navArgument("q") { type = NavType.StringType; defaultValue = "" },
                    navArgument("start") { type = NavType.StringType; defaultValue = "" },
                )) { e ->
                    PlayerScreen(nav, QueryCodec.decode(e.arguments?.getString("q")), e.arguments?.getString("start")?.ifBlank { null })
                }
                composable(Routes.LIST, listOf(
                    navArgument("title") { type = NavType.StringType; defaultValue = "" },
                    navArgument("q") { type = NavType.StringType; defaultValue = "" },
                )) { e ->
                    ReelListScreen(nav, e.arguments?.getString("title").orEmpty(), QueryCodec.decode(e.arguments?.getString("q")))
                }
                composable(Routes.CREATOR) { e -> CreatorScreen(nav, e.arguments?.getString("id").orEmpty()) }
                composable(Routes.COLLECTION) { e -> CollectionScreen(nav, e.arguments?.getString("id").orEmpty()) }
                composable(Routes.REEL) { e -> ReelDetailScreen(nav, e.arguments?.getString("id").orEmpty()) }
            }
        }
    }
}
