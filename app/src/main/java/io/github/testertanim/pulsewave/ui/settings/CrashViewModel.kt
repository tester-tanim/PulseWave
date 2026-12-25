package io.github.testertanim.pulsewave.ui.settings

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.testertanim.pulsewave.crash.CrashLog
import io.github.testertanim.pulsewave.crash.CrashReport
import io.github.testertanim.pulsewave.ui.common.Content
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@HiltViewModel
class CrashViewModel @Inject constructor(private val log: CrashLog) : ViewModel() {

    private val mutableReports = MutableStateFlow<Content<List<CrashReport>>>(Content.Loading)
    val reports: StateFlow<Content<List<CrashReport>>> = mutableReports.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            mutableReports.value = try {
                Content.Ready(withContext(Dispatchers.IO) { log.reports() })
            } catch (error: IOException) {
                Log.e("PulseWave", "Could not read the crash reports", error)
                Content.Failed
            }
        }
    }

    fun clear() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { log.clear() }
            load()
        }
    }
}
