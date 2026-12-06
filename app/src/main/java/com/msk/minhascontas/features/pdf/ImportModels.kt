package com.msk.minhascontas.features.pdf

import com.msk.minhascontas.db.Conta
import java.util.Calendar

data class ContaImportada(
    var conta: Conta,
    val originalText: String,
    var needsReview: Boolean = false,
    var reviewReason: String? = null,
    var isParcelada: Boolean = false,
    var parcelaAtual: Int = 1,
    var totalParcelas: Int = 1
)

data class ImportSummary(
    val banco: String,
    val tipoArquivo: String, // "Extrato" ou "Fatura"
    val dataInicio: Calendar?,
    val dataFim: Calendar?,
    val totalRegistros: Int,
    val totalReceitas: Double,
    val totalDespesas: Double,
    val itensParaRevisao: Int,
    val totalDuplicados: Int = 0,
    val contas: List<ContaImportada>
)
