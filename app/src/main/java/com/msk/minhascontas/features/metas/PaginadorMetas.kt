package com.msk.minhascontas.features.metas

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModelProvider
import com.msk.minhascontas.MinhasContas
import com.msk.minhascontas.R
import com.msk.minhascontas.db.ContasRepository
import com.msk.minhascontas.features.info.Ajustes
import com.msk.minhascontas.features.listas.PaginadorListas
import com.msk.minhascontas.ui.layouts.BasePaginadorScreen
import com.msk.minhascontas.ui.theme.MinhasContasTheme
import com.msk.minhascontas.utils.AjustesUtils
import com.msk.minhascontas.features.contas.ContasViewModel

class PaginadorMetas : ComponentActivity() {

    private lateinit var repository: ContasRepository
    private lateinit var contasViewModel: ContasViewModel

    private val mPaginaListaLauncher = registerForActivityResult(
        StartActivityForResult()
    ) { result ->
        if (result.resultCode == Ajustes.RESULT_RESTART_REQUIRED) {
            AjustesUtils.pendingRestartReason = result.data?.getStringExtra(Ajustes.EXTRA_RESTART_REASON)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        repository = ContasRepository.getInstance(this)
        contasViewModel = ViewModelProvider(this)[ContasViewModel::class.java]

        var initialPosition = intent.getIntExtra(MinhasContas.KEY_PAGINA, MinhasContas.START_PAGE)
        if (savedInstanceState != null) {
            initialPosition = savedInstanceState.getInt(MinhasContas.KEY_PAGINA, initialPosition)
        }
        contasViewModel.setViewPagerPosition(initialPosition)

        setContent {
            MinhasContasTheme {
                val currentPos by contasViewModel.viewPagerPosition.collectAsState()

                BasePaginadorScreen(
                    title = stringResource(R.string.nav_metas),
                    initialPage = initialPosition,
                    contasViewModel = contasViewModel,
                    repository = repository,
                    onBackClick = { finishWithResult() },
                    onSearchClick = {
                        val intent = Intent("com.msk.minhascontas.BUSCACONTA").apply {
                            putExtra(MinhasContas.KEY_PAGINA, currentPos)
                        }
                        mPaginaListaLauncher.launch(intent)
                    },
                    onAjustesClick = {
                        mPaginaListaLauncher.launch(Intent(this, Ajustes::class.java))
                    },
                    onSobreClick = {
                        startActivity(Intent("com.msk.minhascontas.SOBRE"))
                    },
                    onFabClick = {
                        val intent = Intent("com.msk.minhascontas.NOVACONTA")
                        val current = contasViewModel.currentDateState.value
                        if (current != null) {
                            intent.putExtra(MinhasContas.KEY_PAGINA, current.nrPagina)
                            intent.putExtra(MinhasContas.KEY_MES, current.mes)
                            intent.putExtra(MinhasContas.KEY_ANO, current.ano)
                        }
                        mPaginaListaLauncher.launch(intent)
                    }
                ) { _, dateState ->
                    MetasScreen(
                        mes = dateState.mes,
                        ano = dateState.ano,
                        dia = dateState.dia,
                        onCategoryClick = { tipo, categoria ->
                            val intent = Intent(this, PaginadorListas::class.java).apply {
                                putExtra("tipo", tipo)
                                putExtra("categoria", categoria)
                                putExtra("filtro", -1)
                                putExtra(MinhasContas.KEY_PAGINA, currentPos)
                            }
                            mPaginaListaLauncher.launch(intent)
                        }
                    )
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(MinhasContas.KEY_PAGINA, contasViewModel.viewPagerPosition.value)
    }

    override fun onResume() {
        super.onResume()
        AjustesUtils.checkPendingUpdates(this) {
            contasViewModel.setViewPagerPosition(contasViewModel.viewPagerPosition.value)
        }
    }

    private fun finishWithResult() {
        val returnIntent = Intent().apply {
            putExtra(MinhasContas.RETURN_KEY_PAGINA, contasViewModel.viewPagerPosition.value)
        }
        setResult(RESULT_OK, returnIntent)
        finish()
    }

    @SuppressLint("GestureBackNavigation")
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        finishWithResult()
        @Suppress("DEPRECATION")
        super.onBackPressed()
    }
}
