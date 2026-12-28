package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.AgencyRepository
import com.example.data.ServiceItem
import com.example.data.UiState
import com.example.data.signOutWithCleanup
import com.example.ui.AgencyViewModel
import com.example.ui.components.BrandHeaderBar
import com.example.ui.components.OrderServiceDialog
import com.example.ui.screens.AdminScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.RechargeScreen
import com.example.ui.screens.ServicesScreen
import com.example.ui.theme.OnlineAgencyTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class AppTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    Home(R.string.nav_home, Icons.Filled.Home, Icons.Outlined.Home),
    Services(R.string.nav_services, Icons.Filled.GridView, Icons.Outlined.GridView),
    History(R.string.nav_history, Icons.Filled.History, Icons.Outlined.History),
    Recharge(R.string.nav_recharge, Icons.Filled.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet),
    Profile(R.string.nav_profile, Icons.Filled.Person, Icons.Outlined.Person)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            OnlineAgencyTheme {
                AgencyAppRoot()
            }
        }
    }
}

@Composable
private fun AgencyAppRoot() {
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
            AuthenticatedAgencyShell(currentUser = user)
        }
    }
}

@Composable
private fun AuthenticatedAgencyShell(currentUser: FirebaseUser) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: AgencyViewModel = viewModel(
        key = currentUser.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                AgencyViewModel(
                    repository = AgencyRepository(db),
                    currentUserId = currentUser.uid,
                    currentUser = currentUser
                )
            }
        }
    )

    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val categoriesState by viewModel.categoriesState.collectAsStateWithLifecycle()
    val servicesState by viewModel.servicesState.collectAsStateWithLifecycle()
    val userOrdersState by viewModel.userOrdersState.collectAsStateWithLifecycle()
    val userRechargesState by viewModel.userRechargesState.collectAsStateWithLifecycle()
    val paymentSettingsState by viewModel.paymentSettingsState.collectAsStateWithLifecycle()
    val adminUsersState by viewModel.adminUsersState.collectAsStateWithLifecycle()
    val adminOrdersState by viewModel.adminOrdersState.collectAsStateWithLifecycle()
    val adminRechargesState by viewModel.adminRechargesState.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(AppTab.Home) }
    var inAdminMode by remember { mutableStateOf(false) }
    var selectedCategoryId by remember { mutableStateOf<String?>(null) }
    var orderingService by remember { mutableStateOf<ServiceItem?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    // Handle system back cleanly for Admin view and secondary tabs
    BackHandler(enabled = inAdminMode || currentTab != AppTab.Home) {
        if (inAdminMode) inAdminMode = false
        else currentTab = AppTab.Home
    }

    val performLogout: () -> Unit = {
        inAdminMode = false
        signOutWithCleanup(credentialManager = credentialManager, scope = scope)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp && !inAdminMode

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                Column(modifier = Modifier.statusBarsPadding()) {
                    BrandHeaderBar(
                        isAdmin = isAdmin,
                        inAdminMode = inAdminMode,
                        onToggleAdmin = { inAdminMode = !inAdminMode },
                        onLogoClick = {
                            inAdminMode = false
                            currentTab = AppTab.Home
                        }
                    )
                }
            },
            bottomBar = {
                if (!inAdminMode && !useRail) {
                    NavigationBar(
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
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
                if (useRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        Spacer(modifier = Modifier.weight(1f))
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag("rail_${tab.name.lowercase()}")
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    if (inAdminMode && isAdmin) {
                        AdminScreen(
                            adminEmail = currentUser.email ?: "",
                            usersState = adminUsersState,
                            ordersState = adminOrdersState,
                            rechargesState = adminRechargesState,
                            categoriesState = categoriesState,
                            servicesState = servicesState,
                            paymentSettingsState = paymentSettingsState,
                            isBusy = isBusy,
                            onSeedDefaults = viewModel::seedDefaultCatalog,
                            onAdjustUserBalance = viewModel::adminAdjustUserBalance,
                            onUpdateOrderStatus = viewModel::adminUpdateOrderStatus,
                            onProcessRecharge = viewModel::adminProcessRecharge,
                            onSaveCategory = viewModel::adminSaveCategory,
                            onDeleteCategory = viewModel::adminDeleteCategory,
                            onSaveService = viewModel::adminSaveService,
                            onDeleteService = viewModel::adminDeleteService,
                            onSavePaymentSettings = viewModel::adminSavePaymentSettings,
                            onLogout = performLogout
                        )
                    } else {
                        when (currentTab) {
                            AppTab.Home -> HomeScreen(
                                profileState = profileState,
                                categoriesState = categoriesState,
                                servicesState = servicesState,
                                ordersState = userOrdersState,
                                isAdmin = isAdmin,
                                onExploreServices = {
                                    selectedCategoryId = null
                                    currentTab = AppTab.Services
                                },
                                onRechargeClick = { currentTab = AppTab.Recharge },
                                onCategoryClick = { catId ->
                                    selectedCategoryId = catId
                                    currentTab = AppTab.Services
                                },
                                onSeedDefaults = viewModel::seedDefaultCatalog
                            )

                            AppTab.Services -> ServicesScreen(
                                categoriesState = categoriesState,
                                servicesState = servicesState,
                                selectedCategoryId = selectedCategoryId,
                                onSelectCategory = { selectedCategoryId = it },
                                onOrderClick = { orderingService = it }
                            )

                            AppTab.History -> HistoryScreen(
                                ordersState = userOrdersState
                            )

                            AppTab.Recharge -> RechargeScreen(
                                profileState = profileState,
                                paymentSettingsState = paymentSettingsState,
                                rechargesState = userRechargesState,
                                isBusy = isBusy,
                                onSubmitRecharge = viewModel::submitRecharge,
                                onCopiedNotice = viewModel::emitMessage
                            )

                            AppTab.Profile -> ProfileScreen(
                                profileState = profileState,
                                isAdmin = isAdmin,
                                isBusy = isBusy,
                                onUpdateProfile = { name, phone -> viewModel.updateProfile(name, phone) },
                                onOpenAdminPanel = { inAdminMode = true },
                                onLogout = performLogout
                            )
                        }
                    }
                }
            }
        }
    }

    orderingService?.let { service ->
        val balance = (profileState as? UiState.Success)?.data?.balance ?: 0.0
        OrderServiceDialog(
            service = service,
            walletBalance = balance,
            isBusy = isBusy,
            onDismiss = { orderingService = null },
            onConfirm = { info ->
                if (balance + 0.0001 < service.price) {
                    orderingService = null
                    currentTab = AppTab.Recharge
                } else {
                    viewModel.placeOrder(
                        service = service,
                        info = info,
                        onInsufficientBalance = {
                            orderingService = null
                            currentTab = AppTab.Recharge
                        },
                        onSuccess = {
                            orderingService = null
                            currentTab = AppTab.History
                        }
                    )
                }
            }
        )
    }
}
