package io.github.testertanim.pulsewave.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.testertanim.pulsewave.R

/** A sentence in the middle of the screen, with a button if something can be done. */
@Composable
fun Message(
    text: String,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Text(text, textAlign = TextAlign.Center)
        if (action != null) Button(onClick = onAction) { Text(action) }
    }
}

/** Shows [content] when it has arrived, and until then why it has not. */
@Composable
fun <T> Loaded(
    content: Content<T>,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    show: @Composable (T) -> Unit,
) {
    when (content) {
        Content.Loading -> Box(modifier, contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        Content.Failed -> Message(
            text = stringResource(R.string.library_failed),
            modifier = modifier,
            action = stringResource(R.string.try_again),
            onAction = onRetry,
        )
        is Content.Ready -> show(content.value)
    }
}
