package io.github.testertanim.pulsewave.ui.about

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.testertanim.pulsewave.BuildConfig
import io.github.testertanim.pulsewave.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class Library(val name: String, val licence: String, val url: String)

private data class AboutContent(
    val libraries: List<Library>,
    /** Copyright notices that licences other than Apache require. */
    val notices: String,
    val apacheLicence: String,
)

/** These files are part of the APK, so a read failure means a broken build. */
private fun readAbout(context: Context): AboutContent {
    fun read(name: String) = context.assets.open(name).bufferedReader().use { it.readText() }
    val libraries = read("libraries.tsv").lines().filter { it.isNotBlank() }.map { line ->
        val (name, licence, url) = line.split('\t')
        Library(name, licence, url)
    }
    // The "== name" lines are for the licence check; show the name alone.
    val notices = read("notices.txt").replace("== ", "")
    return AboutContent(libraries, notices, read("apache-2.0.txt"))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val content by produceState<AboutContent?>(initialValue = null) {
        value = withContext(Dispatchers.IO) { readAbout(context) }
    }
    var showLicence by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.about_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painterResource(R.drawable.ic_back),
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        val about = content
        if (about == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column {
                    Text(
                        stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Text(stringResource(R.string.about_version, BuildConfig.VERSION_NAME))
                    Text(stringResource(R.string.about_privacy))
                }
            }
            item {
                Text(
                    stringResource(R.string.about_libraries),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            items(about.libraries, key = { it.name }) { library ->
                Column {
                    Text(library.name, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        listOf(library.licence, library.url)
                            .filter { it.isNotBlank() }
                            .joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item {
                Text(about.notices, style = MaterialTheme.typography.bodySmall)
            }
            item {
                TextButton(onClick = { showLicence = !showLicence }) {
                    Text(
                        stringResource(
                            if (showLicence) R.string.about_hide_apache else R.string.about_show_apache,
                        ),
                    )
                }
                if (showLicence) {
                    Text(about.apacheLicence, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
