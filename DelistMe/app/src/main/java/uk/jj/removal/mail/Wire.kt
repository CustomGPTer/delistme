// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal.mail

import java.io.BufferedInputStream
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.IDN
import java.net.InetSocketAddress
import java.net.Socket
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/** Why a mailbox couldn't be used, in terms the screens can explain. */
class MailError(val why: Why, detail: String = "", cause: Throwable? = null) : IOException(detail, cause) {
    enum class Why { OFFLINE, SWITCHED_OFF, SIGN_IN, REFUSED, NOT_SAFE, OTHER }
}

/**
 * The only place in the app that opens a connection. It refuses unless the user's internet switch is on, and it only
 * ever talks to the user's own email provider, over TLS, with the provider's certificate and name checked.
 */
object Net {
    @Volatile var on: () -> Boolean = { false }
    /** Swapped only by the tests, to trust their own mail server. */
    @Volatile internal var tls: SSLSocketFactory? = null

    /** Asked before each letter and each question to the server, so turning the switch off also stops work that's under way. */
    fun check() { if (!on()) throw MailError(MailError.Why.SWITCHED_OFF, "The internet switch is off") }
    fun connect(host: String, port: Int): Socket {
        check()
        return try { Socket().apply { tcpNoDelay = true; soTimeout = 45_000; connect(InetSocketAddress(host, port), 20_000) } } catch (e: IOException) { throw MailError(MailError.Why.OFFLINE, "No connection to $host", e) }
    }
    /** An address as mail servers write it, where "müller.de" is "xn--mller-kva.de". Null if it can't be written that way. */
    fun plain(a: String): String? = try { (if ('@' in a) a else IDN.toASCII(a, IDN.ALLOW_UNASSIGNED)).takeIf { x -> x.isNotEmpty() && x.all { it.code in 33..126 } } } catch (_: IllegalArgumentException) { null }
    fun secure(s: Socket, host: String, port: Int): SSLSocket {
        val f = tls ?: SSLSocketFactory.getDefault() as SSLSocketFactory
        try {
            return (f.createSocket(s, host, port, true) as SSLSocket).apply {
                sslParameters = sslParameters.apply { endpointIdentificationAlgorithm = "HTTPS" }
                enabledProtocols = supportedProtocols.filter { it == "TLSv1.2" || it == "TLSv1.3" }.toTypedArray(); startHandshake()
            }
        } catch (e: IOException) { runCatching { s.close() }; throw MailError(MailError.Why.NOT_SAFE, "The secure connection to $host failed", e) }
    }
}

/** A line-based conversation with a mail server. */
internal class Wire(private val host: String, private val port: Int, startTls: Boolean) : Closeable {
    private var socket: Socket = Net.connect(host, port); private lateinit var input: InputStream; private lateinit var output: OutputStream

    init { try { if (!startTls) socket = Net.secure(socket, host, port); streams() } catch (e: Throwable) { runCatching { socket.close() }; throw e } }
    private fun streams() { input = BufferedInputStream(socket.getInputStream(), 16_384); output = socket.getOutputStream() }

    /** Moves an open connection to TLS. Anything the server sent early is an attack, not a greeting. */
    fun upgrade() { if (input.available() > 0) throw MailError(MailError.Why.NOT_SAFE, "Unexpected data before the secure connection"); socket = Net.secure(socket, host, port); streams() }

    fun send(line: String) { require('\r' !in line && '\n' !in line); io { output.write((line + "\r\n").toByteArray(Charsets.UTF_8)); output.flush() } }
    fun raw(b: ByteArray) = io { output.write(b); output.flush() }
    fun line(): String = io {
        val b = java.io.ByteArrayOutputStream(120)
        while (true) { val c = input.read(); if (c < 0) throw IOException("The server closed the connection"); if (c == 10) break; if (b.size() > 200_000) throw IOException("The server sent too much"); if (c != 13) b.write(c) }
        String(b.toByteArray(), Charsets.ISO_8859_1)
    }
    fun bytes(n: Int): ByteArray = io { val b = ByteArray(n); var at = 0; while (at < n) { val r = input.read(b, at, n - at); if (r < 0) throw IOException("The server closed the connection"); at += r }; b }
    private inline fun <T> io(f: () -> T): T = try { f() } catch (e: MailError) { throw e } catch (e: IOException) { throw MailError(MailError.Why.OFFLINE, e.message.orEmpty(), e) }
    override fun close() { runCatching { socket.close() } }
}
