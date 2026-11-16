package com.arovia.app.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.arovia.app.AppViewModel
import com.arovia.app.ui.screens.AssistantScreen
import com.arovia.app.ui.screens.DevicesScreen
import com.arovia.app.ui.screens.FoodScanScreen
import com.arovia.app.ui.screens.FoodScreen
import com.arovia.app.ui.screens.FoodSearchScreen
import com.arovia.app.ui.screens.HealthScreen
import com.arovia.app.ui.screens.HomeScreen
import com.arovia.app.ui.screens.LabelScanScreen
import com.arovia.app.ui.screens.MedEditScreen
import com.arovia.app.ui.screens.MedHistoryScreen
import com.arovia.app.ui.screens.MedReviewScreen
import com.arovia.app.ui.screens.MedScanScreen
import com.arovia.app.ui.screens.MedicinesScreen
import com.arovia.app.ui.screens.OnboardingScreen
import com.arovia.app.ui.screens.PrivacyScreen
import com.arovia.app.ui.screens.BreatheScreen
import com.arovia.app.ui.screens.ProfileScreen
import com.arovia.app.ui.screens.ReportsScreen
import com.arovia.app.ui.screens.SettingsScreen
import com.arovia.app.ui.theme.Arovia
import com.arovia.app.ui.theme.Pal

private data class Tab(val route: String, val label: String, val icon: ImageVector, val color: Color)

private val TABS = listOf(
    Tab("home", "Home", Icons.Rounded.Home, Pal.Teal),
    Tab("medicines", "Medicines", Icons.Rounded.Medication, Pal.Meds),
    Tab("food", "Food", Icons.Rounded.Restaurant, Pal.Nutrition),
    Tab("health", "My Health", Icons.Rounded.MonitorHeart, Pal.Heart),
    Tab("assistant", "Arovia AI", Icons.Rounded.AutoAwesome, Pal.Ai),
)

fun mapRoute(raw: String): String = when (raw) {
    "medication_history" -> "med_history"
    "health_heart" -> "health?section=heart"
    "health_sleep" -> "health?section=sleep"
    "health_activity" -> "health?section=activity"
    "health_oxygen" -> "health?section=oxygen"
    "health_body" -> "health?section=body"
    else -> raw
}

private fun isTabRoute(r: String?): Boolean = r != null && TABS.any { r == it.route || r.startsWith(it.route + "?") }

fun navigateTo(nav: NavHostController, raw: String) {
    val r = mapRoute(raw)
    val tab = isTabRoute(r)
    nav.navigate(r) {
        if (tab) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            restoreState = r == "home" || r == "medicines" || r == "food" || r == "assistant"
        }
        launchSingleTop = true
    }
}

@Composable
fun AroviaRoot(vm: AppViewModel, pendingRoute: MutableState<String?>) {
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    if (!prefs.onboarded) {
        OnboardingScreen(vm)
        return
    }
    val nav = rememberNavController()
    val go: (String) -> Unit = { navigateTo(nav, it) }
    val back: () -> Unit = { nav.popBackStack() }

    LaunchedEffect(pendingRoute.value) {
        pendingRoute.value?.let { navigateTo(nav, it); pendingRoute.value = null }
    }

    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val showBar = isTabRoute(route) || route?.startsWith("health") == true

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (showBar) {
                Surface(
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), color = Color.White, shadowElevation = 14.dp,
                ) {
                    NavigationBar(containerColor = Color.Transparent, tonalElevation = 0.dp) {
                        TABS.forEach { t ->
                            val selected = route == t.route || route?.startsWith(t.route + "?") == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { go(t.route) },
                                icon = { Icon(t.icon, contentDescription = null) },
                                label = { Text(t.label, maxLines = 1, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal) },
                                alwaysShowLabel = true,
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = Color.White, selectedTextColor = Arovia.colors.text,
                                    indicatorColor = t.color,
                                    unselectedIconColor = Arovia.colors.textSecondary, unselectedTextColor = Arovia.colors.textSecondary,
                                ),
                            )
                        }
                    }
                }
            }
        },
    ) { inner: PaddingValues ->
        NavHost(
            navController = nav, startDestination = "home",
            modifier = Modifier.fillMaxSize().padding(bottom = if (showBar) inner.calculateBottomPadding() else 0.dp),
        ) {
            composable("home") { HomeScreen(vm, go) }
            composable("medicines") { MedicinesScreen(vm, go) }
            composable("food") { FoodScreen(vm, go) }
            composable(
                "health?section={section}",
                arguments = listOf(navArgument("section") { type = NavType.StringType; defaultValue = "heart" }),
            ) { be -> HealthScreen(vm, be.arguments?.getString("section") ?: "heart", go) }
            composable("assistant") { AssistantScreen(vm, go) }

            composable("med_edit/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { be ->
                MedEditScreen(vm, be.arguments?.getLong("id") ?: -1L, back)
            }
            composable("med_scan") { MedScanScreen(vm, back) { nav.navigate("med_review") { popUpTo("med_scan") { inclusive = true } } } }
            composable("med_review") { MedReviewScreen(vm, back) { nav.popBackStack("medicines", false) } }
            composable("med_history") { MedHistoryScreen(vm, back, go) }
            composable("food_scan") { FoodScanScreen(vm, back, go) }
            composable("food_search") { FoodSearchScreen(vm, back, go) }
            composable("label_scan") { LabelScanScreen(vm, back, go) }
            composable("profile") { ProfileScreen(vm, back) }
            composable("devices") { DevicesScreen(vm, back) }
            composable("reports") { ReportsScreen(vm, back) }
            composable("settings") { SettingsScreen(vm, back, go) }
            composable("privacy") { PrivacyScreen(vm, back) }
            composable("breathe") { BreatheScreen(back) }
        }
    }
}
