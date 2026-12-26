// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal.mail

import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Base64

/** An email reduced to what the app needs. Pictures, links and attachments are never opened or loaded. */
data class Message(val from: String, val subject: String, val day: LocalDate?, val text: String, val attachments: Boolean)

/** Reads raw email safely: every step has a limit, and damaged messages give what can be read rather than an error. */
object Mime {
    private class Part(val head: Map<String, String>, val body: ByteArray)

    fun read(raw: ByteArray): Message {
        val p = part(raw); val found = StringBuilder(); val html = StringBuilder(); var files = false; var seen = 0
        fun walk(x: Part, depth: Int) {
            if (++seen > 60 || depth > 8) return
            val type = x.head["content-type"].orEmpty().ifBlank { "text/plain" }; val kind = type.substringBefore(';').trim().lowercase(); val attached = x.head["content-disposition"].orEmpty().trim().startsWith("attachment", true)
            when {
                kind.startsWith("multipart/") -> pieces(x.body, param(type, "boundary") ?: return).forEach { walk(part(it), depth + 1) }
                attached || !kind.startsWith("text/") -> files = files || kind != "application/pgp-signature" && kind != "application/pkcs7-signature" && !(kind.startsWith("image/") && !attached)
                kind == "text/html" -> html.append(plain(words(x, type))).append('\n')
                kind == "text/plain" -> found.append(words(x, type)).append('\n')
            }
        }
        walk(p, 0); val text = (if (found.isNotBlank()) found else html).toString().replace("\r\n", "\n").replace('\u0000', ' ').replace(Regex("[\\u200B-\\u200F\\u202A-\\u202E\\u2060-\\u2069\\uFEFF]"), "").replace(Regex("\\n{3,}"), "\n\n").trim().take(40_000)
        return Message(address(p.head["from"].orEmpty()), header(p.head["subject"].orEmpty()).take(300), date(p.head["date"]), text, files)
    }

    private fun part(b: ByteArray): Part {
        var end = b.size; var next = b.size; var i = 0
        while (i < b.size - 1) { if (b[i] == LF && b[i + 1] == LF) { end = i; next = i + 2; break }; if (b[i] == LF && b[i + 1] == CR && i + 2 < b.size && b[i + 2] == LF) { end = i; next = i + 3; break }; i++ }
        if (b.isNotEmpty() && (b[0] == LF || b[0] == CR)) { end = 0; next = if (b[0] == CR) 2 else 1 }
        val head = LinkedHashMap<String, String>(); val lines = String(b, 0, minOf(end, 60_000), Charsets.UTF_8).replace("\r", "").replace(Regex("\\n[ \\t]+"), " ").split('\n')
        for (l in lines) { val c = l.indexOf(':'); if (c > 0) head.putIfAbsent(l.substring(0, c).trim().lowercase(), l.substring(c + 1).trim()) }
        return Part(head, b.copyOfRange(minOf(next, b.size), b.size))
    }
    private fun pieces(b: ByteArray, boundary: String): List<ByteArray> {
        val out = mutableListOf<ByteArray>(); val mark = "--$boundary"; var start = -1; var at = 0
        while (at < b.size && out.size < 60) {
            var e = at; while (e < b.size && b[e] != LF) e++
            val len = e - at
            if (len in mark.length..mark.length + 80 && String(b, at, mark.length, Charsets.ISO_8859_1) == mark) { if (start >= 0) out += b.copyOfRange(start, at); if (String(b, at + mark.length, minOf(2, len - mark.length), Charsets.ISO_8859_1) == "--") return out; start = minOf(e + 1, b.size) }
            at = e + 1
        }
        if (start in 0 until b.size) out += b.copyOfRange(start, b.size); return out
    }
    private fun param(v: String, name: String) = Regex("(?:^|;)\\s*" + Regex.escape(name) + "\\s*=\\s*(?:\"([^\"]*)\"|([^;\\s]+))", RegexOption.IGNORE_CASE).find(v)?.let { m -> m.groupValues[1].ifEmpty { m.groupValues[2] } }?.takeIf { it.isNotEmpty() }
    private fun charset(name: String?): Charset = try { Charset.forName(name?.trim()?.trim('\'', '"') ?: "UTF-8") } catch (_: Exception) { Charsets.UTF_8 }
    private fun words(p: Part, type: String): String {
        val b = when (p.head["content-transfer-encoding"].orEmpty().trim().lowercase()) { "base64" -> unbase(p.body); "quoted-printable" -> unquote(p.body); else -> p.body }
        val cs = param(type, "charset"); return String(b, if (cs == null || cs.equals("us-ascii", true)) Charsets.UTF_8 else charset(cs))
    }
    private fun unbase(b: ByteArray): ByteArray {
        val clean = ByteArrayOutputStream(b.size); for (x in b) { val c = x.toInt().toChar(); if (c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9' || c == '+' || c == '/') clean.write(x.toInt()) }
        val s = clean.toByteArray(); return try { Base64.getDecoder().decode(if (s.size % 4 == 1) s.copyOf(s.size - 1) else s) } catch (_: IllegalArgumentException) { ByteArray(0) }
    }
    private fun hex(b: Byte) = Character.digit(b.toInt().toChar(), 16)
    private fun unquote(b: ByteArray, header: Boolean = false): ByteArray {
        val out = ByteArrayOutputStream(b.size); var i = 0
        while (i < b.size) {
            val c = b[i]
            if (c == EQ && i + 2 < b.size && b[i + 1] == CR && b[i + 2] == LF) { i += 3; continue }; if (c == EQ && i + 1 < b.size && b[i + 1] == LF) { i += 2; continue }
            if (c == EQ && i + 2 < b.size && hex(b[i + 1]) >= 0 && hex(b[i + 2]) >= 0) { out.write(hex(b[i + 1]) * 16 + hex(b[i + 2])); i += 3; continue }
            out.write(if (header && c == '_'.code.toByte()) 32 else c.toInt()); i++
        }
        return out.toByteArray()
    }
    /** Turns "=?UTF-8?B?...?=" back into words. Neighbouring pieces are joined before decoding, in case one splits a letter. */
    internal fun header(s: String): String {
        val rx = Regex("=\\?([^?\\s]{1,40})\\?([bBqQ])\\?([^?\\s]*)\\?="); val t = s.replace(Regex("(\\?=)\\s+(=\\?)"), "$1$2"); val out = StringBuilder(); var at = 0; var pending = ByteArrayOutputStream(); var cs = ""
        fun flush() { if (pending.size() > 0) { out.append(String(pending.toByteArray(), charset(cs))); pending = ByteArrayOutputStream() } }
        for (m in rx.findAll(t)) {
            if (m.range.first > at) { flush(); out.append(t, at, m.range.first) }; val name = m.groupValues[1].substringBefore('*'); if (name != cs) flush(); cs = name; val b = m.groupValues[3].toByteArray(Charsets.ISO_8859_1)
            pending.write(if (m.groupValues[2].equals("b", true)) unbase(b) else unquote(b, true)); at = m.range.last + 1
        }
        flush(); out.append(t.substring(at)); return out.toString().replace(Regex("[\\r\\n\\t\\u0000]+"), " ").trim()
    }
    /** The real address, not the display name, which anyone can set to anything. */
    internal fun address(from: String): String = (Regex("<([^<>\\s]+@[^<>\\s]+)>\\s*$").find(from)?.groupValues?.get(1) ?: Regex("[^\\s<>\",;]+@[^\\s<>\",;]+").findAll(from).lastOrNull()?.value).orEmpty().lowercase().take(200)
    private fun date(s: String?): LocalDate? = s?.let { d -> try { ZonedDateTime.parse(d.replace(Regex("\\s*\\([^)]*\\)"), "").replace(Regex("\\s+"), " ").trim().replace(Regex(" (?:UTC|UT|Z)$"), " GMT"), DateTimeFormatter.RFC_1123_DATE_TIME).withZoneSameInstant(ZoneId.systemDefault()).toLocalDate() } catch (_: Exception) { null } }

    private val ENTITY = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ", "pound" to "£", "euro" to "€", "rsquo" to "’", "lsquo" to "‘", "rdquo" to "”", "ldquo" to "“", "ndash" to "–", "mdash" to "—", "hellip" to "…", "copy" to "©", "reg" to "®", "bull" to "•",
        "auml" to "ä", "ouml" to "ö", "uuml" to "ü", "Auml" to "Ä", "Ouml" to "Ö", "Uuml" to "Ü", "szlig" to "ß", "eacute" to "é", "egrave" to "è", "agrave" to "à", "ccedil" to "ç", "ntilde" to "ñ", "ograve" to "ò", "ugrave" to "ù", "igrave" to "ì", "ecirc" to "ê", "aacute" to "á", "iacute" to "í", "oacute" to "ó", "uacute" to "ú")

    /** Web-page text without the page: tags, styles and scripts are dropped, and nothing is ever run or fetched. */
    internal fun plain(html: String): String {
        val out = StringBuilder(); var i = 0; var quote = 0; val h = html.take(600_000)
        while (i < h.length) {
            val c = h[i]
            if (c == '<') {
                if (h.startsWith("<!--", i)) { i = h.indexOf("-->", i).let { if (it < 0) h.length else it + 3 }; continue }
                val end = h.indexOf('>', i).let { if (it < 0) h.length else it }; val tag = h.substring(i + 1, minOf(end, i + 40)).lowercase(); val close = tag.startsWith("/"); val name = tag.trimStart('/').takeWhile { it.isLetterOrDigit() }; i = end + 1
                when (name) {
                    "script", "style", "head", "title" -> if (!close) i = h.indexOf("</$name", i, true).let { if (it < 0) h.length else it }
                    // The user's own letter, quoted underneath.
                    "blockquote" -> { quote = if (close) maxOf(0, quote - 1) else quote + 1; out.append('\n') }
                    "br", "p", "div", "tr", "li", "table", "ul", "ol", "h1", "h2", "h3", "h4", "hr" -> if (quote == 0) { out.append('\n'); if (name == "p" || name.length == 2 && name[0] == 'h' && name[1].isDigit()) out.append('\n') }
                    "td", "th" -> if (quote == 0) out.append(' ')
                }
                continue
            }
            if (quote > 0) { i++; continue }
            if (c == '&') { val e = h.indexOf(';', i); if (e in i + 1..i + 10) { val k = h.substring(i + 1, e); val v = if (k.startsWith("#x", true)) k.drop(2).toIntOrNull(16)?.let(::point) else if (k.startsWith("#")) k.drop(1).toIntOrNull()?.let(::point) else ENTITY[k]; if (v != null) { out.append(v); i = e + 1; continue } } }
            out.append(if (c == '\n' || c == '\r' || c == '\t') ' ' else c); i++
        }
        return out.lines().joinToString("\n") { it.replace(Regex("[ \\u00a0]+"), " ").trim() }.replace(Regex("\\n{3,}"), "\n\n").trim()
    }
    private fun point(c: Int): String? = if (c in 32..0x10FFFF && c !in 0xD800..0xDFFF) String(Character.toChars(c)) else null
    private const val LF: Byte = 10; private const val CR: Byte = 13; private const val EQ: Byte = 61
}
