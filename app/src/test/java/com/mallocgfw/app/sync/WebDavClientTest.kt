package com.mallocgfw.app.sync

import com.mallocgfw.app.model.AppStateStore
import com.mallocgfw.app.model.AppTextLanguage
import com.mallocgfw.app.model.TextLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class WebDavClientTest {
    @Before
    fun setEnglishMessages() {
        AppTextLanguage.current = TextLanguage.English
    }

    @Test
    fun basicAuthHeaderEncodesUserAndPassword() {
        assertEquals("Basic YWxpY2U6c2VjcmV0", basicAuthHeader("alice", "secret"))
    }

    @Test
    fun md5HexMatchesKnownVector() {
        assertEquals("5d41402abc4b2a76b9719d911017c592", md5Hex("hello"))
    }

    @Test
    fun digestChallengeParsesRealmNonceQopAndOpaque() {
        val challenge = parseDigestChallenge(
            "Digest realm=\"testrealm@host.com\", qop=\"auth\", nonce=\"dcd98b7102dd2f0e8b11d0f600bfb0c093\", opaque=\"5ccc069c403ebaf9f0171e9517f40e41\"",
        )
        assertEquals("testrealm@host.com", challenge?.realm)
        assertEquals("dcd98b7102dd2f0e8b11d0f600bfb0c093", challenge?.nonce)
        assertEquals("auth", challenge?.qop)
        assertEquals("5ccc069c403ebaf9f0171e9517f40e41", challenge?.opaque)
    }

    @Test
    fun digestChallengeRejectsNonDigestAndNonMd5() {
        assertNull(parseDigestChallenge("Basic realm=\"x\""))
        assertNull(parseDigestChallenge("Digest realm=\"x\", nonce=\"n\", algorithm=SHA-256"))
    }

    @Test
    fun digestChallengeAlgorithmNamesOnlyUnsupportedAlgorithms() {
        assertEquals("SHA-256", digestChallengeAlgorithm("Digest realm=\"x\", nonce=\"n\", algorithm=SHA-256"))
        assertEquals("SHA-512-256", digestChallengeAlgorithm("Digest realm=\"x\", nonce=\"n\", algorithm=\"SHA-512-256\""))
        assertNull(digestChallengeAlgorithm("Digest realm=\"x\", nonce=\"n\", algorithm=MD5"))
        assertNull(digestChallengeAlgorithm("Digest realm=\"x\", nonce=\"n\""))
        assertNull(digestChallengeAlgorithm("Basic realm=\"x\""))
    }

    @Test
    fun digestHeaderMatchesRfc2617Example() {
        // RFC 2617 §3.5: Mufasa / Circle Of Life, qop=auth, nc=00000001,
        // cnonce=0a4f113b -> response 6629fae49393a05397450978507c4ef1.
        val challenge = DigestChallenge(
            realm = "testrealm@host.com",
            nonce = "dcd98b7102dd2f0e8b11d0f600bfb0c093",
            qop = "auth",
            opaque = "5ccc069c403ebaf9f0171e9517f40e41",
            algorithm = "MD5",
        )
        val header = digestAuthHeader(challenge, "Mufasa", "Circle Of Life", "GET", "/dir/index.html", nonceCount = 1, cnonce = "0a4f113b")
        assertTrue(header.startsWith("Digest "))
        assertTrue(header.contains("response=\"6629fae49393a05397450978507c4ef1\""))
        assertTrue(header.contains("nc=00000001"))
    }

    @Test
    fun propfindHrefsYieldDecodedFileNamesWithoutTheDirectory() {
        val xml = """
            <D:multistatus xmlns:D="DAV:">
              <D:response><D:href>/backups/</D:href></D:response>
              <D:response><D:href>/backups/hopoint-backup.json</D:href></D:response>
              <d:response><d:href>/backups/other%20file.json</d:href></d:response>
            </D:multistatus>
        """.trimIndent()
        assertEquals(listOf("hopoint-backup.json", "other file.json"), parsePropfindHrefs(xml))
    }

    @Test
    fun serverUrlValidationAcceptsHttpAndHttpsAndRejectsUserinfo() {
        assertTrue(isValidWebDavServerUrl("https://dav.example.com/backups"))
        assertTrue(isValidWebDavServerUrl("http://192.168.1.10:8080/dav"))
        assertFalse(isValidWebDavServerUrl("ftp://dav.example.com/backups"))
        assertFalse(isValidWebDavServerUrl("https://user:pass@dav.example.com/backups"))
        assertFalse(isValidWebDavServerUrl("dav.example.com/backups"))
        assertFalse(isValidWebDavServerUrl(""))
    }

    @Test
    fun originAndRequestTargetSplitSchemeHostPortAndPath() {
        assertEquals("https://example.com:8443", originOf("https://example.com:8443/a/b?x=1"))
        assertEquals("http://example.com:80", originOf("http://example.com/a"))
        assertEquals("/a/b?x=1", requestTargetOf("https://example.com/a/b?x=1"))
        assertEquals("/", requestTargetOf("https://example.com"))
    }

    @Test
    fun configOfNeedsServerUserAndPassword() {
        val defaults = AppStateStore.defaultSettings()
        assertNull(WebDavBackup.configOf(defaults))
        assertNull(WebDavBackup.configOf(defaults.copy(webDavServerUrl = "https://dav.example.com/dav")))
        val config = WebDavBackup.configOf(
            defaults.copy(
                webDavServerUrl = "https://dav.example.com/dav/",
                webDavUsername = "alice",
                webDavPassword = "secret",
                webDavAutoBackup = true,
                webDavLastBackupMs = 1_700_000_000_000L,
            ),
        )
        assertEquals("https://dav.example.com/dav", config?.serverUrl)
        assertEquals("alice", config?.username)
        assertEquals("secret", config?.password)
        assertTrue(config?.autoBackup == true)
        assertEquals(1_700_000_000_000L, config?.lastBackupMs)
    }

    @Test
    fun httpErrorsMapToUserMessagesWithoutStatusOnlyLeaks() {
        assertTrue(WebDavBackup.userErrorFor(WebDavException("PUT", 401)).message?.contains("username or password") == true)
        assertTrue(WebDavBackup.userErrorFor(WebDavException("GET", 404)).message?.contains("doesn't exist") == true)
        assertTrue(WebDavBackup.userErrorFor(WebDavException("PUT", 500)).message?.contains("HTTP 500") == true)
    }

    @Test
    fun unsupportedDigestAlgorithmIsNotBlamedOnThePassword() {
        val message = WebDavBackup.userErrorFor(WebDavException("GET", 401, unsupportedAuth = "SHA-256")).message.orEmpty()
        assertTrue(message.contains("SHA-256"))
        assertFalse(message.contains("username or password"))
    }
}
