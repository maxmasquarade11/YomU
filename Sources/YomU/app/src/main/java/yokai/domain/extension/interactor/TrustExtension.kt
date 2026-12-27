package yokai.domain.extension.interactor

import android.content.pm.PackageInfo
import androidx.core.content.pm.PackageInfoCompat
import eu.kanade.tachiyomi.core.preference.getAndSet
import java.util.Locale
import yokai.domain.extension.repo.ExtensionRepoRepository
import yokai.domain.source.SourcePreferences

class TrustExtension(
    private val extensionRepoRepository: ExtensionRepoRepository,
    private val sourcePreferences: SourcePreferences,
) {
    suspend fun isTrustedByRepo(fingerprints: List<String>): Boolean {
        val trustedFingerprints = extensionRepoRepository.getAll()
            .map { it.signingKeyFingerprint.trim().lowercase(Locale.ROOT) }
            .toHashSet()
        // Keiyoushi extensions are signed with the repository's published key. Keep that key
        // trusted even when the repo list is empty (fresh install / restored backup without
        // extension_repos), so Keiyoushi-signed APKs never require manual trust.
        if (sourcePreferences.trustBuiltInKeiyoushi().get()) {
            trustedFingerprints += BUILT_IN_TRUSTED_FINGERPRINTS
        }
        return fingerprints.any { it.trim().lowercase(Locale.ROOT) in trustedFingerprints }
    }

    suspend fun isTrusted(pkgInfo: PackageInfo, fingerprints: List<String>): Boolean {
        val key = "${pkgInfo.packageName}:${PackageInfoCompat.getLongVersionCode(pkgInfo)}:${fingerprints.last()}"
        return isTrustedByRepo(fingerprints) || key in sourcePreferences.trustedExtensions().get()
    }

    fun trust(pkgName: String, versionCode: Long, signatureHash: String) {
       sourcePreferences.trustedExtensions().getAndSet { exts ->
           val removed = exts.filterNot { it.startsWith("$pkgName:") }.toMutableSet()

           removed.also { it += "$pkgName:$versionCode:$signatureHash" }
       }
    }

    fun revokeAll() {
        sourcePreferences.trustedExtensions().delete()
    }

    companion object {
        /**
         * Keiyoushi extension signing certificate SHA-256 (lowercase hex), also published as
         * `signingKey` in the Keiyoushi `index.pb` / `signingKeyFingerprint` in repo.json.
         */
        private val BUILT_IN_TRUSTED_FINGERPRINTS = setOf(
            "9add655a78e96c4ec7a53ef89dccb557cb5d767489fac5e785d671a5a75d4da2",
        )
    }
}
