package com.msk.minhascontas.features.graficos

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.msk.minhascontas.R
import com.msk.minhascontas.db.ContaDao
import com.msk.minhascontas.db.ContasContract
import com.msk.minhascontas.db.ContasRepository
import com.msk.minhascontas.db.ReportSummary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import java.text.NumberFormat
import java.util.Locale

data class GraficosUiState(
    val summary: ReportSummary? = null,
    val gastosPorCategoria: Map<Int, Double> = emptyMap(),
    val receitasPorClasse: Map<Int, Double> = emptyMap(),
    val despesasPorClasse: Map<Int, Double> = emptyMap(),
    val aplicacoesPorClasse: Map<Int, Double> = emptyMap(),
    val gastosDetalhados: List<ContaDao.CategoryStatusSum> = emptyList(),
    val isLoading: Boolean = true
)

@OptIn(ExperimentalCoroutinesApi::class)
class GraficosViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = ContasRepository.getInstance(application)

    /**
     * Retorna o fluxo de estado visual dos gráficos isolado por mês e ano.
     */
    fun getUiStateFlow(mes: Int, ano: Int, dia: Int? = null): Flow<GraficosUiState> = flow {
        val summary = repository.getReportSummary(mes, ano)

        // Calculo consolidado de despesas por classe (0: Fixa, 1: Variável, 2: Prestações, 3: Cartão)
        val despesasClasseMap = mutableMapOf<Int, Double>()
        for (i in 0..3) {
            despesasClasseMap[i] = repository.somaValoresNoPeriodo(1, 31, mes, ano, ContasContract.TIPO_DESPESA, i, -1, null)
        }

        // Receitas por Classe (0: Salário, 1: Extras, 2: Outros)
        val receitasClasseMap = mutableMapOf<Int, Double>()
        for (i in 0..2) {
            receitasClasseMap[i] = repository.somaValoresNoPeriodo(1, 31, mes, ano, ContasContract.TIPO_RECEITA, i, -1, null)
        }

        emit(
            GraficosUiState(
                summary = summary,
                gastosPorCategoria = summary.despesasPorCategoria,
                receitasPorClasse = receitasClasseMap,
                despesasPorClasse = despesasClasseMap,
                aplicacoesPorClasse = summary.aplicacoesPorClasse,
                isLoading = false
            )
        )
    }

    /**
     * Retorna a média de gastos por categoria para o período.
     */
    fun getMediaCategoriasFlow(mes: Int, ano: Int): Flow<Map<Int, Double>> = flow {
        val result = mutableMapOf<Int, Double>()
        for (i in 0..8) {
            result[i] = repository.getMediaCategoriaUltimosMeses(i, 3)
        }
        emit(result)
    }

    /**
     * Retorna a média por tipo para o período.
     */
    fun getMediaTiposFlow(mes: Int, ano: Int): Flow<Map<Int, Double>> = flow {
        val result = mutableMapOf<Int, Double>()
        result[ContasContract.TIPO_RECEITA] = repository.getMediaTipoUltimosMeses(ContasContract.TIPO_RECEITA, 3)
        result[ContasContract.TIPO_DESPESA] = repository.getMediaTipoUltimosMeses(ContasContract.TIPO_DESPESA, 3)
        result[ContasContract.TIPO_APLICACAO] = repository.getMediaTipoUltimosMeses(ContasContract.TIPO_APLICACAO, 3)
        emit(result)
    }

    suspend fun getMediaCategoria(categoria: Int): Double {
        return repository.getMediaCategoriaUltimosMeses(categoria, 3)
    }

    fun gerarDiagnostico(n: Float, d: Float, i: Float, total: Float, context: Context): String {
        val format = NumberFormat.getCurrencyInstance(Locale.getDefault())
        val percN = if (total > 0) (n / total) * 100 else 0f
        val percD = if (total > 0) (d / total) * 100 else 0f
        val percI = if (total > 0) (i / total) * 100 else 0f

        // Pré-formatação das porcentagens para evitar erros de parsing de specifier (%d, %s) com o caractere '%'
        val strPercN = "${percN.toInt()}%"
        val strPercD = "${percD.toInt()}%"
        val strPercI = "${percI.toInt()}%"
        val strMetaInvestimento = "20%"

        return when {
            percN > 70 -> context.getString(
                R.string.essenciais_altos,
                format.format(n),
                strPercN
            )
            percI < 10 -> context.getString(
                R.string.investimento_baixo,
                format.format(i),
                strPercI,
                strMetaInvestimento
            )
            percD > 40 -> context.getString(
                R.string.estilo_vida_alto,
                format.format(d),
                strPercD
            )
            percN <= 50 && percI >= 20 -> context.getString(
                R.string.equilibrado_exemplar,
                strPercN,
                strPercI
            )
            percI > 30 -> context.getString(
                R.string.excelente_poupanca,
                format.format(i)
            )
            else -> context.getString(
                R.string.equilibrado,
                format.format(n),
                format.format(d)
            )
        }
    }
}