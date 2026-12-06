package com.msk.minhascontas.utils

import kotlin.math.ceil
import kotlin.math.ln
import kotlin.math.pow

/**
 * Ponto de evolução patrimonial ou amortização para projeção gráfica
 */
data class Pontoprojecao(
    val mes: Int,
    val saldo: Double,
    val totalAportado: Double,
    val totalJuros: Double
)

/**
 * Motor de Cálculo para o Coach Financeiro do Minhas Contas.
 * Lida com juros compostos, amortizações e projeções de patrimônio.
 */
object FinanceCalculator {

    /**
     * DÍVIDAS: Calcula em quantos meses a dívida será quitada.
     * n = -ln(1 - (PV * i) / P) / ln(1 + i)
     */
    fun calcularMesesParaQuitarDivida(saldo: Double, taxaMensalPercentual: Double, aporte: Double): Int {
        val i = taxaMensalPercentual / 100.0
        if (i == 0.0) return if (aporte > 0) ceil(saldo / aporte).toInt() else -1
        if (aporte <= saldo * i) return -1

        val n = -ln(1 - (saldo * i) / aporte) / ln(1 + i)
        return ceil(n).toInt()
    }

    /**
     * PATRIMÔNIO: Calcula quantos meses faltam para atingir o valor objetivo.
     * n = ln((FV*i + P) / (PV*i + P)) / ln(1 + i)
     */
    fun calcularMesesParaMetaInvestimento(
        objetivo: Double,
        inicial: Double,
        aporte: Double,
        taxaMensalPercentual: Double
    ): Int {
        val i = taxaMensalPercentual / 100.0
        if (i == 0.0) {
            return if (aporte > 0) ceil((objetivo - inicial) / aporte).toInt() else -1
        }

        if (inicial >= objetivo) return 0

        val numerador = objetivo * i + aporte
        val denominador = inicial * i + aporte

        if (denominador <= 0 || numerador / denominador <= 0) return -1

        val n = ln(numerador / denominador) / ln(1 + i)
        return ceil(n).toInt()
    }

    /**
     * PROJEÇÃO: Calcula o valor futuro (FV) após N meses.
     */
    fun calcularValorFuturo(inicial: Double, aporte: Double, taxaMensalPercentual: Double, meses: Int): Double {
        val i = taxaMensalPercentual / 100.0
        val fatorJuros = (1 + i).pow(meses)

        val principal = inicial * fatorJuros
        val acumuladoAportes = if (i == 0.0) {
            aporte * meses
        } else {
            aporte * (fatorJuros - 1) / i
        }

        return principal + acumuladoAportes
    }

    /**
     * Gera a série histórica simulada (mês a mês) para plotagem de gráficos.
     */
    fun gerarSérieProjeção(
        tipo: Int,
        valorInicial: Double,
        valorAlvo: Double,
        aporte: Double,
        taxaMensalPercentual: Double,
        mesesMax: Int
    ): List<Pontoprojecao> {
        val lista = mutableListOf<Pontoprojecao>()
        val i = taxaMensalPercentual / 100.0
        var saldoAtual = valorInicial
        var totalAportado = valorInicial
        var totalJuros = 0.0

        lista.add(Pontoprojecao(0, saldoAtual, totalAportado, totalJuros))

        if (mesesMax <= 0 || mesesMax > 600) return lista

        for (m in 1..mesesMax) {
            if (tipo == 0) { // DÍVIDA
                val jurosDoMes = saldoAtual * i
                val amortizacao = aporte - jurosDoMes
                totalJuros += jurosDoMes
                saldoAtual = (saldoAtual - amortizacao).coerceAtLeast(0.0)
                totalAportado += aporte
            } else { // RESERVA / INVESTIMENTO
                val rendimento = saldoAtual * i
                totalJuros += rendimento
                saldoAtual += rendimento + aporte
                totalAportado += aporte
            }

            lista.add(Pontoprojecao(m, saldoAtual, totalAportado, totalJuros))
            if (tipo == 0 && saldoAtual <= 0) break
            if (tipo != 0 && saldoAtual >= valorAlvo) break
        }

        return lista
    }
}