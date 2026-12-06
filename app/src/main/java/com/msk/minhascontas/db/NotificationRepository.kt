package com.msk.minhascontas.db

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Repositório especializado na gestão de notificações e alertas.
 */
class NotificationRepository private constructor(context: Context) {

    private val appDatabase: AppDatabase = AppDatabase.getDatabase(context)

    companion object {
        @Volatile
        private var instance: NotificationRepository? = null

        fun getInstance(context: Context): NotificationRepository {
            return instance ?: synchronized(this) {
                instance ?: NotificationRepository(context).also { instance = it }
            }
        }
    }

    /**
     * Realiza a limpeza de notificações antigas no Room baseado em um intervalo de dias.
     */
    suspend fun limparNotificacoes(dias: Int) = withContext(Dispatchers.IO) {
        val agora = System.currentTimeMillis()
        val timestamp = agora - (dias.toLong() * 24 * 60 * 60 * 1000)
        appDatabase.notificationDao().deleteVeryOld(timestamp)
    }

    /**
     * Verifica se existem notificações não lidas no Room.
     */
    suspend fun temNotificacoesNaoLidas(): Boolean = withContext(Dispatchers.IO) {
        appDatabase.notificationDao().countUnread() > 0
    }

    /**
     * Busca notificações não lidas no Room.
     */
    suspend fun getNotificacoesNaoLidas(): List<Notificacao> = withContext(Dispatchers.IO) {
        appDatabase.notificationDao().getUnreadSync()
    }

    /**
     * Marca uma notificação específica como lida no Room.
     */
    suspend fun marcarNotificacaoLida(id: Long) = withContext(Dispatchers.IO) {
        appDatabase.notificationDao().markAsRead(id)
    }

    /**
     * Marca todas as notificações como lidas no Room.
     */
    suspend fun marcarTodasNotificacoesLidas() = withContext(Dispatchers.IO) {
        appDatabase.notificationDao().markAllAsRead()
    }

    /**
     * Adiciona uma nova notificação no Room.
     * @param idExterno Identificador único opcional para evitar duplicação por regra de negócio (independente se lida ou não).
     */
    suspend fun addNotificacao(titulo: String, mensagem: String, tipo: String? = null, idExterno: String? = null) {
        withContext(Dispatchers.IO) {
            val existente = if (tipo != null) {
                appDatabase.notificationDao().findUnreadByTypeAndId(tipo, idExterno)
            } else {
                appDatabase.notificationDao().findDuplicateToday(titulo, mensagem)
            }
            
            if (existente == null) {
                appDatabase.notificationDao().insert(Notificacao(titulo = titulo, mensagem = mensagem, tipo = tipo))
            }
        }
    }
}
