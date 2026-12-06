package com.msk.minhascontas.utils

import android.content.Context
import android.os.Build
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

object CurrencyFormatterUtils {

    /**
     * Obtém o Locale ativo do sistema operacional Android considerando a compatibilidade de versões.
     */
    fun getAppLocale(context: Context): Locale {
        val configuration = context.resources.configuration
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            configuration.locales[0]
        } else {
            @Suppress("DEPRECATION")
            configuration.locale
        }
    }

    /**
     * Formata um valor numérico para a moeda correspondente à localidade ativa (pt-BR, en, es, fr).
     * Trata conversões de String para Double e previne falhas de Locale sem Moeda associada.
     */
    fun formatarMoeda(valor: Any?, context: Context): String {
        if (valor == null) return ""

        // Se o valor já for uma String de cabeçalho e não for numérico, retorna o próprio texto
        val valorNumerico = when (valor) {
            is Number -> valor.toDouble()
            is String -> valor.toDoubleOrNull() ?: return valor
            else -> return valor.toString()
        }

        val locale = getAppLocale(context)

        return try {
            val formatador = NumberFormat.getCurrencyInstance(locale)

            // Garantia para Locale sem moeda atribuída por padrão (comum em emuladores com 'es' ou 'fr' genéricos)
            if (formatador.currency == null) {
                formatador.currency = Currency.getInstance(Locale.getDefault())
            }

            formatador.format(valorNumerico)
        } catch (e: Exception) {
            // Fallback robusto em caso de falha de localidade do sistema
            val formatadorPadrao = NumberFormat.getCurrencyInstance(Locale.US)
            formatadorPadrao.format(valorNumerico)
        }
    }

    /**
     * Converte uma String formatada (ex: 1.000,00 ou 1,000.00) em um Double.
     * Implementa uma lógica robusta para identificar separadores decimais e de milhar.
     */
    fun parseMoeda(valorStr: String?): Double {
        if (valorStr.isNullOrBlank()) return 0.0

        // Remove espaços e caracteres não numéricos (exceto separadores)
        var texto = valorStr.trim().replace(Regex("[^0-9,.-]"), "")
        if (texto.isEmpty() || texto == "-") return 0.0

        val lastDot = texto.lastIndexOf('.')
        val lastComma = texto.lastIndexOf(',')

        return try {
            when {
                // Caso 1: Ambos presentes -> O último é o decimal
                lastDot != -1 && lastComma != -1 -> {
                    if (lastDot < lastComma) {
                        // Formato 1.234,56
                        texto.replace(".", "").replace(",", ".").toDouble()
                    } else {
                        // Formato 1,234.56
                        texto.replace(",", "").toDouble()
                    }
                }
                // Caso 2: Apenas vírgula
                lastComma != -1 -> {
                    if (texto.count { it == ',' } > 1) {
                        // Múltiplas vírgulas -> separador de milhar (1,000,000)
                        texto.replace(",", "").toDouble()
                    } else {
                        // Uma única vírgula -> decimal (1000,50)
                        texto.replace(",", ".").toDouble()
                    }
                }
                // Caso 3: Apenas ponto
                lastDot != -1 -> {
                    if (texto.count { it == '.' } > 1) {
                        // Múltiplos pontos -> separador de milhar (1.000.000)
                        texto.replace(".", "").toDouble()
                    } else {
                        // Um único ponto -> Ambiguidade (1.000 pode ser mil ou um ponto zero)
                        // Heurística baseada no Locale: se o padrão local usa vírgula para decimal,
                        // um ponto com 3 dígitos costuma ser milhar.
                        val symbols = (NumberFormat.getInstance(Locale.getDefault()) as? java.text.DecimalFormat)?.decimalFormatSymbols
                        val isDecimalComma = symbols?.decimalSeparator == ','
                        
                        val partes = texto.split('.')
                        if (isDecimalComma && partes.size == 2 && partes[1].length == 3) {
                            texto.replace(".", "").toDouble()
                        } else {
                            texto.toDouble()
                        }
                    }
                }
                else -> texto.toDouble()
            }
        } catch (e: Exception) {
            0.0
        }
    }

    /**
     * Valida se a string contém apenas caracteres permitidos em valores monetários.
     */
    fun isValidCurrencyInput(input: String): Boolean {
        if (input.isEmpty()) return true
        // Permite dígitos, um sinal de menos opcional no início, e separadores . ou ,
        return Regex("^-?[0-9,.]*$").matches(input)
    }
}