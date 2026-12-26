// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal

import com.icegreen.greenmail.util.GreenMail
import com.icegreen.greenmail.util.ServerSetup
import jakarta.mail.Flags
import jakarta.mail.Session
import jakarta.mail.internet.MimeMessage
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uk.jj.removal.data.*
import uk.jj.removal.letters.Letter
import uk.jj.removal.letters.Letters
import uk.jj.removal.mail.*
import java.io.ByteArrayInputStream
import java.io.File
import java.net.ServerSocket
import java.security.KeyStore
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.Properties
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import kotlin.concurrent.thread

/** The mailbox code against a real mail server, over real TLS, on this machine only. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class MailTest {
    private val t = TestMail(); private val gm get() = t.gm; private val user get() = t.user
    private val firms = Codec.firms(File("src/main/assets/firms.json").readText()); private val today = LocalDate.now()
    private fun firm(id: String) = firms.first { it.id == id }
    private fun box(password: String = "app pass \"word\\", host: String = "localhost") = t.box(password, host)

    @Before fun start() = t.start()
    @After fun stop() = t.stop()

    private fun why(f: () -> Unit): MailError.Why = try { f(); fail("no error"); throw AssertionError() } catch (e: MailError) { e.why }
    private fun raw(from: String, subject: String, body: String) = t.raw(from, subject, body)
    private fun raw(from: String, subject: String, body: String, extra: String) = t.raw(from, subject, body, extra)
    private fun arrive(m: String) = t.arrive(m)
    private fun req(id: String, ref: String, days: Long = 5) = Request(id, today.minusDays(days), Rules.dueDate(today.minusDays(days)), ref, setOf(Detail.NAME))
    private fun state(vararg r: Request) = AppState(ALEX, true, requests = r.associateBy { it.firm }, online = true)

    @Test fun signsInAndNoticesAWrongPassword() { Mailbox.test(box()); assertEquals(MailError.Why.SIGN_IN, why { Mailbox.test(box("wrong")) }) }
    @Test fun nothingConnectsWithTheSwitchOff() { Net.on = { false }; assertEquals(MailError.Why.SWITCHED_OFF, why { Mailbox.test(box()) }) }
    /** A server that can't prove who it is never sees the address or password. */
    @Test fun strangersAreRefused() {
        assertEquals("wrong name", MailError.Why.NOT_SAFE, why { Mailbox.test(box(host = "127.0.0.1")) })
        Net.tls = null; assertEquals("unknown certificate", MailError.Why.NOT_SAFE, why { Mailbox.test(box()) })
    }
    @Test fun nobodyAnsweringIsOffline() { val p = ServerSocket(0).use { it.localPort }; assertEquals(MailError.Why.OFFLINE, why { Mailbox.test(box().copy(imapPort = p)) }) }

    @Test fun lettersArriveExactlyAsShown() {
        val me = ALEX.copy(first = "Zoë", last = "O’Example-Łuk", countries = setOf("GB", "DE")); val letters = listOf("caci", "acxiom_de").mapNotNull { id -> firms.firstOrNull { it.id == id } }.ifEmpty { listOf(firm("caci")) }.map { it.id to Letters.write(it, me, setOf(Detail.NAME, Detail.ADDRESS, Detail.EMAIL), "DR-7KQ2MX") } + ("x" to Letter("someone@example.org", "Dots", ".\n..hidden\n.\nEnd = done " + "long word ".repeat(40) + "\n€ ✓"))
        val sent = mutableListOf<String>(); Mailbox.send(box(), me.fullName, letters, { sent += it }, { id, e -> fail("$id ${e.message}") }); assertEquals(letters.map { it.first }, sent)
        val got = gm.receivedMessages; assertEquals(letters.size, got.size)
        letters.zip(got).forEach { (l, m) ->
            assertEquals(l.second.subject, m.subject); assertEquals(l.second.body.trimEnd(), (m.content as String).replace("\r\n", "\n").trimEnd()); assertEquals(l.second.to, m.allRecipients.single().toString())
            val f = m.from.single() as jakarta.mail.internet.InternetAddress; assertEquals("alex@example.com", f.address); assertEquals("Zoë O’Example-Łuk", f.personal)
            // Nothing says which app or phone sent it.
            val heads = m.allHeaders.toList().map { it.name.lowercase() }; assertTrue(heads.toString(), heads.none { it.startsWith("x-") || it == "user-agent" }); assertFalse(m.allHeaderLines.toList().any { "delist" in it.lowercase() || "android" in it.lowercase() })
        }
    }
    @Test fun oneBadAddressDoesNotStopTheRest() {
        val bad = mutableListOf<Pair<String, MailError.Why>>(); val ok = mutableListOf<String>(); val l = Letter("a@example.org", "S", "B")
        Mailbox.send(box(), "Alex", listOf("1" to l, "2" to l.copy(to = "a@example.org>\r\nRCPT TO:<b@evil.example"), "3" to l), { ok += it }, { id, e -> bad += id to e.why }); assertEquals(listOf("1", "3"), ok); assertEquals(listOf("2" to MailError.Why.REFUSED), bad); assertEquals(2, gm.receivedMessages.size)
    }
    @Test fun headersCannotBeSmuggledIn() { val m = Smtp.compose("a@example.com", "Alex\r\nBcc: b@evil.example", Letter("c@example.org", "Hi\r\nBcc: b@evil.example", "x")); assertTrue(m.substringBefore("\n\n").lines().none { it.startsWith("Bcc", true) }) }

    @Test fun findsRepliesAndLeavesTheMailboxAlone() {
        val f = firm("caci"); val at = f.email!!.substringAfter('@')
        arrive(raw("CACI <privacy@$at>", "RE: Delete my data (DR-AAAAAA)", "Dear Alex,\r\n\r\nWe have deleted your personal data."))
        arrive(raw("News <news@example.net>", "Big sale", "Buy now")); arrive(raw("CACI <news@$at>", "Our spring webinar", "Join us for our spring webinar on location planning."))
        arrive(raw("Friend <f@example.net>", "Hello", "About DR-ZZZZZZ which isn't mine"))
        val s = state(req("caci", "DR-AAAAAA"), req("experian", "DR-BBBBBB")); val found = Mailbox.find(box(), s, firms)
        assertEquals(found.toString(), 1, found.size); val x = found.single(); assertEquals("caci", x.firm); assertTrue(x.sure); assertEquals("privacy@$at", x.from); assertEquals(today, x.day); assertTrue("deleted your personal data" in x.text); assertFalse(x.files)
        // Still unread, nothing moved or removed.
        val inbox = gm.managers.imapHostManager.getInbox(user); assertEquals(4, inbox.messageCount); assertTrue(inbox.messages.none { it.flags.contains(Flags.Flag.SEEN) })
        // The same reply isn't found twice.
        assertTrue(Mailbox.find(box(), s.copy(found = found), firms).isEmpty()); assertTrue(Mailbox.find(box(), s.copy(handled = setOf(x.id)), firms).isEmpty()); assertTrue(Mailbox.find(box(), state(), firms).isEmpty())
    }
    /** Many firms answer without the reference. Uses a firm with a shared address, as this test server only matches whole addresses. */
    @Test fun findsAReplyWithoutTheReference() {
        val own = Firm.custom("c1", "Small Data Co", "smalldata@gmail.com", null); arrive(raw("Data Team <smalldata@gmail.com>", "Your request", "We confirm that we have erased your personal data from our systems.")); arrive(raw("Data Team <smalldata@gmail.com>", "Spring offers", "Join our webinar.")); arrive(raw("Other <other@gmail.com>", "Your request", "We have erased your personal data."))
        val x = Mailbox.find(box(), state(req("c1", "DR-AAAAAA")), firms + own).single(); assertFalse(x.sure); assertEquals("Your request", x.subject); assertTrue(Mailbox.belongs(x.from, own))
    }
    @Test fun looksInTheSpamFolderToo() {
        val m = gm.managers.imapHostManager; val junk = m.createMailbox(user, "Junk"); junk.store(MimeMessage(Session.getInstance(Properties()), ByteArrayInputStream(raw("x@other.example", "=?UTF-8?B?" + java.util.Base64.getEncoder().encodeToString("Antwort: DR-AAAAAA – gelöscht".toByteArray()) + "?=", "Ref DR-AAAAAA").toByteArray())))
        val x = Mailbox.find(box(), state(req("caci", "DR-AAAAAA")), firms).single(); assertTrue(x.spam); assertEquals("Antwort: DR-AAAAAA – gelöscht", x.subject); assertFalse(Mailbox.belongs(x.from, firm("caci")))
    }
    @Test fun aLargeEmailIsReadWithoutTakingItAll() {
        val b = "abc"; val big = "A".repeat(76) + "\r\n"; arrive(raw("privacy@${firm("caci").email!!.substringAfter('@')}", "DR-AAAAAA", "--$b\r\nContent-Type: text/plain\r\n\r\nPlease see attached.\r\n--$b\r\nContent-Type: application/pdf\r\nContent-Disposition: attachment; filename=a.pdf\r\nContent-Transfer-Encoding: base64\r\n\r\n${big.repeat(9000)}--$b--\r\n", "Content-Type: multipart/mixed; boundary=\"$b\""))
        val x = Mailbox.find(box(), state(req("caci", "DR-AAAAAA")), firms).single(); assertEquals("Please see attached.", x.text); assertTrue(x.files)
    }

    // ---- STARTTLS, as iCloud uses ----
    /** A small server that records what it hears before the connection is secure. */
    private fun starter(offer: Boolean = true, early: Boolean = false, dropAfterData: Boolean = false): Pair<Int, List<String>> {
        val ss = ServerSocket(0); val heard = java.util.Collections.synchronizedList(mutableListOf<String>())
        thread(isDaemon = true) { ss.use { try { while (true) { var s: java.net.Socket = ss.accept(); var i = s.getInputStream().bufferedReader(); fun say(t: String) { s.getOutputStream().write((t + "\r\n").toByteArray()); s.getOutputStream().flush() }; var safe = false; var data = false; say("220 hi")
            while (true) { val l = i.readLine() ?: break; if (!safe) heard += l else heard += "[safe] $l"
                when { data -> if (l == ".") { data = false; if (dropAfterData) { s.close(); break }; say("250 ok") }; l.startsWith("EHLO") -> say(if (offer && !safe) "250-hi\r\n250 STARTTLS" else "250-hi\r\n250 AUTH LOGIN PLAIN"); l == "STARTTLS" -> { say(if (early) "220 go\r\n250 injected" else "220 go"); if (early) continue; s = (t.server.socketFactory.createSocket(s, null, s.port, false) as javax.net.ssl.SSLSocket).apply { useClientMode = false; startHandshake() }; i = s.getInputStream().bufferedReader(); safe = true }
                    l.startsWith("AUTH") -> say("235 ok"); l == "DATA" -> { data = true; say("354 go") }; l == "QUIT" -> { say("221 bye"); s.close(); break }; else -> say("250 ok") } } } } catch (_: Exception) { } } }
        return ss.localPort to heard
    }
    private fun apple(port: Int) = box("secret").copy(smtpPort = port, startTls = true)
    @Test fun upgradesBeforeSayingAnythingPrivate() {
        val (port, heard) = starter(); val ok = mutableListOf<String>(); Mailbox.send(apple(port), "Alex", listOf("1" to Letter("a@example.org", "S", "B")), { ok += it }, { _, e -> fail(e.message) }); assertEquals(listOf("1"), ok)
        assertEquals(listOf("EHLO [127.0.0.1]", "STARTTLS"), heard.filter { !it.startsWith("[safe]") }); assertTrue(heard.any { it.startsWith("[safe] AUTH PLAIN") })
    }
    @Test fun refusesAServerThatWontGoSecure() { val (port, heard) = starter(offer = false); var w: MailError.Why? = null; Mailbox.send(apple(port), "Alex", listOf("1" to Letter("a@example.org", "S", "B")), { fail() }, { _, e -> w = e.why }); assertEquals(MailError.Why.NOT_SAFE, w); assertEquals(listOf("EHLO [127.0.0.1]"), heard) }
    @Test fun refusesTextSlippedInBeforeTheSecureLine() { val (port, _) = starter(early = true); var w: MailError.Why? = null; Mailbox.send(apple(port), "Alex", listOf("1" to Letter("a@example.org", "S", "B")), { fail() }, { _, e -> w = e.why }); assertEquals(MailError.Why.NOT_SAFE, w) }
    /** If the line drops after a letter was handed over, it may have gone, so it's never sent again by itself. */
    @Test fun aDroppedLineNeverSendsTwice() {
        val (port, heard) = starter(dropAfterData = true); val bad = mutableListOf<Pair<String, MailError.Why>>(); Mailbox.send(apple(port), "Alex", listOf("1", "2", "3").map { it to Letter("$it@example.org", "S", "B") }, { fail() }, { id, e -> bad += id to e.why })
        assertEquals(listOf("1", "2", "3").map { it to MailError.Why.OFFLINE }, bad); listOf("1", "2", "3").forEach { id -> assertTrue(heard.count { "RCPT TO:<$id@example.org>" in it } <= 1) }
    }

    // ---- Reading email ----
    private fun read(s: String) = Mime.read(s.toByteArray(Charsets.ISO_8859_1))
    @Test fun readsAwkwardEmail() {
        assertEquals("Grüße", read("From: a@b.de\r\nSubject: =?ISO-8859-1?Q?Gr=FC=DFe?=\r\n\r\nx").subject); assertEquals("Hello world", Mime.header("=?UTF-8?Q?Hello_?= =?UTF-8?Q?world?="))
        val h = read("From: \"evil@bank.example\" <real@firm.example>\r\nContent-Type: text/html; charset=utf-8\r\nContent-Transfer-Encoding: quoted-printable\r\n\r\n<html><head><style>p{color:red}</style><script>alert(1)</script></head><body><p>We have <b>deleted</b> your=20data.</p><img src=3D\"https://track.example/x.gif\"><p>Ta&amp;ra</p></body></html>")
        assertEquals("real@firm.example", h.from); assertTrue(h.text, "We have deleted your data." in h.text && "Ta&ra" in h.text); listOf("alert", "color", "track.example", "<").forEach { assertFalse(it in h.text) }
        assertEquals("Hidden", read("Subject: a\r\n\r\nHid\u200Bden".let { String(it.toByteArray(), Charsets.ISO_8859_1) }).text)
    }
    /** Whatever arrives, the reader gives something back rather than stopping the app. */
    @Test fun damagedEmailNeverCrashes() {
        val good = raw("a@b.example", "=?UTF-8?B?SGk=?=", "--b\r\nContent-Type: multipart/alternative; boundary=b\r\n\r\n--b\r\n\r\nx\r\n--b--", "Content-Type: multipart/mixed; boundary=b").toByteArray(); val r = java.util.Random(7)
        repeat(3000) { val b = good.copyOf(r.nextInt(good.size + 1)); repeat(r.nextInt(12)) { if (b.isNotEmpty()) b[r.nextInt(b.size)] = r.nextInt(256).toByte() }; Mime.read(b) }
        listOf("", "\r\n", "\n\n", "Content-Type: multipart/mixed; boundary=\"\"\r\n\r\nx", "Content-Type: multipart/mixed; boundary=a\r\n\r\n" + "--a\r\nContent-Type: multipart/mixed; boundary=a\r\n\r\n".repeat(500), "Content-Type: text/plain; charset=nonsense\r\n\r\nx", "Content-Transfer-Encoding: base64\r\n\r\n====").forEach { read(it) }
    }
    @Test fun wrapsLongLinesTheWayMailRequires() { val m = Smtp.compose("a@example.com", "Ä".repeat(120), Letter("c@example.org", "ß".repeat(200), "é".repeat(500) + " \n=x")); assertTrue(m.lines().all { it.length <= 78 && it.all { c -> c.code in 32..126 } }) }

    @Test fun knowsWhoseAddressItIs() {
        val f = firm("caci"); val at = f.email!!.substringAfter('@'); assertTrue(Mailbox.belongs("x@$at", f)); assertTrue(Mailbox.belongs("x@mail.$at", f)); assertFalse(Mailbox.belongs("x@evil$at", f)); assertFalse(Mailbox.belongs("x@$at.evil.example", f)); assertFalse(Mailbox.belongs("", f))
        val own = Firm.custom("c1", "Small", "small@gmail.com", null); assertTrue(Mailbox.belongs("small@gmail.com", own)); assertFalse(Mailbox.belongs("other@gmail.com", own))
        assertEquals("example.co.uk", Mailbox.site("mail.example.co.uk")); assertEquals(Provider.GMAIL, Provider.of("a@Gmail.com")); assertTrue(Provider.microsoft("a@hotmail.co.uk")); assertNull(Provider.of("a@hotmail.co.uk")); assertEquals("abcdefgh", Provider.GMAIL.mail("a@gmail.com", "abcd efgh").password); assertFalse("abcd" in Provider.GMAIL.mail("a@gmail.com", "abcd").toString())
    }
    /** The promise on the protection page: one small file does all the talking, and only that one. */
    @Test fun onlyOneFileCanOpenAConnection() {
        val bad = Regex("Socket|URLConnection|java\\.net\\.(?!URLEncoder|URLDecoder|URI)|HttpClient|WebView|DownloadManager|okhttp"); File("src/main/java").walk().filter { it.extension == "kt" && it.name != "Wire.kt" }.forEach { f -> bad.find(f.readText())?.let { fail("${f.name}: ${it.value}") } }
        assertFalse(Regex("Log\\.[dewiv]\\(|println|printStackTrace").containsMatchIn(File("src/main/java").walk().filter { it.extension == "kt" }.joinToString { it.readText() }))
    }
}
