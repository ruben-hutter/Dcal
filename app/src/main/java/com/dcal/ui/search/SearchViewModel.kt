package com.dcal.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dcal.data.repository.EventRepository
import com.dcal.domain.model.Event
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SearchState(
    val query: String = "",
    val results: List<Event> = emptyList(),
    val searched: Boolean = false,
)

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val eventRepository: EventRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(SearchState())
    val state: StateFlow<SearchState> = _state.asStateFlow()

    fun updateQuery(query: String) {
        _state.value = _state.value.copy(query = query)
        if (query.length >= 2) {
            search()
        } else {
            _state.value = _state.value.copy(results = emptyList(), searched = false)
        }
    }

    fun search() {
        val query = _state.value.query.trim()
        if (query.isBlank()) return

        viewModelScope.launch {
            val results = eventRepository.search(query)
            _state.value = _state.value.copy(results = results, searched = true)
        }
    }
}
