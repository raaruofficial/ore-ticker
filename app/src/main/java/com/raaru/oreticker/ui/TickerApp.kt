package com.raaru.oreticker.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.raaru.oreticker.ui.screens.LiveRoundScreen
import com.raaru.oreticker.ui.screens.MotherlodesScreen
import com.raaru.oreticker.ui.screens.MyDeploysScreen
import com.raaru.oreticker.wallet.WalletConnect
import com.solana.mobilewalletadapter.clientlib.ActivityResultSender

/**
 * App shell: Material 3 Scaffold + NavigationBar (platform components,
 * per the estate UI discipline's Android mirror — no hand-rolled
 * navigation chrome). Three destinations, matching the scope's screens;
 * the fourth surface (Ore Kingdom funnel) is a card on S1, not a tab.
 */
private data class Destination(val route: String, val label: String, val icon: ImageVector)

private val DESTINATIONS = listOf(
    Destination("round", "Round", Icons.Filled.Timeline),
    Destination("motherlodes", "Motherlodes", Icons.Filled.History),
    Destination("deploys", "My Deploys", Icons.Filled.Person)
)

@Composable
fun TickerApp(vm: TickerViewModel, wallet: WalletConnect, sender: ActivityResultSender) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination?.route
    Scaffold(
        bottomBar = {
            NavigationBar {
                DESTINATIONS.forEach { dest ->
                    NavigationBarItem(
                        selected = current == dest.route,
                        onClick = {
                            nav.navigate(dest.route) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(dest.icon, contentDescription = dest.label) },
                        label = { Text(dest.label) }
                    )
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = "round",
            modifier = Modifier.padding(padding)
        ) {
            composable("round") { LiveRoundScreen(vm) }
            composable("motherlodes") { MotherlodesScreen(vm) }
            composable("deploys") { MyDeploysScreen(vm, wallet, sender) }
        }
    }
}
