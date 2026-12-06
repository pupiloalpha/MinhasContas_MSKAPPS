package com.msk.minhascontas.features.info

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.msk.minhascontas.R

/**
 * Diálogo para edição de preferências de texto (ex: resposta secreta).
 */
@Composable
fun EditTextPreferenceDialog(
    title: String,
    initialValue: String,
    isPassword: Boolean = false,
    onDismiss: () -> Unit,
    onValueSaved: (String) -> Unit
) {
    var text by remember { mutableStateOf(initialValue) }
    var localVisivel by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                visualTransformation = if (isPassword && !localVisivel) PasswordVisualTransformation() else VisualTransformation.None,
                trailingIcon = if (isPassword) {
                    {
                        val imagem = if (localVisivel) Icons.Filled.Visibility else Icons.Filled.VisibilityOff
                        val descricao = if (localVisivel) "Ocultar" else "Mostrar"

                        IconButton(onClick = { localVisivel = !localVisivel }) {
                            Icon(imageVector = imagem, contentDescription = descricao)
                        }
                    }
                } else null,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline
                )
            )
        },
        confirmButton = {
            TextButton(onClick = { onValueSaved(text) }) {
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

/**
 * Diálogo rico e estruturado para orientar a migração/troca de aparelho.
 * Reutiliza o componente de cartão de passo padronizado.
 */
@Composable
fun MigrationGuideDialog(
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.migracao_dialog_titulo),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.migracao_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                MigrationStepCard(
                    stepNumber = "1",
                    title = stringResource(R.string.migracao_step1_title),
                    description = stringResource(R.string.migracao_step1_desc)
                )

                MigrationStepCard(
                    stepNumber = "2",
                    title = stringResource(R.string.migracao_step2_title),
                    description = stringResource(R.string.migracao_step2_desc)
                )

                MigrationStepCard(
                    stepNumber = "3",
                    title = stringResource(R.string.migracao_step3_title),
                    description = stringResource(R.string.migracao_step3_desc)
                )

                MigrationStepCard(
                    stepNumber = "4",
                    title = stringResource(R.string.migracao_step4_title),
                    description = stringResource(R.string.migracao_step4_desc)
                )

                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(R.string.migracao_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Text(stringResource(R.string.ok), color = MaterialTheme.colorScheme.onPrimary)
            }
        }
    )
}

/**
 * Componente reutilizável para exibição de etapas em guias e assistentes.
 */
@Composable
fun MigrationStepCard(
    stepNumber: String,
    title: String,
    description: String
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = stepNumber,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Diálogo de progresso e resultado para importação de planilhas e arquivos.
 */
@Composable
fun ImportProcessDialog(
    importState: AjustesViewModel.ImportState,
    importError: String?,
    pdfProgress: Pair<Int, Int>,
    importSummary: com.msk.minhascontas.features.pdf.ImportSummary?,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    onClearDb: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (importState == AjustesViewModel.ImportState.ERROR) onCancel() },
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (importState == AjustesViewModel.ImportState.ERROR) stringResource(R.string.titulo_atencao)
                    else stringResource(R.string.importar_excel),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (importState == AjustesViewModel.ImportState.ERROR) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = importError ?: stringResource(R.string.dica_erro_importacao_falhou),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                fontWeight = FontWeight.Bold
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.error.copy(alpha = 0.2f))
                            Text(
                                text = stringResource(R.string.excel_error_tip),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (importState != AjustesViewModel.ImportState.READING) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (importState != AjustesViewModel.ImportState.READING) colorResource(R.color.receita_color) else MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.import_step_reading) +
                                    if (importState == AjustesViewModel.ImportState.READING && pdfProgress.second > 0) " (${pdfProgress.first}/${pdfProgress.second})" else "",
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    if (importState == AjustesViewModel.ImportState.ANALYZING || importState == AjustesViewModel.ImportState.SUCCESS) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (importState == AjustesViewModel.ImportState.SUCCESS) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (importState == AjustesViewModel.ImportState.SUCCESS) colorResource(R.color.receita_color) else MaterialTheme.colorScheme.outline,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.import_step_analyzing),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    if (importState == AjustesViewModel.ImportState.SUCCESS && importSummary != null) {
                        HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)

                        Text(
                            text = stringResource(R.string.import_ready, importSummary.totalRegistros),
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        if (importSummary.totalDuplicados > 0) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(8.dp)) {
                                    Text(
                                        text = stringResource(R.string.import_duplicate_warning, importSummary.totalDuplicados),
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = stringResource(R.string.limpar_banco_antes),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f)
                                    )
                                }
                            }
                        }
                    } else if (importState == AjustesViewModel.ImportState.READING || importState == AjustesViewModel.ImportState.ANALYZING) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (importState == AjustesViewModel.ImportState.SUCCESS) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (importSummary != null && importSummary.totalDuplicados > 0) {
                        TextButton(
                            onClick = onClearDb,
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                        ) {
                            Text(stringResource(R.string.pref_titulo_apagatudo))
                        }
                    }
                    Button(
                        onClick = onConfirm,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Text(stringResource(R.string.confirmar), color = MaterialTheme.colorScheme.onPrimary)
                    }
                }
            } else if (importState == AjustesViewModel.ImportState.ERROR) {
                Button(onClick = onCancel) {
                    Text(stringResource(R.string.ok))
                }
            }
        },
        dismissButton = {
            if (importState == AjustesViewModel.ImportState.SUCCESS) {
                TextButton(onClick = onCancel) {
                    Text(stringResource(R.string.cancelar), color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    )
}

