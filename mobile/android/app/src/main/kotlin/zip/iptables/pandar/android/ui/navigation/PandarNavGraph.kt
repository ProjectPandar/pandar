package zip.iptables.pandar.android.ui.navigation

import android.net.Uri
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.launch
import zip.iptables.pandar.android.MainActivityViewModel
import zip.iptables.pandar.android.PandarApplication
import zip.iptables.pandar.android.data.auth.AuthState
import zip.iptables.pandar.android.data.settings.SettingsSnapshot
import zip.iptables.pandar.android.ui.agents.AgentsScreen
import zip.iptables.pandar.android.ui.agents.AgentsViewModel
import zip.iptables.pandar.android.ui.agents.DiagnosticsScreen
import zip.iptables.pandar.android.ui.agents.DiagnosticsViewModel
import zip.iptables.pandar.android.ui.jobs.DispatchJobScreen
import zip.iptables.pandar.android.ui.jobs.DispatchJobViewModel
import zip.iptables.pandar.android.ui.jobs.JobsScreen
import zip.iptables.pandar.android.ui.jobs.JobsViewModel
import zip.iptables.pandar.android.ui.login.LoginScreen
import zip.iptables.pandar.android.ui.login.SetupScreen
import zip.iptables.pandar.android.ui.printerdetail.PrinterDetailScreen
import zip.iptables.pandar.android.ui.printerdetail.PrinterDetailViewModel
import zip.iptables.pandar.android.ui.printers.PrintersScreen
import zip.iptables.pandar.android.ui.printers.PrintersViewModel
import zip.iptables.pandar.android.ui.settings.AccessSecurityScreen
import zip.iptables.pandar.android.ui.settings.AccessSecurityViewModel
import zip.iptables.pandar.android.ui.settings.SettingsScreen
import zip.iptables.pandar.android.ui.settings.SettingsViewModel
import zip.iptables.pandar.android.ui.settings.UsersScreen
import zip.iptables.pandar.android.ui.settings.UsersViewModel
import zip.iptables.pandar.android.ui.viewmodel.PandarViewModelFactory

object Routes {
    const val PRINTERS = "printers"
    const val PRINTER_DETAIL = "printers/{printerId}"
    const val JOBS = "jobs"
    const val JOBS_DISPATCH = "jobs/dispatch"
    const val AGENTS = "agents"
    const val AGENTS_DIAGNOSTICS = "agents/diagnostics/{agentId}/{serialNumber}"
    const val SETTINGS = "settings"
    const val SETTINGS_USERS = "settings/users"
    const val SETTINGS_ACCESS = "settings/access"

    fun printerDetail(id: String) = "printers/${Uri.encode(id)}"
    fun diagnostics(agentId: String, serialNumber: String) =
        "agents/diagnostics/${Uri.encode(agentId)}/${Uri.encode(serialNumber)}"
}

private data class BottomItem(val route: String, val label: String, val icon: ImageVector)

private val bottomItems = listOf(
    BottomItem(Routes.PRINTERS, "设备", Icons.Default.Print),
    BottomItem(Routes.JOBS, "任务", Icons.Default.Layers),
    BottomItem(Routes.AGENTS, "Agent", Icons.Default.Dns),
    BottomItem(Routes.SETTINGS, "设置", Icons.Default.Settings),
)

@Composable
fun PandarNavGraph(mainVm: MainActivityViewModel) {
    val navController = rememberNavController()
    val container = (LocalContext.current.applicationContext as PandarApplication).container
    val mainState by mainVm.state.collectAsStateWithLifecycle()
    val settingsSnapshot by container.settings.settings.collectAsState(initial = SettingsSnapshot())
    val scope = rememberCoroutineScope()
    var editingServerOnLogin by remember { mutableStateOf(false) }

    when (mainState.authState) {
        AuthState.NEEDS_CONFIG -> {
            SetupScreen(
                initialHubUrl = settingsSnapshot.hubBaseUrl.orEmpty(),
                onProbeHub = { container.probeHub(it) },
                onSaveHubUrl = { url ->
                    scope.launch { container.settings.update { it.copy(hubBaseUrl = url) } }
                },
            )
            return
        }
        AuthState.SIGNED_OUT, AuthState.SIGNING_IN -> {
            if (editingServerOnLogin) {
                SetupScreen(
                    initialHubUrl = settingsSnapshot.hubBaseUrl.orEmpty(),
                    onProbeHub = { container.probeHub(it) },
                    onSaveHubUrl = { url ->
                        editingServerOnLogin = false
                        scope.launch { container.settings.update { it.copy(hubBaseUrl = url) } }
                    },
                    onCancel = { editingServerOnLogin = false },
                )
            } else {
                val latestToast by mainVm.toasts.collectAsState(initial = null)
                LoginScreen(
                    state = mainState.authState,
                    hubBaseUrl = settingsSnapshot.hubBaseUrl.orEmpty(),
                    onSignIn = { mainVm.signIn() },
                    onChangeServer = { editingServerOnLogin = true },
                    errorMessage = latestToast,
                )
            }
            return
        }
        else -> editingServerOnLogin = false
    }

    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val showBottom = currentRoute in bottomItems.map { it.route }

    fun navigateTopTab(route: String) {
        navController.navigate(route) {
            popUpTo(Routes.PRINTERS) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        bottomBar = {
            if (showBottom) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    bottomItems.forEach { item ->
                        NavigationBarItem(
                            selected = currentRoute == item.route,
                            onClick = { navigateTopTab(item.route) },
                            icon = { Icon(item.icon, contentDescription = item.label) },
                            label = { Text(item.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Routes.PRINTERS,
            modifier = Modifier.padding(padding),
        ) {
            composable(Routes.PRINTERS) {
                val vm: PrintersViewModel = viewModel(factory = PandarViewModelFactory.create(container))
                val uiState by vm.state.collectAsStateWithLifecycle()
                PrintersScreen(
                    state = uiState,
                    onOpenPrinter = { navController.navigate(Routes.printerDetail(it)) },
                    onOpenJobs = { navigateTopTab(Routes.JOBS) },
                    onOpenAgents = { navigateTopTab(Routes.AGENTS) },
                    onRefresh = { vm.refresh() },
                    onSearchChange = { vm.setSearchQuery(it) },
                    onFilterChange = { vm.setFilter(it) },
                    onRefreshAgent = { vm.refreshAgent(it) },
                    onLinkPrinter = { agentId, family, host, accessCode, name, onSuccess ->
                        vm.linkPrinter(agentId, family, host, accessCode, name, onSuccess)
                    },
                    onClearLinkFeedback = { vm.clearLinkFeedback() },
                )
            }

            composable(Routes.PRINTER_DETAIL) { entry ->
                val printerId = Uri.decode(entry.arguments?.getString("printerId").orEmpty())
                val vm: PrinterDetailViewModel = viewModel(
                    factory = PandarViewModelFactory.createDetail(container, printerId),
                )
                val uiState by vm.state.collectAsStateWithLifecycle()
                PrinterDetailScreen(
                    state = uiState,
                    okHttpClient = container.authenticatedOkHttpClient,
                    onBack = { navController.popBackStack() },
                    onRefresh = { vm.load() },
                    onOpenDiagnostics = { agentId, serial ->
                        navController.navigate(Routes.diagnostics(agentId, serial))
                    },
                    onPause = { vm.pause() },
                    onResume = { vm.resume() },
                    onStop = { vm.stop() },
                    onToggleLight = { vm.setChamberLight(uiState.printer?.chamberLightOn != true) },
                    onHome = { vm.home() },
                    onMoveAxis = { axis, deltaMm -> vm.moveAxis(axis, deltaMm) },
                    onSetHotend = { temp, wait, ext -> vm.setHotend(temp, wait, ext) },
                    onSetBed = { temp, wait -> vm.setBed(temp, wait) },
                    onSetChamber = { temp, wait -> vm.setChamber(temp, wait) },
                    onSetPrintSpeed = { vm.setPrintSpeed(it) },
                    onSetFanSpeed = { idx, pct, airduct -> vm.setFanSpeed(idx, pct, airduct) },
                    onSelectExtruder = { vm.selectExtruder(it) },
                    onAmsLoad = { vm.amsLoad(it) },
                    onAmsUnload = { vm.amsUnload(it) },
                    onAmsReread = { amsId, slotId -> vm.amsReread(amsId, slotId) },
                    onRefreshMaterials = { vm.refreshMaterials() },
                    onUpdatePrinter = { name, host, code, onSuccess ->
                        vm.updatePrinter(name, host, code, onSuccess)
                    },
                    onDeletePrinter = { onDeleted -> vm.deletePrinter(onDeleted) },
                    onRetryJob = { vm.retryJob(it) },
                    onReprintJob = { vm.reprintJob(it) },
                    onDeleteJob = { vm.deleteJob(it) },
                    onSelectCamera = { vm.selectCamera(it) },
                    onSendCameraTouch = { action, x, y -> vm.sendCameraTouch(action, x, y) },
                )
            }

            composable(Routes.JOBS) {
                val vm: JobsViewModel = viewModel(factory = PandarViewModelFactory.create(container))
                val uiState by vm.state.collectAsStateWithLifecycle()
                JobsScreen(
                    state = uiState,
                    onRefresh = { vm.load() },
                    onSearchChange = { vm.setSearchQuery(it) },
                    onFilterChange = { vm.setFilter(it) },
                    onRetry = { vm.retry(it) },
                    onReprint = { vm.reprint(it) },
                    onDeleteJob = { vm.deleteJob(it) },
                    onClearHistory = { vm.clearHistory() },
                    onOpenDispatch = { navController.navigate(Routes.JOBS_DISPATCH) },
                )
            }

            composable(Routes.JOBS_DISPATCH) {
                val vm: DispatchJobViewModel = viewModel(factory = PandarViewModelFactory.create(container))
                val uiState by vm.state.collectAsStateWithLifecycle()
                DispatchJobScreen(
                    state = uiState,
                    onBack = { navController.popBackStack() },
                    onSelectPrinter = { vm.selectPrinter(it) },
                    onFilePicked = { name, mime, bytes -> vm.onFilePicked(name, mime, bytes) },
                    onSelectPlate = { vm.selectPlate(it) },
                    onSetUseAms = { vm.setUseAms(it) },
                    onSetTimelapse = { vm.setTimelapse(it) },
                    onSetAutoBedLeveling = { vm.setAutoBedLeveling(it) },
                    onMapFilament = { idx, slot -> vm.mapFilament(idx, slot) },
                    onSubmit = { vm.submit { navController.popBackStack() } },
                )
            }

            composable(Routes.AGENTS) {
                val vm: AgentsViewModel = viewModel(factory = PandarViewModelFactory.create(container))
                val uiState by vm.state.collectAsStateWithLifecycle()
                AgentsScreen(
                    state = uiState,
                    onRefresh = { vm.load() },
                    onDiscover = { vm.discoverPrinters(it) },
                    onRefreshAgentPrinters = { vm.refreshAgentPrinters(it) },
                    onCreatePairing = { vm.createPairing(it) },
                    onClearCreatedPairing = { vm.clearCreatedPairing() },
                    onRotateCredential = { vm.rotateCredential(it) },
                    onClearRotatedCredential = { vm.clearRotatedCredential() },
                    onDeleteAgent = { vm.deleteAgent(it) },
                    onLinkPrinter = { agentId, family, host, accessCode, name, onSuccess ->
                        vm.linkPrinter(agentId, family, host, accessCode, name, onSuccess)
                    },
                    onClearLinkFeedback = { vm.clearLinkFeedback() },
                    onOpenDiagnostics = { agentId, serial ->
                        navController.navigate(Routes.diagnostics(agentId, serial))
                    },
                )
            }

            composable(Routes.AGENTS_DIAGNOSTICS) { entry ->
                val agentId = Uri.decode(entry.arguments?.getString("agentId").orEmpty())
                val serial = Uri.decode(entry.arguments?.getString("serialNumber").orEmpty())
                val vm: DiagnosticsViewModel = viewModel(
                    factory = PandarViewModelFactory.createDiagnostics(container, agentId, serial),
                )
                val uiState by vm.state.collectAsStateWithLifecycle()
                DiagnosticsScreen(
                    state = uiState,
                    onBack = { navController.popBackStack() },
                    onRerun = { vm.runDiagnostics() },
                )
            }

            composable(Routes.SETTINGS) {
                val vm: SettingsViewModel = viewModel(factory = PandarViewModelFactory.create(container))
                val uiState by vm.state.collectAsStateWithLifecycle()
                SettingsScreen(
                    state = uiState,
                    onSetThemeMode = { vm.setThemeMode(it) },
                    onSetLanguage = { vm.setLanguage(it) },
                    onRenameWorkspace = { vm.renameWorkspace(it) },
                    onUpdateHubUrl = { vm.updateHubUrl(it) },
                    onReconnectLive = { vm.reconnectLiveUpdates() },
                    onOpenUsers = { navController.navigate(Routes.SETTINGS_USERS) },
                    onOpenAccessSecurity = { navController.navigate(Routes.SETTINGS_ACCESS) },
                    onSignOut = { mainVm.signOut() },
                )
            }

            composable(Routes.SETTINGS_USERS) {
                val vm: UsersViewModel = viewModel(factory = PandarViewModelFactory.create(container))
                val uiState by vm.state.collectAsStateWithLifecycle()
                UsersScreen(
                    state = uiState,
                    onBack = { navController.popBackStack() },
                    onRefresh = { vm.load() },
                    onSearchChange = { vm.setSearchQuery(it) },
                    onRoleFilterChange = { vm.setRoleFilter(it) },
                    onUpdateRole = { uid, role -> vm.updateRole(uid, role) },
                    onRemoveUser = { vm.removeUser(it) },
                    onCreateJoinLink = { role, email, exp, max -> vm.createJoinLink(role, email, exp, max) },
                    onClearCreatedLink = { vm.clearCreatedLink() },
                    onRevokeJoinLink = { vm.revokeJoinLink(it) },
                )
            }

            composable(Routes.SETTINGS_ACCESS) {
                val vm: AccessSecurityViewModel = viewModel(factory = PandarViewModelFactory.create(container))
                val uiState by vm.state.collectAsStateWithLifecycle()
                AccessSecurityScreen(
                    state = uiState,
                    onBack = { navController.popBackStack() },
                    onRefresh = { vm.load() },
                    onCreateToken = { name, scopes, exp -> vm.createToken(name, scopes, exp) },
                    onRotateToken = { vm.rotateToken(it) },
                    onRevokeToken = { vm.revokeToken(it) },
                    onClearCreatedToken = { vm.clearCreatedToken() },
                )
            }
        }
    }
}
