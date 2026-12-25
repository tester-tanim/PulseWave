package io.github.testertanim.pulsewave.ui.tags

import android.net.Uri
import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.testertanim.pulsewave.core.model.SongId
import io.github.testertanim.pulsewave.core.model.SongTags
import io.github.testertanim.pulsewave.data.TagRepository
import io.github.testertanim.pulsewave.playback.PlayerController
import io.github.testertanim.pulsewave.ui.common.Content
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

sealed interface TagsEvent {
    /** Android must be asked whether this file may be changed. */
    data class AskFor(val song: Uri) : TagsEvent
    data object Saved : TagsEvent
    data object InUse : TagsEvent
    data object NotAllowed : TagsEvent
    data object SaveFailed : TagsEvent
}

@HiltViewModel
class TagsViewModel @Inject constructor(
    saved: SavedStateHandle,
    private val repository: TagRepository,
    private val player: PlayerController,
) : ViewModel() {

    private val id = SongId(checkNotNull(saved.get<String>("song")))

    private val mutableTags = MutableStateFlow<Content<SongTags>>(Content.Loading)

    /** What the fields hold. */
    val tags: StateFlow<Content<SongTags>> = mutableTags.asStateFlow()

    private val mutableSaving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = mutableSaving.asStateFlow()

    private val mutableEvents = Channel<TagsEvent>(Channel.BUFFERED)
    val events = mutableEvents.receiveAsFlow()

    init {
        load()
    }

    fun load() {
        mutableTags.value = Content.Loading
        viewModelScope.launch {
            mutableTags.value = try {
                Content.Ready(repository.read(id))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.e(TAG, "Could not read the tags of $id", error)
                Content.Failed
            }
        }
    }

    fun edit(tags: SongTags) {
        if (!mutableSaving.value) mutableTags.value = Content.Ready(tags)
    }

    /** The first step of saving: the answer to [TagsEvent.AskFor] goes to [write]. */
    fun save() = work {
        // The player reads the file as it goes, and would stumble over the change.
        if (player.state.value.current?.id == id) {
            mutableEvents.send(TagsEvent.InUse)
        } else {
            mutableEvents.send(TagsEvent.AskFor(repository.address(id)))
        }
    }

    fun write(allowed: Boolean) = work {
        if (!allowed) {
            mutableEvents.send(TagsEvent.NotAllowed)
            return@work
        }
        val tags = (mutableTags.value as? Content.Ready)?.value ?: return@work
        repository.write(id, tags)
        mutableEvents.send(TagsEvent.Saved)
    }

    private fun work(block: suspend () -> Unit) {
        if (mutableSaving.value) return
        mutableSaving.value = true
        viewModelScope.launch {
            try {
                block()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.e(TAG, "Could not save the tags of $id", error)
                mutableEvents.send(TagsEvent.SaveFailed)
            } finally {
                mutableSaving.value = false
            }
        }
    }

    private companion object {
        const val TAG = "PulseWave"
    }
}
