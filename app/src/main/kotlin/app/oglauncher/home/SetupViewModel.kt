package app.oglauncher.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.oglauncher.core.data.SetupRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class SetupViewModel @Inject constructor(repository: SetupRepository) : ViewModel() {
    val databaseReady: StateFlow<Boolean> = repository.lastCheckAt
        .map { it != null }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    init {
        viewModelScope.launch { repository.recordCheck(System.currentTimeMillis()) }
    }
}
