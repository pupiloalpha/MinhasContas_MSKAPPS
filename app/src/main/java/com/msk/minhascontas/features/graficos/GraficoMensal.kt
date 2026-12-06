package com.msk.minhascontas.features.graficos

import android.app.Activity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.preference.PreferenceManager
import com.msk.minhascontas.R
import com.msk.minhascontas.db.ContasContract
import com.msk.minhascontas.db.ReportSummary
import com.msk.minhascontas.utils.LabelUtils
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberBottom
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberStart
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLine
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.marker.rememberDefaultCartesianMarker
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoZoomState
import com.patrykandpatrick.vico.compose.common.component.rememberLineComponent
import com.patrykandpatrick.vico.compose.common.component.rememberTextComponent
import com.patrykandpatrick.vico.compose.common.fill
import com.patrykandpatrick.vico.core.cartesian.Zoom
import com.patrykandpatrick.vico.core.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.core.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.core.cartesian.data.CartesianChartModel
import com.patrykandpatrick.vico.core.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.core.cartesian.data.ColumnCartesianLayerModel
import com.patrykandpatrick.vico.core.cartesian.data.LineCartesianLayerModel
import com.patrykandpatrick.vico.core.cartesian.layer.ColumnCartesianLayer
import com.patrykandpatrick.vico.core.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.core.common.shape.CorneredShape
import java.text.NumberFormat
import java.util.*

enum class AbaGrafico { RESUMO, DETALHES, DIAGNOSTICO }

@OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
@Composable
fun GraficosScreen(
    mes: Int,
    ano: Int,
    dia: Int? = null,
    refreshTrigger: Int = 0,
    viewModel: GraficosViewModel = viewModel()
) {
    val context = LocalContext.current
    val activity = context as? Activity ?: return
    val windowSizeClass = calculateWindowSizeClass(activity)
    val isTablet = windowSizeClass.widthSizeClass != WindowWidthSizeClass.Compact

    val dinheiro = remember { NumberFormat.getCurrencyInstance(Locale.getDefault()) }
    val dinheiroSemCentavos = remember {
        NumberFormat.getCurrencyInstance(Locale.getDefault()).apply {
            maximumFractionDigits = 0
        }
    }
    val prefs = remember { PreferenceManager.getDefaultSharedPreferences(context) }

    val uiState by remember(mes, ano, dia, refreshTrigger, viewModel) {
        viewModel.getUiStateFlow(mes, ano, dia)
    }.collectAsState(initial = GraficosUiState(isLoading = true))

    val mediaMap by remember(mes, ano, refreshTrigger, viewModel) {
        viewModel.getMediaCategoriasFlow(mes, ano)
    }.collectAsState(initial = emptyMap())

    val mediaTipos by remember(mes, ano, refreshTrigger, viewModel) {
        viewModel.getMediaTiposFlow(mes, ano)
    }.collectAsState(initial = emptyMap())

    var abaSelecionada by remember { mutableStateOf(AbaGrafico.RESUMO) }

    val colorRec = colorResource(R.color.receita_color)
    val colorDesp = colorResource(R.color.despesa_color)
    val colorAplic = colorResource(R.color.aplicacao_color)
    val colorRecCard = colorResource(R.color.card_receita_color)
    val colorDespCard = colorResource(R.color.card_despesa_color)
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant

    val marker = rememberDefaultCartesianMarker(
        label = rememberTextComponent(
            color = MaterialTheme.colorScheme.onSurface,
            background = rememberLineComponent(fill = fill(MaterialTheme.colorScheme.surface), thickness = 2.dp)
        )
    )

    if (uiState.isLoading || uiState.summary == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val summary = uiState.summary!!
    val vDesp = (summary.totalDespesasPagas + summary.totalDespesasPendentes).toFloat()
    val vRec = (summary.totalReceitasRecebidas + summary.totalReceitasPendentes).toFloat()
    val vAplic = summary.totalAplicacoes.toFloat()
    val vSaldoGeral = summary.saldo.toFloat()

    if (vDesp == 0f && vRec == 0f && vAplic == 0f) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.dica_vazio), color = onSurfaceVariant)
        }
        return
    }

    val receitaRef = prefs.getFloat("plan_receita_referencia", 3000.0f).toDouble()
    val defaultPercentages = mapOf(
        0 to 15.0, 1 to 10.0, 2 to 10.0, 3 to 25.0, 4 to 5.0,
        5 to 5.0, 6 to 5.0, 7 to 5.0, 8 to 20.0
    )

    val vNecessidades = listOf(1, 3, 4, 5).sumOf { uiState.gastosPorCategoria[it] ?: 0.0 }.toFloat()
    val vDesejos = listOf(0, 2, 6, 7).sumOf { uiState.gastosPorCategoria[it] ?: 0.0 }.toFloat()
    val vInvestimentosRegra = (uiState.gastosPorCategoria[8] ?: 0.0).toFloat() + vAplic
    val totalRegra = vNecessidades + vDesejos + vInvestimentosRegra

    Column(modifier = Modifier.fillMaxSize()) {
        if (!isTablet) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = abaSelecionada == AbaGrafico.RESUMO,
                    onClick = { abaSelecionada = AbaGrafico.RESUMO },
                    label = { Text(stringResource(R.string.aba_geral)) },
                    leadingIcon = if (abaSelecionada == AbaGrafico.RESUMO) {
                        { Icon(Icons.Default.Dashboard, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    } else null
                )
                FilterChip(
                    selected = abaSelecionada == AbaGrafico.DETALHES,
                    onClick = { abaSelecionada = AbaGrafico.DETALHES },
                    label = { Text(stringResource(R.string.aba_detalhado)) },
                    leadingIcon = if (abaSelecionada == AbaGrafico.DETALHES) {
                        { Icon(Icons.AutoMirrored.Filled.List, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    } else null
                )
                FilterChip(
                    selected = abaSelecionada == AbaGrafico.DIAGNOSTICO,
                    onClick = { abaSelecionada = AbaGrafico.DIAGNOSTICO },
                    label = { Text(stringResource(R.string.aba_diagnostico), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = if (abaSelecionada == AbaGrafico.DIAGNOSTICO) {
                        { Icon(Icons.Default.Analytics, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    } else null
                )
            }
        }

        if (isTablet) {
            TabletDashboard(
                summary = summary,
                uiState = uiState,
                ano = ano, mes = mes,
                vRec = vRec, vDesp = vDesp, vAplic = vAplic, vSaldoGeral = vSaldoGeral,
                vNecessidades = vNecessidades, vDesejos = vDesejos, vInvestimentosRegra = vInvestimentosRegra,
                totalRegra = totalRegra, receitaRef = receitaRef,
                mediaMap = mediaMap, mediaTipos = mediaTipos, defaultPercentages = defaultPercentages,
                dinheiro = dinheiro, dinheiroSemCentavos = dinheiroSemCentavos,
                colorRec = colorRec, colorDesp = colorDesp, colorAplic = colorAplic,
                colorRecCard = colorRecCard, colorDespCard = colorDespCard,
                marker = marker
            )
        } else {
            MobileContent(
                abaSelecionada = abaSelecionada,
                summary = summary,
                uiState = uiState,
                ano = ano, mes = mes,
                vRec = vRec, vDesp = vDesp, vAplic = vAplic, vSaldoGeral = vSaldoGeral,
                vNecessidades = vNecessidades, vDesejos = vDesejos, vInvestimentosRegra = vInvestimentosRegra,
                totalRegra = totalRegra, receitaRef = receitaRef,
                mediaMap = mediaMap, mediaTipos = mediaTipos, defaultPercentages = defaultPercentages,
                dinheiro = dinheiro, dinheiroSemCentavos = dinheiroSemCentavos,
                colorRec = colorRec, colorDesp = colorDesp, colorAplic = colorAplic,
                colorRecCard = colorRecCard, colorDespCard = colorDespCard,
                marker = marker
            )
        }
    }
}

@Composable
fun TabletDashboard(
    summary: ReportSummary,
    uiState: GraficosUiState,
    ano: Int, mes: Int,
    vRec: Float, vDesp: Float, vAplic: Float, vSaldoGeral: Float,
    vNecessidades: Float, vDesejos: Float, vInvestimentosRegra: Float,
    totalRegra: Float, receitaRef: Double,
    mediaMap: Map<Int, Double>, mediaTipos: Map<Int, Double>, defaultPercentages: Map<Int, Double>,
    dinheiro: NumberFormat, dinheiroSemCentavos: NumberFormat,
    colorRec: Color, colorDesp: Color, colorAplic: Color,
    colorRecCard: Color, colorDespCard: Color,
    marker: com.patrykandpatrick.vico.core.cartesian.marker.CartesianMarker
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // --- SEÇÃO RESUMO ---
        item(span = { GridItemSpan(2) }) {
            Text(
                stringResource(R.string.aba_geral),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 8.dp, bottom = 8.dp)
            )
        }

        item {
            ChartCard(title = stringResource(R.string.dica_grafico_contas)) {
                DonutChart(
                    values = listOf(vDesp, vRec, vAplic),
                    colors = listOf(colorDesp, colorRec, colorAplic),
                    centerText = "${stringResource(R.string.linha_saldo)}\n${dinheiro.format(vSaldoGeral.toDouble())}",
                    labels = stringArrayResource(R.array.GraficoContas).toList()
                )
            }
        }
        item {
            PagamentosStatusChart(summary, colorRec, colorRecCard, colorDesp, colorDespCard, dinheiroSemCentavos, marker)
        }
        item(span = { GridItemSpan(2) }) {
            ChartCard(title = stringResource(R.string.resumo_saldo)) {
                EvolucaoSaldoChart(summary, ano, mes, colorRec, dinheiroSemCentavos, marker)
            }
        }

        // --- SEÇÃO DETALHAMENTO ---
        item(span = { GridItemSpan(2) }) {
            HorizontalDivider(Modifier.padding(vertical = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                stringResource(R.string.aba_detalhado),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }

        item {
            BalancoBrutoChart(vRec, vDesp, vAplic, mediaTipos, receitaRef, defaultPercentages, colorDesp, dinheiroSemCentavos, marker)
        }
        item {
            ReceitasClasseChart(uiState.receitasPorClasse, colorRec, dinheiroSemCentavos, marker)
        }
        item {
            DespesasClasseChart(uiState.despesasPorClasse, colorDesp, dinheiroSemCentavos, marker)
        }
        item {
            AplicacoesClasseChart(uiState.aplicacoesPorClasse, colorAplic, dinheiroSemCentavos, marker)
        }
        item(span = { GridItemSpan(2) }) {
            DespesasCategoriaChart(uiState.gastosPorCategoria, colorDesp, dinheiroSemCentavos, marker)
        }

        // --- SEÇÃO DIAGNÓSTICO ---
        item(span = { GridItemSpan(2) }) {
            HorizontalDivider(Modifier.padding(vertical = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                stringResource(R.string.aba_diagnostico),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }

        item {
            DiagnosticInsightCard(vNecessidades, vDesejos, vInvestimentosRegra, totalRegra)
        }
        item {
            SaudeFinanceiraChart(vNecessidades, vDesejos, vInvestimentosRegra, totalRegra, colorDesp, colorAplic, marker)
        }
        item {
            TaxaPoupancaChart(vRec, vInvestimentosRegra, marker)
        }
        item(span = { GridItemSpan(2) }) {
            TendenciaGastosChart(summary, ano, mes, receitaRef, colorDesp, colorRec, dinheiroSemCentavos, marker)
        }
        item(span = { GridItemSpan(2) }) {
            ComparativoCategoriasChart(uiState.gastosPorCategoria, uiState.aplicacoesPorClasse, mediaMap, defaultPercentages, receitaRef, colorDesp, marker)
        }
    }
}

@Composable
fun MobileContent(
    abaSelecionada: AbaGrafico,
    summary: ReportSummary,
    uiState: GraficosUiState,
    ano: Int, mes: Int,
    vRec: Float, vDesp: Float, vAplic: Float, vSaldoGeral: Float,
    vNecessidades: Float, vDesejos: Float, vInvestimentosRegra: Float,
    totalRegra: Float, receitaRef: Double,
    mediaMap: Map<Int, Double>, mediaTipos: Map<Int, Double>, defaultPercentages: Map<Int, Double>,
    dinheiro: NumberFormat, dinheiroSemCentavos: NumberFormat,
    colorRec: Color, colorDesp: Color, colorAplic: Color,
    colorRecCard: Color, colorDespCard: Color,
    marker: com.patrykandpatrick.vico.core.cartesian.marker.CartesianMarker
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        when (abaSelecionada) {
            AbaGrafico.RESUMO -> {
                item {
                    ChartCard(title = stringResource(R.string.dica_grafico_contas)) {
                        DonutChart(
                            values = listOf(vDesp, vRec, vAplic),
                            colors = listOf(colorDesp, colorRec, colorAplic),
                            centerText = "${stringResource(R.string.linha_saldo)}\n${dinheiro.format(vSaldoGeral.toDouble())}",
                            labels = stringArrayResource(R.array.GraficoContas).toList()
                        )
                    }
                }
                item {
                    PagamentosStatusChart(summary, colorRec, colorRecCard, colorDesp, colorDespCard, dinheiroSemCentavos, marker)
                }
                item {
                    ChartCard(title = stringResource(R.string.resumo_saldo)) {
                        EvolucaoSaldoChart(summary, ano, mes, colorRec, dinheiroSemCentavos, marker)
                    }
                }
            }
            AbaGrafico.DETALHES -> {
                item {
                    BalancoBrutoChart(vRec, vDesp, vAplic, mediaTipos, receitaRef, defaultPercentages, colorDesp, dinheiroSemCentavos, marker)
                }
                item {
                    ReceitasClasseChart(uiState.receitasPorClasse, colorRec, dinheiroSemCentavos, marker)
                }
                item {
                    DespesasClasseChart(uiState.despesasPorClasse, colorDesp, dinheiroSemCentavos, marker)
                }
                item {
                    DespesasCategoriaChart(uiState.gastosPorCategoria, colorDesp, dinheiroSemCentavos, marker)
                }
                item {
                    AplicacoesClasseChart(uiState.aplicacoesPorClasse, colorAplic, dinheiroSemCentavos, marker)
                }
            }
            AbaGrafico.DIAGNOSTICO -> {
                item {
                    DiagnosticInsightCard(vNecessidades, vDesejos, vInvestimentosRegra, totalRegra)
                }
                item {
                    SaudeFinanceiraChart(vNecessidades, vDesejos, vInvestimentosRegra, totalRegra, colorDesp, colorAplic, marker)
                }
                item {
                    TaxaPoupancaChart(vRec, vInvestimentosRegra, marker)
                }
                item {
                    TendenciaGastosChart(summary, ano, mes, receitaRef, colorDesp, colorRec, dinheiroSemCentavos, marker)
                }
                item {
                    ComparativoCategoriasChart(uiState.gastosPorCategoria, uiState.aplicacoesPorClasse, mediaMap, defaultPercentages, receitaRef, colorDesp, marker)
                }
            }
        }
    }
}

@Composable
fun BalancoBrutoChart(
    vRec: Float, vDesp: Float, vAplic: Float,
    mediaTipos: Map<Int, Double>,
    receitaRef: Double,
    defaultPercentages: Map<Int, Double>,
    colorDesp: Color,
    dinheiroSemCentavos: NumberFormat,
    marker: com.patrykandpatrick.vico.core.cartesian.marker.CartesianMarker
) {
    val context = LocalContext.current
    val prefs = remember { PreferenceManager.getDefaultSharedPreferences(context) }
    val labelReceitas = stringResource(R.string.grafico_label_receitas)
    val labelDespesas = stringResource(R.string.grafico_label_despesas)
    val labelAplicacoes = stringResource(R.string.grafico_label_aplicacoes)
    val labelLimite = stringResource(R.string.grafico_legend_limite)
    val labelMedia = stringResource(R.string.grafico_legend_media)
    val labelReal = stringResource(R.string.grafico_legend_real)

    val planRec = receitaRef.toFloat()
    val planDesp = (0..7).sumOf { prefs.getFloat("plan_perc_$it", defaultPercentages[it]?.toFloat() ?: 0f).toDouble() } * receitaRef / 100.0
    val planAplic = prefs.getFloat("plan_perc_8", defaultPercentages[8]?.toFloat() ?: 20f).toDouble() * receitaRef / 100.0

    val medRec = (mediaTipos[ContasContract.TIPO_RECEITA] ?: 0.0).toFloat()
    val medDesp = (mediaTipos[ContasContract.TIPO_DESPESA] ?: 0.0).toFloat()
    val medAplic = (mediaTipos[ContasContract.TIPO_APLICACAO] ?: 0.0).toFloat()

    ChartCard(title = stringResource(R.string.grafico_balanco_bruto_titulo)) {
        val model = remember(vRec, vDesp, vAplic, planRec, planDesp, planAplic, medRec, medDesp, medAplic) {
            CartesianChartModel(
                ColumnCartesianLayerModel.build {
                    series(x = listOf(0, 1, 2), y = listOf(planRec, planDesp.toFloat(), planAplic.toFloat()))
                    series(x = listOf(0, 1, 2), y = listOf(medRec, medDesp, medAplic))
                    series(x = listOf(0, 1, 2), y = listOf(vRec, vDesp, vAplic))
                }
            )
        }
        CartesianChartHost(
            chart = rememberCartesianChart(
                rememberColumnCartesianLayer(
                    columnProvider = ColumnCartesianLayer.ColumnProvider.series(
                        rememberLineComponent(fill = fill(Color(0xFF2196F3)), thickness = 8.dp, shape = CorneredShape.rounded(allPercent = 30)),
                        rememberLineComponent(fill = fill(Color(0xFFFFB300)), thickness = 8.dp, shape = CorneredShape.rounded(allPercent = 30)),
                        rememberLineComponent(fill = fill(colorDesp), thickness = 8.dp, shape = CorneredShape.rounded(allPercent = 30))
                    ),
                    mergeMode = { ColumnCartesianLayer.MergeMode.Grouped() }
                ),
                startAxis = VerticalAxis.rememberStart(valueFormatter = { _, value, _ -> dinheiroSemCentavos.format(value) }),
                bottomAxis = HorizontalAxis.rememberBottom(
                    valueFormatter = { _, v, _ ->
                        when (v.toInt()) {
                            0 -> labelReceitas
                            1 -> labelDespesas
                            2 -> labelAplicacoes
                            else -> ""
                        }
                    }
                ),
                marker = marker
            ),
            model = model,
            zoomState = rememberVicoZoomState(initialZoom = Zoom.Content),
            modifier = Modifier.height(220.dp)
        )
        ChartLegend(listOf(
            labelLimite to Color(0xFF2196F3),
            labelMedia to Color(0xFFFFB300),
            labelReal to colorDesp
        ))
    }
}

@Composable
fun ReceitasClasseChart(
    receitasClasseMap: Map<Int, Double>,
    colorRec: Color,
    dinheiroSemCentavos: NumberFormat,
    marker: com.patrykandpatrick.vico.core.cartesian.marker.CartesianMarker
) {
    val context = LocalContext.current
    val tipoReceita = ContasContract.TIPO_RECEITA
    ChartCard(title = "Receitas por Classe") {
        val model = remember(receitasClasseMap) {
            val xValues = (0..2).toList()
            val yValues = xValues.map { classeId -> (receitasClasseMap[classeId] ?: 0.0).toFloat() }
            CartesianChartModel(ColumnCartesianLayerModel.build { series(xValues, yValues) })
        }
        CartesianChartHost(
            chart = rememberCartesianChart(
                rememberColumnCartesianLayer(
                    columnProvider = ColumnCartesianLayer.ColumnProvider.series(
                        rememberLineComponent(fill = fill(colorRec), thickness = 16.dp, shape = CorneredShape.rounded(allPercent = 40))
                    )
                ),
                startAxis = VerticalAxis.rememberStart(valueFormatter = { _, value, _ -> dinheiroSemCentavos.format(value) }),
                bottomAxis = HorizontalAxis.rememberBottom(
                    valueFormatter = { _, value, _ -> LabelUtils.getClasseLabel(context, tipoReceita, value.toInt()) },
                    labelRotationDegrees = -45f
                ),
                marker = marker
            ),
            model = model,
            zoomState = rememberVicoZoomState(initialZoom = Zoom.Content),
            modifier = Modifier.height(240.dp)
        )
    }
}

@Composable
fun DespesasClasseChart(
    despesasClasseMap: Map<Int, Double>,
    colorDesp: Color,
    dinheiroSemCentavos: NumberFormat,
    marker: com.patrykandpatrick.vico.core.cartesian.marker.CartesianMarker
) {
    val context = LocalContext.current
    val tipoDespesa = ContasContract.TIPO_DESPESA
    ChartCard(title = stringResource(R.string.dica_grafico_despesas)) {
        val model = remember(despesasClasseMap) {
            val xValues = (0..3).toList()
            val yValues = xValues.map { classeId -> (despesasClasseMap[classeId] ?: 0.0).toFloat() }
            CartesianChartModel(ColumnCartesianLayerModel.build { series(xValues, yValues) })
        }
        CartesianChartHost(
            chart = rememberCartesianChart(
                rememberColumnCartesianLayer(
                    columnProvider = ColumnCartesianLayer.ColumnProvider.series(
                        rememberLineComponent(fill = fill(colorDesp), thickness = 16.dp, shape = CorneredShape.rounded(allPercent = 40))
                    )
                ),
                startAxis = VerticalAxis.rememberStart(valueFormatter = { _, value, _ -> dinheiroSemCentavos.format(value) }),
                bottomAxis = HorizontalAxis.rememberBottom(
                    valueFormatter = { _, value, _ -> LabelUtils.getClasseLabel(context, tipoDespesa, value.toInt()) },
                    labelRotationDegrees = -45f
                ),
                marker = marker
            ),
            model = model,
            zoomState = rememberVicoZoomState(initialZoom = Zoom.Content),
            modifier = Modifier.height(240.dp)
        )
    }
}

@Composable
fun DespesasCategoriaChart(
    gastosMap: Map<Int, Double>,
    colorDesp: Color,
    dinheiroSemCentavos: NumberFormat,
    marker: com.patrykandpatrick.vico.core.cartesian.marker.CartesianMarker
) {
    val context = LocalContext.current
    ChartCard(title = stringResource(R.string.pref_titulo_categoria)) {
        val model = remember(gastosMap) {
            val xValues = (0..8).toList()
            val yValues = xValues.map { catId -> (gastosMap[catId] ?: 0.0).toFloat() }
            CartesianChartModel(ColumnCartesianLayerModel.build { series(xValues, yValues) })
        }
        CartesianChartHost(
            chart = rememberCartesianChart(
                rememberColumnCartesianLayer(
                    columnProvider = ColumnCartesianLayer.ColumnProvider.series(
                        rememberLineComponent(fill = fill(colorDesp), thickness = 16.dp, shape = CorneredShape.rounded(allPercent = 40))
                    )
                ),
                startAxis = VerticalAxis.rememberStart(valueFormatter = { _, value, _ -> dinheiroSemCentavos.format(value) }),
                bottomAxis = HorizontalAxis.rememberBottom(
                    valueFormatter = { _, value, _ -> LabelUtils.getCategoriaLabel(context, value.toInt()) },
                    labelRotationDegrees = -45f
                ),
                marker = marker
            ),
            model = model,
            zoomState = rememberVicoZoomState(initialZoom = Zoom.Content),
            modifier = Modifier.height(240.dp)
        )
    }
}

@Composable
fun AplicacoesClasseChart(
    aplicacoesMap: Map<Int, Double>,
    colorAplic: Color,
    dinheiroSemCentavos: NumberFormat,
    marker: com.patrykandpatrick.vico.core.cartesian.marker.CartesianMarker
) {
    val context = LocalContext.current
    val tipoAplicacao = ContasContract.TIPO_APLICACAO
    ChartCard(title = stringResource(R.string.dica_grafico_aplicacoes)) {
        val model = remember(aplicacoesMap) {
            val xValues = (0..3).toList()
            val yValues = xValues.map { classeId -> (aplicacoesMap[classeId] ?: 0.0).toFloat() }
            CartesianChartModel(ColumnCartesianLayerModel.build { series(xValues, yValues) })
        }
        CartesianChartHost(
            chart = rememberCartesianChart(
                rememberColumnCartesianLayer(
                    columnProvider = ColumnCartesianLayer.ColumnProvider.series(
                        rememberLineComponent(fill = fill(colorAplic), thickness = 16.dp, shape = CorneredShape.rounded(allPercent = 40))
                    )
                ),
                startAxis = VerticalAxis.rememberStart(valueFormatter = { _, value, _ -> dinheiroSemCentavos.format(value) }),
                bottomAxis = HorizontalAxis.rememberBottom(
                    valueFormatter = { _, value, _ -> LabelUtils.getClasseLabel(context, tipoAplicacao, value.toInt()) },
                    labelRotationDegrees = -45f
                ),
                marker = marker
            ),
            model = model,
            zoomState = rememberVicoZoomState(initialZoom = Zoom.Content),
            modifier = Modifier.height(240.dp)
        )
    }
}

@Composable
fun EvolucaoSaldoChart(
    summary: ReportSummary,
    ano: Int, mes: Int,
    colorRec: Color,
    dinheiroSemCentavos: NumberFormat,
    marker: com.patrykandpatrick.vico.core.cartesian.marker.CartesianMarker
) {
    val model = remember(summary, ano, mes) {
        var current = 0f
        val daysInMonth = Calendar.getInstance().apply {
            set(Calendar.YEAR, ano)
            set(Calendar.MONTH, mes - 1)
        }.getActualMaximum(Calendar.DAY_OF_MONTH)
        val xValues = (1..daysInMonth).toList()
        val yValues = xValues.map { i ->
            val dayRec = summary.receitasPorDia[i]?.toFloat() ?: 0f
            val dayDesp = summary.despesasPorDia[i]?.toFloat() ?: 0f
            current += (dayRec - dayDesp)
            current
        }
        if (yValues.isNotEmpty()) {
            CartesianChartModel(
                LineCartesianLayerModel.build {
                    series(xValues, yValues)
                }
            )
        } else null
    }
    if (model != null) {
        CartesianChartHost(
            chart = rememberCartesianChart(
                rememberLineCartesianLayer(
                    lineProvider = LineCartesianLayer.LineProvider.series(
                        LineCartesianLayer.rememberLine(fill = LineCartesianLayer.LineFill.single(fill(colorRec)))
                    )
                ),
                startAxis = VerticalAxis.rememberStart(
                    valueFormatter = CartesianValueFormatter { _, value, _ -> dinheiroSemCentavos.format(value) }
                ),
                bottomAxis = HorizontalAxis.rememberBottom(labelRotationDegrees = -45f),
                marker = marker
            ),
            model = model,
            zoomState = rememberVicoZoomState(initialZoom = Zoom.Content),
            modifier = Modifier.height(240.dp)
        )
    }
}

@Composable
fun PagamentosStatusChart(
    summary: ReportSummary,
    colorRec: Color, colorRecCard: Color,
    colorDesp: Color, colorDespCard: Color,
    dinheiroSemCentavos: NumberFormat,
    marker: com.patrykandpatrick.vico.core.cartesian.marker.CartesianMarker
) {
    val labelEntradas = stringResource(R.string.linha_receita).lowercase().replaceFirstChar { it.uppercase() }
    val labelSaidas = stringResource(R.string.linha_despesa).lowercase().replaceFirstChar { it.uppercase() }
    val model = remember(summary) {
        val recPaga = summary.totalReceitasRecebidas.toFloat()
        val recFalta = summary.totalReceitasPendentes.toFloat()
        val despPaga = summary.totalDespesasPagas.toFloat()
        val despFalta = summary.totalDespesasPendentes.toFloat()

        CartesianChartModel(
            ColumnCartesianLayerModel.build {
                series(x = listOf(0), y = listOf(recPaga))
                series(x = listOf(0), y = listOf(recFalta))
                series(x = listOf(1), y = listOf(despPaga))
                series(x = listOf(1), y = listOf(despFalta))
            }
        )
    }
    ChartCard(title = stringResource(R.string.dica_grafico_pagamentos)) {
        CartesianChartHost(
            chart = rememberCartesianChart(
                rememberColumnCartesianLayer(
                    columnProvider = ColumnCartesianLayer.ColumnProvider.series(
                        rememberLineComponent(fill = fill(colorRec), thickness = 24.dp, shape = CorneredShape.rounded(allPercent = 20)),
                        rememberLineComponent(fill = fill(colorRecCard), thickness = 24.dp, shape = CorneredShape.rounded(allPercent = 20)),
                        rememberLineComponent(fill = fill(colorDesp), thickness = 24.dp, shape = CorneredShape.rounded(allPercent = 20)),
                        rememberLineComponent(fill = fill(colorDespCard), thickness = 24.dp, shape = CorneredShape.rounded(allPercent = 20))
                    ),
                    mergeMode = { ColumnCartesianLayer.MergeMode.Stacked }
                ),
                startAxis = VerticalAxis.rememberStart(valueFormatter = CartesianValueFormatter { _, value, _ -> dinheiroSemCentavos.format(value) }),
                bottomAxis = HorizontalAxis.rememberBottom(
                    valueFormatter = CartesianValueFormatter { _, value, _ -> if (value == 0.0) labelEntradas else labelSaidas }
                ),
                marker = marker
            ),
            model = model,
            zoomState = rememberVicoZoomState(initialZoom = Zoom.Content),
            modifier = Modifier.height(240.dp)
        )
        ChartLegend(listOf(
            stringResource(R.string.resumo_recebidas) to colorRec,
            stringResource(R.string.resumo_areceber) to colorRecCard,
            stringResource(R.string.resumo_pagas) to colorDesp,
            stringResource(R.string.resumo_faltam) to colorDespCard
        ))
    }
}

@Composable
fun SaudeFinanceiraChart(
    vNecessidades: Float, vDesejos: Float, vInvestimentosRegra: Float,
    totalRegra: Float,
    colorDesp: Color, colorAplic: Color,
    marker: com.patrykandpatrick.vico.core.cartesian.marker.CartesianMarker
) {
    val labelEssencial = stringResource(R.string.grafico_essencial)
    val labelDesejos = stringResource(R.string.grafico_desejos)
    val labelInvest = stringResource(R.string.grafico_investimentos)
    val labelIdeal = stringResource(R.string.grafico_legend_ideal)
    val labelReal = stringResource(R.string.grafico_legend_real)
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant

    ChartCard(title = stringResource(R.string.grafico_saude_financeira_titulo)) {
        val model = remember(totalRegra, vNecessidades, vDesejos, vInvestimentosRegra) {
            if (totalRegra > 0) {
                CartesianChartModel(
                    ColumnCartesianLayerModel.build {
                        series(x = listOf(0, 1, 2), y = listOf(50f, 30f, 20f))
                        series(x = listOf(0, 1, 2), y = listOf(
                            (vNecessidades / totalRegra) * 100,
                            (vDesejos / totalRegra) * 100,
                            (vInvestimentosRegra / totalRegra) * 100
                        ))
                    }
                )
            } else null
        }
        if (model != null) {
            CartesianChartHost(
                chart = rememberCartesianChart(
                    rememberColumnCartesianLayer(
                        columnProvider = ColumnCartesianLayer.ColumnProvider.series(
                            rememberLineComponent(fill = fill(onSurfaceVariant.copy(0.2f)), thickness = 20.dp),
                            rememberLineComponent(fill = fill(colorDesp), thickness = 20.dp, shape = CorneredShape.rounded(allPercent = 40)),
                            rememberLineComponent(fill = fill(colorDesp), thickness = 20.dp, shape = CorneredShape.rounded(allPercent = 40)),
                            rememberLineComponent(fill = fill(colorAplic), thickness = 20.dp, shape = CorneredShape.rounded(allPercent = 40))
                        ),
                        mergeMode = { ColumnCartesianLayer.MergeMode.Grouped() }
                    ),
                    startAxis = VerticalAxis.rememberStart(valueFormatter = { _, value, _ -> "${value.toInt()}%" }),
                    bottomAxis = HorizontalAxis.rememberBottom(
                        valueFormatter = { _, v, _ ->
                            when(v.toInt()) {
                                0 -> labelEssencial
                                1 -> labelDesejos
                                2 -> labelInvest
                                else -> ""
                            }
                        },
                        labelRotationDegrees = -45f
                    ),
                    marker = marker
                ),
                model = model,
                zoomState = rememberVicoZoomState(initialZoom = Zoom.Content),
                modifier = Modifier.height(240.dp)
            )
            ChartLegend(listOf(
                labelIdeal to onSurfaceVariant.copy(0.2f),
                labelReal to colorDesp
            ))
        }
    }
}

@Composable
fun TaxaPoupancaChart(
    vRec: Float, vInvestimentosRegra: Float,
    marker: com.patrykandpatrick.vico.core.cartesian.marker.CartesianMarker
) {
    val labelMetaPoupanca = stringResource(R.string.grafico_meta_poupanca)
    val labelTaxaAlcancada = stringResource(R.string.grafico_taxa_alcancada)
    val labelMetaRecomendada = stringResource(R.string.grafico_meta_recomendada)
    val labelRealizadoMes = stringResource(R.string.grafico_realizado_mes)

    ChartCard(title = stringResource(R.string.grafico_taxa_poupanca_titulo)) {
        val taxaInvestimentoReal = if (vRec > 0f) (vInvestimentosRegra / vRec) * 100f else 0f
        val model = remember(taxaInvestimentoReal) {
            CartesianChartModel(
                ColumnCartesianLayerModel.build {
                    series(x = listOf(0), y = listOf(20f))
                    series(x = listOf(1), y = listOf(taxaInvestimentoReal))
                }
            )
        }
        CartesianChartHost(
            chart = rememberCartesianChart(
                rememberColumnCartesianLayer(
                    columnProvider = ColumnCartesianLayer.ColumnProvider.series(
                        rememberLineComponent(fill = fill(Color(0xFF4CAF50).copy(alpha = 0.3f)), thickness = 32.dp, shape = CorneredShape.rounded(allPercent = 30)),
                        rememberLineComponent(fill = fill(Color(0xFF4CAF50)), thickness = 32.dp, shape = CorneredShape.rounded(allPercent = 30))
                    ),
                    mergeMode = { ColumnCartesianLayer.MergeMode.Grouped() }
                ),
                startAxis = VerticalAxis.rememberStart(valueFormatter = { _, v, _ -> "${v.toInt()}%" }),
                bottomAxis = HorizontalAxis.rememberBottom(
                    valueFormatter = { _, v, _ ->
                        when (v.toInt()) {
                            0 -> labelMetaPoupanca
                            1 -> labelTaxaAlcancada
                            else -> ""
                        }
                    }
                ),
                marker = marker
            ),
            model = model,
            zoomState = rememberVicoZoomState(initialZoom = Zoom.Content),
            modifier = Modifier.height(220.dp)
        )
        ChartLegend(listOf(
            labelMetaRecomendada to Color(0xFF4CAF50).copy(alpha = 0.3f),
            labelRealizadoMes to Color(0xFF4CAF50)
        ))
    }
}

@Composable
fun TendenciaGastosChart(
    summary: ReportSummary,
    ano: Int, mes: Int,
    receitaRef: Double,
    colorDesp: Color, colorRec: Color,
    dinheiroSemCentavos: NumberFormat,
    marker: com.patrykandpatrick.vico.core.cartesian.marker.CartesianMarker
) {
    val labelReal = stringResource(R.string.grafico_legend_real)
    val labelLimite = stringResource(R.string.grafico_legend_limite)

    ChartCard(title = stringResource(R.string.grafico_tendencia_gasto_titulo)) {
        val model = remember(summary, ano, mes, receitaRef) {
            val daysInMonth = Calendar.getInstance().apply {
                set(Calendar.YEAR, ano)
                set(Calendar.MONTH, mes - 1)
            }.getActualMaximum(Calendar.DAY_OF_MONTH)
            var acumuladoReal = 0f
            val yReal = (1..daysInMonth).map { d ->
                acumuladoReal += summary.despesasPorDia[d]?.toFloat() ?: 0f
                acumuladoReal
            }
            val yLimite = (1..daysInMonth).map { d -> (receitaRef.toFloat() / daysInMonth) * d }
            if (yReal.isNotEmpty() && yLimite.isNotEmpty()) {
                CartesianChartModel(
                    LineCartesianLayerModel.build {
                        series(yReal)
                        series(yLimite)
                    }
                )
            } else null
        }
        if (model != null) {
            CartesianChartHost(
                chart = rememberCartesianChart(
                    rememberLineCartesianLayer(
                        lineProvider = LineCartesianLayer.LineProvider.series(
                            LineCartesianLayer.rememberLine(fill = LineCartesianLayer.LineFill.single(fill(colorDesp))),
                            LineCartesianLayer.rememberLine(fill = LineCartesianLayer.LineFill.single(fill(colorRec.copy(0.3f))))
                        )
                    ),
                    startAxis = VerticalAxis.rememberStart(valueFormatter = { _, value, _ -> dinheiroSemCentavos.format(value) }),
                    bottomAxis = HorizontalAxis.rememberBottom(labelRotationDegrees = -45f),
                    marker = marker
                ),
                model = model,
                zoomState = rememberVicoZoomState(initialZoom = Zoom.Content),
                modifier = Modifier.height(240.dp)
            )
        }
        ChartLegend(listOf(
            labelReal to colorDesp,
            labelLimite to colorRec.copy(0.3f)
        ))
    }
}

@Composable
fun ComparativoCategoriasChart(
    gastosMap: Map<Int, Double>,
    aplicacoesMap: Map<Int, Double>,
    mediaMap: Map<Int, Double>,
    defaultPercentages: Map<Int, Double>,
    receitaRef: Double,
    colorDesp: Color,
    marker: com.patrykandpatrick.vico.core.cartesian.marker.CartesianMarker
) {
    val context = LocalContext.current
    val prefs = remember { PreferenceManager.getDefaultSharedPreferences(context) }
    val unitK = stringResource(R.string.grafico_unidade_milhar)
    val labelLimite = stringResource(R.string.grafico_legend_limite)
    val labelMedia = stringResource(R.string.grafico_legend_media)
    val labelReal = stringResource(R.string.grafico_legend_real)

    ChartCard(title = stringResource(R.string.grafico_real_limite_media_titulo)) {
        val model = remember(gastosMap, aplicacoesMap, receitaRef) {
            val xValues = (0..8).toList()
            val yReal = xValues.map { catId ->
                if (catId == 8) {
                    val totalAplic = aplicacoesMap.values.sum()
                    val despesasInv = gastosMap[8] ?: 0.0
                    (totalAplic + despesasInv).toFloat()
                } else {
                    (gastosMap[catId] ?: 0.0).toFloat()
                }
            }
            val yPlanejado = xValues.map { catId ->
                val perc = prefs.getFloat("plan_perc_$catId", defaultPercentages[catId]?.toFloat() ?: 0f)
                ((perc / 100.0) * receitaRef).toFloat()
            }
            val yMedia = xValues.map { catId ->
                (mediaMap[catId] ?: 0.0).toFloat()
            }
            CartesianChartModel(
                ColumnCartesianLayerModel.build {
                    series(xValues, yPlanejado)
                    series(xValues, yMedia)
                    series(xValues, yReal)
                }
            )
        }
        CartesianChartHost(
            chart = rememberCartesianChart(
                rememberColumnCartesianLayer(
                    columnProvider = ColumnCartesianLayer.ColumnProvider.series(
                        rememberLineComponent(fill = fill(Color(0xFF2196F3)), thickness = 8.dp),
                        rememberLineComponent(fill = fill(Color(0xFFFFB300)), thickness = 8.dp),
                        rememberLineComponent(fill = fill(colorDesp), thickness = 8.dp)
                    ),
                    mergeMode = { ColumnCartesianLayer.MergeMode.Grouped() }
                ),
                startAxis = VerticalAxis.rememberStart(
                    valueFormatter = { _, v, _ ->
                        if (v >= 1000) "${(v / 1000).toInt()}$unitK" else v.toInt().toString()
                    }
                ),
                bottomAxis = HorizontalAxis.rememberBottom(
                    valueFormatter = { _, value, _ -> LabelUtils.getCategoriaLabel(context, value.toInt()) },
                    labelRotationDegrees = -45f
                ),
                marker = marker
            ),
            model = model,
            zoomState = rememberVicoZoomState(initialZoom = Zoom.Content),
            modifier = Modifier.height(400.dp)
        )
        ChartLegend(listOf(
            labelLimite to Color(0xFF2196F3),
            labelMedia to Color(0xFFFFB300),
            labelReal to colorDesp
        ))
    }
}

@Composable
fun DiagnosticInsightCard(
    vNecessidades: Float, vDesejos: Float, vInvestimentosRegra: Float,
    totalRegra: Float,
    viewModel: GraficosViewModel = viewModel()
) {
    val context = LocalContext.current
    val status = viewModel.gerarDiagnostico(vNecessidades, vDesejos, vInvestimentosRegra, totalRegra, context)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary
        )
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.diagnostico_financeiro_titulo),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            }
            Spacer(Modifier.height(12.dp))

            Text(
                status,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimary
            )
        }
    }
}

@Composable
fun LegendItem(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
            modifier = Modifier.size(10.dp),
            shape = RoundedCornerShape(2.dp),
            color = color
        ) {}
        Spacer(Modifier.width(4.dp))
        Text(text = label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun ChartLegend(items: List<Pair<String, Color>>) {
    val chunked = items.chunked(if (items.size > 3) 2 else items.size)
    Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        chunked.forEach { rowItems ->
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                rowItems.forEachIndexed { index, item ->
                    LegendItem(item.first, item.second)
                    if (index < rowItems.size - 1) {
                        Spacer(Modifier.width(16.dp))
                    }
                }
            }
            if (chunked.size > 1) Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
fun ChartCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(4.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(16.dp))
            content()
        }
    }
}

@Composable
fun DonutChart(
    values: List<Float>,
    colors: List<Color>,
    centerText: String,
    labels: List<String>
) {
    val total = values.sum()
    if (total <= 0f) return
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Box(Modifier.size(140.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                var startAngle = -90f
                values.forEachIndexed { index, value ->
                    if (value > 0) {
                        val sweepAngle = (value / total) * 360f
                        drawArc(
                            color = colors[index],
                            startAngle = startAngle,
                            sweepAngle = sweepAngle,
                            useCenter = false,
                            style = Stroke(width = 25.dp.toPx(), cap = StrokeCap.Round)
                        )
                        startAngle += sweepAngle
                    }
                }
            }
            Text(
                text = centerText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = onSurface,
                textAlign = TextAlign.Center
            )
        }

        Column(Modifier.padding(start = 16.dp)) {
            values.forEachIndexed { index, value ->
                if (value > 0) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 2.dp)
                    ) {
                        Surface(
                            modifier = Modifier.size(10.dp),
                            shape = RoundedCornerShape(2.dp),
                            color = colors[index]
                        ) {}
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${labels[index]}: ${((value / total) * 100).toInt()}%",
                            fontSize = 11.sp,
                            color = onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}