package com.msk.minhascontas.features.listas

import android.content.Intent
import android.os.Bundle
import android.provider.CalendarContract
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.msk.minhascontas.MinhasContas
import com.msk.minhascontas.R
import com.msk.minhascontas.db.Conta
import com.msk.minhascontas.features.contas.EditarContaViewModel
import com.msk.minhascontas.features.info.Ajustes
import com.msk.minhascontas.features.contas.EditarContaScreen
import com.msk.minhascontas.features.planos.PlanoFinanceiroActivity
import com.msk.minhascontas.ui.theme.MinhasContasTheme
import com.msk.minhascontas.utils.AjustesUtils
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Calendar

class PesquisaContas : ComponentActivity() {

    private var nrPagina = 0

    private val mLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Ajustes.RESULT_RESTART_REQUIRED) {
            AjustesUtils.pendingRestartReason = result.data?.getStringExtra(Ajustes.EXTRA_RESTART_REASON)
        }
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val extras = intent.extras
        nrPagina = extras?.getInt(MinhasContas.KEY_PAGINA, MinhasContas.START_PAGE) ?: MinhasContas.START_PAGE
        Log.d(TAG, "Posição recebida (KEY_PAGINA): $nrPagina")

        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            val isTablet = windowSizeClass.widthSizeClass != WindowWidthSizeClass.Compact
            var editingAccountIds by remember { mutableStateOf<List<Long>?>(null) }
            val pesquisaViewModel: PesquisaViewModel = viewModel()
            val scope = rememberCoroutineScope()

            MinhasContasTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    PesquisaScreen(
                        viewModel = pesquisaViewModel,
                        onBack = {
                            RetornaPosicaoParaSincronizacao()
                            finish()
                        },
                        onEditConta = { ids ->
                            scope.launch {
                                val firstConta = if (ids.isNotEmpty()) pesquisaViewModel.getConta(ids[0]) else null
                                if (firstConta?.isCoach() == true) {
                                    val intent = Intent(this@PesquisaContas, PlanoFinanceiroActivity::class.java).apply {
                                        putExtra("metaId", firstConta.codigo)
                                    }
                                    startActivity(intent)
                                } else {
                                    if (isTablet) {
                                        editingAccountIds = ids
                                    } else {
                                        val nova = Bundle()
                                        if (ids.size == 1) {
                                            nova.putLong("id", ids[0])
                                        } else {
                                            nova.putLongArray("ids", ids.toLongArray())
                                        }
                                        val app = Intent("com.msk.minhascontas.EDITACONTA")
                                        app.putExtras(nova)
                                        startActivityForResult(app, 1)
                                    }
                                }
                            }
                        },
                        onCoachClick = { metaId ->
                            val intent = Intent(this@PesquisaContas, PlanoFinanceiroActivity::class.java).apply {
                                putExtra("metaId", metaId)
                            }
                            startActivity(intent)
                        },
                        onLembrete = { conta ->
                            createCalendarReminder(conta)
                        }
                    )

                    // Overlay de Edição para Tablet
                    if (isTablet && editingAccountIds != null) {
                        BackHandler { editingAccountIds = null }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.32f))
                                .clickable { editingAccountIds = null },
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(0.45f)
                                    .clickable(enabled = false) { },
                                tonalElevation = 8.dp,
                                shadowElevation = 16.dp
                            ) {
                                val editarViewModel: EditarContaViewModel = viewModel()
                                LaunchedEffect(editingAccountIds) { 
                                    editingAccountIds?.let { editarViewModel.loadContas(it) } 
                                }
                                
                                EditarContaScreen(
                                    viewModel = editarViewModel,
                                    onComplete = { success ->
                                        editingAccountIds = null
                                        // A lista na PesquisaScreen deve atualizar via Flow do DB
                                    },
                                    onCancel = { editingAccountIds = null }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
    }

    override fun onResume() {
        super.onResume()
        AjustesUtils.checkPendingUpdates(this) {
        }
    }

    private fun RetornaPosicaoParaSincronizacao() {
        val returnIntent = Intent()
        returnIntent.putExtra(MinhasContas.RETURN_KEY_PAGINA, nrPagina)
        setResult(RESULT_OK, returnIntent)
        Log.d(TAG, "Retornando posição: $nrPagina")
    }

    private fun createCalendarReminder(conta: Conta) {
        val r = resources
        val c = Calendar.getInstance()
        val dia = conta.dia
        val mes = conta.mes
        val ano = conta.ano
        val valorConta = conta.valor
        val nomeContaCalendario = r.getString(R.string.dica_evento, conta.nome)

        c.set(ano, mes - 1, dia)

        val evento = Intent(Intent.ACTION_EDIT)
        evento.type = "vnd.android.cursor.item/event"
        evento.putExtra(CalendarContract.Events.TITLE, nomeContaCalendario)

        val current = r.configuration.locales[0]
        val dinheiro = NumberFormat.getCurrencyInstance(current)

        evento.putExtra(
            CalendarContract.Events.DESCRIPTION,
            r.getString(R.string.dica_calendario, dinheiro.format(valorConta))
        )

        evento.putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, c.timeInMillis)
        evento.putExtra(CalendarContract.EXTRA_EVENT_END_TIME, c.timeInMillis)

        evento.putExtra(CalendarContract.Events.ACCESS_LEVEL, CalendarContract.Events.ACCESS_PRIVATE)
        evento.putExtra(CalendarContract.Events.AVAILABILITY, CalendarContract.Events.AVAILABILITY_BUSY)
        startActivity(evento)
    }

    companion object {
        private const val TAG = "PesquisaContas"
    }
}
