package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.ToggleOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.ToggleOn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.auth.attemptAutoSignIn
import com.example.auth.signOutUser
import com.example.data.HomeAutomationRepository
import com.example.model.AutomationScene
import com.example.model.HomeRoom
import com.example.model.SmartDevice
import com.example.model.UiState
import com.example.ui.components.AddEditDeviceDialog
import com.example.ui.components.AddEditRoomDialog
import com.example.ui.components.AddEditSceneDialog
import com.example.ui.screens.ActivityScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DevicesDashboardScreen
import com.example.ui.screens.ScenesScreen
import com.example.ui.theme.HomeSwitchTheme
import com.example.viewmodel.HomeAutomationViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private const val ROUTE_DEVICES = "devices"
private const val ROUTE_SCENES = "scenes"
private const val ROUTE_ACTIVITY = "activity"

private data class HomeNavTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val HOME_TABS = listOf(
    HomeNavTab(
        route = ROUTE_DEVICES,
        labelRes = R.string.nav_home,
        selectedIcon = Icons.Rounded.ToggleOn,
        unselectedIcon = Icons.Outlined.ToggleOff
    ),
    HomeNavTab(
        route = ROUTE_SCENES,
        labelRes = R.string.nav_scenes,
        selectedIcon = Icons.Rounded.AutoAwesome,
        unselectedIcon = Icons.Outlined.AutoAwesome
    ),
    HomeNavTab(
        route = ROUTE_ACTIVITY,
        labelRes = R.string.nav_activity,
        selectedIcon = Icons.Rounded.History,
        unselectedIcon = Icons.Outlined.History
    )
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            HomeSwitchTheme {
                AppNavigation()
            }
        }
    }
}

@Composable
fun AppNavigation() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                onUnauthenticated = { /* Interactive AuthScreen handles sign-in */ },
                scope = scope
            )
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        val uid = user.uid
        key(uid) {
            HomeAutomationShell(
                currentUserId = uid,
                userEmail = user.email ?: user.displayName ?: "Signed in",
                onSignOut = {
                    signOutUser(
                        credentialManager = credentialManager,
                        scope = scope
                    )
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeAutomationShell(
    currentUserId: String,
    userEmail: String,
    onSignOut: () -> Unit
) {
    val viewModel: HomeAutomationViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                HomeAutomationViewModel(HomeAutomationRepository(db), currentUserId)
            }
        }
    )

    val roomsState by viewModel.roomsState.collectAsStateWithLifecycle()
    val devicesState by viewModel.devicesState.collectAsStateWithLifecycle()
    val scenesState by viewModel.scenesState.collectAsStateWithLifecycle()
    val activityState by viewModel.activityState.collectAsStateWithLifecycle()
    val selectedRoomId by viewModel.selectedRoomId.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val switchingDeviceIds by viewModel.switchingDeviceIds.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_DEVICES

    var showRoomDialog by remember { mutableStateOf(false) }
    var editingRoom by remember { mutableStateOf<HomeRoom?>(null) }
    var showDeviceDialog by remember { mutableStateOf(false) }
    var editingDevice by remember { mutableStateOf<SmartDevice?>(null) }
    var showSceneDialog by remember { mutableStateOf(false) }
    var editingScene by remember { mutableStateOf<AutomationScene?>(null) }
    var showAccountMenu by remember { mutableStateOf(false) }

    val rooms = (roomsState as? UiState.Success)?.data ?: emptyList()
    val devices = (devicesState as? UiState.Success)?.data ?: emptyList()

    BackHandler(enabled = currentRoute != ROUTE_DEVICES) {
        navController.navigate(ROUTE_DEVICES) {
            popUpTo(ROUTE_DEVICES) { inclusive = false }
            launchSingleTop = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    ),
                    actions = {
                        Box {
                            IconButton(
                                onClick = { showAccountMenu = true },
                                modifier = Modifier.testTag("account_menu_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                                    contentDescription = "Account menu"
                                )
                            }
                            DropdownMenu(
                                expanded = showAccountMenu,
                                onDismissRequest = { showAccountMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = userEmail,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    },
                                    onClick = {},
                                    enabled = false
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.sign_out)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                                            contentDescription = null
                                        )
                                    },
                                    onClick = {
                                        showAccountMenu = false
                                        onSignOut()
                                    }
                                )
                            }
                        }
                    }
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar {
                        HOME_TABS.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    if (!selected) {
                                        navController.navigate(tab.route) {
                                            popUpTo(ROUTE_DEVICES) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag("nav_${tab.route}")
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                if (currentRoute == ROUTE_DEVICES && rooms.isNotEmpty()) {
                    FloatingActionButton(
                        onClick = {
                            editingDevice = null
                            showDeviceDialog = true
                        },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("fab_add_device")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.add_device)
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail {
                        HOME_TABS.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    if (!selected) {
                                        navController.navigate(tab.route) {
                                            popUpTo(ROUTE_DEVICES) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) }
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ROUTE_DEVICES,
                    modifier = Modifier.fillMaxSize()
                ) {
                    composable(ROUTE_DEVICES) {
                        DevicesDashboardScreen(
                            roomsState = roomsState,
                            devicesState = devicesState,
                            selectedRoomId = selectedRoomId,
                            selectedCategory = selectedCategory,
                            searchQuery = searchQuery,
                            switchingDeviceIds = switchingDeviceIds,
                            isBusy = isBusy,
                            onSelectRoom = viewModel::selectRoom,
                            onSelectCategory = viewModel::selectCategory,
                            onSearchQueryChange = viewModel::updateSearchQuery,
                            onToggleDevice = viewModel::toggleDevice,
                            onLevelCommitted = viewModel::updateDeviceLevel,
                            onToggleFavorite = viewModel::toggleFavorite,
                            onEditDevice = { device ->
                                editingDevice = device
                                showDeviceDialog = true
                            },
                            onAddDevice = {
                                editingDevice = null
                                showDeviceDialog = true
                            },
                            onAddRoom = {
                                editingRoom = null
                                showRoomDialog = true
                            },
                            onEditRoom = { room ->
                                editingRoom = room
                                showRoomDialog = true
                            },
                            onSwitchRoom = viewModel::switchRoomDevices,
                            onSwitchAll = viewModel::switchAllDevices,
                            onLoadStarterHome = viewModel::loadStarterHome
                        )
                    }

                    composable(ROUTE_SCENES) {
                        ScenesScreen(
                            scenesState = scenesState,
                            devicesState = devicesState,
                            isBusy = isBusy,
                            onRunScene = viewModel::runScene,
                            onAddScene = {
                                editingScene = null
                                showSceneDialog = true
                            },
                            onEditScene = { scene ->
                                editingScene = scene
                                showSceneDialog = true
                            },
                            onDeleteScene = viewModel::deleteScene
                        )
                    }

                    composable(ROUTE_ACTIVITY) {
                        ActivityScreen(
                            activityState = activityState,
                            isBusy = isBusy,
                            onClearActivity = viewModel::clearActivity
                        )
                    }
                }
            }
        }
    }

    if (showRoomDialog) {
        val currentRoom = editingRoom
        AddEditRoomDialog(
            existingRoom = currentRoom,
            onDismiss = { showRoomDialog = false },
            onSave = { name, iconKey ->
                if (currentRoom == null) {
                    viewModel.addRoom(name, iconKey, rooms.size) {
                        showRoomDialog = false
                    }
                } else {
                    viewModel.updateRoom(currentRoom, name, iconKey) {
                        showRoomDialog = false
                    }
                }
            },
            onDelete = currentRoom?.let { roomToDelete ->
                {
                    val roomDevices = devices.filter { it.roomId == roomToDelete.id }
                    viewModel.deleteRoom(roomToDelete, roomDevices) {
                        showRoomDialog = false
                    }
                }
            }
        )
    }

    if (showDeviceDialog && rooms.isNotEmpty()) {
        val currentDevice = editingDevice
        AddEditDeviceDialog(
            existingDevice = currentDevice,
            rooms = rooms,
            defaultRoomId = selectedRoomId,
            onDismiss = { showDeviceDialog = false },
            onSave = { name, room, category, level, wattage, favorite, onUrl, offUrl, method ->
                if (currentDevice == null) {
                    viewModel.addDevice(
                        name = name,
                        room = room,
                        category = category,
                        level = level,
                        wattage = wattage,
                        favorite = favorite,
                        webhookOnUrl = onUrl,
                        webhookOffUrl = offUrl,
                        webhookMethod = method
                    ) { showDeviceDialog = false }
                } else {
                    viewModel.updateDevice(
                        deviceId = currentDevice.id,
                        name = name,
                        room = room,
                        category = category,
                        level = level,
                        wattage = wattage,
                        favorite = favorite,
                        webhookOnUrl = onUrl,
                        webhookOffUrl = offUrl,
                        webhookMethod = method
                    ) { showDeviceDialog = false }
                }
            },
            onDelete = currentDevice?.let { deviceToDelete ->
                {
                    viewModel.deleteDevice(deviceToDelete) {
                        showDeviceDialog = false
                    }
                }
            }
        )
    }

    if (showSceneDialog) {
        val currentScene = editingScene
        AddEditSceneDialog(
            existingScene = currentScene,
            devices = devices,
            onDismiss = { showSceneDialog = false },
            onSave = { name, subtitle, iconKey, turnOnIds, turnOffIds ->
                if (currentScene == null) {
                    viewModel.addScene(name, subtitle, iconKey, turnOnIds, turnOffIds) {
                        showSceneDialog = false
                    }
                } else {
                    viewModel.updateScene(currentScene.id, name, subtitle, iconKey, turnOnIds, turnOffIds) {
                        showSceneDialog = false
                    }
                }
            }
        )
    }
}
