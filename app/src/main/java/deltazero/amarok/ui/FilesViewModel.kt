package deltazero.amarok.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import deltazero.amarok.core.Hider
import deltazero.amarok.core.HiderStateRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class FilesViewModel
@Inject
constructor(
  @param:ApplicationContext private val context: Context,
  private val hiderStateRepo: HiderStateRepository,
) : ViewModel() {

  val hiddenFolders = hiderStateRepo.hiddenFolders
  val folderStates = Hider.folderStates
  val folderProgress =
    Hider.folderProgress
      .map { folders -> folders.mapValues { it.value.percent } }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

  fun hideFolder(path: String) {
    Hider.processFolders(context, setOf(path), Hider.Action.HIDE)
  }

  fun unhideFolder(path: String) {
    Hider.processFolders(context, setOf(path), Hider.Action.UNHIDE)
  }

  fun addFolder(path: String) {
    viewModelScope.launch {
      if (path in hiderStateRepo.managedFolders.value) return@launch
      hiderStateRepo.addManagedFolder(path)
    }
  }

  fun removeFolder(path: String) = Hider.removeManagedFolder(path)
}
