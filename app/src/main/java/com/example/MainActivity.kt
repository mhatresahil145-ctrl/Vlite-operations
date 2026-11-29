package com.example

import android.os.Bundle
import android.widget.Toast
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.signOut
import com.example.data.ProductionReport
import com.example.data.ProductionRepository
import com.example.export.ExportedFileResult
import com.example.export.ReportExportManager
import com.example.ui.auth.AuthScreen
import com.example.ui.entry.QuickEntryScreen
import com.example.ui.screens.AnalyticsScreen
import com.example.ui.screens.ExportCenterScreen
import com.example.ui.screens.ReportsDashboardScreen
import com.example.ui.theme.Amber500
import com.example.ui.theme.Emerald600
import com.example.ui.theme.ProdLogTheme
import com.example.ui.theme.Slate900
import com.example.ui.viewmodel.ProductionViewModel
import com.example.ui.viewmodel.ReportsUiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ProdLogTheme {
                ProdLogRootApp()
            }
        }
    }
}

private enum class AppTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    REPORTS(R.string.nav_reports, Icons.Filled.Inventory2, Icons.Outlined.Inventory2, "nav_reports"),
    ANALYTICS(R.string.nav_analytics, Icons.Filled.Assessment, Icons.Outlined.Assessment, "nav_analytics"),
    EXPORT(R.string.nav_export, Icons.Filled.Download, Icons.Outlined.Download, "nav_export")
}

@Composable
private fun ProdLogRootApp() {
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
            AuthenticatedProdLogShell(currentUser = user)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedProdLogShell(
    currentUser: FirebaseUser
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val viewModel: ProductionViewModel = viewModel(
        key = currentUser.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                ProductionViewModel(ProductionRepository(db), currentUser.uid)
            }
        }
    )

    val reportsState by viewModel.reportsState.collectAsStateWithLifecycle()
    val filteredReports by viewModel.filteredReports.collectAsStateWithLifecycle()
    val filters by viewModel.filters.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val exportState by viewModel.exportState.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    var activeTab by rememberSaveable { mutableStateOf(AppTab.REPORTS) }
    var showQuickEntry by remember { mutableStateOf(false) }
    var editingReport by remember { mutableStateOf<ProductionReport?>(null) }
    var showAccountMenu by remember { mutableStateOf(false) }

    val allReports = remember(reportsState) {
        (reportsState as? ReportsUiState.Success)?.reports.orEmpty()
    }
    val recentMachines = remember(allReports) {
        allReports.map { it.lineOrMachine }.filter { it.isNotBlank() }.distinct().take(8)
    }
    val recentProducts = remember(allReports) {
        allReports.map { it.productName }.filter { it.isNotBlank() }.distinct().take(8)
    }
    val recentOperators = remember(allReports) {
        allReports.map { it.operatorName }.filter { it.isNotBlank() }.distinct().take(8)
    }
    val preparedByName = currentUser.displayName?.takeIf { it.isNotBlank() }
        ?: currentUser.email
        ?: "ProdLog Supervisor"

    LaunchedEffect(statusMessage) {
        val msg = statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    val openExportedFile: (ExportedFileResult) -> Unit = { file ->
        try {
            context.startActivity(ReportExportManager.openFileIntent(context, file))
        } catch (_: Exception) {
            Toast.makeText(
                context,
                "Saved to ${file.savedLocationLabel}. Install a viewer app or use Share.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    val shareExportedFile: (ExportedFileResult) -> Unit = { file ->
        try {
            context.startActivity(ReportExportManager.shareFileIntent(context, file))
        } catch (_: Exception) {
            Toast.makeText(context, "Unable to open share chooser.", Toast.LENGTH_SHORT).show()
        }
    }

    if (showQuickEntry) {
        QuickEntryScreen(
            editingReport = editingReport,
            lastReport = allReports.firstOrNull(),
            defaultOperatorName = currentUser.displayName.orEmpty(),
            recentMachines = recentMachines,
            recentProducts = recentProducts,
            recentOperators = recentOperators,
            isSaving = isSaving,
            onDismiss = {
                showQuickEntry = false
                editingReport = null
            },
            onSave = { editId, draft, onError ->
                viewModel.saveReport(
                    editingReportId = editId,
                    draft = draft,
                    onSuccess = {
                        showQuickEntry = false
                        editingReport = null
                    },
                    onError = onError
                )
            }
        )
        return
    }

    BackHandler(enabled = activeTab != AppTab.REPORTS) {
        activeTab = AppTab.REPORTS
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useNavRail) {
                NavigationRail(
                    modifier = Modifier.fillMaxHeight(),
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    Spacer(modifier = Modifier.size(12.dp))
                    AppTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        NavigationRailItem(
                            selected = selected,
                            onClick = { activeTab = tab },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = stringResource(tab.labelRes)
                                )
                            },
                            label = { Text(stringResource(tab.labelRes)) },
                            modifier = Modifier.testTag(tab.tag)
                        )
                    }
                }
            }

            Scaffold(
                modifier = Modifier.weight(1f),
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    TopAppBar(
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.Default.CloudDone,
                                    contentDescription = "Synced to cloud",
                                    tint = Emerald600,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        actions = {
                            Box {
                                IconButton(
                                    onClick = { showAccountMenu = true },
                                    modifier = Modifier.testTag("account_menu_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AccountCircle,
                                        contentDescription = "Account menu"
                                    )
                                }
                                DropdownMenu(
                                    expanded = showAccountMenu,
                                    onDismissRequest = { showAccountMenu = false }
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                                        Text(
                                            text = preparedByName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (!currentUser.email.isNullOrBlank()) {
                                            Text(
                                                text = currentUser.email.orEmpty(),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.action_sign_out)) },
                                        leadingIcon = {
                                            Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null)
                                        },
                                        onClick = {
                                            showAccountMenu = false
                                            signOut(credentialManager, scope)
                                        },
                                        modifier = Modifier.testTag("sign_out_menu_item")
                                    )
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background
                        )
                    )
                },
                bottomBar = {
                    if (!useNavRail) {
                        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                            AppTab.entries.forEach { tab ->
                                val selected = activeTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { activeTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(tab.labelRes)) },
                                    modifier = Modifier.testTag(tab.tag)
                                )
                            }
                        }
                    }
                },
                floatingActionButton = {
                    ExtendedFloatingActionButton(
                        onClick = {
                            editingReport = null
                            showQuickEntry = true
                        },
                        icon = { Icon(Icons.Default.Add, contentDescription = null) },
                        text = {
                            Text(
                                text = stringResource(R.string.action_log_shift),
                                fontWeight = FontWeight.Bold
                            )
                        },
                        containerColor = Amber500,
                        contentColor = Slate900,
                        modifier = Modifier.testTag("log_shift_fab")
                    )
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    when (activeTab) {
                        AppTab.REPORTS -> ReportsDashboardScreen(
                            reportsState = reportsState,
                            filteredReports = filteredReports,
                            filters = filters,
                            exportState = exportState,
                            onDateRangeChange = viewModel::setDateRange,
                            onShiftFilterChange = viewModel::setShiftFilter,
                            onSearchQueryChange = viewModel::setSearchQuery,
                            onClearFilters = viewModel::clearFilters,
                            onQuickLogClick = {
                                editingReport = null
                                showQuickEntry = true
                            },
                            onEditReport = { report ->
                                editingReport = report
                                showQuickEntry = true
                            },
                            onDeleteReport = { report -> viewModel.deleteReport(report.id) },
                            onExportFilteredPdf = { list, subtitle ->
                                viewModel.exportPdf(context, list, subtitle, preparedByName)
                            },
                            onExportFilteredExcel = { list, subtitle ->
                                viewModel.exportExcel(context, list, subtitle, preparedByName)
                            },
                            onExportSinglePdf = { report ->
                                viewModel.exportPdf(
                                    context,
                                    listOf(report),
                                    "${report.reportDate} · ${report.lineOrMachine}",
                                    preparedByName
                                )
                            },
                            onExportSingleExcel = { report ->
                                viewModel.exportExcel(
                                    context,
                                    listOf(report),
                                    "${report.reportDate} · ${report.lineOrMachine}",
                                    preparedByName
                                )
                            },
                            onOpenExportedFile = openExportedFile,
                            onShareExportedFile = shareExportedFile
                        )

                        AppTab.ANALYTICS -> AnalyticsScreen(
                            reports = allReports,
                            onQuickLogClick = {
                                editingReport = null
                                showQuickEntry = true
                            }
                        )

                        AppTab.EXPORT -> ExportCenterScreen(
                            allReports = allReports,
                            exportState = exportState,
                            onExportPdf = { list, subtitle ->
                                viewModel.exportPdf(context, list, subtitle, preparedByName)
                            },
                            onExportExcel = { list, subtitle ->
                                viewModel.exportExcel(context, list, subtitle, preparedByName)
                            },
                            onOpenExportedFile = openExportedFile,
                            onShareExportedFile = shareExportedFile
                        )
                    }
                }
            }
        }
    }
}
