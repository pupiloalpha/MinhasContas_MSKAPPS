package com.msk.minhascontas.features.info

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.msk.minhascontas.R
import com.msk.minhascontas.features.excel.ImportarPreviewScreen
import com.msk.minhascontas.ui.layouts.MCAlertDialog
import com.msk.minhascontas.ui.layouts.MCListDialog
import com.msk.minhascontas.ui.layouts.RestartAppDialog
import com.msk.minhascontas.ui.layouts.StandardTopAppBar
import com.msk.minhascontas.ui.theme.MinhasContasDialogTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AjustesScreen(
    viewModel: AjustesViewModel,
    onBackClick: () -> Unit,
    onNavigateToPersonalizarCategorias: () -> Unit,
    onNavigateToPlanejamento: () -> Unit,
    onSelectBackupFolder: () -> Unit,
    onExecuteBackup: () -> Unit,
    onExecuteRestore: () -> Unit,
    onExportExcel: () -> Unit,
    onImportExcel: () -> Unit,
    onImportPDF: () -> Unit,
    onImportOldDB: () -> Unit,
    onDeleteAll: () -> Unit,
    isNotificationServiceEnabled: Boolean,
    onOpenNotificationSettings: () -> Unit,
    onPreferenceChanged: () -> Unit,
    restartReason: String? = null,
    onRestartReasonChange: (String?) -> Unit = {},
    isLoading: Boolean = false,
    loadingMessage: String = ""
) {
    val context = LocalContext.current
    val appVersion by viewModel.appVersion.observeAsState("N/A")
    val backupLocation by viewModel.backupLocation.observeAsState("")

    val importSuccessFormat = stringResource(R.string.dica_importacao_sucesso)
    val deleteEverythingMsg = stringResource(R.string.dica_exclusao_bd)

    val importSummary by viewModel.importSummary.collectAsState()
    val importState by viewModel.importState.collectAsState()
    val importError by viewModel.importError.collectAsState()
    val pdfProgress by viewModel.pdfProgress.collectAsState()
    var showPreview by remember { mutableStateOf(false) }

    // Estados para os Diálogos
    var showOrderDialog by remember { mutableStateOf(false) }
    var showPasswordDialog by remember { mutableStateOf(false) }
    var showQuestionDialog by remember { mutableStateOf(false) }
    var showAnswerDialog by remember { mutableStateOf(false) }
    var showDeleteAllDialog by remember { mutableStateOf(false) }
    var showNotificationDialog by remember { mutableStateOf(false) }
    var showMigrationDialog by remember { mutableStateOf(false) }

    // Estado do Assistente de Segurança (Wizard)
    var showSecurityWizardDialog by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.systemBarsPadding(),
            topBar = {
                StandardTopAppBar(
                    title = stringResource(R.string.menu_ajustes),
                    onBackClick = onBackClick,
                    containerColor = MaterialTheme.colorScheme.primary
                )
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                // CATEGORIA: EXIBIÇÃO E COMPORTAMENTO
                item { PreferenceCategory(stringResource(R.string.pref_titulo_geral)) }

                item {
                    val key = stringResource(R.string.pref_key_ordem)
                    val entries = stringArrayResource(R.array.ordem_contas)
                    val values = stringArrayResource(R.array.ordem_contas_valores)
                    val currentValue = viewModel.getPreference(key, values[0])
                    val currentIndex = values.indexOf(currentValue).coerceAtLeast(0)

                    PreferenceItem(
                        title = stringResource(R.string.pref_dialogo_ordem),
                        summary = entries[currentIndex],
                        onClick = { showOrderDialog = true }
                    )

                    if (showOrderDialog) {
                        MCListDialog(
                            title = stringResource(R.string.pref_titulo_ordem),
                            entries = entries,
                            values = values,
                            currentValue = currentValue,
                            onDismissRequest = { showOrderDialog = false },
                            onValueSelected = {
                                viewModel.setPreference(key, it)
                                showOrderDialog = false
                                onPreferenceChanged()
                            }
                        )
                    }
                }

                item {
                    val key = stringResource(R.string.pref_key_resumo)
                    var checked by remember { mutableStateOf(viewModel.getPreference(key, true)) }
                    SwitchPreferenceItem(
                        title = stringResource(R.string.pref_titulo_resumo),
                        summary = if (checked) stringResource(R.string.pref_descricao_resumo_mensal) else stringResource(R.string.pref_descricao_resumo_diario),
                        checked = checked,
                        onCheckedChange = {
                            checked = it
                            viewModel.setPreference(key, it)
                            onPreferenceChanged()
                        }
                    )
                }

                item {
                    val key = stringResource(R.string.pref_key_categoria)
                    var checked by remember { mutableStateOf(viewModel.getPreference(key, false)) }
                    SwitchPreferenceItem(
                        title = stringResource(R.string.pref_titulo_categoria),
                        summary = if (checked) stringResource(R.string.pref_descricao_categoria) else stringResource(R.string.pref_descricao_sem_categoria),
                        checked = checked,
                        onCheckedChange = {
                            checked = it
                            viewModel.setPreference(key, it)
                            onPreferenceChanged()
                        }
                    )
                }

                item {
                    val key = stringResource(R.string.pref_key_saldo)
                    var checked by remember { mutableStateOf(viewModel.getPreference(key, false)) }
                    SwitchPreferenceItem(
                        title = stringResource(R.string.pref_titulo_saldo),
                        summary = if (checked) stringResource(R.string.pref_descricao_saldo_somado) else stringResource(R.string.pref_descricao_saldo_real),
                        checked = checked,
                        onCheckedChange = {
                            checked = it
                            viewModel.setPreference(key, it)
                            onPreferenceChanged()
                        }
                    )
                }

                item {
                    val key = stringResource(R.string.pref_key_auto_import_fixas)
                    var checked by remember { mutableStateOf(viewModel.getPreference(key, false)) }
                    SwitchPreferenceItem(
                        title = stringResource(R.string.pref_titulo_auto_import_fixas),
                        summary = if (checked) stringResource(R.string.pref_descricao_auto_import_fixas_on) else stringResource(R.string.pref_descricao_auto_import_fixas_off),
                        checked = checked,
                        onCheckedChange = {
                            checked = it
                            viewModel.setPreference(key, it)
                            onPreferenceChanged()
                        }
                    )
                }

                item {
                    val key = stringResource(R.string.pref_key_pagamento)
                    var checked by remember { mutableStateOf(viewModel.getPreference(key, false)) }
                    SwitchPreferenceItem(
                        title = stringResource(R.string.pref_titulo_pagamento),
                        summary = if (checked) stringResource(R.string.pref_descricao_autopagamento) else stringResource(R.string.pref_descricao_editapagamento),
                        checked = checked,
                        onCheckedChange = {
                            checked = it
                            viewModel.setPreference(key, it)
                            onPreferenceChanged()
                        }
                    )
                }

                // CATEGORIA: RECURSOS E PERSONALIZAÇÃO
                item { PreferenceCategory(stringResource(R.string.pref_titulo_categoria_recursos)) }
                item {
                    PreferenceItem(
                        title = stringResource(R.string.pref_titulo_personalizar_categorias),
                        summary = stringResource(R.string.pref_descricao_personalizar_categorias),
                        onClick = onNavigateToPersonalizarCategorias
                    )
                }
                item {
                    PreferenceItem(
                        title = stringResource(R.string.pref_titulo_planejamento_financeiro),
                        summary = stringResource(R.string.pref_descricao_planejamento_financeiro),
                        onClick = onNavigateToPlanejamento
                    )
                }
                item {
                    val key = stringResource(R.string.pref_key_notificacao)
                    var checked by remember { mutableStateOf(viewModel.getPreference(key, false)) }
                    SwitchPreferenceItem(
                        title = stringResource(R.string.pref_titulo_notificacao),
                        summary = stringResource(R.string.pref_descricao_notificacao),
                        checked = checked,
                        onCheckedChange = {
                            checked = it
                            viewModel.setPreference(key, it)
                            if (it && !isNotificationServiceEnabled) {
                                showNotificationDialog = true
                            }
                        }
                    )

                    if (showNotificationDialog) {
                        MCAlertDialog(
                            onDismissRequest = { showNotificationDialog = false },
                            title = stringResource(R.string.pref_titulo_notificacao),
                            text = stringResource(R.string.msg_permissao_notificacao),
                            confirmLabel = stringResource(R.string.ir_para_configuracoes),
                            onConfirm = {
                                onOpenNotificationSettings()
                                showNotificationDialog = false
                            },
                            dismissLabel = stringResource(R.string.cancelar)
                        )
                    }
                }

                // CATEGORIA: ALERTAS E NOTIFICAÇÕES INTERNAS
                item { PreferenceCategory(stringResource(R.string.pref_titulo_alertas)) }
                item {
                    val key = stringResource(R.string.pref_alert_vencimento_key)
                    var checked by remember { mutableStateOf(viewModel.getPreference(key, true)) }
                    SwitchPreferenceItem(
                        title = stringResource(R.string.pref_alert_vencimento_titulo),
                        summary = stringResource(R.string.pref_alert_vencimento_desc),
                        checked = checked,
                        onCheckedChange = {
                            checked = it
                            viewModel.setPreference(key, it)
                            onPreferenceChanged()
                        }
                    )
                }
                item {
                    val key = stringResource(R.string.pref_alert_limite_categoria_key)
                    var checked by remember { mutableStateOf(viewModel.getPreference(key, true)) }
                    SwitchPreferenceItem(
                        title = stringResource(R.string.pref_alert_limite_categoria_titulo),
                        summary = stringResource(R.string.pref_alert_limite_categoria_desc),
                        checked = checked,
                        onCheckedChange = {
                            checked = it
                            viewModel.setPreference(key, it)
                            onPreferenceChanged()
                        }
                    )
                }
                item {
                    val key = stringResource(R.string.pref_alert_objetivo_plano_key)
                    var checked by remember { mutableStateOf(viewModel.getPreference(key, true)) }
                    SwitchPreferenceItem(
                        title = stringResource(R.string.pref_alert_objetivo_plano_titulo),
                        summary = stringResource(R.string.pref_alert_objetivo_plano_desc),
                        checked = checked,
                        onCheckedChange = {
                            checked = it
                            viewModel.setPreference(key, it)
                            onPreferenceChanged()
                        }
                    )
                }
                item {
                    val key = stringResource(R.string.pref_alert_receita_referencia_key)
                    var checked by remember { mutableStateOf(viewModel.getPreference(key, true)) }
                    SwitchPreferenceItem(
                        title = stringResource(R.string.pref_alert_receita_referencia_titulo),
                        summary = stringResource(R.string.pref_alert_receita_referencia_desc),
                        checked = checked,
                        onCheckedChange = {
                            checked = it
                            viewModel.setPreference(key, it)
                            onPreferenceChanged()
                        }
                    )
                }
                item {
                    val key = stringResource(R.string.pref_alert_despesa_receita_key)
                    var checked by remember { mutableStateOf(viewModel.getPreference(key, true)) }
                    SwitchPreferenceItem(
                        title = stringResource(R.string.pref_alert_despesa_receita_titulo),
                        summary = stringResource(R.string.pref_alert_despesa_receita_desc),
                        checked = checked,
                        onCheckedChange = {
                            checked = it
                            viewModel.setPreference(key, it)
                            onPreferenceChanged()
                        }
                    )
                }
                item {
                    val key = stringResource(R.string.pref_alert_falta_aplicacao_key)
                    var checked by remember { mutableStateOf(viewModel.getPreference(key, true)) }
                    SwitchPreferenceItem(
                        title = stringResource(R.string.pref_alert_falta_aplicacao_titulo),
                        summary = stringResource(R.string.pref_alert_falta_aplicacao_desc),
                        checked = checked,
                        onCheckedChange = {
                            checked = it
                            viewModel.setPreference(key, it)
                            onPreferenceChanged()
                        }
                    )
                }
                item {
                    val key = stringResource(R.string.pref_alert_fim_serie_key)
                    var checked by remember { mutableStateOf(viewModel.getPreference(key, true)) }
                    SwitchPreferenceItem(
                        title = stringResource(R.string.pref_alert_fim_serie_titulo),
                        summary = stringResource(R.string.pref_alert_fim_serie_desc),
                        checked = checked,
                        onCheckedChange = {
                            checked = it
                            viewModel.setPreference(key, it)
                            onPreferenceChanged()
                        }
                    )
                }

                // CATEGORIA: SEGURANÇA E ACESSO
                item { PreferenceCategory(stringResource(R.string.titulo_acesso)) }
                item {
                    val keyAcesso = stringResource(R.string.pref_key_acesso)
                    val keySenha = stringResource(R.string.pref_key_senha)
                    val keyResposta = "resposta_secreta"

                    var checked by remember { mutableStateOf(viewModel.getPreference(keyAcesso, false)) }

                    SwitchPreferenceItem(
                        title = stringResource(R.string.pref_titulo_acesso),
                        summary = if (checked) stringResource(R.string.pref_descricao_acesso_negado) else stringResource(R.string.pref_descricao_acesso_livre),
                        checked = checked,
                        onCheckedChange = { isChecking ->
                            if (isChecking) {
                                val senhaValida = viewModel.getPreference(keySenha, "").isNotBlank()
                                val respostaValida = viewModel.getPreference(keyResposta, "").isNotBlank()

                                if (senhaValida && respostaValida) {
                                    checked = true
                                    viewModel.setPreference(keyAcesso, true)
                                    onPreferenceChanged()
                                } else {
                                    showSecurityWizardDialog = true
                                }
                            } else {
                                checked = false
                                viewModel.setPreference(keyAcesso, false)
                                onPreferenceChanged()
                            }
                        }
                    )

                    if (showSecurityWizardDialog) {
                        MinhasContasDialogTheme {
                            SecuritySetupWizardDialog(
                                viewModel = viewModel,
                                onDismiss = {
                                    showSecurityWizardDialog = false
                                },
                                onCompleted = {
                                    viewModel.setPreference(keyAcesso, true)
                                    checked = true
                                    showSecurityWizardDialog = false
                                    onPreferenceChanged()
                                }
                            )
                        }
                    }
                }

                item {
                    val key = stringResource(R.string.pref_key_senha)
                    val senha = viewModel.getPreference(key, "")
                    PreferenceItem(
                        title = stringResource(R.string.pref_titulo_senha),
                        summary = if (senha.isEmpty()) stringResource(R.string.pref_descricao_senha) else stringResource(R.string.pref_descricao_senha_definida),
                        onClick = { showPasswordDialog = true }
                    )
                    if (showPasswordDialog) {
                        MinhasContasDialogTheme {
                            EditTextPreferenceDialog(
                                title = stringResource(R.string.pref_dialogo_senha),
                                initialValue = senha,
                                isPassword = true,
                                onDismiss = { showPasswordDialog = false },
                                onValueSaved = {
                                    viewModel.setPreference(key, it)
                                    showPasswordDialog = false
                                }
                            )
                        }
                    }
                }

                item {
                    val key = "pergunta_seguranca_id"
                    val entries = stringArrayResource(R.array.perguntas_seguranca)
                    val values = stringArrayResource(R.array.perguntas_seguranca_valores)
                    val currentValue = viewModel.getPreference(key, "0")
                    val currentIndex = values.indexOf(currentValue).coerceAtLeast(0)

                    PreferenceItem(
                        title = stringResource(R.string.titulo_pergunta_secreta),
                        summary = entries[currentIndex],
                        onClick = { showQuestionDialog = true }
                    )

                    if (showQuestionDialog) {
                        MCListDialog(
                            title = stringResource(R.string.titulo_pergunta_secreta),
                            entries = entries,
                            values = values,
                            currentValue = currentValue,
                            onDismissRequest = { showQuestionDialog = false },
                            onValueSelected = {
                                viewModel.setPreference(key, it)
                                showQuestionDialog = false
                            }
                        )
                    }
                }

                item {
                    val key = "resposta_secreta"
                    val resposta = viewModel.getPreference(key, "")
                    PreferenceItem(
                        title = stringResource(R.string.dica_resposta_secreta_ajustes),
                        summary = if (resposta.isEmpty()) stringResource(R.string.dica_resposta_secreta_ajustes_summary) else stringResource(R.string.resposta_definida),
                        onClick = { showAnswerDialog = true }
                    )
                    if (showAnswerDialog) {
                        MinhasContasDialogTheme {
                            EditTextPreferenceDialog(
                                title = stringResource(R.string.titulo_pergunta_secreta),
                                initialValue = resposta,
                                isPassword = true,
                                onDismiss = { showAnswerDialog = false },
                                onValueSaved = {
                                    viewModel.setPreference(key, it)
                                    showAnswerDialog = false
                                }
                            )
                        }
                    }
                }

                // CATEGORIA: BACKUP E RESTAURAÇÃO
                item { PreferenceCategory(stringResource(R.string.pref_titulo_bkup_restaura)) }

                item {
                    PreferenceItem(
                        title = stringResource(R.string.pref_titulo_migracao),
                        summary = stringResource(R.string.pref_descricao_migracao),
                        onClick = { showMigrationDialog = true }
                    )
                    if (showMigrationDialog) {
                        MinhasContasDialogTheme {
                            MigrationGuideDialog(onDismiss = { showMigrationDialog = false })
                        }
                    }
                }

                item {
                    val key = stringResource(R.string.pref_key_auto_bkup)
                    var checked by remember { mutableStateOf(viewModel.getPreference(key, true)) }
                    SwitchPreferenceItem(
                        title = stringResource(R.string.pref_titulo_auto_bkup),
                        summary = if (checked) stringResource(R.string.pref_descricao_auto_bkup_on) else stringResource(R.string.pref_descricao_auto_bkup_off),
                        checked = checked,
                        onCheckedChange = {
                            checked = it
                            viewModel.setPreference(key, it)
                            onPreferenceChanged()
                        }
                    )
                }
                item {
                    PreferenceItem(
                        title = stringResource(R.string.pref_titulo_bkup_select_folder),
                        summary = if (backupLocation.isEmpty()) stringResource(R.string.pref_descricao_bkup_select_folder) else "${stringResource(R.string.pref_descricao_bkup_local_chosen)}: $backupLocation",
                        onClick = onSelectBackupFolder
                    )
                }
                if (backupLocation.isNotEmpty()) {
                    item {
                        PreferenceItem(
                            title = stringResource(R.string.pref_titulo_bkup_execute),
                            summary = stringResource(R.string.pref_descricao_bkup_execute),
                            onClick = onExecuteBackup
                        )
                    }
                    item {
                        PreferenceItem(
                            title = stringResource(R.string.pref_titulo_restaura_execute),
                            summary = stringResource(R.string.pref_descricao_restaura_execute),
                            onClick = onExecuteRestore
                        )
                    }
                }

                // CATEGORIA: EXPORTAÇÃO E IMPORTAÇÃO
                item { PreferenceCategory(stringResource(R.string.pref_titulo_categoria_exportar)) }
                item {
                    PreferenceItem(
                        title = stringResource(R.string.pref_titulo_exportar),
                        summary = stringResource(R.string.pref_descricao_exportar),
                        onClick = onExportExcel
                    )
                }
                item {
                    PreferenceItem(
                        title = stringResource(R.string.pref_titulo_importar),
                        summary = stringResource(R.string.pref_descricao_importar),
                        onClick = onImportExcel
                    )
                }
                item {
                    PreferenceItem(
                        title = stringResource(R.string.pref_titulo_importar_pdf),
                        summary = stringResource(R.string.pref_descricao_importar_pdf),
                        onClick = onImportPDF
                    )
                }
                item {
                    PreferenceItem(
                        title = stringResource(R.string.pref_titulo_importar_banco_antigo),
                        summary = stringResource(R.string.pref_descricao_importar_banco_antigo),
                        onClick = onImportOldDB
                    )
                }

                // CATEGORIA: MANUTENÇÃO
                item { PreferenceCategory(stringResource(R.string.pref_titulo_apagatudo)) }
                item {
                    PreferenceItem(
                        title = stringResource(R.string.pref_titulo_apagatudo),
                        summary = stringResource(R.string.pref_descricao_apagatudo),
                        titleColor = colorResource(R.color.despesa_color),
                        onClick = { showDeleteAllDialog = true }
                    )

                    if (showDeleteAllDialog) {
                        MCAlertDialog(
                            onDismissRequest = { showDeleteAllDialog = false },
                            title = stringResource(R.string.titulo_exclui_tudo),
                            text = stringResource(R.string.texto_exclui_tudo),
                            onConfirm = {
                                onDeleteAll()
                                showDeleteAllDialog = false
                            },
                            dismissLabel = stringResource(R.string.cancelar)
                        )
                    }
                }

                // CATEGORIA: SOBRE
                item { PreferenceCategory(stringResource(R.string.pref_titulo_categoria_info)) }
                item {
                    PreferenceItem(
                        title = stringResource(R.string.pref_titulo_autor),
                        summary = stringResource(R.string.pref_descricao_autor)
                    )
                }
                item {
                    PreferenceItem(
                        title = stringResource(R.string.pref_titulo_versao),
                        summary = appVersion
                    )
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }

        // Overlay de Preview de Importação
        if (showPreview) {
            importSummary?.let { summary ->
                MinhasContasDialogTheme {
                    ImportarPreviewScreen(
                        summary = summary,
                        onConfirm = { contas, gerarFuturas ->
                            viewModel.confirmarImportacao(contas, gerarFuturas) { total ->
                                showPreview = false
                                Toast.makeText(
                                    context,
                                    String.format(importSuccessFormat, total),
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        },
                        onCancel = {
                            showPreview = false
                            viewModel.cancelarImportacao()
                        }
                    )
                }
            }
        }

        // Diálogo de Processamento de Importação
        if (importState != AjustesViewModel.ImportState.IDLE && !showPreview) {
            MinhasContasDialogTheme {
                ImportProcessDialog(
                    importState = importState,
                    importError = importError,
                    pdfProgress = pdfProgress,
                    importSummary = importSummary,
                    onConfirm = { showPreview = true },
                    onCancel = { viewModel.cancelarImportacao() },
                    onClearDb = {
                        viewModel.excluirTudo {
                            Toast.makeText(context, deleteEverythingMsg, Toast.LENGTH_SHORT).show()
                            viewModel.confirmarLimpezaEDuplicados()
                        }
                    }
                )
            }
        }

        LaunchedEffect(importSummary) {
            if (importSummary == null) showPreview = false
        }
    }

    if (isLoading) {
        Dialog(onDismissRequest = {}) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator()
                    if (loadingMessage.isNotEmpty()) {
                        Spacer(Modifier.height(16.dp))
                        Text(text = loadingMessage, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }

    if (restartReason != null) {
        RestartAppDialog(
            reason = restartReason,
            onDismiss = { onRestartReasonChange(null) }
        )
    }
}

@Composable
fun SecuritySetupWizardDialog(
    viewModel: AjustesViewModel,
    onDismiss: () -> Unit,
    onCompleted: () -> Unit
) {
    val keySenha = stringResource(R.string.pref_key_senha)
    val keyPerguntaId = "pergunta_seguranca_id"
    val keyResposta = "resposta_secreta"

    val perguntasEntries = stringArrayResource(R.array.perguntas_seguranca)
    val perguntasValues = stringArrayResource(R.array.perguntas_seguranca_valores)

    var currentSenha by remember { mutableStateOf(viewModel.getPreference(keySenha, "")) }
    var currentPerguntaId by remember { mutableStateOf(viewModel.getPreference(keyPerguntaId, "0")) }
    var currentResposta by remember { mutableStateOf(viewModel.getPreference(keyResposta, "")) }

    var senhaVisivel by remember { mutableStateOf(false) }
    var respostaVisivel by remember { mutableStateOf(false) }

    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.pref_titulo_acesso)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.pref_descricao_senha),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = currentSenha,
                    onValueChange = {
                        currentSenha = it
                        errorMsg = null
                    },
                    label = { Text(stringResource(R.string.pref_titulo_senha)) },
                    singleLine = true,
                    visualTransformation = if (senhaVisivel) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        val imagem = if (senhaVisivel) Icons.Filled.Visibility else Icons.Filled.VisibilityOff
                        val descricao = if (senhaVisivel) "Ocultar senha" else "Mostrar senha"

                        IconButton(onClick = { senhaVisivel = !senhaVisivel }) {
                            Icon(imageVector = imagem, contentDescription = descricao)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                Text(
                    text = stringResource(R.string.titulo_pergunta_secreta),
                    style = MaterialTheme.typography.titleMedium
                )

                var dropdownExpanded by remember { mutableStateOf(false) }
                val selectedIndex = perguntasValues.indexOf(currentPerguntaId).coerceAtLeast(0)

                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { dropdownExpanded = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(perguntasEntries.getOrElse(selectedIndex) { "" })
                    }
                    DropdownMenu(
                        expanded = dropdownExpanded,
                        onDismissRequest = { dropdownExpanded = false }
                    ) {
                        perguntasEntries.forEachIndexed { idx, itemText ->
                            DropdownMenuItem(
                                text = { Text(itemText) },
                                onClick = {
                                    if (idx < perguntasValues.size) {
                                        currentPerguntaId = perguntasValues[idx]
                                    }
                                    dropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = currentResposta,
                    onValueChange = {
                        currentResposta = it
                        errorMsg = null
                    },
                    label = { Text(stringResource(R.string.dica_resposta_secreta_ajustes)) },
                    singleLine = true,
                    visualTransformation = if (respostaVisivel) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        val imagem = if (respostaVisivel) Icons.Filled.Visibility else Icons.Filled.VisibilityOff
                        val descricao = if (respostaVisivel) "Ocultar resposta" else "Mostrar resposta"

                        IconButton(onClick = { respostaVisivel = !respostaVisivel }) {
                            Icon(imageVector = imagem, contentDescription = descricao)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                if (errorMsg != null) {
                    Text(
                        text = errorMsg!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (currentSenha.isBlank()) {
                        errorMsg = "A senha não pode estar em branco."
                        return@TextButton
                    }
                    if (currentResposta.isBlank()) {
                        errorMsg = "A resposta de segurança não pode estar em branco."
                        return@TextButton
                    }

                    viewModel.setPreference(keySenha, currentSenha)
                    viewModel.setPreference(keyPerguntaId, currentPerguntaId)
                    viewModel.setPreference(keyResposta, currentResposta)

                    onCompleted()
                }
            ) {
                Text(stringResource(R.string.salvar), color = MaterialTheme.colorScheme.primary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancelar), color = MaterialTheme.colorScheme.primary)
            }
        }
    )
}

@Composable
fun PreferenceCategory(title: String) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelLarge,
        color = colorResource(R.color.total_planejado_color),
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .padding(start = 16.dp, top = 24.dp, bottom = 8.dp)
    )
}

@Composable
fun PreferenceItem(
    title: String,
    summary: String? = null,
    titleColor: Color = Color.Unspecified,
    onClick: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = onClick != null) { onClick?.invoke() }
            .padding(16.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = titleColor
        )
        if (summary != null) {
            Text(
                text = summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun SwitchPreferenceItem(
    title: String,
    summary: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            if (summary != null) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colorResource(R.color.total_planejado_color),
                checkedTrackColor = colorResource(R.color.total_planejado_color).copy(alpha = 0.5f)
            )
        )
    }
}