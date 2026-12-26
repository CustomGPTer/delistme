// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal.mail

import uk.jj.removal.data.Mail
import uk.jj.removal.letters.Letter
import java.io.Closeable
import java.security.SecureRandom
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.Locale

/** Sends letters through the user's own email provider. */
internal class Smtp(private val m: Mail) : Closeable {
    private val w = Wire(m.smtpHost, m.smtpPort, m.startTls)

    init {
        try {
            reply(220); var caps = hello()
            if (m.startTls) { if (caps.none { it.equals("STARTTLS", true) }) throw MailError(MailError.Why.NOT_SAFE, "The server offers no secure connection"); w.send("STARTTLS"); reply(220); w.upgrade(); caps = hello() }
            signIn(caps)
        } catch (e: Throwable) { w.close(); throw e }
    }
    // The phone's name and address are never given away in the greeting.
    private fun hello(): List<String> { w.send("EHLO [127.0.0.1]"); return reply(250).drop(1) }
    private fun b64(s: String) = Base64.getEncoder().encodeToString(s.toByteArray(Charsets.UTF_8))
    private fun signIn(caps: List<String>) {
        val auth = caps.firstOrNull { it.startsWith("AUTH", true) }.orEmpty().uppercase().split(' ', '=')
        try {
            if ("LOGIN" in auth && "PLAIN" !in auth) { w.send("AUTH LOGIN"); reply(334); w.send(b64(m.user)); reply(334); w.send(b64(m.password)); reply(235) } else { w.send("AUTH PLAIN " + b64("\u0000${m.user}\u0000${m.password}")); reply(235) }
        } catch (e: MailError) { throw if (e.why == MailError.Why.REFUSED) MailError(MailError.Why.SIGN_IN, e.message.orEmpty()) else e }
    }

    /** Returns only once the provider has accepted the letter. */
    fun send(name: String, l: Letter) {
        require(ADDRESS.matches(l.to) && ADDRESS.matches(m.address)) { "Not an email address" }; Net.check()
        try { w.send("MAIL FROM:<${m.address}>"); reply(250); w.send("RCPT TO:<${l.to}>"); reply(250); w.send("DATA"); reply(354) } catch (e: MailError) { if (e.why == MailError.Why.REFUSED) runCatching { w.send("RSET"); reply(250) }; throw e }
        w.raw(compose(m.address, name, l).lines().joinToString("\r\n") { if (it.startsWith(".")) ".$it" else it }.toByteArray(Charsets.US_ASCII)); w.raw("\r\n.\r\n".toByteArray()); reply(250)
    }

    /** Reads one reply, which may run over several lines, and checks its code. */
    private fun reply(want: Int): List<String> {
        val out = mutableListOf<String>()
        while (true) { val l = w.line(); if (l.length < 3 || !l.take(3).all { it.isDigit() }) throw MailError(MailError.Why.OTHER, "Unexpected answer"); out += l.drop(4); if (l.getOrNull(3) != '-') { val code = l.take(3).toInt(); if (code / 10 != want / 10) throw MailError(MailError.Why.REFUSED, "$code ${l.drop(4)}".take(200)); return out } }
    }
    override fun close() { runCatching { w.send("QUIT") }; w.close() }

    companion object {
        val ADDRESS = Regex("[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
        private val random = SecureRandom()

        /** The whole message, using only ASCII. Nothing about the phone or the app is included. */
        internal fun compose(from: String, name: String, l: Letter, now: ZonedDateTime = ZonedDateTime.now(ZoneOffset.UTC)): String {
            val id = ByteArray(16).also { random.nextBytes(it) }.joinToString("") { "%02x".format(it) }
            return listOf(
                "From: ${word(name)} <$from>", "To: ${l.to}", "Subject: ${word(l.subject)}", "Date: " + DateTimeFormatter.ofPattern("EEE, d MMM yyyy HH:mm:ss Z", Locale.ENGLISH).format(now), "Message-ID: <$id@${from.substringAfter('@')}>",
                "MIME-Version: 1.0", "Content-Type: text/plain; charset=UTF-8", "Content-Transfer-Encoding: quoted-printable", "", quoted(l.body),
            ).joinToString("\n")
        }
        /** Header text, encoded when it holds anything but plain letters. Line breaks can't get through. */
        internal fun word(s: String): String {
            val t = s.replace(Regex("[\\r\\n\\t]+"), " ").trim(); if (t.all { it.code in 32..126 } && t.none { it in "\"\\<>@,;" } && t.length < 60 && "=?" !in t) return t
            val parts = mutableListOf<String>(); var part = StringBuilder(); var i = 0
            while (i < t.length) { val c = t.codePointAt(i); val u = String(Character.toChars(c)); if ((part.toString() + u).toByteArray().size > 42) { parts += part.toString(); part = StringBuilder() }; part.append(u); i += u.length }
            parts += part.toString(); return parts.joinToString("\n ") { "=?UTF-8?B?" + Base64.getEncoder().encodeToString(it.toByteArray()) + "?=" }
        }
        internal fun quoted(s: String): String = s.replace("\r\n", "\n").split('\n').joinToString("\n") { line ->
            val out = StringBuilder(); var width = 0; val b = line.toByteArray(Charsets.UTF_8)
            b.forEachIndexed { i, x -> val c = x.toInt() and 0xff; val e = if (c in 33..126 && c != 61 || c == 32 && i < b.lastIndex) c.toChar().toString() else "=%02X".format(c); if (width + e.length > 75) { out.append("=\n"); width = 0 }; out.append(e); width += e.length }
            out.toString()
        }
    }
}
