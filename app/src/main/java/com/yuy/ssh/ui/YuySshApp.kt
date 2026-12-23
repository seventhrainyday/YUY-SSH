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
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.yuy.ssh.ui.glass.GlassBackground
import com.yuy.ssh.ui.glass.GlassBar
import com.yuy.ssh.ui.glass.LocalAppTheme
import com.yuy.ssh.ui.glass.LocalHazeState
import dev.chrisbanes.haze.HazeState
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
    val pendingTerminal by PendingNav.openTerminalId.collectAsStateWithLifecycle()
    LaunchedEffect(pendingTerminal) {
        val id = pendingTerminal ?: return@LaunchedEffect
        PendingNav.openTerminalId.value = null
        navController.navigate("terminal?connectionId=$id")
    }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val showBottomBar = Dest.entries.any { it.route == currentDestination?.route }

    val hazeState = remember { HazeState() }
    val spec = LocalAppTheme.current
    val wallpaperUri = com.yuy.ssh.ui.glass.LocalWallpaperUri.current

    CompositionLocalProvider(LocalHazeState provides hazeState) {
    Box(modifier = Modifier.fillMaxSize()) {
        if (spec != null) {
            GlassBackground(spec = spec, imageUri = wallpaperUri, modifier = Modifier.matchParentSize())
        }
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            bottomBar = {
                if (showBottomBar) FloatingCapsuleBar(
                    currentRoute = currentDestination?.route,
                    onSelect = { dest ->
                        navController.navigate(dest.route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            },
        ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Dest.Hosts.route,
            modifier = Modifier.padding(innerPadding)
                // 1.7.5: Scaffold's innerPadding already accounts for the floating bar's real
                // height; only add a 12dp gap (was a fixed 72dp → huge dead space at the bottom).
                .padding(bottom = if (showBottomBar) 12.dp else 0.dp),
        ) {
            composable(Dest.Hosts.route) {
                ConnectionsScreen(
                    onPaletteAction = { key ->
                        when (key) {
                            "add" -> navController.navigate("edit")
                            "snippets" -> navController.navigate("snippets")
                            "forwards" -> navController.navigate("pick-forward-connection")
                            "identities" -> navController.navigate("identities")
                            "known-hosts" -> navController.navigate("known-hosts")
                            "proxies" -> navController.navigate("proxies")
                            "qr-import" -> navController.navigate("qr-import")
                            "qr-scan" -> navController.navigate("qr-scan")
                            "appearance" -> navController.navigate("appearance")
                        }
                    },
                    onAdd = { navController.navigate("edit") },
                    onEdit = { id -> navController.navigate("edit?connectionId=$id") },
                    onOpen = { id -> navController.navigate("terminal?connectionId=$id") },
                    onOpenSftp = { id -> navController.navigate("sftp?connectionId=$id") },
                    onOpenForwards = { id -> navController.navigate("forwards?connectionId=$id") },
                    onOpenDetail = { id -> navController.navigate("host?id=$id") },
                    onOpenSync = { navController.navigate("sync") },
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
                    onOpenAuthCenter = { navController.navigate("auth-center") },
                )
            }
            composable(Dest.Settings.route) {
                SettingsScreen(
                    onOpenAppearance = { navController.navigate("appearance") },
                    onOpenSync = { navController.navigate("sync") },
                )
            }
            composable("sync") {
                com.yuy.ssh.ui.sync.SyncScreen(onBack = { navController.popBackStack() })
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
            composable("auth-center") {
                com.yuy.ssh.ui.auth.AuthCenterScreen(
                    onBack = { navController.popBackStack() },
                    onOpenIdentities = { navController.navigate("identities") },
                )
            }
            composable("qr-import") {
                QrImportScreen(
                    onBack = { navController.popBackStack() },
                    onScan = { navController.navigate("qr-scan") },
                )
            }
            composable("appearance") {
                com.yuy.ssh.ui.appearance.AppearanceScreen(onBack = { navController.popBackStack() })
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
    }
}

@Composable
private fun FloatingCapsuleBar(currentRoute: String?, onSelect: (Dest) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(percent = 50)
    Box(
        modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        GlassBar(shape = shape, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Dest.entries.forEach { dest ->
                    val selected = currentRoute == dest.route
                    val indicator by androidx.compose.animation.animateColorAsState(
                        if (selected) cs.primaryContainer else Color.Transparent,
                        label = "navIndicator",
                    )
                    val scale by androidx.compose.animation.core.animateFloatAsState(
                        targetValue = if (selected) 1.08f else 1f,
                        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.55f),
                        label = "navScale",
                    )
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(shape)
                            .background(indicator)
                            .clickable { onSelect(dest) }
                            .padding(vertical = 8.dp),
                        horizontalArrangement =Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            dest.icon,
                            contentDescription = stringResource(dest.labelRes),
                            tint = if (selected) cs.onPrimaryContainer else cs.onSurfaceVariant,
                            modifier = Modifier.size(22.dp).then(
                                Modifier.graphicsLayer { scaleX = scale; scaleY = scale }
                            ),
                        )
                        if (selected) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                stringResource(dest.labelRes),
                                style = MaterialTheme.typography.labelMedium,
                                color = cs.onPrimaryContainer,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}
