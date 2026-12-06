package com.msk.minhascontas.features.info

import android.app.backup.BackupManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.ViewModelProvider
import com.msk.minhascontas.R
import com.msk.minhascontas.db.AppDatabase
import com.msk.minhascontas.db.DBContas
import com.msk.minhascontas.features.metas.PersonalizarCategorias
import com.msk.minhascontas.features.metas.PlanejamentoFinanceiro
import com.msk.minhascontas.tarefas.BarraProgresso
import com.msk.minhascontas.tarefas.ExportarExcelTarefa
import com.msk.minhascontas.tarefas.ImportarBancoAntigoTarefa
import com.msk.minhascontas.ui.theme.MinhasContasTheme
import com.msk.minhascontas.utils.AjustesUtils
import com.msk.minhascontas.utils.BackupUtils
import java.util.Calendar

class Ajustes : ComponentActivity() {

    private lateinit var viewModel: AjustesViewModel

    private var isLoading by mutableStateOf(false)
    private var loadingMessage by mutableStateOf("")
    private var restartReasonState by mutableStateOf<String?>(null)

    private lateinit var safDirectoryPickerLauncher: ActivityResultLauncher<Uri?>
    private lateinit var exportadorExcelLauncher: ActivityResultLauncher<String>
    private lateinit var importadorExcelLauncher: ActivityResultLauncher<Array<String>>
    private lateinit var importadorPdfLauncher: ActivityResultLauncher<Array<String>>
    private lateinit var importadorBancoAntigoLauncher: ActivityResultLauncher<Array<String>>

    companion object {
        const val RESULT_RESTART_REQUIRED = 1001
        const val EXTRA_RESTART_REASON = "restart_reason"
        const val REASON_DB_RESTORE = "db_restore"
        const val REASON_PREFERENCES_CHANGED = "preferences_changed"
        const val REASON_LABELS_CHANGED = "labels_changed"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        viewModel = ViewModelProvider(this)[AjustesViewModel::class.java]

        initLaunchers()

        setContent {
            MinhasContasTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    AjustesScreen(
                        viewModel = viewModel,
                        onBackClick = { finish() },
                        onNavigateToPersonalizarCategorias = {
                            startActivity(Intent(this@Ajustes, PersonalizarCategorias::class.java))
                        },
                        onNavigateToPlanejamento = {
                            startActivity(Intent(this@Ajustes, PlanejamentoFinanceiro::class.java))
                        },
                        onSelectBackupFolder = { openSafDirectoryPicker() },
                        onExecuteBackup = { executeManualBackup() },
                        onExecuteRestore = { executeManualRestore() },
                        onExportExcel = {
                            val cal = Calendar.getInstance()
                            val nomeArquivo =
                                "${getString(R.string.export_filename_prefix)}${cal.get(Calendar.YEAR)}_${
                                    cal.get(Calendar.MONTH) + 1
                                }.xlsx"
                            exportadorExcelLauncher.launch(nomeArquivo)
                        },
                        onImportExcel = {
                            val mimeTypes = arrayOf(
                                "application/vnd.ms-excel",
                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                "application/vnd.google-apps.spreadsheet",
                                "application/octet-stream"
                            )
                            importadorExcelLauncher.launch(mimeTypes)
                        },
                        onImportPDF = {
                            val mimeTypes = arrayOf("application/pdf")
                            importadorPdfLauncher.launch(mimeTypes)
                        },
                        onImportOldDB = {
                            val mimeTypes = arrayOf(
                                "application/x-sqlite3",
                                "application/octet-stream",
                                "application/vnd.sqlite3"
                            )
                            importadorBancoAntigoLauncher.launch(mimeTypes)
                        },
                        onDeleteAll = {
                            viewModel.excluirTudo {
                                Toast.makeText(
                                    this@Ajustes,
                                    getString(R.string.dica_exclusao_bd),
                                    Toast.LENGTH_SHORT
                                ).show()
                                restartReasonState = REASON_DB_RESTORE
                            }
                        },
                        isNotificationServiceEnabled = isNotificationServiceEnabled(),
                        onOpenNotificationSettings = {
                            val intent =
                                Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")
                            startActivity(intent)
                        },
                        onPreferenceChanged = {
                            restartReasonState = REASON_PREFERENCES_CHANGED
                        },
                        restartReason = restartReasonState,
                        onRestartReasonChange = { restartReasonState = it },
                        isLoading = isLoading,
                        loadingMessage = loadingMessage
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()

        // Ao retornar de telas filhas (como PersonalizarCategorias),
        // verifica se existe algum motivo pendente para solicitar o reinício do App
        AjustesUtils.checkPendingUpdates(this) {
            // Callback opcional caso precise atualizar algum dado em tela
        }
    }

    private fun initLaunchers() {
        safDirectoryPickerLauncher = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri: Uri? ->
            if (treeUri != null) {
                contentResolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                val sharedPrefBackup = getSharedPreferences("backup", MODE_PRIVATE)
                sharedPrefBackup.edit().putString("backup_uri", treeUri.toString()).apply()
                viewModel.loadBackupLocation()
                Toast.makeText(this, getString(R.string.backup_location_set, DocumentFile.fromTreeUri(this, treeUri)?.name), Toast.LENGTH_LONG).show()
                BackupManager(this).dataChanged()
            }
        }

        exportadorExcelLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) { uri: Uri? ->
            if (uri != null) iniciaExportacaoExcel(uri)
        }

        importadorExcelLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) iniciaImportacaoExcel(uri)
        }

        importadorPdfLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) iniciaImportacaoPDF(uri)
        }

        importadorBancoAntigoLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) iniciaImportacaoBancoAntigo(uri)
        }
    }

    private fun isNotificationServiceEnabled(): Boolean {
        val pkgName = packageName
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
        return flat != null && flat.contains(pkgName)
    }

    private fun openSafDirectoryPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
        val uriString = getSharedPreferences("backup", MODE_PRIVATE).getString("backup_uri", "")
        if (!uriString.isNullOrEmpty()) {
            intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI, uriString.toUri())
        }
        safDirectoryPickerLauncher.launch(null)
    }

    private fun executeManualBackup() {
        BackupUtils.flushDatabases(this)
        val uriString = getSharedPreferences("backup", MODE_PRIVATE).getString("backup_uri", "")
        if (uriString.isNullOrEmpty()) {
            Toast.makeText(this, getString(R.string.error_backup_location_not_set), Toast.LENGTH_LONG).show()
            return
        }
        val backupUri = uriString.toUri()
        BackupUtils.copiaBD(this, backupUri)
        BackupUtils.copiaSharedPreferences(this, backupUri)
        Toast.makeText(this, getString(R.string.backup_complete), Toast.LENGTH_SHORT).show()
    }

    private fun executeManualRestore() {
        val uriString = getSharedPreferences("backup", MODE_PRIVATE).getString("backup_uri", "")
        if (uriString.isNullOrEmpty()) {
            Toast.makeText(this, getString(R.string.error_restore_location_not_set), Toast.LENGTH_LONG).show()
            return
        }
        val restoreUri = uriString.toUri()
        DBContas.getInstance(this).close()
        AppDatabase.closeDatabase()

        System.gc()
        System.runFinalization()

        BackupUtils.restauraBD(this, restoreUri)
        BackupUtils.restauraSharedPreferences(this, restoreUri)

        Toast.makeText(this, getString(R.string.dica_restaura_bd), Toast.LENGTH_SHORT).show()
        restartReasonState = REASON_DB_RESTORE
    }

    private fun iniciaExportacaoExcel(uri: Uri) {
        val c = Calendar.getInstance()
        val tarefa = ExportarExcelTarefa(uri, c.get(Calendar.MONTH) + 1, c.get(Calendar.YEAR))
        BarraProgresso(this, tarefa).execute()
    }

    private fun iniciaImportacaoExcel(uri: Uri) {
        viewModel.lerExcel(uri)
    }

    private fun iniciaImportacaoPDF(uri: Uri) {
        viewModel.lerPDF(uri)
    }

    private fun iniciaImportacaoBancoAntigo(uri: Uri) {
        BarraProgresso(this, ImportarBancoAntigoTarefa(uri)).execute()
    }
}