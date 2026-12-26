// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal.mail

import uk.jj.removal.data.Mail
import java.io.Closeable
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Looks for replies in the user's mailbox. Folders are opened read-only and messages are peeked at, so nothing in the
 * mailbox changes, not even "unread". Only messages that match a search are ever downloaded.
 */
internal class Imap(m: Mail) : Closeable {
    private val w = Wire(m.imapHost, m.imapPort, false); private var n = 0
    private class Line(val text: String, val data: List<ByteArray>)

    init {
        try {
            if (!w.line().startsWith("* OK", true)) throw MailError(MailError.Why.OTHER, "Unexpected greeting")
            // Apple's incoming server expects the name without "@icloud.com". Its outgoing server wants the whole address.
            val names = if (m.provider == Provider.ICLOUD.name) listOf(m.user.substringBefore('@'), m.user) else listOf(m.user)
            for ((i, u) in names.withIndex()) try { run("LOGIN ${quote(u)} ${quote(m.password)}"); break } catch (e: MailError) { if (e.why != MailError.Why.REFUSED) throw e; if (i == names.lastIndex) throw MailError(MailError.Why.SIGN_IN, e.message.orEmpty()) }
        } catch (e: Throwable) { w.close(); throw e }
    }

    /** Runs one command and returns the server's untagged lines, with any attached blocks of data. */
    private fun run(command: String): List<Line> {
        Net.check(); val tag = "A${++n}"; w.send("$tag $command"); val out = mutableListOf<Line>(); var total = 0L
        while (true) {
            val text = StringBuilder(); val data = mutableListOf<ByteArray>()
            while (true) {
                val l = w.line(); text.append(l); val size = BLOCK.find(l)?.groupValues?.get(1)?.toIntOrNull() ?: break
                total += size; if (size > LIMIT + 4096 || total > 40_000_000) throw MailError(MailError.Why.OTHER, "The server sent too much"); data += w.bytes(size); text.append(' ')
            }
            val t = text.toString()
            if (t.startsWith("$tag ")) { if (!t.startsWith("$tag OK", true)) throw MailError(MailError.Why.REFUSED, t.drop(tag.length + 1).take(200)); return out }
            out += Line(t, data); if (out.size > 20_000) throw MailError(MailError.Why.OTHER, "The server sent too much")
        }
    }

    /** The spam folder's name, if there is one. Replies from firms often land there. */
    fun spam(): String? {
        val all = run("LIST \"\" \"*\"").mapNotNull { l -> FOLDER.find(l.text)?.let { it.groupValues[1] to (l.data.firstOrNull()?.toString(Charsets.UTF_8) ?: unquote(it.groupValues[2])) } }
        return (all.firstOrNull { "\\junk" in it.first.lowercase() } ?: all.firstOrNull { it.second.substringAfterLast('/').lowercase() in setOf("junk", "spam", "bulk", "bulk mail", "junk mail", "junk e-mail", "spamverdacht") })?.second
    }

    /** Opens a folder read-only. Returns its version number, which makes message numbers unique over time. */
    fun open(folder: String): Long = run("EXAMINE ${quote(folder)}").firstNotNullOfOrNull { Regex("UIDVALIDITY (\\d+)", RegexOption.IGNORE_CASE).find(it.text)?.groupValues?.get(1)?.toLong() } ?: 0L

    /** Messages since a day that quote the user's reference, then any others from the firm, newest first in each. That way a firm's adverts can't crowd out its answer. Two plain searches, as some providers can't handle one with several parts. */
    fun search(since: LocalDate, ref: String, from: String?): List<Long> {
        fun look(what: String) = run("UID SEARCH SINCE ${DAY.format(since)} $what").filter { it.text.startsWith("* SEARCH", true) }.flatMap { l -> l.text.drop(8).trim().split(' ').mapNotNull { it.toLongOrNull() } }
        val theirs = if (from != null) look("FROM ${quote(from)}") else emptyList()
        // A provider that won't search inside messages still finds everything the firm sent from its own address.
        val quoted = try { look("OR SUBJECT ${quote(ref)} BODY ${quote(ref)}") } catch (e: MailError) { if (e.why == MailError.Why.REFUSED && from != null) emptyList() else throw e }
        return (quoted.sortedDescending() + theirs.sortedDescending()).distinct()
    }

    /** One message, without marking it as read. Long ones are cut, which only ever loses the end of an attachment. */
    fun fetch(uid: Long): ByteArray? = run("UID FETCH $uid (UID BODY.PEEK[]<0.$LIMIT>)").firstOrNull { it.data.isNotEmpty() }?.data?.maxByOrNull { it.size }

    override fun close() { runCatching { w.send("Z LOGOUT") }; w.close() }

    companion object {
        const val LIMIT = 400_000
        private val BLOCK = Regex("\\{(\\d{1,9})\\+?\\}$"); private val FOLDER = Regex("^\\* LIST \\(([^)]*)\\) (?:\"[^\"]*\"|NIL) (.*)$", RegexOption.IGNORE_CASE); private val DAY = DateTimeFormatter.ofPattern("d-MMM-yyyy", Locale.ENGLISH)
        fun quote(s: String): String { require(s.none { it.code < 32 || it.code > 126 }) { "Only plain characters are allowed" }; return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"" }
        private fun unquote(s: String) = if (s.startsWith('"')) s.trim().removeSurrounding("\"").replace("\\\"", "\"").replace("\\\\", "\\") else s.trim()
    }
}
