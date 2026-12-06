package com.minhascontas.app.ui.resumo

import androidx.compose.runtime.Immutable

@Immutable
data class ResumoTipoState(
    val valorReceber: Double = 0.0,
    val valorRecebido: Double = 0.0,
    val valorReceitasTotal: Double = 0.0,
    val valorDespPaga: Double = 0.0,
    val valorDespPagar: Double = 0.0,
    val valorDespFixa: Double = 0.0,
    val valorDespVar: Double = 0.0,
    val valorPrestacoes: Double = 0.0,
    val valorCartaoCredito: Double = 0.0,
    val valorDespesasTotal: Double = 0.0,
    val valorFundos: Double = 0.0,
    val valorPoupancas: Double = 0.0,
    val valorPrevidencias: Double = 0.0,
    val valorAplicacoesTotal: Double = 0.0,
    val valorSaldoAtual: Double = 0.0,
    val valorSaldoAnterior: Double = 0.0,
    val valorSaldoTotal: Double = 0.0,
    val isLoading: Boolean = false
)

@Immutable
data class ResumoCategoriaState(
    // Valores de Receitas
    val valorReceitasTotal: Double = 0.0,
    val valorRecebido: Double = 0.0,
    val valorReceber: Double = 0.0,

    // Valores de Despesas Gerais
    val valorDespesasTotal: Double = 0.0,
    val valorDespPaga: Double = 0.0,
    val valorDespPagar: Double = 0.0,

    // Categorias Fixas de Despesas (resumo_despesas.xml)
    val valorAlimentacao: Double = 0.0,
    val valorEducacao: Double = 0.0,
    val valorMoradia: Double = 0.0,
    val valorSaude: Double = 0.0,
    val valorTransporte: Double = 0.0,
    val valorOutros: Double = 0.0,

    // Valores de Aplicações
    val valorAplicacoesTotal: Double = 0.0,
    val valorFundos: Double = 0.0,
    val valorPoupancas: Double = 0.0,
    val valorPrevidencias: Double = 0.0,

    // Valores de Saldo
    val valorSaldoTotal: Double = 0.0,
    val valorSaldoAtual: Double = 0.0,
    val valorSaldoAnterior: Double = 0.0,
    val valorBanco: Double = 0.0,
    val valorCartaoCredito: Double = 0.0,

    val isLoading: Boolean = false
)