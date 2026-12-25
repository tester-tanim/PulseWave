package io.github.testertanim.pulsewave.source.local

import android.Manifest
import android.os.Build

/** The permission needed to read the music on this Android version. */
val audioPermission: String
    get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
