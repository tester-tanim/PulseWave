package io.github.testertanim.pulsewave.playback

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.ResolvingDataSource
import java.io.IOException

/** Where to play from, for this moment only. It is never saved. */
data class StreamAddress(val url: Uri, val headers: Map<String, String>)

/** Knows how to reach songs that are not on the phone. */
interface StreamAddresses {
    /**
     * Null if [uri] can be opened as it is. Called just before playing, on a thread that may
     * wait. Throws an [IOException] if the song cannot be reached.
     */
    fun find(uri: Uri): StreamAddress?
}

/** Asks for the real address each time something is opened. */
@OptIn(UnstableApi::class)
internal class FindStream(private val addresses: StreamAddresses) : ResolvingDataSource.Resolver {

    override fun resolveDataSpec(dataSpec: DataSpec): DataSpec {
        val found = addresses.find(dataSpec.uri) ?: return dataSpec
        return dataSpec.buildUpon()
            .setUri(found.url)
            .setHttpRequestHeaders(dataSpec.httpRequestHeaders + found.headers)
            .build()
    }
}
