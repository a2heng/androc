package com.a2heng.androc.ui.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 配对解析是纯 JVM 逻辑，直接对着官方 `pairing.ts` 的两种形状验。 */
class PairingTest {

    @Test
    fun parsesOfficialLink() {
        val link = Pairing.parse("http://192.168.1.5:4096/auth/connect/AbC-123_x")
        assertEquals("AbC-123_x", link?.code)
        assertEquals(listOf("http://192.168.1.5:4096"), link?.urls)
    }

    @Test
    fun keepsSchemeAndTrailingSlash() {
        val link = Pairing.parse("https://abc.example.com/auth/connect/code123/")
        assertEquals("code123", link?.code)
        assertEquals(listOf("https://abc.example.com"), link?.urls)
    }

    @Test
    fun parsesQrJsonWithSeveralUrls() {
        val link = Pairing.parse(
            """{"code":"xyz","urls":["http://10.0.0.2:4096","https://far.example/","http://10.0.0.2:4096"]}""",
        )
        assertEquals("xyz", link?.code)
        assertEquals(
            listOf("http://10.0.0.2:4096", "https://far.example"),
            link?.urls,
        )
    }

    @Test
    fun rejectsNonPairingValues() {
        assertNull(Pairing.parse(""))
        assertNull(Pairing.parse("192.168.1.5:4096"))
        assertNull(Pairing.parse("http://192.168.1.5:4096/"))
        assertNull(Pairing.parse("http://192.168.1.5:4096/connect#abc"))
        assertNull(Pairing.parse("ftp://host/auth/connect/abc"))
        assertNull(Pairing.parse("http://host/auth/connect/"))
        assertNull(Pairing.parse("http://user:pass@host/auth/connect/abc"))
        assertNull(Pairing.parse("""{"code":"a b","urls":["http://host"]}"""))
        assertNull(Pairing.parse("""{"code":"abc","urls":[]}"""))
    }

    @Test
    fun classifiesConnections() {
        assertEquals(ConnectionKind.Local, connectionKindOf("http://127.0.0.1:4098"))
        assertEquals(ConnectionKind.Local, connectionKindOf("http://localhost:4096"))
        assertEquals(ConnectionKind.Lan, connectionKindOf("http://192.168.0.105:4096"))
        assertEquals(ConnectionKind.Lan, connectionKindOf("http://10.1.2.3:4096"))
        assertEquals(ConnectionKind.Lan, connectionKindOf("http://172.20.0.1:4096"))
        assertEquals(ConnectionKind.Lan, connectionKindOf("http://mybox.local:4096"))
        assertEquals(ConnectionKind.Remote, connectionKindOf("https://abc.opencode.tunnel"))
        assertEquals(ConnectionKind.Remote, connectionKindOf("http://8.8.8.8:4096"))
    }
}
