package io.github.testertanim.pulsewave.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import java.io.File
import java.security.MessageDigest

/** What makes an APK an upgrade of this app: its name, its number and who signed it. */
data class AppIdentity(
    val packageName: String,
    val versionCode: Long,
    /** SHA-256 of each signing certificate. */
    val signers: Set<String>,
)

/**
 * Throws unless [candidate] is a newer build of [installed] from the same signer. Android
 * checks the signer too, but only after the listener has been asked to install.
 */
fun checkUpgrade(installed: AppIdentity, candidate: AppIdentity) {
    if (candidate.packageName != installed.packageName) {
        throw UpdateFailure(UpdateProblem.NotOurs, "Another app: ${candidate.packageName}")
    }
    if (candidate.signers.isEmpty() || candidate.signers != installed.signers) {
        throw UpdateFailure(UpdateProblem.NotOurs, "Signed with another key")
    }
    if (candidate.versionCode <= installed.versionCode) {
        throw UpdateFailure(UpdateProblem.NotNewer, "Version ${candidate.versionCode} is not newer")
    }
}

// The old flag is still asked for: some versions give no signing information for a file.
@Suppress("DEPRECATION")
private val SIGNATURE_FLAGS = PackageManager.GET_SIGNATURES or
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        PackageManager.GET_SIGNING_CERTIFICATES
    } else {
        0
    }

fun installedIdentity(context: Context): AppIdentity = identityOf(
    context.packageManager.getPackageInfo(context.packageName, SIGNATURE_FLAGS),
)

/** Null if the file is not an APK that Android can read. */
fun fileIdentity(context: Context, apk: File): AppIdentity? =
    context.packageManager.getPackageArchiveInfo(apk.path, SIGNATURE_FLAGS)?.let(::identityOf)

@Suppress("DEPRECATION")
private fun identityOf(info: PackageInfo): AppIdentity {
    val certificates =
        (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.signingInfo?.apkContentsSigners else null)
            ?: info.signatures
    return AppIdentity(
        packageName = info.packageName,
        versionCode = PackageInfoCompat.getLongVersionCode(info),
        signers = certificates.orEmpty().map { sha256(it.toByteArray()) }.toSet(),
    )
}

internal fun sha256(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).toHex()

internal fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
