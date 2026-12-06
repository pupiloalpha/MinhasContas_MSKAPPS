package com.msk.minhascontas.features.excel

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import com.msk.minhascontas.features.ai.TransactionClassifier
import com.msk.minhascontas.db.Conta
import com.msk.minhascontas.db.ContasContract
import com.msk.minhascontas.db.ContasContract.Colunas
import com.msk.minhascontas.features.pdf.ContaImportada
import com.msk.minhascontas.features.pdf.ImportSummary
import org.apache.poi.ss.usermodel.*
import kotlinx.coroutines.*
import java.io.BufferedInputStream
import java.io.InputStream
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.*
import kotlin.collections.iterator
import kotlin.math.abs

/**
 * Classe de serviço responsável pela leitura, validação e conversão de dados
 * de um arquivo Excel (.xls ou .xlsx) para uma lista de objetos Conta.
 * Suporta 4 tipos de estrutura:
 * 1. Nativo (Exportado pelo App)
 * 2. Aba única com sinais (+/-)
 * 3. Múltiplas abas (Receitas/Despesas)
 * 4. Aba única, todos positivos (requer coluna de tipo ou inferência)
 */
class ImportarExcel {

    internal class ColumnMapping {
        enum class ImportMode {
            FULL_DB_MATCH,
            BASIC_MATCH,
            INVALID
        }

        var mode: ImportMode = ImportMode.INVALID
        var headerRowIndex: Int = -1
        val colIndexMap: MutableMap<String, Int> = HashMap()

        // Armazena colunas extras de texto para concatenação
        val textCols: MutableList<Int> = mutableListOf()
    }

    private val ALIASES_DATA = listOf("DATA", "VENCIMENTO", "EMISSAO", "DIA", "DATA_CONTA", "FECHA", "DT VENC", "DATA MOV", "MOVIMENTACAO", "DATE", "WHEN", "TIMESTAMP")

    suspend fun lerExcel(
        context: Context,
        uri: Uri?,
        onProgress: ((Int, Int) -> Unit)? = null
    ): ImportSummary? = withContext(Dispatchers.IO) {
        if (uri == null) return@withContext null
        var inputStream: InputStream? = null
        var workbook: Workbook? = null
        val todasContas = mutableListOf<ContaImportada>()

        var minDate: Calendar? = null
        var maxDate: Calendar? = null
        var totalReceitas = 0.0
        var totalDespesas = 0.0
        var fileName = "Excel"

        try {
            val contentResolver = context.contentResolver
            
            // Tenta pegar o nome do arquivo
            try {
                contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val nameIndex = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (cursor.moveToFirst()) fileName = cursor.getString(nameIndex)
                }
            } catch (e: Exception) {}

            // 1. Identifica se é um arquivo virtual (como Google Sheets)
            val mimeType = contentResolver.getType(uri)
            val streamTypes = try { contentResolver.getStreamTypes(uri, "*/*") } catch (e: Exception) { null }
            
            val canExportXlsx = streamTypes?.contains("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet") == true
            val canExportXls = streamTypes?.contains("application/vnd.ms-excel") == true
            val isVirtual = canExportXlsx || canExportXls || mimeType?.startsWith("application/vnd.google-apps") == true ||
                    (DocumentsContract.isDocumentUri(context, uri) && isVirtualFile(context, uri))

            // 2. Tenta obter o Stream adequado
            inputStream = if (isVirtual) {
                val exportMime = when {
                    canExportXlsx -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                    canExportXls -> "application/vnd.ms-excel"
                    else -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                }
                
                try {
                    contentResolver.openTypedAssetFileDescriptor(uri, exportMime, null)?.createInputStream()
                } catch (e: Exception) {
                    Log.w(TAG, "Falha na exportação ($exportMime), tentando alternativa: ${e.message}")
                    val altMime = if (exportMime.contains("openxmlformats")) "application/vnd.ms-excel" else "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                    try {
                        contentResolver.openTypedAssetFileDescriptor(uri, altMime, null)?.createInputStream()
                    } catch (e2: Exception) {
                        Log.e(TAG, "Falha em ambas as exportações. Tentando abertura direta...")
                        try { contentResolver.openInputStream(uri) } catch (e3: Exception) { null }
                    }
                }
            } else {
                try {
                    contentResolver.openInputStream(uri)
                } catch (e: Exception) {
                    Log.e(TAG, "Erro ao abrir stream: ${e.message}")
                    null
                }
            }

            if (inputStream == null) {
                Log.e(TAG, "Não foi possível obter acesso aos dados do arquivo: $uri")
                return@withContext null
            }

            // 3. Processamento com POI
            val bis = BufferedInputStream(inputStream, 128 * 1024)
            workbook = WorkbookFactory.create(bis)

            val totalSheets = workbook.numberOfSheets
            var totalLinhasGlobal = 0
            for (i in 0 until totalSheets) {
                totalLinhasGlobal += workbook.getSheetAt(i).lastRowNum + 1
            }

            var processadasGlobal = 0
            for (i in 0 until totalSheets) {
                val sheet = workbook.getSheetAt(i)
                val sheetNameNorm = normalizarHeader(sheet.sheetName)

                // Pular abas de resumo
                val abasVisuais = listOf("RESUMO", "DASHBOARD", "ANALISE DE GASTOS", "METAS E ORCAMENTO", "EXTRATO DETALHADO")
                val isDataSheet = sheetNameNorm.contains("DADOS") || sheetNameNorm.contains("SYSTEM") || sheetNameNorm.contains("SISTEMA")
                
                if (totalSheets > 1 && abasVisuais.contains(sheetNameNorm) && !isDataSheet) {
                    processadasGlobal += sheet.lastRowNum + 1
                    onProgress?.invoke(processadasGlobal, totalLinhasGlobal)
                    continue
                }

                val contasDaAba = processarPlanilha(context, sheet) {
                    processadasGlobal++
                    onProgress?.invoke(processadasGlobal, totalLinhasGlobal)
                }

                if (!contasDaAba.isNullOrEmpty()) {
                    todasContas.addAll(contasDaAba)
                }
            }

            // Calcula estatísticas
            for (item in todasContas) {
                val c = item.conta
                val cal = Calendar.getInstance().apply {
                    set(c.ano, c.mes - 1, c.dia)
                }
                if (minDate == null || cal.before(minDate)) minDate = cal.clone() as Calendar
                if (maxDate == null || cal.after(maxDate)) maxDate = cal.clone() as Calendar

                if (c.tipo == ContasContract.TIPO_RECEITA) totalReceitas += c.valor
                else totalDespesas += c.valor
            }

            return@withContext ImportSummary(
                banco = fileName,
                tipoArquivo = "Planilha",
                dataInicio = minDate,
                dataFim = maxDate,
                totalRegistros = todasContas.size,
                totalReceitas = totalReceitas,
                totalDespesas = totalDespesas,
                itensParaRevisao = todasContas.count { it.needsReview },
                contas = todasContas
            )
        } catch (e: Exception) {
            Log.e(TAG, "Erro na importação de Excel: ${e.message}", e)
            return@withContext null
        } finally {
            try { workbook?.close(); inputStream?.close() } catch (e: Exception) {}
        }
    }

    private fun isSuspicious(desc: String): Boolean {
        if (desc.isBlank()) return true
        val upper = desc.uppercase()
        if (desc.length < 5) return true
        val genericWords = listOf(
            "PIX", "TED", "DOC", "PAGTO", "TRANSF", "LANÇAMENTO", "VALOR", 
            "SISPAG", "TITULO", "PAGAMENTO", "DEBITO", "CREDITO", "ESTORNO",
            "TARIFA", "MANUT", "CONTA", "BANCO", "LIQUIDAÇÃO", "RESGATE"
        )
        if (genericWords.any { upper == it }) return true
        val nonAlpha = desc.count { !it.isLetter() }
        if (nonAlpha > desc.length * 0.7) return true
        return false
    }

    private fun detectParcela(desc: String): Triple<Boolean, Int, Int> {
        val regex = Regex("""(\d{1,2})/(\d{1,2})""")
        val match = regex.find(desc)
        return if (match != null) {
            val atual = match.groupValues[1].toIntOrNull() ?: 1
            val total = match.groupValues[2].toIntOrNull() ?: 1
            if (total in 2..100 && atual <= total) {
                Triple(true, atual, total)
            } else {
                Triple(false, 1, 1)
            }
        } else {
            Triple(false, 1, 1)
        }
    }

    private suspend fun processarPlanilha(
        context: Context,
        sheet: Sheet,
        onRowProcessed: (() -> Unit)? = null
    ): List<ContaImportada>? = withContext(Dispatchers.IO) {
        val mapping = identificarColunas(sheet)
        if (mapping.mode == ColumnMapping.ImportMode.INVALID) {
            repeat(sheet.lastRowNum + 1) { onRowProcessed?.invoke() }
            return@withContext null
        }

        val startRow = mapping.headerRowIndex + 1
        repeat(mapping.headerRowIndex + 1) { onRowProcessed?.invoke() }

        val totalRows = sheet.lastRowNum - startRow + 1
        if (totalRows <= 0) return@withContext null

        val classifier = TransactionClassifier(context)
        val contasImportadas = mutableListOf<ContaImportada>()
        val sheetNameNorm = normalizarHeader(sheet.sheetName)

        for (i in startRow..sheet.lastRowNum) {
            val row = sheet.getRow(i)
            if (row == null) {
                onRowProcessed?.invoke()
                continue
            }

            // 1. Extração de Nome e Valor (Obrigatórios)
            val colNomeIdx = mapping.colIndexMap[Colunas.COLUNA_NOME_CONTA] ?: -1
            val colValorIdx = mapping.colIndexMap[Colunas.COLUNA_VALOR_CONTA] ?: -1

            val nomeParts = mutableListOf<String>()
            if (colNomeIdx != -1) {
                val valBase = getCellValueAsString(row.getCell(colNomeIdx)).trim()
                if (valBase.isNotEmpty()) nomeParts.add(valBase)
            }
            mapping.textCols.forEach { idx ->
                if (idx != colNomeIdx && idx >= 0) {
                    val part = getCellValueAsString(row.getCell(idx)).trim()
                    if (part.isNotEmpty() && !nomeParts.contains(part)) nomeParts.add(part)
                }
            }
            val originalNome = nomeParts.joinToString(" - ")
            val nome = originalNome.take(150)

            val valorStr = getCellValueAsString(if (colValorIdx >= 0) row.getCell(colValorIdx) else null)
            val valorNum = parseDouble(valorStr, 0.0)

            if (nome.isBlank() || valorNum == 0.0) {
                onRowProcessed?.invoke()
                continue
            }

            // 2. Extração de Data (Obrigatória)
            var dataCalendar: Calendar? = null
            if (mapping.mode == ColumnMapping.ImportMode.FULL_DB_MATCH) {
                val diaStr = getCellValueAsString(mapping.colIndexMap[Colunas.COLUNA_DIA_DATA_CONTA]?.let { row.getCell(it) })
                val mesStr = getCellValueAsString(mapping.colIndexMap[Colunas.COLUNA_MES_DATA_CONTA]?.let { row.getCell(it) })
                val anoStr = getCellValueAsString(mapping.colIndexMap[Colunas.COLUNA_ANO_DATA_CONTA]?.let { row.getCell(it) })
                
                val dia = diaStr.toDoubleOrNull()?.toInt()
                val mes = mesStr.toDoubleOrNull()?.toInt()
                val ano = anoStr.toDoubleOrNull()?.toInt()

                if (dia != null && mes != null && ano != null) {
                    dataCalendar = Calendar.getInstance().apply { set(ano, mes - 1, dia) }
                }
            }
            
            // Fallback para data completa se FULL falhar ou for BASIC
            if (dataCalendar == null) {
                dataCalendar = getDateFromCell(sheet, mapping.colIndexMap["DATA_COMPLETA"], i)
            }
            
            // Se ainda não temos data, usamos a data atual (pode ser 01/01/2006 se o sistema tiver data errada, mas é improvável)
            if (dataCalendar == null) dataCalendar = Calendar.getInstance()

            val sinalNegativo = valorNum < 0
            val valorAbsoluto = abs(valorNum)

            // 3. Extração de Tipo e Categoria
            var tipoFinal = -1
            var classeFinal = -1
            var categoriaFinal = -1
            var statusFinal = ContasContract.STATUS_PENDENTE
            
            // Tenta ler TIPO se a coluna existir
            mapping.colIndexMap[Colunas.COLUNA_TIPO_CONTA]?.let { idx ->
                tipoFinal = parseTipo(getCellValueAsString(row.getCell(idx)))
            }
            
            // Tenta ler CLASSE se a coluna existir
            mapping.colIndexMap[Colunas.COLUNA_CLASSE_CONTA]?.let { idx ->
                classeFinal = getCellValueAsString(row.getCell(idx)).toDoubleOrNull()?.toInt() ?: -1
            }

            // Tenta ler CATEGORIA se a coluna existir
            mapping.colIndexMap[Colunas.COLUNA_CATEGORIA_CONTA]?.let { idx ->
                categoriaFinal = getCellValueAsString(row.getCell(idx)).toDoubleOrNull()?.toInt() ?: -1
            }

            // Inferência lógica se Tipo ainda for desconhecido
            if (tipoFinal == -1) {
                val infoInferida = inferirTipoeClasse(nome, sheetNameNorm, sinalNegativo)
                tipoFinal = infoInferida.first
                if (classeFinal == -1) classeFinal = infoInferida.second
            }

            // Status do Pagamento
            mapping.colIndexMap[Colunas.COLUNA_PAGOU_CONTA]?.let { idx ->
                statusFinal = parseStatus(getCellValueAsString(row.getCell(idx)))
            }

            // Classificador de Categoria (Fallback)
            if (categoriaFinal == -1 || categoriaFinal == ContasContract.CATEGORIA_OUTROS) {
                val classificacao = classifier.classificar(descricao = nome, tipoPadrao = tipoFinal, usarIA = false)
                if (classeFinal == -1 || classeFinal == 0) classeFinal = classificacao.classe
                categoriaFinal = classificacao.categoria
            }

            // Outros campos (Native/Full)
            var idFinal = 0L
            var qtRepeteFinal = 1
            var nRepeteFinal = 1
            var intervaloFinal = 0
            var valorJurosFinal = 0.0
            var codigoFinal = UUID.randomUUID().toString()

            if (mapping.mode == ColumnMapping.ImportMode.FULL_DB_MATCH) {
                idFinal = getCellValueAsString(mapping.colIndexMap["_id"]?.let { row.getCell(it) }).toDoubleOrNull()?.toLong() ?: 0L
                
                mapping.colIndexMap[Colunas.COLUNA_QT_REPETICOES_CONTA]?.let { idx ->
                    getCellValueAsString(row.getCell(idx)).toDoubleOrNull()?.toInt()?.let { if (it > 0) qtRepeteFinal = it }
                }
                mapping.colIndexMap[Colunas.COLUNA_NR_REPETICAO_CONTA]?.let { idx ->
                    getCellValueAsString(row.getCell(idx)).toDoubleOrNull()?.toInt()?.let { if (it > 0) nRepeteFinal = it }
                }
                mapping.colIndexMap[Colunas.COLUNA_INTERVALO_CONTA]?.let { idx ->
                    getCellValueAsString(row.getCell(idx)).toDoubleOrNull()?.toInt()?.let { intervaloFinal = it }
                }
                mapping.colIndexMap[Colunas.COLUNA_VALOR_JUROS]?.let { idx ->
                    getCellValueAsString(row.getCell(idx)).toDoubleOrNull()?.let { valorJurosFinal = it }
                }
                mapping.colIndexMap[Colunas.COLUNA_CODIGO_CONTA]?.let { idx ->
                    val codStr = getCellValueAsString(row.getCell(idx))
                    if (codStr.isNotBlank()) codigoFinal = codStr
                }
            }

            val conta = Conta().apply {
                this.idConta = idFinal
                this.nome = nome
                this.valor = valorAbsoluto
                this.tipo = tipoFinal
                this.classeConta = classeFinal
                this.categoria = categoriaFinal
                this.dia = dataCalendar[Calendar.DAY_OF_MONTH]
                this.mes = dataCalendar[Calendar.MONTH] + 1
                this.ano = dataCalendar[Calendar.YEAR]
                this.pagamento = statusFinal
                this.qtRepete = qtRepeteFinal
                this.nRepete = nRepeteFinal
                this.intervalo = intervaloFinal
                this.codigo = codigoFinal
                this.valorJuros = valorJurosFinal
            }

            val isSuspicious = isSuspicious(nome) || categoriaFinal == ContasContract.CATEGORIA_OUTROS
            val parcelInfo = detectParcela(originalNome)

            contasImportadas.add(ContaImportada(
                conta = conta,
                originalText = originalNome,
                needsReview = isSuspicious,
                reviewReason = if (isSuspicious) context.getString(com.msk.minhascontas.R.string.import_reason_suspicious) else null,
                isParcelada = parcelInfo.first,
                parcelaAtual = parcelInfo.second,
                totalParcelas = parcelInfo.third
            ))
            onRowProcessed?.invoke()
        }
        return@withContext contasImportadas
    }

    internal fun identificarColunas(sheet: Sheet): ColumnMapping {
        val mapping = ColumnMapping()
        if (sheet.physicalNumberOfRows < 1) return mapping

        val sheetNameNorm = normalizarHeader(sheet.sheetName)
        val isNativeAba = sheetNameNorm == "DADOS" || sheetNameNorm == "DADOS SISTEMA"

        val maxRowsToScan = minOf(sheet.physicalNumberOfRows, 50)
        for (rowIndex in 0 until maxRowsToScan) {
            val row = sheet.getRow(rowIndex) ?: continue
            val excelHeaders = mutableMapOf<String, Int>()
            
            for (i in 0 until row.lastCellNum.toInt()) {
                val headerText = normalizarHeader(getCellValueAsString(row.getCell(i)))
                if (headerText.isNotEmpty()) excelHeaders[headerText] = i
            }

            if (excelHeaders.isEmpty()) continue

            val fullMap = mutableMapOf<String, Int>()
            var foundEssentialCount = 0
            val essentialFields = listOf(Colunas.COLUNA_NOME_CONTA, Colunas.COLUNA_VALOR_CONTA)

            for (field in DB_FULL_ALIASES.keys) {
                val aliases = DB_FULL_ALIASES[field] ?: continue
                var foundIdx = -1
                for (alias in aliases) {
                    val normAlias = normalizarHeader(alias)
                    if (excelHeaders.containsKey(normAlias)) {
                        foundIdx = excelHeaders[normAlias]!!
                        break
                    }
                    for ((header, idx) in excelHeaders) {
                        if (header.contains(normAlias) || normAlias.contains(header)) {
                            foundIdx = idx
                            break
                        }
                    }
                    if (foundIdx != -1) break
                }
                
                if (foundIdx != -1) {
                    fullMap[field] = foundIdx
                    if (essentialFields.contains(field)) foundEssentialCount++
                }
            }

            if (foundEssentialCount >= 2) {
                // Modo FULL requer DIA, MES, ANO e TIPO (ou ser aba nativa)
                val hasFullDateParts = fullMap.containsKey(Colunas.COLUNA_DIA_DATA_CONTA) && 
                                      fullMap.containsKey(Colunas.COLUNA_MES_DATA_CONTA) && 
                                      fullMap.containsKey(Colunas.COLUNA_ANO_DATA_CONTA)
                
                if (isNativeAba || (hasFullDateParts && fullMap.containsKey(Colunas.COLUNA_TIPO_CONTA))) {
                    mapping.mode = ColumnMapping.ImportMode.FULL_DB_MATCH
                } else {
                    mapping.mode = ColumnMapping.ImportMode.BASIC_MATCH
                    // Se não tem partes da data, tenta achar a coluna "DATA_COMPLETA" se ainda não mapeada
                    if (!fullMap.containsKey("DATA_COMPLETA") && !hasFullDateParts) {
                         val foundDataCol = findColumnByAliases(excelHeaders, ALIASES_DATA)
                         if (foundDataCol != -1) fullMap["DATA_COMPLETA"] = foundDataCol
                    }
                }
                
                mapping.headerRowIndex = rowIndex
                mapping.colIndexMap.putAll(fullMap)
                return mapping
            }
        }

        return identificarPorHeuristica(sheet)
    }

    private fun isVirtualFile(context: Context, uri: Uri): Boolean {
        if (!DocumentsContract.isDocumentUri(context, uri)) return false
        return try {
            context.contentResolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_FLAGS), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val flags = cursor.getInt(0)
                    (flags and DocumentsContract.Document.FLAG_VIRTUAL_DOCUMENT) != 0
                } else false
            } ?: false
        } catch (e: Exception) { false }
    }

    private fun normalizarHeader(text: String): String {
        return text.uppercase()
            .replace("[ÁÀÂÃ]".toRegex(), "A")
            .replace("[ÉÈÊ]".toRegex(), "E")
            .replace("[ÍÌÎ]".toRegex(), "I")
            .replace("[ÓÒÔÕ]".toRegex(), "O")
            .replace("[ÚÙÛ]".toRegex(), "U")
            .replace("Ç", "C")
            .replace(".", "")
            .replace("_", " ")
            .replace("-", " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun findColumnByAliases(headers: Map<String, Int>, aliases: List<String>): Int {
        for (alias in aliases) {
            val normAlias = normalizarHeader(alias)
            if (headers.containsKey(normAlias)) return headers[normAlias]!!
            for (header in headers.keys) {
                if (header.contains(normAlias)) return headers[header]!!
            }
        }
        return -1
    }

    private fun identificarPorHeuristica(sheet: Sheet): ColumnMapping {
        val mapping = ColumnMapping()
        val numRows = minOf(sheet.physicalNumberOfRows, 100)
        if (numRows < 1) return mapping

        val sampleRows = (0 until numRows).mapNotNull { sheet.getRow(it) }
        val numCols = sampleRows.maxOfOrNull { it.lastCellNum.toInt() } ?: 0
        if (numCols == 0) return mapping

        val dateScore = IntArray(numCols)
        val numberScore = IntArray(numCols)
        val textScore = IntArray(numCols)

        for (row in sampleRows) {
            for (j in 0 until minOf(numCols, row.lastCellNum.toInt())) {
                val cell = row.getCell(j) ?: continue
                if (isLikelyDate(cell)) dateScore[j]++
                else if (isLikelyNumber(cell)) numberScore[j]++
                else if (getCellValueAsString(cell).trim().length > 3) textScore[j]++
            }
        }

        var bestDataCol = dateScore.indices.maxByOrNull { dateScore[it] } ?: -1
        if (bestDataCol != -1 && dateScore[bestDataCol] < 2) bestDataCol = -1

        var bestValorCol = numberScore.indices.filter { it != bestDataCol }.maxByOrNull { numberScore[it] } ?: -1
        if (bestValorCol != -1 && numberScore[bestValorCol] < 2) bestValorCol = -1

        val textCols = mutableListOf<Int>()
        for (j in 0 until numCols) {
            if (j != bestDataCol && j != bestValorCol && textScore[j] >= 2) textCols.add(j)
        }

        if (textCols.isNotEmpty() && bestValorCol != -1) {
            mapping.colIndexMap[Colunas.COLUNA_NOME_CONTA] = textCols.first()
            mapping.colIndexMap[Colunas.COLUNA_VALOR_CONTA] = bestValorCol
            if (bestDataCol != -1) mapping.colIndexMap["DATA_COMPLETA"] = bestDataCol
            mapping.textCols.addAll(textCols)
            mapping.mode = ColumnMapping.ImportMode.BASIC_MATCH
            mapping.headerRowIndex = -1
        }
        return mapping
    }

    private fun isLikelyDate(cell: Cell): Boolean {
        if (cell.cellType == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) return true
        if (cell.cellType == CellType.STRING) {
            return cell.stringCellValue.matches(".*\\d{2}[/-]\\d{2}[/-]\\d{2,4}.*".toRegex())
        }
        return false
    }

    private fun isLikelyNumber(cell: Cell): Boolean {
        if (cell.cellType == CellType.NUMERIC && !DateUtil.isCellDateFormatted(cell)) return true
        if (cell.cellType == CellType.STRING) {
            val s = cell.stringCellValue.replace(",", ".").replace("[^0-9.-]".toRegex(), "")
            return s.isNotEmpty() && s.toDoubleOrNull() != null
        }
        return false
    }

    private fun getCellValueAsString(cell: Cell?): String {
        if (cell == null) return ""
        return try {
            when (cell.cellType) {
                CellType.STRING -> cell.stringCellValue
                CellType.NUMERIC -> {
                    if (DateUtil.isCellDateFormatted(cell)) {
                        SimpleDateFormat("dd/MM/yyyy", Locale.US).format(cell.dateCellValue)
                    } else {
                        val value = cell.numericCellValue
                        if (value == value.toLong().toDouble()) value.toLong().toString() else value.toString()
                    }
                }
                CellType.FORMULA -> {
                    val evaluator = cell.sheet.workbook.creationHelper.createFormulaEvaluator()
                    val cv = evaluator.evaluate(cell)
                    if (cv.cellType == CellType.NUMERIC) cv.numberValue.toString() else cv.stringValue ?: ""
                }
                else -> ""
            }
        } catch (e: Exception) { "" }
    }

    private fun parseDouble(value: String, defaultValue: Double): Double {
        if (value.isEmpty()) return defaultValue
        try {
            var clean = value.replace("R$", "").replace("$", "").trim()
            if (clean.contains(",") && clean.contains(".")) clean = clean.replace(".", "").replace(",", ".")
            else if (clean.contains(",")) clean = clean.replace(",", ".")
            clean = clean.replace("[^0-9.-]".toRegex(), "")
            return clean.toDouble()
        } catch (e: Exception) {
            return try {
                NumberFormat.getInstance(Locale.forLanguageTag("pt-BR")).parse(value.trim())?.toDouble() ?: defaultValue
            } catch (e2: Exception) { defaultValue }
        }
    }

    private fun getDateFromCell(sheet: Sheet, col: Int?, row: Int): Calendar? {
        if (col == null || col < 0) return null
        val cell = sheet.getRow(row)?.getCell(col) ?: return null
        val calendar = Calendar.getInstance()

        if (cell.cellType == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
            calendar.time = cell.dateCellValue
            return calendar
        }

        val s = getCellValueAsString(cell).trim()
        val formats = listOf("dd/MM/yyyy", "dd/MM/yy", "yyyy-MM-dd", "dd-MM-yyyy", "MM/dd/yyyy")
        for (f in formats) {
            try {
                val sdf = SimpleDateFormat(f, Locale.US)
                sdf.isLenient = false
                calendar.time = sdf.parse(s)!!
                return calendar
            } catch (e: Exception) {}
        }

        try {
            val p = s.split("[^0-9]+".toRegex()).filter { it.isNotEmpty() }
            if (p.size >= 3) {
                val d = p[0].toInt()
                val m = p[1].toInt()
                var y = p[2].toInt()
                if (y < 100) y += 2000
                if (d in 1..31 && m in 1..12) {
                    calendar.set(y, m - 1, d)
                    return calendar
                }
            }
        } catch (e: Exception) {}
        return null
    }

    private fun parseTipo(value: String): Int {
        val v = value.uppercase().trim()
        if (v.isEmpty()) return -1
        v.toDoubleOrNull()?.toInt()?.let { if (it in 0..2) return it }
        return when {
            v.contains("RECEITA") || v.contains("GANHO") || v.contains("ENTRADA") || v.contains("SALARIO") || v.contains("CREDITO") -> ContasContract.TIPO_RECEITA
            v.contains("APLICACAO") || v.contains("INVESTIMENTO") || v.contains("POUPANCA") || v.contains("INVESTI") || v.contains("CDB") -> ContasContract.TIPO_APLICACAO
            v.contains("DESPESA") || v.contains("GASTO") || v.contains("SAIDA") || v.contains("PAGAMENTO") || v.contains("BOLETO") || v.contains("DEBITO") -> ContasContract.TIPO_DESPESA
            else -> -1
        }
    }

    private fun parseStatus(value: String): String {
        val v = value.lowercase().trim()
        return if (v.matches(Regex(".*(pago|sim|yes|ok|paguei|recebido|paga|true|1).*"))) {
            ContasContract.STATUS_PAGO_RECEBIDO
        } else {
            ContasContract.STATUS_PENDENTE
        }
    }

    private fun inferirTipoeClasse(nome: String, aba: String, isNegativo: Boolean): Pair<Int, Int> {
        val textoAlvo = "$nome $aba".lowercase()
        if (textoAlvo.matches(Regex(".*(aplicacao|investimento|cdb|selic|acao|ações|poupanca|fundo).*"))) {
            return Pair(ContasContract.TIPO_APLICACAO, ContasContract.CLASSE_APLICACAO_OUTRAS)
        }
        if (textoAlvo.matches(Regex(".*(receita|salario|ganho|entrada|rendimento|honorario|venda).*")) || aba.contains("receita")) {
            return Pair(ContasContract.TIPO_RECEITA, 1)
        }
        if (textoAlvo.matches(Regex(".*(despesa|gasto|compra|saida|pagamento|boleto|fatura).*")) || aba.contains("despesa") || isNegativo) {
            return Pair(ContasContract.TIPO_DESPESA, ContasContract.CLASSE_DESPESA_VARIAVEL)
        }
        return Pair(if (isNegativo) ContasContract.TIPO_DESPESA else ContasContract.TIPO_RECEITA, 0)
    }

    companion object {
        private const val TAG = "ImportarExcel"

        private val DB_FULL_ALIASES: Map<String, List<String>> = mapOf(
            Colunas.COLUNA_NOME_CONTA to listOf("NOME", "NOME_CONTA", "DESCRICAO", "HISTORICO", "CONTA"),
            Colunas.COLUNA_TIPO_CONTA to listOf("TIPO", "TIPO_CONTA", "NATUREZA"),
            Colunas.COLUNA_CLASSE_CONTA to listOf("CLASSE", "CLASSE_CONTA", "TIPO_DETALHE"),
            Colunas.COLUNA_CATEGORIA_CONTA to listOf("CATEGORIA", "CATEGORIA_CONTA", "GRUPO"),
            Colunas.COLUNA_DIA_DATA_CONTA to listOf("DIA", "DIA_DATA"),
            Colunas.COLUNA_MES_DATA_CONTA to listOf("MES", "MES_DATA", "MÊS", "PERIODO"),
            Colunas.COLUNA_ANO_DATA_CONTA to listOf("ANO", "ANO_DATA", "EXERCICIO"),
            Colunas.COLUNA_VALOR_CONTA to listOf("VALOR", "VALOR_CONTA", "MONTANTE", "QUANTIA"),
            Colunas.COLUNA_PAGOU_CONTA to listOf("PAGAMENTO", "PAGOU_CONTA", "STATUS", "SITUACAO"),
            Colunas.COLUNA_QT_REPETICOES_CONTA to listOf("QT_REPETICOES", "QT_REPETE", "QT REPET", "QUANTIDADE", "TOTAL_PARCELAS"),
            Colunas.COLUNA_NR_REPETICAO_CONTA to listOf("NR_REPETICAO", "N_REPETE", "N REPET", "NUMERO", "PARCELA_ATUAL"),
            Colunas.COLUNA_INTERVALO_CONTA to listOf("INTERVALO", "INTERVALO_CONTA", "PERIODICIDADE"),
            Colunas.COLUNA_CODIGO_CONTA to listOf("CODIGO", "CODIGO_CONTA", "GUID", "UUID"),
            Colunas.COLUNA_VALOR_JUROS to listOf("VALOR_JUROS", "JUROS", "TAXA"),
            "_id" to listOf("ID", "IDENTIFICADOR", "PK", "COD"),
            "DATA_COMPLETA" to listOf("DATA", "VENCIMENTO", "MOVIMENTACAO", "FECHA", "DATE")
        )
    }
}
