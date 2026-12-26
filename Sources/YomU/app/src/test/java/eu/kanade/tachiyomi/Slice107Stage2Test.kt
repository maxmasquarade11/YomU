package eu.kanade.tachiyomi

import eu.kanade.tachiyomi.extension.api.decodeUtf8NoBom
import eu.kanade.tachiyomi.extension.api.resolveExtensionIndexUrl
import eu.kanade.tachiyomi.extension.util.isSafeExtensionApkUrl
import eu.kanade.tachiyomi.extension.util.verifyExtensionApkPackage
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import yokai.presentation.extension.repo.component.formatSigningKeyShort

class Slice107Stage2Test {

    @Test
    fun `isSafeExtensionApkUrl allows only valid https urls`() {
        assertTrue(isSafeExtensionApkUrl("https://github.com/keiyoushi/extensions/releases/download/1/ext.apk"))
        assertFalse(isSafeExtensionApkUrl("http://example.com/ext.apk"))
        assertFalse(isSafeExtensionApkUrl("file:///sdcard/ext.apk"))
        assertFalse(isSafeExtensionApkUrl(""))
        assertFalse(isSafeExtensionApkUrl("not a url"))
    }

    @Test
    fun `verifyExtensionApkPackage requires exact non-blank match`() {
        assertTrue(verifyExtensionApkPackage("eu.kanade.tachiyomi.extension.en.test", "eu.kanade.tachiyomi.extension.en.test"))
        assertFalse(verifyExtensionApkPackage("eu.kanade.tachiyomi.extension.en.other", "eu.kanade.tachiyomi.extension.en.test"))
        assertFalse(verifyExtensionApkPackage(null, "eu.kanade.tachiyomi.extension.en.test"))
        assertFalse(verifyExtensionApkPackage("", "eu.kanade.tachiyomi.extension.en.test"))
    }

    @Test
    fun `decodeUtf8NoBom strips leading utf8 bom only`() {
        val bomBytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "{}".toByteArray()
        assertEquals("{}", decodeUtf8NoBom(bomBytes))
        assertEquals("[]", decodeUtf8NoBom("[]".toByteArray()))
    }

    @Test
    fun `resolveExtensionIndexUrl resolves relative paths and blocks https downgrade`() {
        val base = "https://example.com/repo/v2"
        assertEquals(
            "https://example.com/repo/v2/list.pb",
            resolveExtensionIndexUrl(base, "list.pb"),
        )
        assertEquals(
            "https://example.com/repo/list.pb",
            resolveExtensionIndexUrl(base, "../list.pb"),
        )
        assertEquals(
            "https://cdn.example.org/ext/list.pb",
            resolveExtensionIndexUrl(base, "https://cdn.example.org/ext/list.pb"),
        )
        assertNull(resolveExtensionIndexUrl(base, "http://cdn.example.org/ext/list.pb"))
        assertNull(resolveExtensionIndexUrl(base, "   "))
    }

    @Test
    fun `formatSigningKeyShort abbreviates long fingerprints`() {
        val key = "9add655a78e96c4ec7a53ef89dccb557cb5d767489fac5e785d671a5a75d4da2"
        assertEquals("9add655a…a75d4da2", formatSigningKeyShort(key))
        assertEquals("shortkey", formatSigningKeyShort("shortkey"))
    }
}
