package com.msk.minhascontas

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowHeightSizeClass
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.preference.PreferenceManager
import com.msk.minhascontas.db.ContasContract
import com.msk.minhascontas.db.ContasRepository
import com.msk.minhascontas.features.graficos.PaginadorGraficos
import com.msk.minhascontas.features.info.Ajustes
import com.msk.minhascontas.features.listas.PaginadorListas
import com.msk.minhascontas.features.metas.PaginadorMetas
import com.msk.minhascontas.features.planos.PlanoFinanceiroActivity
import com.msk.minhascontas.ui.layouts.AiLoadingDialog
import com.msk.minhascontas.ui.layouts.AiResultDialog
import com.msk.minhascontas.ui.layouts.AppLockScreen
import com.msk.minhascontas.ui.layouts.MCAlertDialog
import com.msk.minhascontas.ui.layouts.MCListDialog
import com.msk.minhascontas.ui.layouts.NotificationsDialog
import com.msk.minhascontas.ui.layouts.RestartAppDialog
import com.msk.minhascontas.ui.layouts.ShareSelectionDialog
import com.msk.minhascontas.ui.layouts.MobileLayout
import com.msk.minhascontas.ui.layouts.TabletLayout
import com.msk.minhascontas.ui.theme.MinhasContasTheme
import com.msk.minhascontas.utils.AjustesUtils
import com.msk.minhascontas.utils.AlertHelper
import com.msk.minhascontas.utils.BackupUtils
import com.msk.minhascontas.utils.DetailDestination
import com.msk.minhascontas.features.contas.ContasViewModel
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import kotlin.jvm.java
import android.app.backup.BackupManager as AndroidBackupManager

/**
 * Activity principal da aplicação "Minhas Contas" migrada para Jetpack Compose.
 */
class MinhasContas : AppCompatActivity() {

    private var contasRepository: ContasRepository? = null
    private var contasViewModel: ContasViewModel? = null
    var onResumoCardClickAction: ((Int, Int, Int) -> Unit)? = null

    private var autobkup = true
    private var bloqueioApp = false
    private var atualizaPagamento = false

    private val restartReasonState = mutableStateOf<String?>(null)
    private val editingAccountIds = mutableStateOf<List<Long>?>(null)
    private var isTablet = false

    // Estados para Diálogos Compose
    private val showRestoreDialog = mutableStateOf(false)
    private val showFilterDialog = mutableStateOf<DetailDestination.Contas?>(null)
    private val showDbResetDialog = mutableStateOf(false)
    private val showRenovarSerieDialog = mutableStateOf<Long?>(null)

    private val someActivityResultLauncher = registerForActivityResult(
        StartActivityForResult()
    ) { result ->
        val viewModel = contasViewModel ?: return@registerForActivityResult
        val currentPage = viewModel.viewPagerPosition.value
        var positionToSync = currentPage

        when (result.resultCode) {
            Ajustes.RESULT_RESTART_REQUIRED -> {
                val restartReason = result.data?.getStringExtra(Ajustes.EXTRA_RESTART_REASON)
                    ?: AjustesUtils.pendingRestartReason
                AjustesUtils.pendingRestartReason = null
                restartReasonState.value = restartReason
                Log.d(TAG, "ActivityResult: Reinício obrigatório detectado. Razão: $restartReason")
            }
            RESULT_OK -> {
                val data = result.data
                if (data != null && data.hasExtra(RETURN_KEY_PAGINA)) {
                    positionToSync = data.getIntExtra(RETURN_KEY_PAGINA, currentPage)
                }
                syncViewPagerPositionAndRefresh(positionToSync)
            }
            else -> {
                Log.w(TAG, "Resultado da Activity filha não foi OK.")
            }
        }
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        if (savedInstanceState != null) {
            savedInstanceState.remove("android:support:fragments")
            savedInstanceState.remove("android:fragments")
        }

        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        contasRepository = ContasRepository.getInstance(this)
        contasViewModel = ViewModelProvider(this)[ContasViewModel::class.java]

        // Inicialização assíncrona para não travar a abertura do app
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                loadUserPreferences()
                checkFirstRunAndRestore()
                checkDatabaseReset()
            }
            // Ajustes pesados de banco delegados ao ViewModel para execução em background com feedback na UI
            contasViewModel?.runInitialAdjustments(contasRepository!!, atualizaPagamento)
            checkAndRequestPermissions()
        }

        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            MinhasContasTheme {
                MainScreen(windowSizeClass)
            }
        }
    }

    @OptIn(ExperimentalMaterial3AdaptiveApi::class)
    @Composable
    fun MainScreen(windowSizeClass: WindowSizeClass) {
        val context = LocalContext.current
        val coroutineScope = rememberCoroutineScope()
        val isCompact = windowSizeClass.widthSizeClass == WindowWidthSizeClass.Compact ||
                windowSizeClass.heightSizeClass == WindowHeightSizeClass.Compact

        LaunchedEffect(isCompact) {
            isTablet = !isCompact
        }

        val viewModel = contasViewModel ?: return
        val viewPagerPosition by viewModel.viewPagerPosition.collectAsState()

        val aiAnalysisResult by viewModel.aiAnalysisResult.collectAsState()
        val isAiLoading by viewModel.isAiLoading.collectAsState()

        var showAppLock by remember { mutableStateOf(bloqueioApp) }
        var showNotifications by remember { mutableStateOf(false) }
        var showShareDialog by remember { mutableStateOf(false) }
        val restartReason by restartReasonState

        val currentContas by viewModel.currentContas.collectAsState()
        val currentDateState by viewModel.currentDateState.collectAsState()

        if (showAppLock) {
            AppLockScreen(onUnlock = { showAppLock = false })
            return
        }

        if (isAiLoading) {
            AiLoadingDialog()
        }

        aiAnalysisResult?.let { result ->
            AiResultDialog(
                result = result,
                onDismiss = { viewModel.clearAiResult() }
            )
        }

        val repository = contasRepository ?: return

        val hasUnreadNotifications by viewModel.hasUnreadNotifications.collectAsState()

        LaunchedEffect(showNotifications) {
            if (!showNotifications) {
                viewModel.refreshNotifications()
            }
        }

        val totalPages by viewModel.totalPages.collectAsState()
        val listPagerState = rememberPagerState(initialPage = START_PAGE) { totalPages }
        val detailPagerState = rememberPagerState(initialPage = START_PAGE) { totalPages }

        var isFirstSync by rememberSaveable { mutableStateOf(true) }
        LaunchedEffect(Unit) {
            if (isFirstSync) {
                viewModel.setViewPagerPosition(START_PAGE)
                listPagerState.scrollToPage(START_PAGE)
                detailPagerState.scrollToPage(START_PAGE)
                isFirstSync = false
            }
        }

        LaunchedEffect(listPagerState.settledPage) { viewModel.expandPagesIfNeeded(listPagerState.settledPage) }
        LaunchedEffect(detailPagerState.settledPage) { viewModel.expandPagesIfNeeded(detailPagerState.settledPage) }

        val navigator = rememberListDetailPaneScaffoldNavigator<DetailDestination>()

        if (!isCompact) {
            LaunchedEffect(listPagerState) {
                snapshotFlow { listPagerState.settledPage }.collect { settled ->
                    val isListActive = navigator.currentDestination?.pane == ListDetailPaneScaffoldRole.List || navigator.currentDestination?.pane == null
                    if (isListActive && settled != viewPagerPosition) {
                        viewModel.setViewPagerPosition(settled)
                    }
                }
            }

            LaunchedEffect(detailPagerState) {
                snapshotFlow { detailPagerState.settledPage }.collect { settled ->
                    val isDetailActive = navigator.currentDestination?.pane == ListDetailPaneScaffoldRole.Detail
                    if (isDetailActive && settled != viewPagerPosition) {
                        viewModel.setViewPagerPosition(settled)
                    }
                }
            }
        }

        LaunchedEffect(viewPagerPosition) {
            viewModel.expandPagesIfNeeded(viewPagerPosition)

            if (!isCompact) {
                if (viewPagerPosition != listPagerState.currentPage) {
                    listPagerState.animateScrollToPage(viewPagerPosition.coerceIn(0, totalPages - 1))
                }
                if (viewPagerPosition != detailPagerState.currentPage) {
                    detailPagerState.animateScrollToPage(viewPagerPosition.coerceIn(0, totalPages - 1))
                }
            }
        }

        LaunchedEffect(isCompact, navigator, viewPagerPosition) {
            onResumoCardClickAction = { tipo, filtro, categoria ->
                if (isCompact) {
                    val intent = Intent(this@MinhasContas, PaginadorListas::class.java).apply {
                        putExtra("tipo", tipo)
                        putExtra("filtro", filtro)
                        putExtra("categoria", categoria)
                        putExtra(KEY_PAGINA, viewPagerPosition)
                    }
                    someActivityResultLauncher.launch(intent)
                } else {
                    coroutineScope.launch {
                        navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, DetailDestination.Contas(tipo, filtro, categoria))
                    }
                }
            }
        }

        if (restartReason != null) {
            RestartAppDialog(
                reason = restartReason,
                onDismiss = {
                    restartReasonState.value = null
                    //AjustesUtils.pendingRestartReason = null // Limpeza dupla preventiva
                }
            )
        }

        if (showRenovarSerieDialog.value != null) {
            val idConta = showRenovarSerieDialog.value!!
            MCAlertDialog(
                onDismissRequest = { showRenovarSerieDialog.value = null },
                title = stringResource(R.string.msg_fim_serie_titulo),
                text = stringResource(R.string.confirmar_renovar_msg),
                confirmLabel = stringResource(R.string.sim),
                onConfirm = {
                    contasRepository?.renovarSerie(idConta)
                    Toast.makeText(context, R.string.ajustes_salvos, Toast.LENGTH_SHORT).show()
                    showRenovarSerieDialog.value = null
                },
                dismissLabel = stringResource(R.string.nao)
            )
        }

        if (showNotifications) {
            NotificationsDialog(
                onDismiss = { showNotifications = false },
                onRenovarSerie = { idConta ->
                    showRenovarSerieDialog.value = idConta
                }
            )
        }

        if (showRestoreDialog.value) {
            MCAlertDialog(
                onDismissRequest = { }, // Não cancelável
                title = stringResource(R.string.backup_detected_title),
                text = stringResource(R.string.backup_detected_msg),
                confirmLabel = stringResource(R.string.backup_detected_positive),
                onConfirm = {
                    Toast.makeText(this, R.string.ajustes_salvos, Toast.LENGTH_SHORT).show()
                    showRestoreDialog.value = false
                },
                dismissLabel = stringResource(R.string.backup_detected_negative),
                onDismiss = {
                    lifecycleScope.launch(Dispatchers.IO) {
                        try {
                            contasRepository?.closeLegacy()
                            com.msk.minhascontas.db.AppDatabase.getDatabase(this@MinhasContas).close()
                            com.msk.minhascontas.db.AppDatabase.closeDatabase()
                            deleteDatabase("minhas_contas_room_db")
                            deleteDatabase("minhas_contas")
                            withContext(Dispatchers.Main) {
                                Toast.makeText(this@MinhasContas, getString(R.string.dica_exclusao_bd), Toast.LENGTH_LONG).show()
                                recreate()
                            }
                        } catch (e: Exception) {
                            Log.e(TAG, "Erro ao limpar banco restaurado", e)
                        }
                    }
                    showRestoreDialog.value = false
                }
            )
            // Botão Neutro "Configurações" pode ser adicionado como um botão extra ou tratado no dismiss
            // Para manter o MCAlertDialog simples, vamos tratar o dismiss como a ação negativa.
            // O botão neutro não está no MCAlertDialog padrão, mas podemos adicionar se necessário.
            // Para simplicidade, vamos usar o padrão Sim/Não/Cancelar.
        }

        if (showDbResetDialog.value) {
            MCAlertDialog(
                onDismissRequest = { showDbResetDialog.value = false },
                title = stringResource(R.string.atencao),
                text = stringResource(R.string.msg_db_reset),
                onConfirm = { showDbResetDialog.value = false },
                dismissLabel = null
            )
        }

        var filterCallback by remember { mutableStateOf<((Int) -> Unit)?>(null) }
        if (showFilterDialog.value != null) {
            val dest = showFilterDialog.value!!
            val labels = com.msk.minhascontas.utils.LabelUtils.getFiltroLabels(this, dest.tipo)
            if (labels.isNotEmpty()) {
                val values = Array(labels.size) { it.toString() }
                MCListDialog(
                    onDismissRequest = { 
                        showFilterDialog.value = null
                        filterCallback = null
                    },
                    title = stringResource(R.string.titulo_filtro),
                    entries = labels as Array<String>,
                    values = values,
                    currentValue = "",
                    onValueSelected = {
                        val id = it.toInt()
                        val filtro = when (dest.tipo) {
                            ContasContract.TIPO_DESPESA -> if (id < 6) id else -1
                            ContasContract.TIPO_RECEITA -> if (id < 5) id else -1
                            ContasContract.TIPO_APLICACAO -> if (id < 4) id else -1
                            else -> -1
                        }
                        filterCallback?.invoke(filtro)
                        showFilterDialog.value = null
                        filterCallback = null
                    }
                )
            }
        }

        if (showShareDialog) {
            currentDateState?.let { date ->
                ShareSelectionDialog(
                    month = date.mes,
                    year = date.ano,
                    contas = currentContas,
                    onDismiss = { showShareDialog = false },
                    onShare = { text -> executeShare(text) }
                )
            }
        }

        Surface(color = MaterialTheme.colorScheme.background) {
            if (isCompact) {
                MobileLayout(
                    contasViewModel = viewModel,
                    contasRepository = contasRepository,
                    fragmentManager = supportFragmentManager,
                    totalPages = totalPages,
                    viewPagerPosition = viewPagerPosition,
                    hasUnreadNotifications = hasUnreadNotifications,
                    onShowNotifications = { showNotifications = true },
                    onNavigateToDashboard = { someActivityResultLauncher.launch(Intent(this@MinhasContas, PaginadorGraficos::class.java).apply { putExtra(KEY_PAGINA, viewPagerPosition) }) },
                    onNavigateToContas = { someActivityResultLauncher.launch(Intent(this@MinhasContas, PaginadorListas::class.java).apply { putExtra("tipo", -1); putExtra(KEY_PAGINA, viewPagerPosition) }) },
                    onNavigateToMetas = { someActivityResultLauncher.launch(Intent(this@MinhasContas, PaginadorMetas::class.java).apply { putExtra(KEY_PAGINA, viewPagerPosition) }) },
                    onNavigateToPlanejamento = { startActivity(Intent(this@MinhasContas,
                        PlanoFinanceiroActivity::class.java)) },
                    onNavigateToBusca = { openSearch() },
                    onShare = { showShareDialog = true },
                    onNavigateToAjustes = { someActivityResultLauncher.launch(Intent(this@MinhasContas, Ajustes::class.java)) },
                    onNavigateToSobre = { startActivity(Intent("com.msk.minhascontas.SOBRE")) },
                    onNavigateToNovaConta = { openNovaConta() }
                )
            } else {
                TabletLayout(
                    windowSizeClass = windowSizeClass,
                    contasViewModel = viewModel,
                    contasRepository = contasRepository,
                    fragmentManager = supportFragmentManager,
                    navigator = navigator,
                    directive = calculatePaneScaffoldDirective(currentWindowAdaptiveInfo()),
                    listPagerState = listPagerState,
                    detailPagerState = detailPagerState,
                    totalPages = totalPages,
                    viewPagerPosition = viewPagerPosition,
                    hasUnreadNotifications = hasUnreadNotifications,
                    onShowNotifications = { showNotifications = true },
                    onShare = { showShareDialog = true },
                    onShowFilterDialog = { dest, onFilterSelected -> 
                        filterCallback = onFilterSelected
                        showFilterDialog.value = dest
                    },
                    onRestartReasonChange = { restartReasonState.value = it },
                    getAppVersion = { getAppVersion() },
                    isNotificationServiceEnabled = { isNotificationServiceEnabled() },
                    executeManualBackup = { executeManualBackup() },
                    executeManualRestore = { executeManualRestore() },
                    editingAccountIds = editingAccountIds.value,
                    onEditContaRequest = { ids -> 
                        lifecycleScope.launch(Dispatchers.IO) {
                            val firstConta = if (ids != null && ids.isNotEmpty()) repository.getConta(ids[0]) else null
                            withContext(Dispatchers.Main) {
                                if (firstConta?.isCoach() == true) {
                                    navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, DetailDestination.Planejamento(firstConta.codigo))
                                } else {
                                    editingAccountIds.value = ids
                                }
                            }
                        }
                    }
                )
            }
        }
    }

    fun onEditarConta(ids: List<Long>) {
        lifecycleScope.launch(Dispatchers.IO) {
            val firstConta = if (ids.isNotEmpty()) contasRepository?.getConta(ids[0]) else null
            withContext(Dispatchers.Main) {
                if (firstConta?.isCoach() == true) {
                    if (isTablet) {
                        // navigator.navigateTo(...) - This is tricky because navigator is local to MainScreen
                        // Actually onEditarConta is usually for Mobile flow or legacy calls.
                        // If it's tablet, we use the lambda above.
                        // But for safety:
                        val intent = Intent(this@MinhasContas, com.msk.minhascontas.features.planos.PlanoFinanceiroActivity::class.java).apply {
                            putExtra("metaId", firstConta.codigo)
                        }
                        startActivity(intent)
                    } else {
                        val intent = Intent(this@MinhasContas, com.msk.minhascontas.features.planos.PlanoFinanceiroActivity::class.java).apply {
                            putExtra("metaId", firstConta.codigo)
                        }
                        startActivity(intent)
                    }
                } else {
                    if (isTablet) {
                        editingAccountIds.value = ids
                    } else {
                        val intent = Intent("com.msk.minhascontas.EDITACONTA")
                        if (ids.size == 1) {
                            intent.putExtra("id", ids[0])
                        } else {
                            intent.putExtra("ids", ids.toLongArray())
                        }
                        someActivityResultLauncher.launch(intent)
                    }
                }
            }
        }
    }

    private suspend fun checkFirstRunAndRestore() = withContext(Dispatchers.IO) {
        val prefs = getSharedPreferences("app_state", MODE_PRIVATE)

        if (!prefs.contains("is_first_run")) {
            val roomDbFile = getDatabasePath("minhas_contas_room_db")
            val legacyDbFile = getDatabasePath("minhas_contas")

            if (roomDbFile.exists() || legacyDbFile.exists()) {
                prefs.edit().putBoolean("is_first_run", false).apply()
                return@withContext
            }
        }

        val isFirstRun = prefs.getBoolean("is_first_run", true)
        if (isFirstRun) {
            val roomDbFile = getDatabasePath("minhas_contas_room_db")
            val legacyDbFile = getDatabasePath("minhas_contas")

            if (roomDbFile.exists() || legacyDbFile.exists()) {
                withContext(Dispatchers.Main) {
                    showRestoreDialog.value = true
                }
            }
            prefs.edit().putBoolean("is_first_run", false).apply()
        }
    }



    private suspend fun checkDatabaseReset() = withContext(Dispatchers.IO) {
        val prefs = getSharedPreferences("MinhasContasPrefs", MODE_PRIVATE)
        if (prefs.getBoolean(ContasRepository.PREF_DB_RESET_FLAG, false)) {
            withContext(Dispatchers.Main) {
                showDbResetDialog.value = true
            }
            prefs.edit { putBoolean(ContasRepository.PREF_DB_RESET_FLAG, false) }
        }
    }

    private fun loadUserPreferences() {
        val prefs = PreferenceManager.getDefaultSharedPreferences(this)
        autobkup = prefs.getBoolean(getString(R.string.pref_key_auto_bkup), true)
        bloqueioApp = prefs.getBoolean(getString(R.string.pref_key_acesso), false)
        atualizaPagamento = prefs.getBoolean(getString(R.string.pref_key_pagamento), false)
    }

    private fun openSearch() {
        val intent = Intent("com.msk.minhascontas.BUSCACONTA")
        val viewModel = contasViewModel ?: return
        val current = viewModel.currentDateState.value
        intent.putExtra(KEY_PAGINA, current?.nrPagina ?: START_PAGE)
        someActivityResultLauncher.launch(intent)
    }

    private fun openNovaConta() {
        val intent = Intent("com.msk.minhascontas.NOVACONTA")
        val viewModel = contasViewModel ?: return
        viewModel.currentDateState.value?.let {
            intent.putExtra(KEY_PAGINA, it.nrPagina)
            intent.putExtra(KEY_MES, it.mes)
            intent.putExtra(KEY_ANO, it.ano)
        } ?: intent.putExtra(KEY_PAGINA, START_PAGE)
        someActivityResultLauncher.launch(intent)
    }

    private fun executeShare(text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            putExtra(Intent.EXTRA_SUBJECT, getString(R.string.app_name))
            putExtra(Intent.EXTRA_TEXT, text)
            type = "text/plain"
        }
        startActivity(Intent.createChooser(intent, getString(R.string.titulo_enviar)))
    }

    private fun checkAndRequestPermissions() {
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), 1)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1) {
            contasViewModel?.runInitialAdjustments(contasRepository!!, atualizaPagamento)
        }
    }

    fun syncViewPagerPositionAndRefresh(returnedPosition: Int) {
        contasViewModel?.setViewPagerPosition(returnedPosition)
    }

    override fun onResume() {
        super.onResume()

        // Leitura única e centralizada da flag de reinício pendente
        AjustesUtils.checkPendingUpdates(
            activity = this,
            onRestartReason = { reason ->
                // Atualiza o estado centralizado do diálogo.
                restartReasonState.value = reason
            },
            onRefresh = {
                // Atualiza dados após alteração de categorias/preferências
                contasViewModel?.let { viewModel ->
                    viewModel.setViewPagerPosition(viewModel.viewPagerPosition.value)
                    viewModel.refreshNotifications()
                }
            }
        )
    }

    override fun onDestroy() {
        if (autobkup) {
            val context = applicationContext
            val uriString = getSharedPreferences("backup", MODE_PRIVATE).getString("backup_uri", "")

            lifecycleScope.launch(Dispatchers.IO) {
                AndroidBackupManager(context).dataChanged()

                if (!uriString.isNullOrEmpty()) {
                    try {
                        val backupUri = uriString.toUri()
                        BackupUtils.copiaBD(context, backupUri)
                        BackupUtils.copiaSharedPreferences(context, backupUri)
                    } catch (e: Exception) {
                        Log.e(TAG, "Erro no backup automático local", e)
                    }
                }
            }
        }
        super.onDestroy()
    }

    private fun getAppVersion(): String {
        return try {
            val pInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            else packageManager.getPackageInfo(packageName, 0)
            pInfo.versionName ?: "?"
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao obter versão do app", e)
            "?"
        }
    }

    private fun isNotificationServiceEnabled(): Boolean {
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
        return flat != null && flat.contains(packageName)
    }

    private fun executeManualBackup() {
        val uriString = getSharedPreferences("backup", MODE_PRIVATE).getString("backup_uri", "")
        if (uriString.isNullOrEmpty()) { Toast.makeText(this, getString(R.string.error_backup_location_not_set), Toast.LENGTH_LONG).show(); return }
        val backupUri = uriString.toUri(); BackupUtils.copiaBD(this, backupUri); BackupUtils.copiaSharedPreferences(this, backupUri); Toast.makeText(this, getString(R.string.backup_complete), Toast.LENGTH_SHORT).show()
    }

    private fun executeManualRestore() {
        val uriString = getSharedPreferences("backup", MODE_PRIVATE).getString("backup_uri", "")
        if (uriString.isNullOrEmpty()) {
            Toast.makeText(this, getString(R.string.error_restore_location_not_set), Toast.LENGTH_LONG).show()
            return
        }
        val restoreUri = uriString.toUri()

        contasRepository?.closeLegacy()
        com.msk.minhascontas.db.AppDatabase.getDatabase(this).close()
        com.msk.minhascontas.db.AppDatabase.closeDatabase()

        BackupUtils.restauraBD(this, restoreUri)
        BackupUtils.restauraSharedPreferences(this, restoreUri)

        restartReasonState.value = Ajustes.REASON_DB_RESTORE
    }

    companion object {
        private const val TAG = "MinhasContas"
        const val START_PAGE = 1000
        const val KEY_PAGINA = "nrPagina"
        const val KEY_MES = "mes"
        const val KEY_ANO = "ano"
        const val RETURN_KEY_PAGINA = "nr_pagina"
    }
}