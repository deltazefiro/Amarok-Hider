package deltazero.amarok.ui.calendar

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import deltazero.amarok.calendar.CalendarEvent
import deltazero.amarok.calendar.CalendarRepository
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

@HiltViewModel
class CalendarViewModel
@Inject
constructor(private val repository: CalendarRepository, state: SavedStateHandle) : ViewModel() {
  val editing = state.getMutableStateFlow<CalendarEvent?>("editing", null)
  var error by mutableStateOf(false)
  var saved by mutableStateOf<CalendarEvent?>(null)
  private var saving = false

  val events =
    repository.events.catch {
      if (it !is IOException) throw it
      error = true
    }

  init {
    viewModelScope.launch {
      try {
        repository.refresh()
      } catch (_: IOException) {
        error = true
      }
    }
  }

  fun commit(event: CalendarEvent?) {
    val initial = editing.value ?: return
    if (saving) return
    saving = true
    viewModelScope.launch {
      try {
        if (event == null) repository.delete(initial) else repository.save(event)
        if (editing.value?.id == initial.id) editing.value = null
        saved = event
      } catch (_: IOException) {
        error = true
      } finally {
        saving = false
      }
    }
  }
}
