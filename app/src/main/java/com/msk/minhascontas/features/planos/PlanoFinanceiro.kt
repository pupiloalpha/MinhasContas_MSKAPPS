package com.msk.minhascontas.features.planos

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.lifecycle.viewmodel.compose.viewModel
import com.msk.minhascontas.features.info.Ajustes
import com.msk.minhascontas.ui.theme.MinhasContasTheme
import com.msk.minhascontas.utils.AjustesUtils

class PlanoFinanceiroActivity : ComponentActivity() {

    private val mLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Ajustes.RESULT_RESTART_REQUIRED) {
            AjustesUtils.pendingRestartReason = result.data?.getStringExtra(Ajustes.EXTRA_RESTART_REASON)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val metaId = intent.getStringExtra("metaId")
        
        setContent {
            MinhasContasTheme {
                PlanoFinanceiroScreen(
                    initialMetaId = metaId,
                    onVoltar = { finish() },
                    onSearch = {
                        val intent = Intent("com.msk.minhascontas.BUSCACONTA")
                        mLauncher.launch(intent)
                    },
                    onAjustes = {
                        val intent = Intent(this, Ajustes::class.java)
                        mLauncher.launch(intent)
                    },
                    onSobre = {
                        startActivity(Intent("com.msk.minhascontas.SOBRE"))
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        AjustesUtils.checkPendingUpdates(this) {
            // Se houver algo para atualizar na tela principal do Coach, faz aqui.
        }
    }
}

@Composable
fun PlanoFinanceiroScreen(
    initialMetaId: String? = null,
    onVoltar: () -> Unit,
    onSearch: () -> Unit,
    onAjustes: () -> Unit,
    onSobre: () -> Unit
) {
    val viewModel: PlanoFinanceiroViewModel = viewModel()
    var currentScreen by remember { mutableStateOf(if (initialMetaId != null) "simulador" else "dashboard") }
    var metaSelecionada by remember { mutableStateOf<MetaFinanceira?>(null) }

    LaunchedEffect(initialMetaId) {
        if (initialMetaId != null) {
            val meta = viewModel.getMetaById(initialMetaId)
            if (meta != null) {
                metaSelecionada = meta
            } else {
                currentScreen = "dashboard"
            }
        }
    }
    
    when (currentScreen) {
        "dashboard" -> {
            DashboardCoachScreen(
                onNavegarSimulador = {
                    metaSelecionada = null
                    currentScreen = "simulador"
                },
                onMetaClick = { meta ->
                    metaSelecionada = meta
                    currentScreen = "simulador"
                },
                onVoltar = onVoltar,
                onSearch = onSearch,
                onAjustes = onAjustes,
                onSobre = onSobre
            )
        }
        "simulador" -> {
            SimuladorCoachScreen(
                metaParaEditar = metaSelecionada,
                onMetaCriada = {
                    currentScreen = "dashboard"
                },
                onVoltar = {
                    currentScreen = "dashboard"
                }
            )
        }
    }
}
