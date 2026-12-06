package com.msk.minhascontas.utils

import android.app.Activity
import android.content.Intent
import androidx.appcompat.app.AlertDialog
import com.msk.minhascontas.R
import com.msk.minhascontas.features.info.Ajustes

/**
 * Utilitário para gerenciar o status de atualizações e reinícios após alterações nas configurações.
 */
object AjustesUtils {

    // Status global para controle de atualizações
    var pendingRestartReason: String? = null
    var pendingDataRefresh: Boolean = false


    /**
     * Exibe o diálogo de reinício em atividades baseadas em Views.
     */
    fun showRestartDialog(activity: Activity, reason: String?) {
        val title = when (reason) {
            Ajustes.REASON_DB_RESTORE -> activity.getString(R.string.dica_restaura_bd_titulo)
            Ajustes.REASON_PREFERENCES_CHANGED, Ajustes.REASON_LABELS_CHANGED -> activity.getString(R.string.dica_restart_app_titulo)
            else -> activity.getString(R.string.atencao)
        }
        val message = when (reason) {
            Ajustes.REASON_DB_RESTORE -> activity.getString(R.string.dica_restaura_bd_completa)
            Ajustes.REASON_PREFERENCES_CHANGED, Ajustes.REASON_LABELS_CHANGED -> activity.getString(R.string.dica_restart_app_message)
            else -> activity.getString(R.string.dica_texto_reinicio)
        }

        AlertDialog.Builder(activity, R.style.TemaDialogo)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton(R.string.reiniciar_agora) { _, _ ->
                restartApplication(activity)
            }
            .setNegativeButton(R.string.cancelar) { dialog, _ ->
                dialog.dismiss()
            }
            .setCancelable(false)
            .show()
    }

    /**
     * Reinicia a aplicação a partir da atividade atual de forma robusta.
     */
    fun restartApplication(activity: Activity) {
        // Zera o estado ANTES de reiniciar para evitar reexibição do diálogo
        pendingRestartReason = null
        pendingDataRefresh = false

        val intent = activity.packageManager.getLaunchIntentForPackage(activity.packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        if (intent != null) {
            activity.startActivity(intent)
        }
        activity.finish()
        // Finaliza o processo para garantir que o estado em memória seja totalmente limpo
        android.os.Process.killProcess(android.os.Process.myPid())
    }

    /**
     * Verifica se há atualizações pendentes e as processa.
     * Aceita opcionalmente um manipulador de razões de reinício para chamadas Compose no Tablet.
     */
    fun checkPendingUpdates(
        activity: Activity,
        onRestartReason: ((String) -> Unit)? = null,
        onRefresh: () -> Unit
    ) {
        val currentReason = pendingRestartReason
        if (currentReason != null) {
            // Limpa imediatamente ANTES de invocar qualquer callback
            pendingRestartReason = null

            if (onRestartReason != null) {
                onRestartReason(currentReason)
            } else {
                showRestartDialog(activity, currentReason)
            }
        }

        if (pendingDataRefresh) {
            pendingDataRefresh = false
            onRefresh()
        }
    }
}