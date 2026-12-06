package com.msk.minhascontas.features.listas

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.msk.minhascontas.MinhasContas
import com.msk.minhascontas.R
import com.msk.minhascontas.db.Conta
import com.msk.minhascontas.db.ContasContract
import com.msk.minhascontas.db.ContasRepository
import com.msk.minhascontas.db.ContaFilter
import com.msk.minhascontas.db.TipoExclusao
import com.msk.minhascontas.features.info.Ajustes
import com.msk.minhascontas.features.planos.PlanoFinanceiroActivity
import com.msk.minhascontas.ui.layouts.MCListDialog
import com.msk.minhascontas.ui.layouts.BasePaginadorScreen
import com.msk.minhascontas.ui.theme.MinhasContasTheme
import androidx.compose.runtime.saveable.rememberSaveable
import com.msk.minhascontas.utils.LabelUtils
import com.msk.minhascontas.features.contas.ContasViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat

class PaginadorListas : ComponentActivity() {

    private lateinit var repository: ContasRepository
    private lateinit var contasViewModel: ContasViewModel

    private var tipo = ContasContract.TIPO_DESPESA
    private var filtro = -1
    private var categoria = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        contasViewModel = ViewModelProvider(this)[ContasViewModel::class.java]
        repository = ContasRepository.getInstance(this)

        var initialPosition = MinhasContas.START_PAGE
        intent.extras?.let { bundle ->
            tipo = bundle.getInt("tipo", ContasContract.TIPO_DESPESA)
            categoria = bundle.getInt("categoria", -1)
            filtro = bundle.getInt("filtro", if (tipo == -1) -2 else -1)
            val receivedPos = bundle.getInt(MinhasContas.KEY_PAGINA, MinhasContas.START_PAGE)
            if (receivedPos >= 0) initialPosition = receivedPos
        }

        savedInstanceState?.let {
            initialPosition = it.getInt(MinhasContas.KEY_PAGINA, initialPosition)
        }

        contasViewModel.setViewPagerPosition(initialPosition)

        lifecycleScope.launch(Dispatchers.IO) {
            repository.confirmaPagamentos()
            repository.ajustaRepeticoesContas()
        }

        setContent {
            MinhasContasTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    val viewPagerPosition by contasViewModel.viewPagerPosition.collectAsState()
                    val currentDateState by contasViewModel.currentDateState.collectAsState()
                    val viewState by contasViewModel.viewState.collectAsState()
                    val isMonthly = viewState?.isMonthlySummary ?: true

                    var currentFiltro by rememberSaveable { mutableIntStateOf(filtro) }
                    val title = getScreenTitle(tipo, currentFiltro, categoria)

                    // Cálculo da cor dinâmica para a TopAppBar
                    val topBarColor = when (tipo) {
                        ContasContract.TIPO_RECEITA -> colorResource(R.color.azul)
                        ContasContract.TIPO_DESPESA -> colorResource(R.color.vermelho)
                        ContasContract.TIPO_APLICACAO -> colorResource(R.color.verde)
                        else -> colorResource(R.color.primary)
                    }

                    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
                    
                    // Garante a limpeza da seleção ao navegar entre meses/páginas
                    LaunchedEffect(viewPagerPosition) {
                        selectedIds = emptySet()
                    }

                    var refreshTotalTrigger by remember { mutableIntStateOf(0) }
                    var totalMensal by remember { mutableStateOf<Double?>(null) }

                    var showDeleteDialog by remember { mutableStateOf(false) }
                    var showFilterDialogState by remember { mutableStateOf(false) }
                    var contaParaExcluir by remember { mutableStateOf<Conta?>(null) }

                    val dinheiro = remember { NumberFormat.getCurrencyInstance(resources.configuration.locales[0]) }

                    LaunchedEffect(viewPagerPosition, currentDateState, isMonthly, currentFiltro, refreshTotalTrigger) {
                        val state = currentDateState ?: return@LaunchedEffect
                        withContext(Dispatchers.IO) {
                            val mes = state.mes
                            val ano = state.ano
                            val diaFim = if (isMonthly) -1 else state.dia

                            val total = if (tipo == -2) {
                                // Investimentos/Dívidas especial
                                val despesasCat8 = repository.somaValoresPorFiltro(ano, mes, ContasContract.TIPO_DESPESA, -1, 8, null, diaFim)
                                val aplicacoes = repository.somaValoresPorFiltro(ano, mes, ContasContract.TIPO_APLICACAO, -1, -1, null, diaFim)
                                despesasCat8 + aplicacoes
                            } else if (categoria >= 0) {
                                repository.somaValoresPorFiltro(ano, mes, tipo, -1, categoria, null, diaFim)
                            } else if (tipo != -1) {
                                val filter = ContaFilter().setMes(mes).setAno(ano).setDiaFim(diaFim).setTipo(tipo)
                                if (currentFiltro >= 0) {
                                    if (tipo == ContasContract.TIPO_DESPESA && currentFiltro == 4) filter.setPagamento(ContasContract.STATUS_PENDENTE)
                                    else if (tipo == ContasContract.TIPO_DESPESA && currentFiltro == 5) filter.setPagamento(ContasContract.STATUS_PAGO_RECEBIDO)
                                    else if (tipo == ContasContract.TIPO_RECEITA && currentFiltro == 3) filter.setPagamento(ContasContract.STATUS_PENDENTE)
                                    else if (tipo == ContasContract.TIPO_RECEITA && currentFiltro == 4) filter.setPagamento(ContasContract.STATUS_PAGO_RECEBIDO)
                                    else filter.setClasse(currentFiltro)
                                }
                                repository.calcularTotalMensal(mes, ano, tipo, filter)
                            } else {
                                repository.calcularTotalMensal(mes, ano, tipo, ContaFilter().setMes(mes).setAno(ano).setDiaFim(diaFim))
                            }
                            totalMensal = total
                        }
                    }

                    val subtitle = totalMensal?.let { dinheiro.format(it) }

                    BasePaginadorScreen(
                        title = title,
                        subtitle = subtitle,
                        topBarColor = topBarColor,
                        initialPage = viewPagerPosition,
                        contasViewModel = contasViewModel,
                        repository = repository,
                        selectedIds = selectedIds,
                        onSelectionClear = { selectedIds = emptySet() },
                        onFilterClick = if (tipo != -1) {
                            {
                                showFilterDialogState = true
                            }
                        } else null,
                        onEditarConta = { ids ->
                            lifecycleScope.launch(Dispatchers.IO) {
                                val firstConta = if (ids.isNotEmpty()) repository.getConta(ids[0]) else null
                                withContext(Dispatchers.Main) {
                                    if (firstConta?.isCoach() == true) {
                                        val intent = Intent(this@PaginadorListas, PlanoFinanceiroActivity::class.java).apply {
                                            putExtra("metaId", firstConta.codigo)
                                        }
                                        startActivity(intent)
                                    } else {
                                        val intent = Intent("com.msk.minhascontas.EDITACONTA").apply {
                                            if (ids.size == 1) {
                                                putExtra("id", ids[0])
                                            } else {
                                                putExtra("ids", ids.toLongArray())
                                            }
                                        }
                                        startActivity(intent)
                                    }
                                }
                            }
                        },
                        onExcluirContas = { ids ->
                            if (ids.size == 1) {
                                lifecycleScope.launch(Dispatchers.IO) {
                                    val c = repository.getConta(ids.first())
                                    withContext(Dispatchers.Main) {
                                        contaParaExcluir = c
                                        showDeleteDialog = true
                                    }
                                }
                            } else {
                                lifecycleScope.launch(Dispatchers.IO) {
                                    ids.forEach { repository.excluirConta(it) }
                                    withContext(Dispatchers.Main) {
                                        selectedIds = emptySet()
                                        refreshTotalTrigger++
                                    }
                                }
                            }
                        },
                        onListaAtualizada = {
                            refreshTotalTrigger++
                        },
                        onBackClick = {
                            prepararResultadoParaRetorno()
                            finish()
                        },
                        onSearchClick = {
                            val intent = Intent("com.msk.minhascontas.BUSCACONTA").apply {
                                putExtra(MinhasContas.KEY_PAGINA, viewPagerPosition)
                            }
                            startActivity(intent)
                        },
                        onAjustesClick = {
                            startActivity(Intent(this, Ajustes::class.java))
                        },
                        onSobreClick = {
                            startActivity(Intent("com.msk.minhascontas.SOBRE"))
                        },
                        onFabClick = {
                            val date = contasViewModel.currentDateState.value
                            val intent = Intent("com.msk.minhascontas.NOVACONTA").apply {
                                putExtra(MinhasContas.KEY_PAGINA, date?.nrPagina ?: viewPagerPosition)
                                putExtra(MinhasContas.KEY_MES, date?.mes ?: -1)
                                putExtra(MinhasContas.KEY_ANO, date?.ano ?: -1)
                            }
                            startActivity(intent)
                        }
                    ) { _, dateState ->
                        ListaMensalContasScreen(
                            mes = dateState.mes,
                            ano = dateState.ano,
                            dia = if (contasViewModel.viewState.collectAsState().value?.isMonthlySummary == false) dateState.dia else 0,
                            tipo = tipo,
                            filtro = currentFiltro,
                            categoria = categoria,
                            repository = repository,
                            selectedIds = selectedIds,
                            onSelectionChange = { selectedIds = it },
                            onEditarConta = { ids ->
                                val intent = Intent("com.msk.minhascontas.EDITACONTA").apply {
                                    if (ids.size == 1) {
                                        putExtra("id", ids[0])
                                    } else {
                                        putExtra("ids", ids.toLongArray())
                                    }
                                }
                                startActivity(intent)
                            },
                            onCoachClick = { metaId ->
                                val intent = Intent(this@PaginadorListas, PlanoFinanceiroActivity::class.java).apply {
                                    putExtra("metaId", metaId)
                                }
                                startActivity(intent)
                            },
                            onListaAtualizada = {
                                refreshTotalTrigger++
                            }
                        )
                    }

                    if (showDeleteDialog && contaParaExcluir != null) {
                        val options = resources.getStringArray(R.array.TipoAjusteConta)
                        MCListDialog(
                            onDismissRequest = { showDeleteDialog = false },
                            title = stringResource(R.string.dica_menu_exclusao),
                            entries = options,
                            values = options.indices.map { it.toString() }.toTypedArray(),
                            currentValue = "-1",
                            onValueSelected = { value ->
                                val index = value.toInt()
                                lifecycleScope.launch(Dispatchers.IO) {
                                    val target = contaParaExcluir!!
                                    when (index) {
                                        0 -> repository.excluirConta(target.idConta)
                                        1 -> repository.excluirContasRecorrentes(target.idConta, target.codigo, target.nRepete, TipoExclusao.DESTA_EM_DIANTE)
                                        2 -> repository.excluirContasRecorrentes(target.idConta, target.codigo, target.nRepete, TipoExclusao.TODAS_AS_REPETICOES)
                                    }
                                    withContext(Dispatchers.Main) {
                                        showDeleteDialog = false
                                        selectedIds = emptySet()
                                        contasViewModel.setViewPagerPosition(viewPagerPosition)
                                    }
                                }
                            }
                        )
                    }

                    if (showFilterDialogState) {
                        val labels = LabelUtils.getFiltroLabels(this@PaginadorListas, tipo)
                        if (labels.isNotEmpty()) {
                            MCListDialog(
                                onDismissRequest = { showFilterDialogState = false },
                                title = stringResource(R.string.titulo_filtro),
                                entries = labels,
                                values = labels.indices.map { it.toString() }.toTypedArray(),
                                currentValue = currentFiltro.toString(),
                                onValueSelected = { value ->
                                    val id = value.toInt()
                                    val novoFiltro = when (tipo) {
                                        ContasContract.TIPO_DESPESA -> if (id < 6) id else -1
                                        ContasContract.TIPO_RECEITA -> if (id < 5) id else -1
                                        ContasContract.TIPO_APLICACAO -> if (id < 4) id else -1
                                        else -> -1
                                    }
                                    currentFiltro = novoFiltro
                                    showFilterDialogState = false
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    private fun getScreenTitle(tipo: Int, filtro: Int, categoria: Int): String {
        if (categoria >= 0) {
            val categoriaLabels = resources.getStringArray(R.array.CategoriaConta)
            if (categoria < categoriaLabels.size) return categoriaLabels[categoria]
        }
        if (filtro >= 0) {
            val labels = LabelUtils.getFiltroLabels(this, tipo)
            if (filtro < labels.size) return labels[filtro]
        }
        return when (tipo) {
            ContasContract.TIPO_RECEITA -> getString(R.string.linha_receita)
            ContasContract.TIPO_DESPESA -> getString(R.string.linha_despesa)
            ContasContract.TIPO_APLICACAO -> getString(R.string.linha_aplicacoes)
            else -> getString(R.string.app_name)
        }
    }



    private fun prepararResultadoParaRetorno() {
        setResult(RESULT_OK, Intent().putExtra(MinhasContas.RETURN_KEY_PAGINA, contasViewModel.viewPagerPosition.value))
    }

    @SuppressLint("GestureBackNavigation")
    @Deprecated("Superseded by onBackPressedCallback in Compose")
    override fun onBackPressed() {
        prepararResultadoParaRetorno()
        super.onBackPressed()
    }
}
