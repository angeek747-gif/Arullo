package com.arrullo.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.arrullo.app.ArrulloApp
import com.arrullo.app.data.BabyEntity
import com.arrullo.app.data.Repository
import com.arrullo.app.data.Settings
import com.arrullo.app.growth.WhoGrowth
import com.arrullo.app.sync.SyncManager
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Estado compartido de la app: ajustes, bebés y bebé elegido. */
class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as ArrulloApp).container
    val repo: Repository = container.repo
    val sync: SyncManager = container.sync
    val who: WhoGrowth get() = container.who

    val settings: StateFlow<Settings?> = repo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val babies: StateFlow<List<BabyEntity>> = repo.babies().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val baby: StateFlow<BabyEntity?> = combine(settings, babies) { s, list ->
        list.firstOrNull { it.id == s?.selectedBabyId } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages

    fun toast(message: String) { _messages.tryEmit(message) }

    /** Ejecuta una acción del repositorio sin bloquear la pantalla y avisa si falla. */
    fun act(success: String? = null, block: suspend Repository.() -> Unit) {
        viewModelScope.launch {
            try {
                repo.block()
                success?.let { _messages.emit(it) }
            } catch (e: Exception) {
                _messages.emit(e.message ?: "Algo salió mal, inténtalo de nuevo")
            }
        }
    }

    fun startSync() = sync.startListening(viewModelScope)
    fun stopSync() = sync.stopListening()

    override fun onCleared() {
        sync.stopListening()
    }
}
