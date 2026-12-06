package com.msk.minhascontas.features.pdf

import android.content.Context
import android.net.Uri
import android.util.Log
import com.msk.minhascontas.features.ai.TransactionClassifier
import com.msk.minhascontas.db.Conta
import com.msk.minhascontas.db.ContasContract
import com.msk.minhascontas.db.ContasRepository
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.*
import java.io.InputStream
import java.util.*

class ImportarPDF {

    companion object {
        private const val TAG = "ImportarPDF"
        private const val KEY_ITAU = "itau"
        private const val KEY_BB = "brasil"
        private const val KEY_INTER = "inter"
    }

    suspend fun confirmarImportacao(
        context: Context,
        contasImportadas: List<ContaImportada>,
        gerarFuturas: Boolean
    ): Int = withContext(Dispatchers.IO) {
        val repository = ContasRepository.getInstance(context)
        val contasParaSalvar = mutableListOf<Conta>()

        contasImportadas.forEach { item ->
            val contaBase = item.conta

            if (gerarFuturas && item.isParcelada && item.parcelaAtual < item.totalParcelas) {
                val parcelasRestantes = item.totalParcelas - item.parcelaAtual
                val codigoSerie = UUID.randomUUID().toString()

                // Atualiza a conta atual com o código da série e o número da repetição
                contaBase.codigo = codigoSerie
                contaBase.nRepete = item.parcelaAtual
                contaBase.qtRepete = item.totalParcelas

                contasParaSalvar.add(contaBase)

                for (i in 1..parcelasRestantes) {
                    val novaParcela = contaBase.copy(idConta = 0).apply {
                        nRepete = item.parcelaAtual + i
                        // Avança o mês
                        val cal = Calendar.getInstance().apply {
                            set(Calendar.DAY_OF_MONTH, dia)
                            set(Calendar.MONTH, mes - 1)
                            set(Calendar.YEAR, ano)
                            add(Calendar.MONTH, i)
                        }
                        dia = cal.get(Calendar.DAY_OF_MONTH)
                        mes = cal.get(Calendar.MONTH) + 1
                        ano = cal.get(Calendar.YEAR)
                    }
                    contasParaSalvar.add(novaParcela)
                }
            } else {
                contasParaSalvar.add(contaBase)
            }
        }

        if (contasParaSalvar.isNotEmpty()) {
            repository.inserirContasEmMassa(contasParaSalvar)
        } else {
            0
        }
    }

    suspend fun lerPDF(
        context: Context,
        uri: Uri,
        onProgress: ((Int, Int) -> Unit)? = null
    ): ImportSummary? = withContext(Dispatchers.IO) {
        val contasImportadas = mutableListOf<ContaImportada>()
        var inputStream: InputStream? = null
        var document: PDDocument? = null

        var minDate: Calendar? = null
        var maxDate: Calendar? = null
        var totalReceitas = 0.0
        var totalDespesas = 0.0
        var bancoDetectado = "generic"
        var tipoArquivo = "Extrato"

        try {
            PDFBoxResourceLoader.init(context)
            inputStream = context.contentResolver.openInputStream(uri) ?: return@withContext null
            document = PDDocument.load(inputStream)

            val stripper = PDFTextStripper().apply {
                sortByPosition = true
                startPage = 1
                endPage = document.numberOfPages
            }
            val fullText = stripper.getText(document)

            if (fullText.length < 500) {
                Log.w(TAG, "Texto extraído muito pequeno. PDF pode ser imagem.")
            }
            val lowerText = fullText.lowercase(Locale.getDefault())

            val bank = when {
                lowerText.contains(KEY_ITAU) || lowerText.contains("itaú") || lowerText.contains("itaucard") -> "itau"
                lowerText.contains(KEY_BB) || lowerText.contains("banco do brasil") || lowerText.contains(" extrato bb ") || lowerText.contains("ourocard") -> "bb"
                lowerText.contains(KEY_INTER) || lowerText.contains("banco inter") -> "inter"
                lowerText.contains("caixa") || lowerText.contains("cef") -> "caixa"
                lowerText.contains("nubank") || lowerText.contains("nu pagamentos") -> "nubank"
                lowerText.contains("santander") || lowerText.contains("getnet") -> "santander"
                lowerText.contains("bradesco") || lowerText.contains("bradescard") -> "bradesco"
                lowerText.contains("visa") || lowerText.contains("mastercard") || lowerText.contains("elo") || lowerText.contains("amex") -> "card"
                else -> "generic"
            }
            bancoDetectado = bank
            Log.d(TAG, "Banco detectado: $bank")

            // Refinamento da detecção de Fatura: exige termos exclusivos que não costumam aparecer em extratos comuns
            val faturaKeywords = listOf(
                "vencimento", "limite", "total a pagar", "melhor dia", "pagamento mínimo", 
                "detalhamento", "compras nacionais", "lançamentos nesta fatura", 
                "compras e outros lançamentos", "demonstrativo", "resumo da fatura"
            )
            val foundFaturaKeywords = faturaKeywords.count { lowerText.contains(it) }
            
            val isFatura = foundFaturaKeywords >= 2 && 
                    (lowerText.contains("fatura") || lowerText.contains("cartão") || lowerText.contains("cartao") || 
                     lowerText.contains("visa") || lowerText.contains("master") || lowerText.contains("elo"))
            
            if (isFatura) tipoArquivo = "Fatura"

            var transactions = when {
                isFatura -> parseFatura(fullText)
                bank == "itau" -> parseItau(fullText)
                bank == "bb" -> parseBB(fullText)
                bank == "inter" -> parseInter(fullText)
                bank == "caixa" -> parseCaixa(fullText)
                else -> parseGeneric(fullText)
            }

            // Fallback: Se o parser específico falhou, tenta o genérico
            if (transactions.isEmpty() && (bank != "generic" || isFatura)) {
                Log.d(TAG, "Parser específico ($bank) falhou ou não encontrou transações. Tentando parser genérico...")
                transactions = parseGeneric(fullText)
            }

            val total = transactions.size
            var processed = 0
            
            if (total == 0) {
                Log.w(TAG, "Nenhuma transação encontrada no texto extraído.")
                return@withContext null
            }
            
            // 5. Primeira fase: Classificação local (rápida, sem IA)
            val classifier = TransactionClassifier(context)
            val tempContas = mutableListOf<ContaImportada>()

            for ((dataStr, descRaw, valorRaw) in transactions) {
                if (descRaw.isBlank() || valorRaw == 0.0) {
                    processed++
                    onProgress?.invoke(processed, total)
                    continue
                }

                val descLimpa = limparDescricao(descRaw)
                val valorAbsoluto = kotlin.math.abs(valorRaw)
                val tipoForcado = if (valorRaw > 0) ContasContract.TIPO_RECEITA else ContasContract.TIPO_DESPESA

                // CLASSIFICAÇÃO LOCAL APENAS
                val classificacao = classifier.classificar(
                    descricao = descLimpa,
                    tipoPadrao = tipoForcado,
                    usarIA = false 
                )

                val calendar = parseData(dataStr) ?: Calendar.getInstance()
                
                if (minDate == null || calendar.before(minDate)) minDate = calendar.clone() as Calendar
                if (maxDate == null || calendar.after(maxDate)) maxDate = calendar.clone() as Calendar

                if (valorRaw > 0) totalReceitas += valorRaw else totalDespesas += valorAbsoluto

                val descLower = descLimpa.lowercase(Locale.getDefault())
                val ehCartao = isFatura || descLower.contains("cartao") || descLower.contains("cartão") ||
                        descLower.contains("compra no") || descLower.contains("apple pay") || descLower.contains("google pay")

                val conta = Conta().apply {
                    nome = descLimpa.take(100)
                    valor = valorAbsoluto
                    tipo = classificacao.tipo
                    classeConta = if (ehCartao && classificacao.tipo == ContasContract.TIPO_DESPESA) {
                        ContasContract.CLASSE_DESPESA_CARTAO
                    } else {
                        classificacao.classe
                    }
                    categoria = classificacao.categoria
                    dia = calendar[Calendar.DAY_OF_MONTH]
                    mes = calendar[Calendar.MONTH] + 1
                    ano = calendar[Calendar.YEAR]
                    pagamento = ContasContract.STATUS_PENDENTE
                    qtRepete = 1
                    nRepete = 1
                    valorJuros = 0.0
                }

                val parcelInfo = detectParcela(descRaw)
                // Uma conta é suspeita se não foi categorizada ou se o nome parece truncado
                val isSuspicious = isSuspicious(descLimpa) || classificacao.categoria == ContasContract.CATEGORIA_OUTROS
                
                tempContas.add(ContaImportada(
                    conta = conta,
                    originalText = descRaw,
                    needsReview = isSuspicious,
                    reviewReason = when {
                        isSuspicious(descLimpa) -> context.getString(com.msk.minhascontas.R.string.import_reason_truncated)
                        classificacao.categoria == ContasContract.CATEGORIA_OUTROS -> context.getString(com.msk.minhascontas.R.string.import_reason_no_category)
                        else -> null
                    },
                    isParcelada = parcelInfo.first,
                    parcelaAtual = parcelInfo.second,
                    totalParcelas = parcelInfo.third
                ))
                processed++
                onProgress?.invoke(processed, total)
            }

            // 5.3 Segunda fase: Otimização com IA seletiva
            // Se houver poucos itens sem categoria, usamos IA neles para melhorar a experiência
            val itensSemCategoria = tempContas.filter { it.conta.categoria == ContasContract.CATEGORIA_OUTROS }
            if (itensSemCategoria.isNotEmpty() && itensSemCategoria.size <= 15) {
                Log.d(TAG, "Tentando classificar ${itensSemCategoria.size} itens restantes com IA...")
                for (item in itensSemCategoria) {
                    val resultIA = classifier.classificar(
                        descricao = item.originalText,
                        tipoPadrao = item.conta.tipo,
                        usarIA = true
                    )
                    if (resultIA.categoria != ContasContract.CATEGORIA_OUTROS) {
                        item.conta.categoria = resultIA.categoria
                        item.conta.classeConta = resultIA.classe
                        // Se a IA resolveu, podemos até tirar o flag de revisão se o nome for aceitável
                        if (!isSuspicious(limparDescricao(item.originalText))) {
                            item.needsReview = false
                            item.reviewReason = null
                        }
                    }
                }
            }
            
            contasImportadas.addAll(tempContas)
            Log.d(TAG, "Total de transações processadas: ${contasImportadas.size}")
            
            if (contasImportadas.isEmpty()) {
                return@withContext null
            }
            
            return@withContext ImportSummary(
                banco = bancoDetectado,
                tipoArquivo = tipoArquivo,
                dataInicio = minDate,
                dataFim = maxDate,
                totalRegistros = contasImportadas.size,
                totalReceitas = totalReceitas,
                totalDespesas = totalDespesas,
                itensParaRevisao = contasImportadas.count { it.needsReview },
                contas = contasImportadas
            )
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao processar PDF", e)
            return@withContext null
        } finally {
            document?.close()
            inputStream?.close()
        }
    }

    private fun isSuspicious(desc: String): Boolean {
        if (desc.isBlank()) return true
        val upper = desc.uppercase()
        
        // Nomes muito curtos
        if (desc.length < 8) return true
        
        // Termos genéricos de bancos que escondem o real recebedor
        val genericWords = listOf(
            "PIX", "TED", "DOC", "PAGTO", "TRANSF", "LANÇAMENTO", "VALOR", 
            "SISPAG", "TITULO", "PAGAMENTO", "DEBITO", "CREDITO", "ESTORNO",
            "TARIFA", "MANUT", "CONTA", "BANCO", "LIQUIDAÇÃO", "RESGATE"
        )
        if (genericWords.any { upper.startsWith(it) || upper == it }) return true
        
        // Verifica se tem muitos números e símbolos (códigos de barra ou transação)
        val nonAlpha = desc.count { !it.isLetter() }
        if (nonAlpha > desc.length / 2) return true
        
        // Nomes truncados (geralmente terminam com um número ou sigla estranha)
        if (desc.matches(Regex(".*[A-Z]{3,}\\d+$"))) return true

        return false
    }

    private fun detectParcela(desc: String): Triple<Boolean, Int, Int> {
        // Padrões comuns: "01/10", "PARC 01/10", "(01/10)"
        val regex = Regex("""(\d{1,2})/(\d{1,2})""")
        val match = regex.find(desc)
        return if (match != null) {
            val atual = match.groupValues[1].toIntOrNull() ?: 1
            val total = match.groupValues[2].toIntOrNull() ?: 1
            // Validação básica para evitar falsos positivos como datas
            if (total in 2..100 && atual <= total) {
                Triple(true, atual, total)
            } else {
                Triple(false, 1, 1)
            }
        } else {
            Triple(false, 1, 1)
        }
    }


    // --------------------------------------------------------------
    // PARSER FATURA DE CARTÃO DE CRÉDITO (Otimizado)
    // --------------------------------------------------------------
    private fun parseFatura(text: String): List<Triple<String, String, Double>> {
        val result = mutableListOf<Triple<String, String, Double>>()
        val lines = text.lines()

        val monthMap = mapOf(
            "JAN" to 1, "FEV" to 2, "MAR" to 3, "ABR" to 4, "MAI" to 5, "JUN" to 6,
            "JUL" to 7, "AGO" to 8, "SET" to 9, "OUT" to 10, "NOV" to 11, "DEZ" to 12
        )

        // Aceita valores com prefixo R$ opcional (ex: "R$ 50,00", "R$-3.694,65")
        val regex1 = Regex("""(\d{2}/\d{2})\s+(.+?)\s+(?:R\$?\s*)?([+-]?\s*[\d.]{1,10},\d{2})""", RegexOption.IGNORE_CASE)
        val regex2 = Regex("""(\d{2})\s+([A-Z]{3})\s+(.+?)\s+(?:R\$?\s*)?([+-]?\s*[\d.]{1,10},\d{2})""", RegexOption.IGNORE_CASE)

        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() ||
                trimmed.contains("Total a pagar", ignoreCase = true) ||
                trimmed.contains("Limite", ignoreCase = true) ||
                trimmed.contains("Subtotal", ignoreCase = true) ||
                trimmed.contains("SALDO FATURA", ignoreCase = true) ||
                trimmed.contains("Total da Fatura", ignoreCase = true)) continue

            var data: String? = null
            var desc: String? = null
            var valorFinal = 0.0

            val m1 = regex1.find(trimmed)
            if (m1 != null) {
                data = m1.groupValues[1]
                desc = m1.groupValues[2].trim()
                val valorStr = m1.groupValues[3]
                val valor = valorStr.replace(" ", "").replace(".", "").replace(",", ".").toDoubleOrNull() ?: 0.0
                // Em faturas, valores positivos na lista geralmente são gastos (despesas)
                valorFinal = -valor
            } else {
                val m2 = regex2.find(trimmed)
                if (m2 != null) {
                    val dia = m2.groupValues[1]
                    val mesNome = m2.groupValues[2].uppercase()
                    val mes = monthMap[mesNome]
                    if (mes != null) {
                        data = "$dia/${mes.toString().padStart(2, '0')}"
                        desc = m2.groupValues[3].trim()
                        val valorStr = m2.groupValues[4]
                        val valor = valorStr.replace(" ", "").replace(".", "").replace(",", ".").toDoubleOrNull() ?: 0.0
                        valorFinal = -valor
                    }
                }
            }

            if (data != null && desc != null && valorFinal != 0.0) {
                // Remove a sigla do país ("BR") e o símbolo "R$" que podem sobrar na descrição
                desc = desc.replace(Regex("""\s+BR$""", RegexOption.IGNORE_CASE), "")
                           .replace(Regex("""\s+R\$$""", RegexOption.IGNORE_CASE), "")
                           .trim()

                // Se a descrição indicar um crédito ou pagamento, invertemos de volta para positivo
                if (desc.contains("PGTO", ignoreCase = true) ||
                    desc.contains("PAGAMENTO", ignoreCase = true) ||
                    desc.contains("CREDITO", ignoreCase = true) ||
                    desc.contains("ESTORNO", ignoreCase = true)) {
                    valorFinal = kotlin.math.abs(valorFinal)
                }

                result.add(Triple(data, desc, valorFinal))
            }
        }
        return result
    }

    // --------------------------------------------------------------
    // PARSER BANCO DO BRASIL (Otimizado para Multilinhas)
    // --------------------------------------------------------------
    private fun parseBB(text: String): List<Triple<String, String, Double>> {
        val result = mutableListOf<Triple<String, String, Double>>()
        val lines = text.lines()

        // Regex para identificar uma linha de transação: Data + qualquer texto + Valor + Sinal entre parênteses
        val regexLinhaTransacao = Regex(
            """(\d{2}/\d{2}(?:/\d{4})?).*?(\d{1,3}(?:\.\d{3})*,\d{2})\s*\(\s*([+-])\s*\)""",
            RegexOption.IGNORE_CASE
        )

        var i = 0
        while (i < lines.size) {
            val line = lines[i].trim()

            if (line.isEmpty() ||
                line.contains("Saldo do dia", ignoreCase = true) ||
                line.contains("SALDO", ignoreCase = true) ||
                line.contains("Saldo Anterior", ignoreCase = true)) {
                i++
                continue
            }

            val match = regexLinhaTransacao.find(line)
            if (match != null) {
                val data = match.groupValues[1]
                val valorStr = match.groupValues[2]
                val sinal = match.groupValues[3]

                // Começamos a descrição com o que sobrou da linha da transação
                var descAcumulada = line
                    .replace(data, "")
                    .replace(valorStr, "")
                    .replace("($sinal)", "")

                // Avançamos para as próximas linhas para capturar o resto da descrição (Histórico estendido)
                i++
                while (i < lines.size) {
                    val nextLine = lines[i].trim()
                    // Se a próxima linha for outra transação ou um saldo, paramos de acumular
                    if (nextLine.isEmpty() ||
                        regexLinhaTransacao.containsMatchIn(nextLine) ||
                        nextLine.contains("Saldo do dia", ignoreCase = true) ||
                        nextLine.contains("Saldo Anterior", ignoreCase = true) ||
                        nextLine.contains("Data Lote Doc", ignoreCase = true)) {
                        break
                    }
                    descAcumulada += " $nextLine"
                    i++
                }

                val valor = valorStr.replace(".", "").replace(",", ".").toDoubleOrNull() ?: 0.0
                if (valor != 0.0) {
                    val valorFinal = if (sinal == "-") -valor else valor
                    val descricaoFinal = limparDescricaoBB(descAcumulada)

                    if (descricaoFinal.isNotBlank()) {
                        result.add(Triple(data, descricaoFinal, valorFinal))
                    }
                }
            } else {
                i++
            }
        }
        return result
    }

    private fun limparDescricaoBB(desc: String): String {
        return desc
            .replace(Regex("""\b(Lote|Documento|Histórico|Valor|Rende Fácil)\b""", RegexOption.IGNORE_CASE), "")
            // Remove números de Lote/Documento (geralmente sequências de 4 a 15 dígitos isoladas)
            .replace(Regex("""\b\d{4,15}\b"""), " ")
            // Remove datas internas (ex: "04/05 13:09")
            .replace(Regex("""\d{2}/\d{2}(\s+\d{2}:\d{2})?"""), " ")
            .replace(Regex("""[./:,\-–—+()"]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .take(100)
    }

    // --------------------------------------------------------------
    // PARSER BANCO ITAÚ
    // --------------------------------------------------------------
    private fun parseItau(text: String): List<Triple<String, String, Double>> {
        val result = mutableListOf<Triple<String, String, Double>>()
        val lines = text.lines()

        // Regex mais flexível: Removeu ^ e $, aceita data dd/mm ou dd/mm/aaaa, e sinal opcional
        val regex = Regex(
            """(\d{2}/\d{2}(?:/\d{4})?)\s+(.+?)\s+([+-]?\s*[\d.]{1,10},\d{2})\s*([+-])?"""
        )

        for (line in lines) {
            val trimmedLine = line.trim()
            if (trimmedLine.contains("SALDO DO DIA", ignoreCase = true) ||
                trimmedLine.contains("SALDO ANTERIOR", ignoreCase = true) ||
                trimmedLine.contains("SALDO FINAL", ignoreCase = true)) continue

            val match = regex.find(trimmedLine)
            if (match != null) {
                val data = match.groupValues[1]
                val desc = match.groupValues[2].trim()
                var valorStr = match.groupValues[3].replace(" ", "").replace(".", "").replace(",", ".")
                val sinalFinal = match.groupValues[4]

                val isNegativePrefix = valorStr.startsWith("-")
                if (isNegativePrefix) valorStr = valorStr.substring(1)

                val valor = valorStr.toDoubleOrNull() ?: 0.0
                val valorFinal = if (isNegativePrefix || sinalFinal == "-") -valor else valor

                if (desc.isNotBlank() && valorFinal != 0.0) {
                    result.add(Triple(data, desc, valorFinal))
                }
            }
        }
        return result
    }

    // --------------------------------------------------------------
    // PARSER BANCO INTER
    // --------------------------------------------------------------
    private fun parseInter(text: String): List<Triple<String, String, Double>> {
        val result = mutableListOf<Triple<String, String, Double>>()
        val lines = text.lines()
        var currentDate: String? = null

        val monthMap = mapOf(
            "janeiro" to 1, "fevereiro" to 2, "março" to 3, "abril" to 4,
            "maio" to 5, "junho" to 6, "julho" to 7, "agosto" to 8,
            "setembro" to 9, "outubro" to 10, "novembro" to 11, "dezembro" to 12,
            "jan" to 1, "fev" to 2, "mar" to 3, "abr" to 4, "mai" to 5, "jun" to 6,
            "jul" to 7, "ago" to 8, "set" to 9, "out" to 10, "nov" to 11, "dez" to 12
        )

        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue

            // 1. Tenta identificar data (formato: "2 de Maio de 2026")
            val dateMatch1 = Regex("""(\d{1,2})\s+(?:de\s+)?(\w+)\s+(?:de\s+)?(\d{4})""", RegexOption.IGNORE_CASE).find(trimmed)
            if (dateMatch1 != null) {
                val dia = dateMatch1.groupValues[1].padStart(2, '0')
                val mesNome = dateMatch1.groupValues[2].lowercase()
                val ano = dateMatch1.groupValues[3]
                val mes = monthMap[mesNome]
                if (mes != null) {
                    currentDate = "$dia/${mes.toString().padStart(2, '0')}/$ano"
                    // Não damos 'continue' aqui para podermos processar transações que estejam na mesma linha da data
                }
            }

            // 2. Tenta identificar data (formato: "02/05/2026")
            val dateMatch2 = Regex("""^(\d{2}/\d{2}/\d{4})$""").find(trimmed)
            if (dateMatch2 != null) {
                currentDate = dateMatch2.groupValues[1]
                continue
            }

            if (currentDate != null) {
                // Banco Inter: Descrição seguido de um valor [Sinal]R$ 0,00. 
                // Pode haver um segundo valor (saldo) na mesma linha, então capturamos apenas o primeiro valor numérico que aparecer
                // Regex: Pega descrição + Valor (com sinal, prefixo R$ opcional)
                val regexTransacaoFlex = Regex("""^(.*?)\s+([-+]?\s*(?:R\$?\s*)?[\d.]{1,11},\d{2})""", RegexOption.IGNORE_CASE)
                val match = regexTransacaoFlex.find(trimmed)
                
                if (match != null) {
                    var descricao = match.groupValues[1]
                    val valorRawStr = match.groupValues[2].replace(" ", "")
                    
                    // Se a descrição contiver a data ou "Saldo do dia", limpamos ela ou ignoramos se for apenas o cabeçalho do dia
                    if (descricao.contains("Saldo do dia", ignoreCase = true)) {
                        // Extraímos a descrição real que vem antes da data no texto corrido
                        // No Inter, às vezes o texto é: "Pix enviado: ... -R$ 1.000,00"
                        // Se a linha começar com a data, o regex match.groupValues[1] pode pegar lixo.
                        // Vamos filtrar termos de saldo.
                        continue 
                    }

                    val valorLimpo = valorRawStr.replace(Regex("""[^0-9,-]"""), "").replace(",", ".")
                    val valorNum = valorLimpo.toDoubleOrNull() ?: 0.0

                    if (valorNum != 0.0) {
                        descricao = descricao
                            .replace(Regex("""^["']|["']$"""), "")
                            .replace(Regex("""Cp\s*:\s*[\d-]+""", RegexOption.IGNORE_CASE), "")
                            .replace(Regex("""\s+"""), " ")
                            .trim()
                        
                        // Evita pegar linhas de "Saldo do dia" como transação
                        if (!descricao.lowercase().contains("saldo do dia")) {
                            result.add(Triple(currentDate, descricao, valorNum))
                        }
                    }
                }
            }
        }
        return result
    }

    // --------------------------------------------------------------
    // PARSER CAIXA ECONÔMICA FEDERAL
    // --------------------------------------------------------------
    private fun parseCaixa(text: String): List<Triple<String, String, Double>> {
        val result = mutableListOf<Triple<String, String, Double>>()
        val lines = text.lines()

        val regex = Regex(
            """(\d{2}/\d{2}(?:/\d{4})?)\s+(.+?)\s+(\d{1,3}(?:\.\d{3})*,\d{2})\s+([CD])""",
            RegexOption.IGNORE_CASE
        )

        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.contains("SALDO", ignoreCase = true)) continue

            val match = regex.find(trimmed)
            if (match != null) {
                val data = match.groupValues[1]
                val desc = match.groupValues[2].trim()
                val valorStr = match.groupValues[3]
                val tipoCD = match.groupValues[4].uppercase()

                val valor = valorStr.replace(".", "").replace(",", ".").toDoubleOrNull() ?: 0.0
                if (valor == 0.0) continue

                val valorFinal = if (tipoCD == "D") -valor else valor

                result.add(Triple(data, desc, valorFinal))
            }
        }
        return result
    }

    // --------------------------------------------------------------
    // PARSER GENÉRICO
    // --------------------------------------------------------------
    private fun parseGeneric(text: String): List<Triple<String, String, Double>> {
        val result = mutableListOf<Triple<String, String, Double>>()

        // Regex que tenta pegar Data, uma descrição opcional, Valor e um sufixo C/D opcional
        // Adicionada a capacidade de capturar o resto da linha após o valor
        val regex = Regex(
            """(\d{2}/\d{2}(?:/\d{4})?)\s+(.*?)\s*([+-]?\s*\d{1,3}(?:\.\d{3})*,\d{2})\s*([CD])?(.*)""",
            RegexOption.IGNORE_CASE
        )

        text.lines().forEach { line ->
            val match = regex.find(line) ?: return@forEach

            var data = match.groupValues[1]
            val descAntes = match.groupValues[2].trim()
            var valorStr = match.groupValues[3].replace(" ", "").replace(".", "").replace(",", ".")
            val sufixoCD = match.groupValues[4].uppercase()
            val descDepois = match.groupValues[5].trim()

            val isNegativeSinal = valorStr.startsWith("-")
            val isPositiveSinal = valorStr.startsWith("+")

            if (isNegativeSinal || isPositiveSinal) {
                valorStr = valorStr.substring(1)
            }

            val valor = valorStr.toDoubleOrNull() ?: 0.0
            var valorFinal = if (isNegativeSinal) -valor else valor

            if (sufixoCD == "D") {
                valorFinal = -kotlin.math.abs(valor)
            } else if (sufixoCD == "C") {
                valorFinal = kotlin.math.abs(valor)
            }

            // Combina a descrição capturada antes e depois do valor
            val descCompleta = "$descAntes $descDepois".trim()

            val descLower = descCompleta.lowercase()
            if (descLower.contains("saldo") || descLower.contains("disponível") || descLower.contains("bloqueado")) {
                return@forEach
            }

            if (data.split("/").size == 2) {
                data += "/${Calendar.getInstance()[Calendar.YEAR]}"
            }

            if (valorFinal != 0.0 && descCompleta.isNotBlank()) {
                result.add(Triple(data, descCompleta, valorFinal))
            }
        }
        return result
    }

    // --------------------------------------------------------------
    // AUXILIARES
    // --------------------------------------------------------------
    private fun limparDescricao(desc: String): String {
        return desc
            .replace(Regex("<[^>]*>"), " ")
            .replace(Regex("\\s+"), " ")
            .replace(Regex("\\d{2}/\\d{2}/\\d{4}"), "")
            .replace(Regex("\\d{2}/\\d{2}"), "")
            .replace(Regex("\\d{5,}"), "")
            .trim()
    }

    private fun parseData(dataStr: String): Calendar? {
        val partes = dataStr.split("/")
        if (partes.size < 2) return null
        val cal = Calendar.getInstance()
        return try {
            val dia = partes[0].toInt()
            val mes = partes[1].toInt()
            var ano = if (partes.size > 2) partes[2].toInt() else cal[Calendar.YEAR]
            if (ano < 100) ano += 2000
            cal.set(ano, mes - 1, dia)
            cal
        } catch (ignored: Exception) {
            null
        }
    }

    private data class Triple<A, B, C>(val first: A, val second: B, val third: C)
}