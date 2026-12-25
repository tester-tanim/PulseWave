package io.github.testertanim.pulsewave.ui.settings

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.testertanim.pulsewave.data.BackupRepository
import io.github.testertanim.pulsewave.data.BackupTooNew
import io.github.testertanim.pulsewave.data.NotABackup
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** How far saving or restoring has got. */
sealed interface BackupStage {
    data object Idle : BackupStage
    data object Working : BackupStage
    data object Saved : BackupStage

    /** [missing] songs of the backup are not on this phone. */
    data class Restored(val missing: Int) : BackupStage
    data object SaveFailed : BackupStage
    data object RestoreFailed : BackupStage
    data object NotOurs : BackupStage
    data object TooNew : BackupStage
}

@HiltViewModel
class BackupViewModel @Inject constructor(private val repository: BackupRepository) : ViewModel() {

    private val mutableStage = MutableStateFlow<BackupStage>(BackupStage.Idle)
    val stage: StateFlow<BackupStage> = mutableStage.asStateFlow()

    fun save(to: Uri) = work(BackupStage.SaveFailed) {
        repository.save(to)
        BackupStage.Saved
    }

    fun restore(from: Uri) = work(BackupStage.RestoreFailed) {
        try {
            BackupStage.Restored(repository.restore(from))
        } catch (error: NotABackup) {
            Log.w("PulseWave", "Not a backup", error)
            BackupStage.NotOurs
        } catch (error: BackupTooNew) {
            Log.w("PulseWave", "Backup too new", error)
            BackupStage.TooNew
        }
    }

    private fun work(failed: BackupStage, block: suspend () -> BackupStage) {
        if (mutableStage.value == BackupStage.Working) return
        mutableStage.value = BackupStage.Working
        viewModelScope.launch {
            mutableStage.value = try {
                block()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                // Whatever app holds the chosen file can fail in ways of its own.
                Log.e("PulseWave", "Backup or restore failed", error)
                failed
            }
        }
    }
}
