package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.auth.CredentialAuthManager
import com.example.data.broker.BrokerGatewayRouter
import com.example.data.firebase.TradingRepository
import com.example.data.security.KeystoreApiVault
import com.example.engine.BotForegroundService
import com.example.ui.screens.AccountScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.JournalScreen
import com.example.ui.screens.SetupScreen
import com.example.ui.theme.TitanTheme
import com.example.ui.viewmodel.TradingBotViewModel
import com.example.ui.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class BotTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("home", "HOME", Icons.Filled.Bolt, Icons.Outlined.Bolt),
    JOURNAL("journal", "JOURNAL", Icons.Filled.Assessment, Icons.Outlined.Assessment),
    ACCOUNT("account", "ACCOUNT", Icons.Filled.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet),
    SETUP("setup", "SETUP", Icons.Filled.Tune, Icons.Outlined.Tune)
}

@Composable
fun TitanXApp() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            AuthenticatedBotShell(
                currentUserId = user.uid,
                userEmail = user.email.orEmpty()
            )
        }
    }
}

@Composable
private fun AuthenticatedBotShell(
    currentUserId: String,
    userEmail: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: TradingBotViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                TradingBotViewModel(
                    repository = TradingRepository(db),
                    apiVault = KeystoreApiVault(app.applicationContext),
                    brokerRouter = BrokerGatewayRouter(),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val brokerProfilesUi by viewModel.brokerProfilesState.collectAsStateWithLifecycle()
    val strategiesUi by viewModel.strategiesState.collectAsStateWithLifecycle()
    val riskSettingsUi by viewModel.riskSettingsState.collectAsStateWithLifecycle()
    val journalUi by viewModel.journalState.collectAsStateWithLifecycle()
    val engine by viewModel.engineState.collectAsStateWithLifecycle()

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Service runs cleanly with or without post-notifications grant */ }

    val navController = rememberNavController()
    val navBackStack by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStack?.destination?.route ?: BotTab.HOME.route
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(engine.statusMessage, engine.errorMessage) {
        val msg = engine.errorMessage ?: engine.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBannerMessages()
        }
    }

    val activeBroker = (brokerProfilesUi as? UiState.Success)?.data?.firstOrNull { it.active }
        ?: (brokerProfilesUi as? UiState.Success)?.data?.firstOrNull()
    val activeStrategy = viewModel.activeStrategy
    val currentRisk = viewModel.currentRisk

    fun navigateToTab(tab: BotTab) {
        navController.navigate(tab.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val handleEngineToggle: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted && !engine.running) {
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        viewModel.toggleBotEngine { isRunning, sym, modeName ->
            if (isRunning) {
                BotForegroundService.start(context, sym, modeName)
            } else {
                BotForegroundService.stop(context)
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 840.dp
        val colors = TitanTheme.colors

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp
                    ) {
                        BotTab.entries.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = colors.gold,
                                    selectedTextColor = colors.gold,
                                    indicatorColor = colors.goldContainer,
                                    unselectedIconColor = colors.textMuted,
                                    unselectedTextColor = colors.textMuted
                                ),
                                modifier = Modifier.testTag("nav_${tab.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        BotTab.entries.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = colors.gold,
                                    selectedTextColor = colors.gold,
                                    indicatorColor = colors.goldContainer,
                                    unselectedIconColor = colors.textMuted,
                                    unselectedTextColor = colors.textMuted
                                ),
                                modifier = Modifier.testTag("nav_rail_${tab.route}")
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = BotTab.HOME.route,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(BotTab.HOME.route) {
                        HomeScreen(
                            engine = engine,
                            activeBroker = activeBroker,
                            activeStrategy = activeStrategy,
                            onToggleEngine = handleEngineToggle,
                            onScanOnce = { viewModel.scanOnceNow() },
                            onSelectSymbol = { viewModel.selectActiveSymbol(it) },
                            onOpenJournal = { navigateToTab(BotTab.JOURNAL) },
                            onOpenSetup = { navigateToTab(BotTab.SETUP) },
                            onOpenAccount = { navigateToTab(BotTab.ACCOUNT) }
                        )
                    }
                    composable(BotTab.JOURNAL.route) {
                        JournalScreen(
                            engine = engine,
                            journalUiState = journalUi,
                            onClosePosition = { viewModel.closeLivePosition(it) },
                            onModifySlTp = { pos, sl, tp -> viewModel.modifyLivePositionSlTp(pos, sl, tp) }
                        )
                    }
                    composable(BotTab.ACCOUNT.route) {
                        AccountScreen(
                            userEmail = userEmail,
                            engine = engine,
                            profilesUiState = brokerProfilesUi,
                            onSaveAndTestBroker = { id, label, type, endpoint, acctId, server, currency, paper, token, secret, activate ->
                                viewModel.saveAndTestBrokerProfile(
                                    id, label, type, endpoint, acctId, server, currency, paper, token, secret, activate
                                )
                            },
                            onActivateBroker = { viewModel.activateBrokerProfile(it) },
                            onDeleteBroker = { viewModel.deleteBrokerProfile(it) },
                            onSignOut = {
                                viewModel.stopEngine()
                                BotForegroundService.stop(context)
                                CredentialAuthManager.signOut(credentialManager, scope)
                            }
                        )
                    }
                    composable(BotTab.SETUP.route) {
                        SetupScreen(
                            strategiesUiState = strategiesUi,
                            activeStrategy = activeStrategy,
                            riskSettings = currentRisk,
                            onActivateStrategy = { viewModel.activateStrategy(it) },
                            onSaveStrategy = { viewModel.saveStrategy(it) },
                            onSaveRiskSettings = { viewModel.saveRiskSettings(it) }
                        )
                    }
                }
            }
        }
    }
}
