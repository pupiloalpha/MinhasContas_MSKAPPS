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
import com.msk.minhascontas.db.ContasContract
import com.minhascontas.app.ui.resumo.ResumoPorTipoScreen
import com.msk.minhascontas.MinhasContas
import com.msk.minhascontas.ui.theme.MinhasContasTheme

/**
 * Fragmento de Resumo Mensal por Tipo adaptado para Jetpack Compose.
 */
class ResumoTipoMensal : Fragment() {

    private val viewModel: ResumoViewModel by viewModels()

    private var mes: Int = 1
    private var ano: Int = 2026

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let {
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
                        tipoFiltro = TipoFiltroResumo.MENSAL,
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
        // Dispara o carregamento reativo dos dados com os parâmetros do mês/ano recebidos
        viewModel.setFiltro(
            mes = mes,
            ano = ano,
            dia = 1,
            tipoFiltro = TipoFiltroResumo.MENSAL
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
                putInt("dia", 1)
                putInt("tipo", tipo)
            }
            val mostraResumo = Intent("com.msk.minhascontas.CONTASDOMES").apply {
                putExtras(dadosMes)
            }
            startActivity(mostraResumo)
        }
    }

    companion object {
        private const val ARG_NR_PAGINA = "nrPagina"
        private const val ARG_MES = "mes"
        private const val ARG_ANO = "ano"

        @JvmStatic
        fun newInstance(nrPagina: Int, mes: Int, ano: Int): ResumoTipoMensal {
            val fragment = ResumoTipoMensal()
            val args = Bundle().apply {
                putInt(ARG_NR_PAGINA, nrPagina)
                putInt(ARG_MES, mes)
                putInt(ARG_ANO, ano)
            }
            fragment.arguments = args
            return fragment
        }
    }
}