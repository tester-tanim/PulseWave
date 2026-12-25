package io.github.testertanim.pulsewave.ui.services

import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.testertanim.pulsewave.R
import io.github.testertanim.pulsewave.scrobble.LastFmProblem
import io.github.testertanim.pulsewave.scrobble.LastFmStatus
import io.github.testertanim.pulsewave.scrobble.ScrobbleRepository
import io.github.testertanim.pulsewave.ui.settings.Page
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class LastFmViewModel @Inject constructor(private val scrobbles: ScrobbleRepository) : ViewModel() {

    /** Null until it is known whether there is an account. */
    val status: StateFlow<LastFmStatus?> = scrobbles.status
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val pages = Channel<String>(Channel.CONFLATED)

    /** A page to open in the browser. */
    val open = pages.receiveAsFlow()

    private val failures = Channel<Unit>(Channel.CONFLATED)
    val saveFailed = failures.receiveAsFlow()

    fun connect() = change { pages.send(scrobbles.startSignIn()) }

    fun disconnect() = change { scrobbles.signOut() }

    private fun change(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.e("PulseWave", "Could not change the Last.fm account", error)
                failures.send(Unit)
            }
        }
    }
}

@Composable
fun LastFmScreen(
    status: LastFmStatus?,
    snackbar: SnackbarHostState,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onBack: () -> Unit,
) {
    Page(stringResource(R.string.lastfm), onBack, snackbar) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (status == null) return@Column
            val name = status.name
            if (name != null) {
                Text(
                    stringResource(R.string.lastfm_connected, name),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Text(stringResource(R.string.lastfm_explanation))
            if (name != null && status.waiting > 0) {
                Text(pluralStringResource(R.plurals.lastfm_waiting, status.waiting, status.waiting))
            }
            if (status.signingIn) LinearProgressIndicator(Modifier.fillMaxWidth())
            status.problem?.let {
                Problem(
                    when (it) {
                        LastFmProblem.Later -> R.string.lastfm_problem_later
                        LastFmProblem.SignIn -> R.string.lastfm_problem_sign_in
                        LastFmProblem.Refused -> R.string.lastfm_problem_refused
                    },
                )
            }
            if (name == null || status.problem == LastFmProblem.SignIn) {
                Button(
                    onClick = onConnect,
                    enabled = !status.signingIn,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.lastfm_connect)) }
            }
            if (name != null) {
                OutlinedButton(onClick = onDisconnect, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.lastfm_disconnect))
                }
            }
        }
    }
}
