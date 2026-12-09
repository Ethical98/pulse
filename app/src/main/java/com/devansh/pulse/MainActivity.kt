package com.devansh.pulse

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.devansh.pulse.ui.screens.CaloriesScreen
import com.devansh.pulse.ui.screens.HealthAgeScreen
import com.devansh.pulse.ui.screens.JournalScreen
import com.devansh.pulse.ui.screens.MoreScreen
import com.devansh.pulse.ui.screens.OnboardingScreen
import com.devansh.pulse.ui.screens.RecoveryScreen
import com.devansh.pulse.ui.screens.SettingsScreen
import com.devansh.pulse.ui.screens.SleepScreen
import com.devansh.pulse.ui.screens.StrainScreen
import com.devansh.pulse.ui.screens.StressScreen
import com.devansh.pulse.ui.screens.TodayScreen
import com.devansh.pulse.ui.screens.TrendsScreen
import com.devansh.pulse.ui.theme.PulseColors
import com.devansh.pulse.ui.theme.PulseTheme

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { PulseTheme { Root(vm) } }
    }

    override fun onResume() {
        super.onResume()
        vm.checkHealthConnect()
    }
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("today", "Today", Icons.Filled.MonitorHeart),
    Tab("calories", "Calories", Icons.Filled.LocalFireDepartment),
    Tab("sleep", "Sleep", Icons.Filled.Bedtime),
    Tab("strain", "Strain", Icons.Filled.Speed),
    Tab("more", "More", Icons.Filled.Menu),
)

@Composable
private fun Root(vm: MainViewModel) {
    val state by vm.hcState.collectAsState()

    val hcLauncher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) {
        vm.checkHealthConnect()
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val context = androidx.compose.ui.platform.LocalContext.current
    val requestHc = { hcLauncher.launch(vm.permissions()) }

    LaunchedEffect(state) {
        if (state == HcState.READY && Build.VERSION.SDK_INT >= 33 && !vm.onboarded) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            vm.onboarded = true
        }
    }

    Box(Modifier.fillMaxSize().background(PulseColors.Bg)) {
        when (state) {
            HcState.CHECKING -> Unit
            HcState.READY -> MainScaffold(vm, requestHc)
            else -> Column(Modifier.fillMaxSize().padding(top = 32.dp)) {
                OnboardingScreen(
                    state,
                    onGrant = requestHc,
                    onInstall = { try { context.startActivity(vm.playStoreIntent()) } catch (_: Exception) { } },
                    onRetry = { vm.checkHealthConnect() },
                )
            }
        }
    }
}

@Composable
private fun MainScaffold(vm: MainViewModel, requestHc: () -> Unit) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination?.route
    Scaffold(
        containerColor = PulseColors.Bg,
        bottomBar = {
            NavigationBar(containerColor = PulseColors.Surface) {
                tabs.forEach { t ->
                    NavigationBarItem(
                        selected = current == t.route,
                        onClick = {
                            nav.navigate(t.route) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(t.icon, t.label) },
                        label = { Text(t.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = PulseColors.Green, selectedTextColor = PulseColors.Green,
                            indicatorColor = PulseColors.SurfaceHi, unselectedIconColor = PulseColors.Muted, unselectedTextColor = PulseColors.Muted,
                        ),
                    )
                }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad)) {
            val open: (String) -> Unit = { nav.navigate(it) { launchSingleTop = true } }
            NavHost(nav, startDestination = "today") {
                composable("today") { TodayScreen(vm, open) }
                composable("calories") { CaloriesScreen(vm) }
                composable("sleep") { SleepScreen(vm) }
                composable("strain") { StrainScreen(vm) }
                composable("more") { MoreScreen(open) }
                composable("recovery") { RecoveryScreen(vm) }
                composable("stress") { StressScreen(vm) }
                composable("trends") { TrendsScreen(vm) }
                composable("journal") { JournalScreen(vm) }
                composable("healthage") { HealthAgeScreen(vm) }
                composable("settings") { SettingsScreen(vm, requestHc) }
            }
        }
    }
}
