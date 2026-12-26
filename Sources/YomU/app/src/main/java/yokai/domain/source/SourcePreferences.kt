package yokai.domain.source

import eu.kanade.tachiyomi.core.preference.PreferenceStore

class SourcePreferences(private val preferenceStore: PreferenceStore) {
    fun trustedExtensions() = preferenceStore.getStringSet("trusted_extensions", emptySet())

    fun trustBuiltInKeiyoushi() = preferenceStore.getBoolean("trust_builtin_keiyoushi", true)

    fun externalLocalSource() = preferenceStore.getBoolean("pref_external_local_source", false)
}
