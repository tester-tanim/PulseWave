package io.github.testertanim.pulsewave.update

import io.github.testertanim.pulsewave.core.model.Version
import org.json.JSONException
import org.json.JSONObject

/** A published version of the app that can be downloaded. */
data class Release(
    val version: Version,
    /** What changed, as written on the release. */
    val notes: String,
    val apkUrl: String,
    val sizeBytes: Long,
    /** Lower-case hexadecimal, as GitHub computed it when the file was uploaded. */
    val sha256: String,
)

private val DIGEST = Regex("sha256:([0-9a-f]{64})")

/**
 * Reads GitHub's answer about the latest release. A release that cannot be checked after
 * downloading, or has no app in it, is refused.
 */
fun parseRelease(json: String): Release {
    try {
        val release = JSONObject(json)
        val tag = release.getString("tag_name")
        val version = Version.parse(tag)
            ?: throw UpdateFailure(UpdateProblem.BadRelease, "Not a version: $tag")
        val assets = release.getJSONArray("assets")
        val apk = (0 until assets.length())
            .map { assets.getJSONObject(it) }
            .firstOrNull { it.getString("name").endsWith(".apk") }
            ?: throw UpdateFailure(UpdateProblem.BadRelease, "No APK in $tag")
        val digest = DIGEST.matchEntire(apk.optString("digest").lowercase())
            ?: throw UpdateFailure(UpdateProblem.BadRelease, "No checksum for $tag")
        return Release(
            version = version,
            notes = if (release.isNull("body")) "" else release.getString("body").trim(),
            apkUrl = apk.getString("browser_download_url"),
            sizeBytes = apk.getLong("size"),
            sha256 = digest.groupValues[1],
        )
    } catch (error: JSONException) {
        throw UpdateFailure(UpdateProblem.BadRelease, "Unreadable answer", error)
    }
}
