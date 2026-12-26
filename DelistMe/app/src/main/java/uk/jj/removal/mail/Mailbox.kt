// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal.mail

import uk.jj.removal.data.*
import uk.jj.removal.letters.Letter
import uk.jj.removal.letters.ReplyReader
import java.time.LocalDate

/** Email providers that offer app passwords. [steps] names the guide shown to the user. */
enum class Provider(val title: String, val imap: String, val smtp: String, val port: Int, val startTls: Boolean, val page: String, val domains: Set<String>) {
    GMAIL("Gmail", "imap.gmail.com", "smtp.gmail.com", 465, false, "https://myaccount.google.com/apppasswords", setOf("gmail.com", "googlemail.com")),
    YAHOO("Yahoo Mail", "imap.mail.yahoo.com", "smtp.mail.yahoo.com", 465, false, "https://login.yahoo.com/account/security", setOf("yahoo.com", "yahoo.co.uk", "yahoo.de", "yahoo.fr", "yahoo.it", "yahoo.es", "ymail.com", "rocketmail.com")),
    ICLOUD("iCloud Mail", "imap.mail.me.com", "smtp.mail.me.com", 587, true, "https://account.apple.com/", setOf("icloud.com", "me.com", "mac.com")),
    VIRGIN("Virgin Media", "imap.virginmedia.com", "smtp.virginmedia.com", 465, false, "https://www.virginmedia.com/help/broadband/manage-email-settings", setOf("virginmedia.com", "ntlworld.com", "blueyonder.co.uk", "virgin.net")),
    AOL("AOL Mail", "imap.aol.com", "smtp.aol.com", 465, false, "https://login.aol.com/account/security", setOf("aol.com", "aol.co.uk")),
    FASTMAIL("Fastmail", "imap.fastmail.com", "smtp.fastmail.com", 465, false, "https://app.fastmail.com/settings/security", setOf("fastmail.com", "fastmail.co.uk")),
    OTHER("Another provider", "", "", 465, false, "", emptySet());

    fun mail(address: String, password: String): Mail = address.trim().let { a -> Mail(name, a, a, if (this == OTHER) password else password.filterNot { it.isWhitespace() }, imap, 993, smtp, port, startTls) }

    companion object {
        /** Microsoft no longer accepts app passwords, so these use the email app instead. */
        private val MICROSOFT = setOf("outlook.com", "hotmail.com", "hotmail.co.uk", "live.com", "live.co.uk", "msn.com", "outlook.fr", "outlook.de", "outlook.es", "outlook.it", "hotmail.fr", "hotmail.de", "hotmail.es", "hotmail.it")
        private fun domain(address: String) = address.substringAfter('@', "").trim().lowercase()
        fun microsoft(address: String) = domain(address) in MICROSOFT
        fun of(address: String): Provider? = domain(address).let { d -> entries.firstOrNull { d in it.domains } }
    }
}

/** Everything the app does with the user's mailbox. All of it runs only when they've switched it on. */
object Mailbox {
    /** Signs in to both sides, so a wrong password is caught before anything is saved. */
    fun test(m: Mail) { Imap(m).use { it.open("INBOX") }; Smtp(m).use { } }

    /** Sends letters one at a time. [sent] is called only after the provider has accepted each one. A refused address doesn't stop the rest. */
    fun send(m: Mail, name: String, letters: List<Pair<String, Letter>>, sent: (String) -> Unit, failed: (String, MailError) -> Unit) {
        val left = ArrayDeque(letters); var again = true
        while (left.isNotEmpty()) {
            val smtp = try { Smtp(m) } catch (e: MailError) { left.forEach { failed(it.first, e) }; return }
            smtp.use {
                while (left.isNotEmpty()) {
                    val (id, l) = left.first()
                    try { it.send(name, l); left.removeFirst(); sent(id); again = true } catch (e: MailError) {
                        if (e.why == MailError.Why.REFUSED) { left.removeFirst(); failed(id, e); continue }
                        // A dropped line may have come after the letter was accepted. Sending it twice is worse than asking the user to check.
                        left.removeFirst(); failed(id, e); if (!again) { left.forEach { x -> failed(x.first, e) }; return }; again = false; break
                    } catch (e: IllegalArgumentException) { left.removeFirst(); failed(id, MailError(MailError.Why.REFUSED, "Not an email address")) }
                }
            }
        }
    }

    /** The part of a web or email address that belongs to the firm, such as "experian.com" for "uk.experian.com". */
    internal fun site(host: String): String { val p = host.lowercase().removePrefix("www.").split('.'); return p.takeLast(if (p.size > 2 && p.last().length == 2 && p[p.size - 2] in setOf("co", "org", "com", "gov", "ac", "net", "ltd", "plc")) 3 else 2).joinToString(".") }
    private val SHARED = setOf("gmail.com", "googlemail.com", "outlook.com", "hotmail.com", "yahoo.com", "icloud.com", "aol.com")
    internal fun sender(f: Firm): String? { val m = f.email?.lowercase(); return (if (m != null) site(m.substringAfter('@')).let { if (it in SHARED) m else it } else f.form?.removePrefix("https://")?.substringBefore('/')?.let(::site))?.let(Net::plain) }
    /** Whether an address really belongs to the firm. */
    fun belongs(from: String, f: Firm): Boolean = sender(f)?.let { d -> if ('@' in d) from == d else from.substringAfter('@').let { it == d || it.endsWith(".$d") } } == true

    /** Looks in the inbox and spam folder for replies to open requests. Nothing else is downloaded. */
    fun find(m: Mail, s: AppState, firms: List<Firm>): List<Found> {
        val open = s.requests.values.filter { it.open }; if (open.isEmpty()) return emptyList()
        // The date in an email is only the sender's word for it, so it's kept between the letter and today.
        val known = s.handled + s.found.map { it.id }; val out = LinkedHashMap<String, Found>(); val today = LocalDate.now()
        Imap(m).use { box ->
            val folders = listOfNotNull("INBOX" to false, runCatching { box.spam() }.getOrNull()?.let { it to true })
            for ((name, spam) in folders) {
                val version = try { box.open(name) } catch (e: MailError) { if (spam && e.why == MailError.Why.REFUSED) continue else throw e }
                for (r in open) {
                    val f = firms.firstOrNull { it.id == r.firm } ?: continue
                    for (uid in box.search(r.sent, r.ref, sender(f)).take(20)) {
                        val id = "${if (spam) "s" else "i"}$version-$uid"; if (id in known || id in out) continue
                        val msg = Mime.read(box.fetch(uid) ?: continue); if (msg.from == m.address.lowercase()) continue
                        fun quotes(x: Request) = x.ref in msg.subject || x.ref in msg.text
                        // Firms in the same group share an address, so a message that quotes another request belongs to that one.
                        val sure = quotes(r); if (!sure && s.requests.values.any { it.firm != r.firm && quotes(it) }) continue; val own = ReplyReader.read(msg.text, r, f, firms, s.profile)
                        // Without the reference, only a message that reads like an answer counts, so a firm's adverts are left alone.
                        if (!sure && !(belongs(msg.from, f) && own.guess != null && ReplyReader.aboutData(msg.subject + "\n" + msg.text))) continue
                        out[id] = Found(id, r.firm, msg.from, (msg.day ?: today).coerceIn(r.sent, maxOf(r.sent, today)), msg.subject, msg.text, spam, sure, msg.attachments)
                    }
                }
            }
        }
        return out.values.toList()
    }
}
