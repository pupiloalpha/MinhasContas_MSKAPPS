package com.msk.minhascontas

import android.app.Application
import androidx.lifecycle.ProcessLifecycleOwner
import com.msk.minhascontas.utils.AppLifecycleObserver

class MinhasContasApp : Application() {
    override fun onCreate() {
        super.onCreate()
        
        // Registrar o observer do ciclo de vida do processo
        ProcessLifecycleOwner.get().lifecycle.addObserver(AppLifecycleObserver(this))
    }
}
