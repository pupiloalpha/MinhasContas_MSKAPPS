package com.minhascontas.app.ui.resumo

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.msk.minhascontas.MinhasContas
import com.msk.minhascontas.db.ContasContract
import com.msk.minhascontas.ui.theme.MinhasContasTheme
import com.msk.minhascontas.features.resumos.ResumoViewModel
import com.msk.minhascontas.features.resumos.TipoFiltroResumo

class ResumoCategoriaDiario : Fragment() {

    private val resumoViewModel: ResumoViewModel by viewModels()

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
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)

            setContent {
                MinhasContasTheme {
                    ResumoPorCategoriaScreen(
                        viewModel = resumoViewModel,
                        tipoFiltro = TipoFiltroResumo.DIARIO,
                        mes = mes,
                        ano = ano,
                        dia = dia,
                        onCardClick = { tipoResumo ->
                            onCardResumoSelecionado(tipoResumo)
                        }
                    )
                }
            }
        }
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
        fun newInstance(dia: Int, mes: Int, ano: Int): ResumoCategoriaDiario {
            return ResumoCategoriaDiario().apply {
                arguments = Bundle().apply {
                    putInt(ARG_DIA, dia)
                    putInt(ARG_MES, mes)
                    putInt(ARG_ANO, ano)
                }
            }
        }
    }
}