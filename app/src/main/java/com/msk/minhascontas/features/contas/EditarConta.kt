package com.msk.minhascontas.features.contas

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import com.msk.minhascontas.ui.theme.MinhasContasTheme

class EditarConta : ComponentActivity() {
    private val viewModel: EditarContaViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val idConta = intent.getLongExtra("id", -1L)
        val idsContas = intent.getLongArrayExtra("ids")
        
        if (idsContas != null && idsContas.isNotEmpty()) {
            viewModel.loadContas(idsContas.toList())
        } else if (idConta != -1L) {
            viewModel.loadConta(idConta)
        } else {
            finish()
            return
        }

        setContent {
            MinhasContasTheme {
                EditarContaScreen(
                    viewModel = viewModel,
                    onComplete = { success ->
                        if (success) {
                            setResult(RESULT_OK)
                        }
                        finish()
                    },
                    onCancel = { finish() },
                )
            }
        }
    }
}
