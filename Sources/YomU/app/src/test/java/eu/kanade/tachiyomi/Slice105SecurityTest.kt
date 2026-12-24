package eu.kanade.tachiyomi

import eu.kanade.tachiyomi.data.backup.restore.restorers.isProtectedBackupPreferenceKey
import eu.kanade.tachiyomi.data.preference.PreferenceKeys
import eu.kanade.tachiyomi.ui.crash.CrashReportKind
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class Slice105SecurityTest {

    @Test
    fun `isProtectedBackupPreferenceKey blocks trust, app state, and lock keys`() {
        assertTrue(isProtectedBackupPreferenceKey("trusted_extensions"))
        assertTrue(isProtectedBackupPreferenceKey("trusted_signatures"))
        assertTrue(isProtectedBackupPreferenceKey("__APP_STATE_last_check"))
        assertTrue(isProtectedBackupPreferenceKey("use_biometrics"))
        assertTrue(isProtectedBackupPreferenceKey(PreferenceKeys.lockAfter))
        assertTrue(isProtectedBackupPreferenceKey(PreferenceKeys.lastUnlock))

        assertFalse(isProtectedBackupPreferenceKey("night_mode"))
        assertFalse(isProtectedBackupPreferenceKey("pref_display_refresh_rate"))
        assertFalse(isProtectedBackupPreferenceKey("pref_library_update_extra_sources"))
    }

    @Test
    fun `CrashReportKind separates fatal and recovered reports`() {
        assertEquals("last_crash.txt", CrashReportKind.FATAL.fileName)
        assertEquals("last_recovered_error.txt", CrashReportKind.RECOVERED.fileName)
    }
}
