package com.msk.minhascontas.features.listas

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.preference.PreferenceManager
import com.msk.minhascontas.R
import com.msk.minhascontas.db.Conta
import com.msk.minhascontas.db.ContasRepository
import com.msk.minhascontas.db.ContaFilter
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class ListaMensalViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = ContasRepository.getInstance(application)
    private val prefs = PreferenceManager.getDefaultSharedPreferences(application)
    private val keyOrdem = application.getString(R.string.pref_key_ordem)

    private val _ordem = MutableStateFlow(prefs.getString(keyOrdem, "dia_data ASC") ?: "dia_data ASC")
    val ordem: StateFlow<String> = _ordem.asStateFlow()

    init {
        prefs.registerOnSharedPreferenceChangeListener { sharedPreferences, key ->
            if (key == keyOrdem) {
                _ordem.value = sharedPreferences.getString(key, "dia_data ASC") ?: "dia_data ASC"
            }
        }
    }

    /**
     * Retorna um Flow reativo e isolado de contas para o conjunto exato de parâmetros da página.
     * Reage automaticamente a alterações no banco Room e a mudanças nas preferências de ordenação.
     */
    fun getContasFlow(
        mes: Int,
        ano: Int,
        dia: Int = 0,
        tipo: Int = -1,
        filtro: Int = -1,
        categoria: Int = -1
    ): Flow<List<Conta>> {
        return _ordem.flatMapLatest { ordemAtual ->
            if (tipo == -2) {
                val filterDespesas = ContaFilter().setMes(mes).setAno(ano)
                    .setTipo(0) // ContasContract.TIPO_DESPESA
                    .setCategoria(8) // ContasContract.CATEGORIA_INVESTIMENTOS
                if (dia > 0) filterDespesas.setDiaFim(dia)

                val filterAplicacoes = ContaFilter().setMes(mes).setAno(ano)
                    .setTipo(2) // ContasContract.TIPO_APLICACAO
                if (dia > 0) filterAplicacoes.setDiaFim(dia)

                combine(
                    repository.getContasFlow(filterDespesas, ordemAtual),
                    repository.getContasFlow(filterAplicacoes, ordemAtual)
                ) { d, a -> d + a }
            } else {
                val filter = ContaFilter().setMes(mes).setAno(ano)
                if (dia > 0) filter.setDiaFim(dia)
                if (tipo != -1) {
                    filter.setTipo(tipo)
                    if (categoria != -1) {
                        filter.setCategoria(categoria)
                    } else {
                        applyFiltro(filter, tipo, filtro)
                    }
                } else if (categoria != -1) {
                    filter.setCategoria(categoria)
                }
                repository.getContasFlow(filter, ordemAtual)
            }
        }
    }

    private fun applyFiltro(filter: ContaFilter, tipo: Int, filtroValue: Int) {
        if (filtroValue >= 0) {
            when (tipo) {
                0 -> { // TIPO_DESPESA
                    when (filtroValue) {
                        4 -> filter.setPagamento("falta")
                        5 -> filter.setPagamento("paguei")
                        else -> filter.setClasse(filtroValue)
                    }
                }
                1 -> { // TIPO_RECEITA
                    when (filtroValue) {
                        3 -> filter.setPagamento("falta")
                        4 -> filter.setPagamento("paguei")
                        else -> filter.setClasse(filtroValue)
                    }
                }
                else -> filter.setClasse(filtroValue)
            }
        }
    }

    fun setOrdem(novaOrdem: String) {
        _ordem.value = novaOrdem
    }

    fun togglePagamento(conta: Conta) {
        viewModelScope.launch {
            val novoStatus = if ("paguei" == conta.pagamento) "" else "paguei"
            repository.atualizarPagamento(conta.idConta, novoStatus)
        }
    }
}
