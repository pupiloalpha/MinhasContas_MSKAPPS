package com.msk.minhascontas.features.listas

import android.annotation.SuppressLint
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import com.msk.minhascontas.R
import com.msk.minhascontas.db.ContasRepository
import com.msk.minhascontas.ui.layouts.SharedContaItem

@SuppressLint("LocalContextGetResourceValueCall", "LocalContextConfigurationRead")
@Composable
fun ListaMensalContasScreen(
    mes: Int,
    ano: Int,
    dia: Int = 0,
    tipo: Int = -1,
    filtro: Int = -1,
    categoria: Int = -1,
    repository: ContasRepository,
    viewModel: ListaMensalViewModel = viewModel(),
    selectedIds: Set<Long> = emptySet(),
    onSelectionChange: (Set<Long>) -> Unit = {},
    onEditarConta: ((List<Long>) -> Unit)? = null,
    onCoachClick: ((String) -> Unit)? = null,
    onListaAtualizada: (() -> Unit)? = null
) {
    val contasState by remember(mes, ano, dia, tipo, filtro, categoria, viewModel) {
        viewModel.getContasFlow(mes, ano, dia, tipo, filtro, categoria)
    }.collectAsState(initial = emptyList())

    Box(modifier = Modifier.fillMaxSize()) {
        if (contasState.isEmpty()) {
            Text(
                text = stringResource(R.string.dica_vazio),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.Center)
            )
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(items = contasState, key = { it.idConta }) { conta ->
                    SharedContaItem(
                        conta = conta,
                        isSelected = selectedIds.contains(conta.idConta),
                        showFullDate = false, // Em lista mensal focamos no dia
                        onClick = {
                            if (selectedIds.isEmpty()) {
                                if (conta.isCoach() && onCoachClick != null) {
                                    onCoachClick(conta.codigo)
                                } else {
                                    onSelectionChange(setOf(conta.idConta))
                                }
                            } else {
                                val novoSet = if (selectedIds.contains(conta.idConta)) {
                                    selectedIds - conta.idConta
                                } else {
                                    selectedIds + conta.idConta
                                }
                                onSelectionChange(novoSet)
                            }
                        },
                        onLongClick = {
                            if (selectedIds.isEmpty()) {
                                onSelectionChange(setOf(conta.idConta))
                            }
                        },
                        onTogglePagamento = {
                            viewModel.togglePagamento(conta)
                            onListaAtualizada?.invoke()
                        }
                    )
                }
            }
        }
    }
}
