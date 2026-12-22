package com.yuy.ssh.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.ViewList
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.yuy.ssh.R
import com.yuy.ssh.ui.connections.ConnectionEditScreen
import com.yuy.ssh.ui.connections.ConnectionsScreen
import com.yuy.ssh.ui.forwards.PortForwardsScreen
import com.yuy.ssh.ui.hostdetail.HostDetailScreen
import com.yuy.ssh.ui.identities.IdentitiesScreen
import com.yuy.ssh.ui.knownhosts.KnownHostsScreen
import com.yuy.ssh.ui.proxies.ProxiesScreen
import com.yuy.ssh.ui.qr.QrImportScreen
import com.yuy.ssh.ui.qr.QrScanScreen
import com.yuy.ssh.ui.screens.SettingsScreen
import com.yuy.ssh.ui.sessions.SessionsScreen
import com.yuy.ssh.ui.sftp.SftpScreen
import com.yuy.ssh.ui.snippets.SnippetsScreen
import com.yuy.ssh.ui.terminal.TerminalScreen
import com.yuy.ssh.ui.tools.PickConnectionScreen
import com.yuy.ssh.ui.tools.ToolsScreen

private enum class Dest(val route: String, val labelRes: Int, val icon: ImageVector) {
    Hosts("hosts", R.string.nav_hosts, Icons.Outlined.Terminal),
    Sessions("sessions", R.string.nav_sessions, Icons.Outlined.ViewList),
    Tools("tools", R.string.nav_tools, Icons.Outlined.Build),
    Settings("settings", R.string.nav_settings, Icons.Outlined.Settings),
}

private const val EDIT_ROUTE = "edit?connectionId={connectionId}"
private const val TERMINAL_ROUTE = "terminal?connectionId={connectionId}"

@Composable
fun YuySshApp() {
    val navController = rememberNavController()
    val pendingHost by PendingNav.openHostId.collectAsStateWithLifecycle()
    LaunchedEffect(pendingHost) {
        val id = pendingHost ?: return@LaunchedEffect
        PendingNav.openHostId.value = null
        navController.navigate("host?id=$id")
    }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val showBottomBar = Dest.entries.any { it.route == currentDestination?.route }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    Dest.entries.forEach { dest ->
                        val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(dest.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(dest.icon, contentDescription = null) },
                            label = { Text(stringResource(dest.labelRes)) },
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Dest.Hosts.route,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(Dest.Hosts.route) {
                ConnectionsScreen(
                    onAdd = { navController.navigate("edit") },
                    onEdit = { id -> navController.navigate("edit?connectionId=$id") },
                    onOpen = { id -> navController.navigate("terminal?connectionId=$id") },
                    onOpenSftp = { id -> navController.navigate("sftp?connectionId=$id") },
                    onOpenForwards = { id -> navController.navigate("forwards?connectionId=$id") },
                    onOpenDetail = { id -> navController.navigate("host?id=$id") },
                )
            }
            composable(
                route = "host?id={id}",
                arguments = listOf(
                    navArgument("id") {
                        type = NavType.LongType
                        defaultValue = 0L
                    }
                ),
            ) {
                HostDetailScreen(
                    onBack = { navController.popBackStack() },
                    onOpenTerminal = { id -> navController.navigate("terminal?connectionId=$id") },
                    onOpenSftp = { id -> navController.navigate("sftp?connectionId=$id") },
                    onOpenForwards = { id -> navController.navigate("forwards?connectionId=$id") },
                    onEdit = { id -> navController.navigate("edit?connectionId=$id") },
                )
            }
            composable(
                route = EDIT_ROUTE,
                arguments = listOf(
                    navArgument("connectionId") {
                        type = NavType.LongType
                        defaultValue = 0L
                    }
                ),
            ) {
                ConnectionEditScreen(
                    onDone = { navController.popBackStack() },
                    onOpenForwards = { id -> navController.navigate("forwards?connectionId=$id") },
                )
            }
            composable(
                route = TERMINAL_ROUTE,
                arguments = listOf(
                    navArgument("connectionId") {
                        type = NavType.LongType
                        defaultValue = 0L
                    }
                ),
            ) {
                TerminalScreen(
                    onBack = { navController.popBackStack() },
                    onOpenSftp = { id -> navController.navigate("sftp?connectionId=$id") },
                )
            }
            composable(Dest.Sessions.route) {
                SessionsScreen(onOpen = { id -> navController.navigate("terminal?connectionId=$id") })
            }
            composable(Dest.Tools.route) {
                ToolsScreen(
                    onOpenSnippets = { navController.navigate("snippets") },
                    onOpenForwards = { navController.navigate("pick-forward-connection") },
                    onOpenKnownHosts = { navController.navigate("known-hosts") },
                    onOpenProxies = { navController.navigate("proxies") },
                    onOpenIdentities = { navController.navigate("identities") },
                    onOpenQrImport = { navController.navigate("qr-import") },
                )
            }
            composable(Dest.Settings.route) {
                SettingsScreen()
            }
            composable("snippets") {
                SnippetsScreen(onBack = { navController.popBackStack() })
            }
            composable("known-hosts") {
                KnownHostsScreen(onBack = { navController.popBackStack() })
            }
            composable("proxies") {
                ProxiesScreen(onBack = { navController.popBackStack() })
            }
            composable("identities") {
                IdentitiesScreen(onBack = { navController.popBackStack() })
            }
            composable("qr-import") {
                QrImportScreen(
                    onBack = { navController.popBackStack() },
                    onScan = { navController.navigate("qr-scan") },
                )
            }
            composable("qr-scan") {
                QrScanScreen(onBack = { navController.popBackStack() })
            }
            composable("pick-forward-connection") {
                PickConnectionScreen(
                    title = "端口转发 · 选择主机",
                    onBack = { navController.popBackStack() },
                    onPick = { id -> navController.navigate("forwards?connectionId=$id") },
                )
            }
            composable(
                route = "forwards?connectionId={connectionId}",
                arguments = listOf(
                    navArgument("connectionId") {
                        type = NavType.LongType
                        defaultValue = 0L
                    }
                ),
            ) {
                PortForwardsScreen(onBack = { navController.popBackStack() })
            }
            composable(
                route = "sftp?connectionId={connectionId}",
                arguments = listOf(
                    navArgument("connectionId") {
                        type = NavType.LongType
                        defaultValue = 0L
                    }
                ),
            ) {
                SftpScreen(onBack = { navController.popBackStack() })
            }
        }
    }
}
