package cz.dxffinder

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cz.dxffinder.data.DxfFile
import cz.dxffinder.data.SMBRepository
import cz.dxffinder.data.SettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class SearchViewModel(app: Application) : AndroidViewModel(app) {
    private val repository = SMBRepository(SettingsStore(app))
    private val _results = MutableStateFlow<List<DxfFile>>(emptyList())
    val results: StateFlow<List<DxfFile>> = _results
    private val _status = MutableStateFlow("Připraveno")
    val status: StateFlow<String> = _status
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy

    fun search(query: String) {
        if (query.isBlank()) { _status.value = "Zadejte číslo dílu."; return }
        viewModelScope.launch {
            _busy.value = true
            _status.value = "Vyhledávám na síťovém úložišti…"
            try {
                _results.value = repository.searchDxf(query)
                _status.value = "Nalezeno: ${_results.value.size} souborů"
            } catch (e: Exception) {
                _status.value = "Chyba: ${e.message ?: "Nelze prohledat SMB složku"}"
                _results.value = emptyList()
            } finally { _busy.value = false }
        }
    }
}
