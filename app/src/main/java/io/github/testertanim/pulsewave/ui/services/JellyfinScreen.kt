package io.github.testertanim.pulsewave.ui.services

import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.testertanim.pulsewave.R
import io.github.testertanim.pulsewave.data.JellyfinRepository
import io.github.testertanim.pulsewave.data.JellyfinStatus
import io.github.testertanim.pulsewave.source.jellyfin.JellyfinFailure
import io.github.testertanim.pulsewave.source.jellyfin.JellyfinProblem
import io.github.testertanim.pulsewave.ui.settings.Page
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** [problem] is why signing in failed, if it did. */
data class JellyfinPage(
    val status: JellyfinStatus,
    val signingIn: Boolean,
    val problem: JellyfinProblem?,
)

@HiltViewModel
class JellyfinViewModel @Inject constructor(private val jellyfin: JellyfinRepository) : ViewModel() {

    private val signingIn = MutableStateFlow(false)
    private val problem = MutableStateFlow<JellyfinProblem?>(null)

    /** Null until it is known whether there is an account. */
    val page: StateFlow<JellyfinPage?> = combine(jellyfin.status, signingIn, problem, ::JellyfinPage)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun signIn(address: String, user: String, password: String) {
        if (signingIn.value) return
        signingIn.value = true
        problem.value = null
        viewModelScope.launch {
            try {
                jellyfin.signIn(address, user, password)
            } catch (error: JellyfinFailure) {
                Log.w("PulseWave", "Could not sign in to Jellyfin", error)
                problem.value = error.problem
            } catch (error: IOException) {
                Log.e("PulseWave", "Could not save the Jellyfin account", error)
                problem.value = JellyfinProblem.Server
            } finally {
                signingIn.value = false
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            try {
                jellyfin.signOut()
            } catch (error: IOException) {
                Log.e("PulseWave", "Could not forget the Jellyfin account", error)
                problem.value = JellyfinProblem.Server
            }
        }
    }

    fun update() = jellyfin.update()
}

@Composable
fun JellyfinScreen(
    page: JellyfinPage?,
    onSignIn: (address: String, user: String, password: String) -> Unit,
    onSignOut: () -> Unit,
    onUpdate: () -> Unit,
    onBack: () -> Unit,
) {
    Page(stringResource(R.string.jellyfin), onBack) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when {
                page == null -> Unit
                page.status.account == null -> SignIn(page, onSignIn)
                else -> Connected(page.status, onSignOut, onUpdate)
            }
        }
    }
}

@Composable
private fun SignIn(page: JellyfinPage, onSignIn: (String, String, String) -> Unit) {
    var address by rememberSaveable { mutableStateOf("") }
    var user by rememberSaveable { mutableStateOf("") }
    // Not saved, as Android would write it to storage.
    var password by remember { mutableStateOf("") }
    val ready = !page.signingIn && address.isNotBlank() && user.isNotBlank()
    fun signIn() {
        if (ready) onSignIn(address, user.trim(), password)
    }
    Text(stringResource(R.string.jellyfin_explanation))
    Field(R.string.jellyfin_address, address, KeyboardType.Uri) { address = it }
    if (address.trim().startsWith("http://", ignoreCase = true)) {
        Text(
            stringResource(R.string.jellyfin_not_encrypted),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
    Field(R.string.jellyfin_user, user, KeyboardType.Text) { user = it }
    Field(R.string.jellyfin_password, password, KeyboardType.Password, onDone = ::signIn) {
        password = it
    }
    page.problem?.let { Problem(it.words()) }
    if (page.signingIn) LinearProgressIndicator(Modifier.fillMaxWidth())
    Button(
        onClick = ::signIn,
        enabled = ready,
        modifier = Modifier.fillMaxWidth(),
    ) { Text(stringResource(R.string.sign_in)) }
}

@Composable
private fun Connected(status: JellyfinStatus, onSignOut: () -> Unit, onUpdate: () -> Unit) {
    val account = status.account ?: return
    Text(
        stringResource(R.string.jellyfin_connected, account.userName, account.serverName),
        style = MaterialTheme.typography.titleMedium,
    )
    Text(account.server, color = MaterialTheme.colorScheme.onSurfaceVariant)
    // Without a scheme typed, the app may have settled for this by itself.
    if (account.server.startsWith("http://")) {
        Text(
            stringResource(R.string.jellyfin_not_encrypted),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
    Text(stringResource(R.string.jellyfin_songs_explanation))
    if (status.updating) {
        Text(stringResource(R.string.jellyfin_updating))
        LinearProgressIndicator(Modifier.fillMaxWidth())
    } else {
        status.problem?.let { Problem(it.words()) }
    }
    Button(onClick = onUpdate, enabled = !status.updating, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.jellyfin_update))
    }
    OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.sign_out))
    }
}

@Composable
internal fun Problem(text: Int) {
    Text(
        stringResource(text),
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

private fun JellyfinProblem.words() = when (this) {
    JellyfinProblem.Address -> R.string.jellyfin_problem_address
    JellyfinProblem.Network -> R.string.jellyfin_problem_network
    JellyfinProblem.SignIn -> R.string.jellyfin_problem_sign_in
    JellyfinProblem.Server -> R.string.jellyfin_problem_server
}

@Composable
private fun Field(
    label: Int,
    value: String,
    type: KeyboardType,
    onDone: () -> Unit = {},
    onChange: (String) -> Unit,
) {
    val focus = LocalFocusManager.current
    val secret = type == KeyboardType.Password
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        singleLine = true,
        visualTransformation =
            if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = type,
            imeAction = if (secret) ImeAction.Done else ImeAction.Next,
        ),
        keyboardActions = KeyboardActions(
            onDone = {
                focus.clearFocus()
                onDone()
            },
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}
