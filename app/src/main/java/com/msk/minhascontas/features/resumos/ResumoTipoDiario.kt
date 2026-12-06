package com.msk.minhascontas.features.resumos

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.minhascontas.app.ui.resumo.ResumoPorTipoScreen
import com.msk.minhascontas.MinhasContas
import com.msk.minhascontas.db.ContasContract
import com.msk.minhascontas.ui.theme.MinhasContasTheme

/**
 * Fragmento de Resumo Diário por Tipo adaptado para Jetpack Compose.
 */
class ResumoTipoDiario : Fragment() {

    private val viewModel: ResumoViewModel by viewModels()

    private var dia: Int = 1
    private var mes: Int = 1
    private var ano: Int = 2026

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let {
            dia = it.getInt(ARG_DIA, 1)
            mes = it.getInt(ARG_MES, 1)
            ano = it.getInt(ARG_ANO, 2026)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return ComposeView(requireContext()).apply {
            // Garante o descarte correto do ecossistema Compose ao destruir a View do Fragment
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)

            setContent {
                MinhasContasTheme {
                    ResumoPorTipoScreen(
                        viewModel = viewModel,
                        tipoFiltro = TipoFiltroResumo.DIARIO,
                        dia = dia,
                        mes = mes,
                        ano = ano,
                        onCardClick = { tipoResumo ->
                            onCardResumoSelecionado(tipoResumo)
                        }
                    )
                }
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        // Dispara o carregamento reativo dos dados especificando o tipo de filtro como DIARIO
        viewModel.setFiltro(
            mes = mes,
            ano = ano,
            dia = dia,
            tipoFiltro = TipoFiltroResumo.DIARIO
        )
    }

    private fun onCardResumoSelecionado(tipoResumo: String) {
        val tipo = when (tipoResumo) {
            "DESPESAS" -> ContasContract.TIPO_DESPESA
            "RECEITAS" -> ContasContract.TIPO_RECEITA
            "APLICACOES" -> ContasContract.TIPO_APLICACAO
            "SALDO" -> -1
            else -> -1
        }

        val act = activity
        if (act is MinhasContas) {
            act.onResumoCardClickAction?.invoke(tipo, -1, -1)
        } else {
            val dadosMes = Bundle().apply {
                putInt("mes", mes)
                putInt("ano", ano)
                putInt("dia", dia)
                putInt("tipo", tipo)
            }
            val mostraResumo = Intent("com.msk.minhascontas.CONTASDOMES").apply {
                putExtras(dadosMes)
            }
            startActivity(mostraResumo)
        }
    }

    companion object {
        private const val ARG_DIA = "dia"
        private const val ARG_MES = "mes"
        private const val ARG_ANO = "ano"

        @JvmStatic
        fun newInstance(dia: Int, mes: Int, ano: Int): ResumoTipoDiario {
            val fragment = ResumoTipoDiario()
            val args = Bundle().apply {
                putInt(ARG_DIA, dia)
                putInt(ARG_MES, mes)
                putInt(ARG_ANO, ano)
            }
            fragment.arguments = args
            return fragment
        }
    }
}