package io.github.testertanim.pulsewave.update

import java.io.File

/** Why an update could not be had. */
enum class UpdateProblem {
    /** No connection, or it broke. */
    Network,

    /** GitHub answered, but not with what was asked for. */
    Server,

    /** The published release is missing something. */
    BadRelease,

    /** The download is not the file that was published. */
    Damaged,

    /** It is not PulseWave, or not signed with PulseWave's key. */
    NotOurs,

    /** It would not be an upgrade. */
    NotNewer,

    /** The download could not be saved, most likely for lack of room. */
    Storage,
}

class UpdateFailure(
    val problem: UpdateProblem,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

/** Finds and fetches newer versions of the app. */
interface Updater {
    /**
     * The latest release if it is newer than this app, otherwise null.
     * Throws [UpdateFailure].
     */
    suspend fun newerRelease(): Release?

    /**
     * Downloads the release and checks that it is safe to hand to the installer.
     * [progress] goes from 0 to 1. Throws [UpdateFailure].
     */
    suspend fun download(release: Release, progress: (Float) -> Unit): File
}
