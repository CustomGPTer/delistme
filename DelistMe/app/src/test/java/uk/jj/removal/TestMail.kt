// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal

import com.icegreen.greenmail.user.GreenMailUser
import com.icegreen.greenmail.util.GreenMail
import com.icegreen.greenmail.util.ServerSetup
import jakarta.mail.Session
import jakarta.mail.internet.MimeMessage
import uk.jj.removal.data.Mail
import uk.jj.removal.mail.Net
import java.io.ByteArrayInputStream
import java.io.File
import java.net.ServerSocket
import java.security.KeyStore
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.Properties
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import kotlin.concurrent.thread

/** A real mail server with real TLS, on this machine only, for one address: alex@example.com. */
class TestMail {
    companion object {
        private val keys: KeyStore by lazy { makeCertificate() }
        private fun makeCertificate(): KeyStore {
            val f = File.createTempFile("test", ".p12").apply { delete(); deleteOnExit() }
            ProcessBuilder(System.getProperty("java.home") + "/bin/keytool", "-genkeypair", "-alias", "t", "-keyalg", "RSA", "-keysize", "2048", "-dname", "CN=localhost", "-ext", "SAN=dns:localhost", "-validity", "2", "-storetype", "PKCS12", "-keystore", f.path, "-storepass", "changeit", "-keypass", "changeit").redirectErrorStream(true).start().run { inputStream.readBytes(); check(waitFor() == 0) }
            return KeyStore.getInstance("PKCS12").apply { f.inputStream().use { load(it, "changeit".toCharArray()) } }
        }
    }
    lateinit var trust: SSLSocketFactory; private set
    lateinit var server: SSLContext; private set
    lateinit var user: GreenMailUser; private set
    val gm = GreenMail(arrayOf(ServerSetup(0, "localhost", "smtp"), ServerSetup(0, "localhost", "imap"))); private val fronts = mutableListOf<ServerSocket>(); var smtps = 0; private set
    var imaps = 0; private set
    /** Puts real TLS in front of the mail server. The app's side uses the same security library as Android phones. */
    private fun front(to: Int): Int {
        val ss = server.serverSocketFactory.createServerSocket(0, 20, java.net.InetAddress.getByName("localhost")); fronts += ss
        thread(isDaemon = true) { while (true) { val a = try { ss.accept() } catch (_: Exception) { break }; val b = java.net.Socket("localhost", to)
            fun pump(x: java.net.Socket, y: java.net.Socket) = thread(isDaemon = true) { try { val buf = ByteArray(8192); while (true) { val n = x.getInputStream().read(buf); if (n < 0) break; y.getOutputStream().write(buf, 0, n); y.getOutputStream().flush() } } catch (_: Exception) { }; runCatching { x.close() }; runCatching { y.close() } }
            pump(a, b); pump(b, a) } }
        return ss.localPort
    }
    private fun contexts() {
            val only = KeyStore.getInstance("PKCS12").apply { load(null, null); setCertificateEntry("t", keys.getCertificate("t")) }
            val tm = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(only) }; trust = SSLContext.getInstance("TLS").apply { init(null, tm.trustManagers, null) }.socketFactory
            val km = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(keys, "changeit".toCharArray()) }; server = SSLContext.getInstance("TLS").apply { init(km.keyManagers, null, null) }
    }
    fun start() { contexts(); Net.on = { true }; Net.tls = trust; gm.start(); smtps = front(gm.smtp.port); imaps = front(gm.imap.port); user = gm.setUser("alex@example.com", "alex@example.com", "app pass \"word\\") }
    fun stop() { fronts.forEach { runCatching { it.close() } }; gm.stop(); Net.tls = null; Net.on = { false } }
    fun box(password: String = "app pass \"word\\", host: String = "localhost") = Mail("OTHER", "alex@example.com", "alex@example.com", password, host, imaps, host, smtps, false)
    fun raw(from: String, subject: String, body: String, extra: String = "Content-Type: text/plain; charset=UTF-8\r\nContent-Transfer-Encoding: 8bit") = "From: $from\r\nTo: alex@example.com\r\nSubject: $subject\r\nDate: ${DateTimeFormatter.ofPattern("EEE, d MMM yyyy HH:mm:ss Z", Locale.ENGLISH).format(ZonedDateTime.now())}\r\nMIME-Version: 1.0\r\n$extra\r\n\r\n$body"
    fun arrive(m: String) = user.deliver(MimeMessage(Session.getInstance(Properties()), ByteArrayInputStream(m.toByteArray())))
}
