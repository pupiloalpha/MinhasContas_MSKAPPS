package com.msk.minhascontas.tarefas

import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.util.Log
import com.msk.minhascontas.R
import com.msk.minhascontas.db.ContasRepository
import com.msk.minhascontas.features.excel.ExportarExcel

class ExportarExcelTarefa(
    private val arquivoUri: Uri?,
    private val mesExportacao: Int,
    private val anoExportacao: Int,
) : TarefaExecutavel {
    private var mensagemResultado: String? = null
    private val excel = ExportarExcel() // Instância do serviço Excel

    override fun getTitulo(context: Context?): String? {
        return context?.getString(R.string.exportar_excel)
    }

    override fun getMensagemInicial(context: Context?): String? {
        return context?.getString(R.string.aguarde_exportacao)
    }

    override suspend fun executarTarefa(context: Context?, onProgress: ((Int, Int) -> Unit)?): Boolean {
        // Handle nullable context
        if (context == null) {
            mensagemResultado = "Erro: Contexto nulo."
            return false
        }

        val repository = ContasRepository.getInstance(context)
        var sucesso: Boolean

        try {
            onProgress?.invoke(10, 100)
            // 1. Coleta os dados brutos e nomes das linhas
            val reportSummary = repository.getReportSummary(mesExportacao, anoExportacao)
            val nomesLinhas = repository.getNomeLinhas(context)
            
            // Formatação dos valores (Delegado à Tarefa, removendo do repositório)
            val ptBr = java.util.Locale("pt", "BR")
            val dinheiro = java.text.NumberFormat.getCurrencyInstance(ptBr)
            
            val despesasCategorias = context.resources.getStringArray(R.array.TipoDespesa)
            val receitasCategorias = context.resources.getStringArray(R.array.TipoReceita)
            val aplicacoesCategorias = context.resources.getStringArray(R.array.TipoAplicacao)
            
            val ajusteReceita = if (receitasCategorias.size > 1) receitasCategorias.size else 0
            val numLinhasResumo = despesasCategorias.size + ajusteReceita + aplicacoesCategorias.size + 9
            val valoresResumo = arrayOfNulls<String>(numLinhasResumo)
            var indice = 0

            valoresResumo[indice++] = ""
            for (i in despesasCategorias.indices) {
                valoresResumo[indice++] = dinheiro.format(reportSummary.despesasPorCategoria[i] ?: 0.0)
            }

            valoresResumo[indice++] = ""
            if (receitasCategorias.size > 1) {
                for (i in receitasCategorias.indices) {
                    valoresResumo[indice++] = dinheiro.format(reportSummary.receitasPorCategoria[i] ?: 0.0)
                }
            }

            valoresResumo[indice++] = ""
            for (i in aplicacoesCategorias.indices) {
                valoresResumo[indice++] = dinheiro.format(reportSummary.aplicacoesPorClasse[i] ?: 0.0)
            }

            valoresResumo[indice++] = dinheiro.format(reportSummary.saldo)
            valoresResumo[indice++] = dinheiro.format(reportSummary.totalDespesasPagas)
            valoresResumo[indice++] = dinheiro.format(reportSummary.totalDespesasPendentes)
            valoresResumo[indice++] = dinheiro.format(reportSummary.totalReceitasRecebidas)
            valoresResumo[indice++] = dinheiro.format(reportSummary.totalReceitasPendentes)
            valoresResumo[indice] = dinheiro.format(reportSummary.totalAplicacoes)

            onProgress?.invoke(40, 100)
            // 2. Coleta os dados detalhados do Room
            val dadosDetalheLista = repository.getListaContasCompleta(mesExportacao, anoExportacao).toMutableList()

            onProgress?.invoke(60, 100)
            // 3. Coleta metas
            val metas = repository.getMetasSincrono()

            onProgress?.invoke(80, 100)
            // 4. Chama CriaExcel com a Lista
            val erro = excel.CriaExcel(
                context,
                arquivoUri,
                nomesLinhas,
                valoresResumo,
                dadosDetalheLista,
                metas
            )

            if (erro == 0) {
                mensagemResultado = context.getString(R.string.dica_exporta_excel)
                sucesso = true
                onProgress?.invoke(100, 100)
            } else {
                mensagemResultado = context.getString(R.string.dica_erro_exporta_excel)
                sucesso = false
            }
        } catch (e: Exception) {
            Log.e(TAG, "Erro durante a exportação: " + e.message, e)
            mensagemResultado = context.getString(R.string.dica_erro_exporta_excel)
            sucesso = false
        }
        return sucesso
    }

    override fun getMensagemResultado(context: Context?): String? {
        return mensagemResultado
    }

    override fun getQuantidadePassos(): Int {
        return 100 // Valor fixo, pois o número de passos é difícil de prever
    }

    companion object {
        private const val TAG = "ExportarExcelTarefa"
    }
}