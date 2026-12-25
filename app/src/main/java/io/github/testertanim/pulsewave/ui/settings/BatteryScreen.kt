package io.github.testertanim.pulsewave.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.testertanim.pulsewave.R
import java.util.Locale
import kotlinx.coroutines.launch

/** The makes whose phones need their own steps to leave an app running. */
internal enum class PhoneMake(val steps: Int) {
    Xiaomi(R.string.battery_xiaomi),
    Samsung(R.string.battery_samsung),
    Huawei(R.string.battery_huawei),
    Oppo(R.string.battery_oppo),
    Vivo(R.string.battery_vivo),
    Other(R.string.battery_other),
}

internal fun phoneMake(manufacturer: String): PhoneMake {
    val name = manufacturer.lowercase(Locale.ROOT)
    fun isOneOf(vararg makes: String) = makes.any { it in name }
    return when {
        isOneOf("xiaomi", "redmi", "poco") -> PhoneMake.Xiaomi
        isOneOf("samsung") -> PhoneMake.Samsung
        isOneOf("huawei", "honor") -> PhoneMake.Huawei
        isOneOf("oppo", "realme", "oneplus") -> PhoneMake.Oppo
        isOneOf("vivo", "iqoo") -> PhoneMake.Vivo
        else -> PhoneMake.Other
    }
}

/** How to stop the phone from shutting the music off to save battery. */
@Composable
fun BatteryScreen(onBack: () -> Unit, snackbar: SnackbarHostState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cannotOpen = stringResource(R.string.settings_cannot_open)
    var unrestricted by remember { mutableStateOf(false) }
    // Read again on return from the system's settings.
    LifecycleResumeEffect(context) {
        unrestricted = context.getSystemService(PowerManager::class.java)
            .isIgnoringBatteryOptimizations(context.packageName)
        onPauseOrDispose {}
    }
    fun open(intent: Intent) {
        if (!context.tryToStart(intent)) scope.launch { snackbar.showSnackbar(cannotOpen) }
    }

    Page(stringResource(R.string.battery_title), onBack, snackbar) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.battery_intro))
            Text(
                stringResource(
                    if (unrestricted) R.string.battery_unrestricted else R.string.battery_optimised,
                ),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(stringResource(phoneMake(Build.MANUFACTURER).steps))
            Button(
                onClick = {
                    open(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null),
                        ),
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.battery_open_app_settings))
            }
            OutlinedButton(
                onClick = { open(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.battery_open_list))
            }
            Text(
                stringResource(R.string.battery_names_differ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** False if no app on this phone can show what [intent] asks for. */
internal fun Context.tryToStart(intent: Intent): Boolean = try {
    startActivity(intent)
    true
} catch (error: ActivityNotFoundException) {
    Log.w("PulseWave", "Nothing can open ${intent.action}", error)
    false
}
