package com.msk.minhascontas.features.metas

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.msk.minhascontas.R
import com.msk.minhascontas.features.info.Ajustes
import com.msk.minhascontas.ui.theme.MinhasContasTheme
import com.msk.minhascontas.utils.AjustesUtils

class PersonalizarCategorias : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MinhasContasTheme {
                PersonalizarCategoriasScreen(
                    onBack = {
                        finish()
                    },
                    onSaved = {
                        // 1. Define a razão de reinício global e atualização pendente
                        AjustesUtils.pendingDataRefresh = true
                        AjustesUtils.pendingRestartReason = Ajustes.REASON_LABELS_CHANGED

                        // 2. Prepara o resultado da Intent para Activities anteriores
                        val resultIntent = Intent().apply {
                            putExtra(Ajustes.EXTRA_RESTART_REASON, Ajustes.REASON_LABELS_CHANGED)
                        }
                        setResult(Ajustes.RESULT_RESTART_REQUIRED, resultIntent)

                        Toast.makeText(this, R.string.ajustes_salvos, Toast.LENGTH_SHORT).show()

                        // 3. Finaliza a Activity para retornar o fluxo de forma limpa
                        finish()
                    }
                )
            }
        }
    }
}