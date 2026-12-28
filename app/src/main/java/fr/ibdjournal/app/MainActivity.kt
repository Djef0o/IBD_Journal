package fr.ibdjournal.app

import android.app.LocaleManager
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.LocaleList
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MedicalServices
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import dagger.hilt.android.AndroidEntryPoint
import fr.ibdjournal.app.ui.analysis.AnalysisScreen
import fr.ibdjournal.app.ui.day.DayScreen
import fr.ibdjournal.app.ui.history.HistoryScreen
import fr.ibdjournal.app.ui.care.LabsScreen
import fr.ibdjournal.app.ui.home.HomeScreen
import fr.ibdjournal.app.ui.onboarding.OnboardingScreen
import fr.ibdjournal.app.ui.care.CareScreen
import fr.ibdjournal.app.ui.care.CareTopic
import fr.ibdjournal.app.ui.care.CareTopicScreen
import fr.ibdjournal.app.ui.settings.SettingsScreen
import fr.ibdjournal.app.ui.travel.TravelScreen
import fr.ibdjournal.app.data.Appearance
import fr.ibdjournal.app.ui.calendar.CalendarViewModel
import fr.ibdjournal.app.ui.theme.IBDJournalTheme
import fr.ibdjournal.app.ui.theme.isDark
import fr.ibdjournal.app.security.VaultState
import fr.ibdjournal.app.ui.security.LocalLocked
import fr.ibdjournal.app.ui.security.LockScreen
import fr.ibdjournal.app.ui.security.SecurityUpgradeScreen
import fr.ibdjournal.app.ui.security.SecurityViewModel
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.runtime.LaunchedEffect
import java.util.Locale
import javax.inject.Inject

/**
 * AppCompatActivity rather than ComponentActivity: it is what applies the language
 * chosen in the app (AppCompatDelegate.setApplicationLocales) before Android 13.
 */
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    @Inject
    lateinit var launchRequests: LaunchRequests

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        launchRequests.handle(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        launchRequests.handle(intent)
        refreshStaleLanguage()
        announceLanguageChange()

        setContent {
            val viewModel: MainViewModel = hiltViewModel()
            val security: SecurityViewModel = hiltViewModel()
            val loadedAppearance by viewModel.appearance.collectAsStateWithLifecycle()
            val onboardingDone by viewModel.onboardingDone.collectAsStateWithLifecycle()
            val vaultState by security.vaultState.collectAsStateWithLifecycle()
            val setupPhase by security.setupPhase.collectAsStateWithLifecycle()
            val appearance = loadedAppearance ?: Appearance()
            val dark = appearance.isDark()

            // System bar icons light or dark depending on the chosen theme,
            // even when it differs from the phone's mode.
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                )
                onDispose {}
            }

            IBDJournalTheme(appearance) {
                val locked = vaultState == VaultState.LOCKED
                // Dialogs and sheets are windows above the activity: while locked they leave
                // the composition (see LocalLocked) instead of staying on top of the PIN screen.
                CompositionLocalProvider(LocalLocked provides locked) {
                    Box(Modifier.fillMaxSize()) {
                        // Locked: the screens stay composed below (state kept) but hidden.
                        Box(Modifier.fillMaxSize().then(if (locked) Modifier.clearAndSetSemantics {} else Modifier)) {
                            when {
                                loadedAppearance == null || onboardingDone == null -> Surface(Modifier.fillMaxSize()) {}
                                onboardingDone == false -> OnboardingScreen(onFinish = viewModel::finishOnboarding, security = security)
                                // Update from a version without encryption: PIN before anything else.
                                security.setupVisible(vaultState, setupPhase) -> SecurityUpgradeScreen(security)
                                else -> MainScaffold(launchRequests, locked)
                            }
                        }
                        // The lock screen's own dialogs (urgent need card, emergency sheet) must show.
                        if (locked) CompositionLocalProvider(LocalLocked provides false) { LockScreen(security) }
                    }
                }
            }
        }
    }
}

/** Checked once per process: the language can only go stale while the app is not running. */
private var languageChecked = false

/**
 * When the app's language is changed from the system settings while the app is not running but
 * still among the recent ones, Android reopens it in the previous language. Android only updates
 * a running app when the language really changes, so this goes through the displayed language
 * before setting the chosen one again; the activity is then recreated once.
 */
private fun AppCompatActivity.refreshStaleLanguage() {
    if (languageChecked || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    languageChecked = true
    val manager = getSystemService(LocaleManager::class.java)
    val chosen = manager.applicationLocales
    // Read back from a context: Android puts the first language the app supports at the top.
    val expected = inAppLanguage().resources.configuration.locales[0]
    val displayed = resources.configuration.locales[0]
    if (displayed == expected) return
    manager.applicationLocales = LocaleList(displayed)
    manager.applicationLocales = chosen
}

/** Language last announced to [LanguageChangeReceiver] by this process. */
private var announcedLanguage: Locale? = null

/**
 * Before Android 13, choosing the app's language only recreates the activity. Later versions
 * send [LanguageChangeReceiver] a broadcast themselves.
 */
private fun AppCompatActivity.announceLanguageChange() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return
    val language = resources.configuration.locales[0]
    if (language == announcedLanguage) return
    announcedLanguage = language
    sendBroadcast(
        Intent(this, LanguageChangeReceiver::class.java)
            .setAction(LanguageChangeReceiver.ACTION_APP_LANGUAGE_CHANGED),
    )
}

private data class Tab(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector,
)

private val tabs = listOf(
    Tab("home", R.string.nav_home, Icons.Outlined.Home),
    Tab("history", R.string.nav_history, Icons.Outlined.CalendarMonth),
    Tab("analysis", R.string.nav_analysis, Icons.Outlined.BarChart),
    Tab("care", R.string.nav_care, Icons.Outlined.MedicalServices),
)

private const val TRANSITION_MILLIS = 220
private const val FADE_OUT_MILLIS = 120

/** Tabs replace each other in place; the other screens slide in over the one that opened them. */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.betweenTabs(): Boolean =
    listOf(initialState, targetState).all { entry -> tabs.any { it.route == entry.destination.route } }

/**
 * One text size for all the tabs, on a single line: with a large system font, it stops at what
 * the longest label allows instead of leaving labels of different sizes side by side.
 */
@Composable
private fun tabLabelStyle(barWidth: Dp): TextStyle {
    val style = MaterialTheme.typography.labelMedium
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val labels = tabs.map { stringResource(it.labelRes) }
    return remember(barWidth, style, measurer, density, labels) {
        with(density) {
            // Material separates the tabs by 8 dp; 3 dp more on each side keep the first and last
            // labels off the edges of the screen.
            val available = ((barWidth - 8.dp * (tabs.size - 1)) / tabs.size - 6.dp).toPx()
            val longest = labels.maxOf { measurer.measure(it, style, softWrap = false).size.width }
            val ratio = (available / longest).coerceAtMost(1f)
            // Through pixels: Android enlarges small text more than large text.
            style.copy(
                fontSize = (style.fontSize.toPx() * ratio).toSp(),
                letterSpacing = (style.letterSpacing.toPx() * ratio).toSp(),
            )
        }
    }
}

@Composable
private fun MainScaffold(launchRequests: LaunchRequests, locked: Boolean) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = tabs.any { it.route == currentRoute }
    val quickEntry by launchRequests.quickEntry.collectAsStateWithLifecycle()
    // Asked from outside the app: land on Home, which opens the entry.
    LaunchedEffect(quickEntry) {
        // Closes whatever is open above Home, the start of the graph.
        if (quickEntry != null) navController.popBackStack("home", inclusive = false)
    }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                BoxWithConstraints {
                    val labelStyle = tabLabelStyle(maxWidth)
                    NavigationBar {
                        tabs.forEach { tab ->
                            NavigationBarItem(
                                selected = currentRoute == tab.route,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(tab.icon, contentDescription = null) },
                                label = {
                                    Text(
                                        stringResource(tab.labelRes),
                                        style = labelStyle,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(),
                            )
                        }
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = "home",
            modifier = Modifier.padding(padding),
            enterTransition = {
                val fade = fadeIn(tween(TRANSITION_MILLIS))
                if (betweenTabs()) fade else fade + slideInHorizontally(tween(TRANSITION_MILLIS)) { it / 8 }
            },
            exitTransition = { fadeOut(tween(FADE_OUT_MILLIS)) },
            popEnterTransition = { fadeIn(tween(TRANSITION_MILLIS)) },
            popExitTransition = {
                val fade = fadeOut(tween(FADE_OUT_MILLIS))
                if (betweenTabs()) fade else fade + slideOutHorizontally(tween(TRANSITION_MILLIS)) { it / 8 }
            },
        ) {
            composable("home") {
                HomeScreen(
                    onOpenSettings = { navController.navigate("settings") { launchSingleTop = true } },
                    onOpenDay = { date -> navController.navigate("day/${date.toEpochDays()}") },
                    // Never above the PIN screen: the entry opens once the journal is unlocked.
                    quickEntry = quickEntry.takeUnless { locked },
                    onQuickEntryHandled = launchRequests::consumeQuickEntry,
                )
            }
            composable("history") {
                HistoryScreen(
                    onOpenDay = { date -> navController.navigate("day/${date.toEpochDays()}") },
                )
            }
            composable("analysis") {
                AnalysisScreen(
                    onOpenDay = { date -> navController.navigate("day/${date.toEpochDays()}") },
                )
            }
            composable("care") {
                CareScreen(
                    onOpenLabs = { navController.navigate("care/labs") },
                    onOpenTravel = { navController.navigate("care/travel") },
                    onOpenTopic = { topic -> navController.navigate("care/topic/${topic.name}") },
                )
            }
            composable("care/labs") { LabsScreen(onBack = { navController.popBackStack() }) }
            composable("care/travel") { TravelScreen(onBack = { navController.popBackStack() }) }
            composable("care/topic/{topic}") { entry ->
                CareTopicScreen(
                    topic = CareTopic.valueOf(checkNotNull(entry.arguments?.getString("topic"))),
                    onBack = { navController.popBackStack() },
                )
            }
            composable("settings") { SettingsScreen(onBack = { navController.popBackStack() }) }
            composable("day/{${CalendarViewModel.ARG_DATE}}") {
                DayScreen(onBack = { navController.popBackStack() })
            }
        }
    }
}
