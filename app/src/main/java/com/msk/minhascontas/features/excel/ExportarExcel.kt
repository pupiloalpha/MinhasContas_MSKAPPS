package com.msk.minhascontas.features.excel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.preference.PreferenceManager
import com.msk.minhascontas.db.Conta
import com.msk.minhascontas.features.planos.MetaFinanceira
import com.msk.minhascontas.utils.LabelUtils
import org.apache.poi.ss.usermodel.*
import org.apache.poi.xssf.usermodel.*
import java.io.IOException
import java.io.OutputStream

/**
 * Designer Sênior: Classe otimizada para exportação de dados financeiros com foco em UX e análise.
 * Melhoras: Formatação condicional visual, congelamento de painéis, auto-ajuste e organização por Dashboards.
 */
class ExportarExcel {
    private var arquivoExcel: XSSFWorkbook? = null
    private var helperDataFormat: DataFormat? = null

    // Estilos de Design Profissional
    private var styleHeader: XSSFCellStyle? = null
    private var styleText: XSSFCellStyle? = null
    private var styleCurrency: XSSFCellStyle? = null
    private var styleCurrencyNegative: XSSFCellStyle? = null
    private var styleTitle: XSSFCellStyle? = null
    private var styleInteger: XSSFCellStyle? = null
    private var stylePercent: XSSFCellStyle? = null

    private val colunasDados = arrayOf<String?>(
        "ID", "Nome", "Tipo", "Classe", "Categoria", "Dia", "Mês", "Ano",
        "Valor", "Status", "Qt. Repet.", "N. Repet.", "Intervalo", "Código", "Juros"
    )

    private var erro = 0

    /**
     * Ponto de entrada para criação da planilha.
     */
    fun CriaExcel(
        context: Context, outputUri: Uri?, resumoLinhas: Array<String?>,
        resumoValores: Array<String?>, contasDetalhada: MutableList<Conta>,
        metas: List<MetaFinanceira>
    ): Int {
        erro = 0
        var os: OutputStream? = null

        try {
            os = context.contentResolver.openOutputStream(outputUri!!)
            arquivoExcel = XSSFWorkbook()
            ConfiguraFormatos()

            // 1. Aba DASHBOARD (Resumo Executivo)
            val planilhaResumo = arquivoExcel!!.createSheet("DASHBOARD")
            EscreveResumoDashboard(planilhaResumo, resumoLinhas, resumoValores)

            // 2. Aba ANÁLISE DE GASTOS (Categorias e Classes)
            val planilhaAnalise = arquivoExcel!!.createSheet("ANÁLISE DE GASTOS")
            EscreveResumoCategorias(planilhaAnalise, contasDetalhada, context)

            // 3. Aba METAS E ORÇAMENTO
            val planilhaMetas = arquivoExcel!!.createSheet("METAS E ORÇAMENTO")
            EscreveMetas(planilhaMetas, metas)
            EscrevePlanejamento(planilhaMetas, context, contasDetalhada)

            // 4. Aba EXTRATO DETALHADO (Visualização para o Usuário)
            val planilhaFormatada = arquivoExcel!!.createSheet("EXTRATO DETALHADO")
            EscreveDadosAnalise(planilhaFormatada, contasDetalhada, context)

            // 5. Aba DADOS_SISTEMA (Para Importação/Backup)
            val planilhaDados = arquivoExcel!!.createSheet("DADOS_SISTEMA")
            EscreveDadosDetalhado(planilhaDados, contasDetalhada)

            // No Android, o autoSizeColumn costuma falhar por depender de java.awt (NoClassDefFoundError)
            // Definimos larguras manuais para evitar o crash e garantir que o arquivo seja gravado.
            for (i in 0 until arquivoExcel!!.numberOfSheets) {
                val sheet = arquivoExcel!!.getSheetAt(i)
                for (col in 0..15) {
                    sheet.setColumnWidth(col, 4500)
                }
            }

            if (erro == 0) {
                arquivoExcel!!.write(os)
            }
            arquivoExcel!!.close()
        } catch (e: Throwable) {
            Log.e("ExportarExcel", "Erro fatal ao criar Excel: ${e.message}", e)
            erro++
        } finally {
            try {
                os?.close()
            } catch (e: IOException) {
                Log.e("ExportarExcel", "Erro ao fechar stream: ${e.message}")
            }
        }
        return erro
    }

    private fun ConfiguraFormatos() {
        helperDataFormat = arquivoExcel!!.getCreationHelper().createDataFormat()

        // Definição de Fontes
        val fontDefault = arquivoExcel!!.createFont().apply { 
            fontHeightInPoints = 10.toShort()
            fontName = "Segoe UI" 
        }
        val fontBold = arquivoExcel!!.createFont().apply { 
            fontHeightInPoints = 10.toShort()
            fontName = "Segoe UI"
            bold = true 
        }
        val fontTitle = arquivoExcel!!.createFont().apply { 
            fontHeightInPoints = 14.toShort()
            fontName = "Segoe UI"
            bold = true
            color = IndexedColors.WHITE.index
        }

        // Estilo Cabeçalho de Tabela
        styleHeader = arquivoExcel!!.createCellStyle().apply {
            setFont(fontBold)
            fillForegroundColor = IndexedColors.GREY_25_PERCENT.index
            fillPattern = FillPatternType.SOLID_FOREGROUND
            setAlignment(HorizontalAlignment.CENTER)
            setVerticalAlignment(VerticalAlignment.CENTER)
            setBorderBottom(BorderStyle.THIN)
            setBorderTop(BorderStyle.THIN)
            setBorderLeft(BorderStyle.THIN)
            setBorderRight(BorderStyle.THIN)
        }

        // Estilo Título de Seção (Dashboard)
        styleTitle = arquivoExcel!!.createCellStyle().apply {
            setFont(fontTitle)
            fillForegroundColor = IndexedColors.DARK_BLUE.index
            fillPattern = FillPatternType.SOLID_FOREGROUND
            setAlignment(HorizontalAlignment.LEFT)
        }

        // Estilos de Moeda
        styleCurrency = arquivoExcel!!.createCellStyle().apply {
            setFont(fontDefault)
            setDataFormat(helperDataFormat!!.getFormat("R$ #,##0.00"))
            setAlignment(HorizontalAlignment.RIGHT)
        }

        styleCurrencyNegative = arquivoExcel!!.createCellStyle().apply {
            val fontRed = arquivoExcel!!.createFont().apply { 
                color = IndexedColors.RED.index
                fontName = "Segoe UI" 
            }
            setFont(fontRed)
            setDataFormat(helperDataFormat!!.getFormat("R$ #,##0.00"))
            setAlignment(HorizontalAlignment.RIGHT)
        }

        // Estilos Gerais
        styleText = arquivoExcel!!.createCellStyle().apply { 
            setFont(fontDefault)
            setWrapText(true) 
        }
        styleInteger = arquivoExcel!!.createCellStyle().apply { 
            setFont(fontDefault)
            setAlignment(HorizontalAlignment.CENTER)
        }
        stylePercent = arquivoExcel!!.createCellStyle().apply { 
            setFont(fontDefault)
            setDataFormat(helperDataFormat!!.getFormat("0.0%"))
            setAlignment(HorizontalAlignment.CENTER)
        }
    }

    private fun EscreveResumoDashboard(sheet: XSSFSheet, linhas: Array<String?>, valores: Array<String?>) {
        val rowTitle = sheet.createRow(0)
        rowTitle.createCell(0).apply { setCellValue("RESUMO FINANCEIRO MENSAL"); cellStyle = styleTitle }
        sheet.addMergedRegion(org.apache.poi.ss.util.CellRangeAddress(0, 0, 0, 1))

        for (i in linhas.indices) {
            val row = sheet.createRow(i + 2)
            row.createCell(0).apply { setCellValue(linhas[i]); cellStyle = styleText }
            val cellVal = row.createCell(1)
            try {
                // Limpeza básica para converter string de moeda em número
                val valueStr = valores[i]?.replace("R$", "")?.replace(".", "")?.replace(",", ".")?.trim()
                val value = valueStr?.toDouble() ?: 0.0
                cellVal.setCellValue(value)
                
                // Formatação condicional simplificada via código
                cellVal.cellStyle = if (value < 0 && i > 0) styleCurrencyNegative else styleCurrency
            } catch (e: Exception) {
                cellVal.setCellValue(valores[i])
                cellVal.cellStyle = styleText
            }
        }
    }

    private fun EscreveDadosAnalise(sheet: XSSFSheet, contas: List<Conta>, context: Context) {
        val cabecalhos = arrayOf("Data", "Descrição", "Tipo", "Classe", "Categoria", "Valor", "Status")
        val headerRow = sheet.createRow(0)
        cabecalhos.forEachIndexed { i, s -> 
            headerRow.createCell(i).apply { setCellValue(s); cellStyle = styleHeader } 
        }
        sheet.createFreezePane(0, 1) // Fixa o cabeçalho

        contas.forEachIndexed { index, conta ->
            val row = sheet.createRow(index + 1)
            row.createCell(0).apply { setCellValue("%02d/%02d/%04d".format(conta.dia, conta.mes, conta.ano)); cellStyle = styleText }
            row.createCell(1).apply { setCellValue(conta.nome); cellStyle = styleText }
            
            val tipoStr = when(conta.tipo) { 0 -> "Despesa"; 1 -> "Receita"; 2 -> "Aplicação"; else -> "Outro" }
            row.createCell(2).apply { setCellValue(tipoStr); cellStyle = styleText }
            row.createCell(3).apply { setCellValue(LabelUtils.getClasseLabel(context, conta.tipo, conta.classeConta)); cellStyle = styleText }
            row.createCell(4).apply { setCellValue(LabelUtils.getCategoriaLabel(context, conta.categoria)); cellStyle = styleText }
            
            row.createCell(5).apply { 
                setCellValue(conta.valor)
                cellStyle = if (conta.tipo == 0) styleCurrencyNegative else styleCurrency 
            }
            row.createCell(6).apply { setCellValue(conta.pagamento); cellStyle = styleText }
        }
    }

    private fun EscreveMetas(sheet: XSSFSheet, metas: List<MetaFinanceira>) {
        var rowNum = 0
        sheet.createRow(rowNum++).createCell(0).apply { setCellValue("METAS E OBJETIVOS ESTRATÉGICOS"); cellStyle = styleTitle }
        sheet.addMergedRegion(org.apache.poi.ss.util.CellRangeAddress(0, 0, 0, 3))
        
        val head = sheet.createRow(rowNum++)
        val cols = arrayOf("Meta", "Objetivo", "Atual", "Progresso")
        cols.forEachIndexed { i, s -> head.createCell(i).apply { setCellValue(s); cellStyle = styleHeader } }

        metas.forEach { meta ->
            val row = sheet.createRow(rowNum++)
            row.createCell(0).apply { setCellValue(meta.nome); cellStyle = styleText }
            row.createCell(1).apply { setCellValue(meta.valorObjetivo); cellStyle = styleCurrency }
            row.createCell(2).apply { setCellValue(meta.valorAtual); cellStyle = styleCurrency }
            row.createCell(3).apply { 
                val prog = if (meta.valorObjetivo > 0) meta.valorAtual / meta.valorObjetivo else 0.0
                setCellValue(prog); cellStyle = stylePercent 
            }
        }
    }

    private fun EscreveResumoCategorias(sheet: XSSFSheet, contas: List<Conta>, context: Context) {
        val categorias = mutableMapOf<Int, Double>()
        contas.filter { it.tipo == 0 }.forEach {
            categorias[it.categoria] = (categorias[it.categoria] ?: 0.0) + it.valor
        }

        var rowNum = 0
        sheet.createRow(rowNum++).createCell(0).apply { setCellValue("DISTRIBUIÇÃO DE GASTOS POR CATEGORIA"); cellStyle = styleTitle }
        sheet.addMergedRegion(org.apache.poi.ss.util.CellRangeAddress(0, 0, 0, 1))
        
        val head = sheet.createRow(rowNum++)
        head.createCell(0).apply { setCellValue("Categoria"); cellStyle = styleHeader }
        head.createCell(1).apply { setCellValue("Total Gasto"); cellStyle = styleHeader }

        var totalGeral = 0.0
        for (i in 0..8) {
            val total = categorias[i] ?: 0.0
            totalGeral += total
            val row = sheet.createRow(rowNum++)
            row.createCell(0).apply { setCellValue(LabelUtils.getCategoriaLabel(context, i)); cellStyle = styleText }
            row.createCell(1).apply { setCellValue(total); cellStyle = styleCurrencyNegative }
        }

        rowNum++
        val footer = sheet.createRow(rowNum)
        footer.createCell(0).apply { setCellValue("TOTAL DESPESAS NO PERÍODO"); cellStyle = styleHeader }
        footer.createCell(1).apply { setCellValue(totalGeral); cellStyle = styleCurrencyNegative }
    }

    private fun EscreveDadosDetalhado(planilhaDados: XSSFSheet, contas: MutableList<Conta>) {
        val headerRow = planilhaDados.createRow(0)
        colunasDados.forEachIndexed { i, s -> headerRow.createCell(i).apply { setCellValue(s); cellStyle = styleHeader } }
        
        contas.forEachIndexed { rowNum, conta ->
            val row = planilhaDados.createRow(rowNum + 1)
            var c = 0
            row.createCell(c++).apply { setCellValue(conta.idConta.toDouble()); cellStyle = styleInteger }
            row.createCell(c++).apply { setCellValue(conta.nome); cellStyle = styleText }
            row.createCell(c++).apply { setCellValue(conta.tipo.toDouble()); cellStyle = styleInteger }
            row.createCell(c++).apply { setCellValue(conta.classeConta.toDouble()); cellStyle = styleInteger }
            row.createCell(c++).apply { setCellValue(conta.categoria.toDouble()); cellStyle = styleInteger }
            row.createCell(c++).apply { setCellValue(conta.dia.toDouble()); cellStyle = styleInteger }
            row.createCell(c++).apply { setCellValue(conta.mes.toDouble()); cellStyle = styleInteger }
            row.createCell(c++).apply { setCellValue(conta.ano.toDouble()); cellStyle = styleInteger }
            row.createCell(c++).apply { setCellValue(conta.valor); cellStyle = styleCurrency }
            row.createCell(c++).apply { setCellValue(conta.pagamento); cellStyle = styleText }
            row.createCell(c++).apply { setCellValue(conta.qtRepete.toDouble()); cellStyle = styleInteger }
            row.createCell(c++).apply { setCellValue(conta.nRepete.toDouble()); cellStyle = styleInteger }
            row.createCell(c++).apply { setCellValue(conta.intervalo.toDouble()); cellStyle = styleInteger }
            row.createCell(c++).apply { setCellValue(conta.codigo); cellStyle = styleText }
            row.createCell(c++).apply { setCellValue(conta.valorJuros); cellStyle = styleCurrency }
        }
    }

    private fun EscrevePlanejamento(planilha: XSSFSheet, context: Context, contas: List<Conta>) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val receitaRef = prefs.getFloat("plan_receita_referencia", 0.0f).toDouble()

        var rowNum = planilha.lastRowNum + 2
        planilha.createRow(rowNum++).createCell(0).apply { setCellValue("CONTROLE ORÇAMENTÁRIO (PLANEJADO VS REAL)"); cellStyle = styleTitle }
        planilha.addMergedRegion(org.apache.poi.ss.util.CellRangeAddress(rowNum-1, rowNum-1, 0, 4))

        val header = planilha.createRow(rowNum++)
        val cols = arrayOf("Categoria", "% Plan.", "Valor Planejado", "Valor Real", "Desvio (Economia)")
        cols.forEachIndexed { i, s -> header.createCell(i).apply { setCellValue(s); cellStyle = styleHeader } }

        val gastosReais = mutableMapOf<Int, Double>()
        contas.forEach { 
            if (it.tipo == 0) gastosReais[it.categoria] = (gastosReais[it.categoria] ?: 0.0) + it.valor
            else if (it.tipo == 2) gastosReais[8] = (gastosReais[8] ?: 0.0) + it.valor
        }

        for (i in 0..8) {
            val perc = prefs.getFloat("plan_perc_$i", -1.0f).toDouble()
            val percFinal = if (perc >= 0) perc else 10.0 
            val vPlan = (percFinal / 100.0) * receitaRef
            val vReal = gastosReais[i] ?: 0.0
            val desvio = vPlan - vReal

            val row = planilha.createRow(rowNum++)
            row.createCell(0).apply { setCellValue(LabelUtils.getCategoriaLabel(context, i)); cellStyle = styleText }
            row.createCell(1).apply { setCellValue(percFinal / 100.0); cellStyle = stylePercent }
            row.createCell(2).apply { setCellValue(vPlan); cellStyle = styleCurrency }
            row.createCell(3).apply { setCellValue(vReal); cellStyle = styleCurrencyNegative }
            row.createCell(4).apply { 
                setCellValue(desvio)
                cellStyle = if (desvio < 0) styleCurrencyNegative else styleCurrency 
            }
        }
    }
}
