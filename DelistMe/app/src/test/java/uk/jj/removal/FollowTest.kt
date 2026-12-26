// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal

import android.app.AlarmManager
import android.app.NotificationManager
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uk.jj.removal.data.*
import uk.jj.removal.letters.*
import uk.jj.removal.record.Record
import uk.jj.removal.remind.Reminders
import java.io.File
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "en-rGB", application = android.app.Application::class)
class FollowTest {
    private val app = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val firms = Codec.firms(app.assets.open("firms.json").use { it.readBytes().decodeToString() })
    private fun firm(id: String) = firms.first { it.id == id }
    private val day = LocalDate.of(2026, 10, 5); private val eu = ALEX.copy(countries = setOf("DE", "FR"))
    private fun first(id: String, p: Profile = ALEX): Request { val f = firm(id); val share = Letters.defaultShare(f, p); val l = Letters.write(f, p, share, "DR-ABC234"); return Request(id, day, Rules.dueDate(day), "DR-ABC234", share, events = listOf(Event(day, Act.SENT, "${l.subject}\n\n${l.body}"))) }

    // ---- Reading replies ----
    private fun guess(t: String, id: String = "caci") = ReplyReader.read(t, first(id), firm(id), firms, ALEX)
    private fun check(want: Guess?, vararg replies: String) = replies.forEach { val r = guess(it); assertEquals("\"$it\"\n  read as ${r.guess} because: ${r.because}", want, r.guess) }

    @Test fun readsRemoved() = check(Guess.REMOVED,
        "Dear Alex,\n\nThank you for your email. I can confirm that we have now deleted your personal data from our systems.\n\nKind regards,\nPrivacy Team",
        "Your information has been removed from our database. If you need any further information, please contact us.",
        "We've erased the records we held about you and added you to our suppression file so you aren't added again. ".replace(" and added you to our suppression file so you aren't added again", ""),
        "Following your request, all of your data was permanently deleted on 3 November 2026.",
        "Hi, the deletion of your data is now complete.",
        "Thank you for sending your ID. We have now erased your personal data in full.",
        "Your profile has been removed. Please allow 48 hours for the page to disappear from search engines.",
    )
    @Test fun neverSaysRemovedTooSoon() = listOf(
        "Your data will be deleted within 30 days.", "Once we have verified your identity, your data will be erased.", "We have received your request to have your data deleted.", "We have not deleted your data.",
        "You have asked for your data to be removed from our systems.", "If your data has been deleted, you may still see adverts for a while.", "We cannot confirm that your data has been deleted.", "Your request to be removed has been passed to our team.",
        "We are unable to confirm whether your record was deleted.", "To have your details removed, please complete the form on our website.", "Ihre Daten werden in Kürze gelöscht.", "Vos données seront supprimées sous 30 jours.", "I dati saranno cancellati entro 30 giorni.", "Sus datos serán eliminados en 30 días.",
    ).forEach { assertNotEquals("\"$it\"", Guess.REMOVED, guess(it).guess) }
    @Test fun readsStoppedMarketing() = check(Guess.STOPPED,
        "We have suppressed your details so they will no longer be used for marketing. We must keep your credit file as we have a legal obligation to do so.",
        "You have been opted out of all marketing products.",
        "We have removed your details from our marketing data. However, we are required by law to retain your credit reference information.",
        "Your name and address have been added to our suppression list.",
    )
    @Test fun readsNothingHeld() = check(Guess.NOTHING,
        "We have searched our systems and do not hold any personal data about you.", "I can confirm that we don't hold any information relating to you.", "We were unable to find any records matching your details.", "There is no record of you in our database.",
        "Having carried out a search, no data was found for you.", "We hold no personal data relating to Alex Example. If you would like more information about how we use data, please see our privacy policy.", "We could not locate your details on our database.",
    )
    @Test fun readsIdRequests() = check(Guess.ID,
        "To process your request we need to verify your identity. Please send a copy of your passport or driving licence.", "Before we can proceed, please provide proof of identity and proof of address, such as a utility bill.", "We cannot delete your data until you confirm your identity.",
        "For security, please supply photo ID.",
    )
    @Test fun readsLinks() = check(Guess.LINK, "Please click the link below to confirm your removal request.", "To complete your request, use the button below to verify your email.", "Please confirm your request by clicking here.")
    @Test fun readsForms() = check(Guess.FORM,
        "Thanks for getting in touch. To make a data request, please complete the online form at example.com/privacy.", "Requests can only be made through our privacy centre.", "We are unable to process requests by email. Please use the web form on our website.", "Please submit your request via our privacy portal.",
    )
    @Test fun readsMoreDetails() = check(Guess.INFO,
        "We could not find a match. Please provide any previous addresses so we can search again.", "So that we can locate your records, please confirm your date of birth.", "Could you let us know the email address you used?", "We need some further information to find you.",
    )
    @Test fun readsRefusals() = check(Guess.REFUSED,
        "We are unable to erase your data because we rely on legitimate interests.", "Unfortunately we cannot comply with your request.", "We have decided to refuse your request as it is manifestly unfounded.", "We do not have to delete this data, as it comes from public registers.", "Your request has been declined. We are required by law to keep these records.",
    )
    @Test fun readsMoreTime() = check(Guess.MORE_TIME, "Due to the complexity of your request, we need to extend the deadline by a further two months.", "We need more time to look into this and will write again soon.")
    @Test fun readsAutomaticReplies() = check(Guess.RECEIVED,
        "Thank you for contacting us. We have received your email and will respond within one month.", "Your request has been passed to our Data Protection team. Your case number is 12345.", "We acknowledge receipt of your request.", "Your data will be deleted within 30 days.",
    )
    @Test fun saysWhenItIsNotSure() = check(null, "Hello Alex, hope you are well.", "Please see attached.", "")
    @Test fun readsOtherLanguages() {
        check(Guess.REMOVED, "Guten Tag, wir haben Ihre Daten gelöscht.", "Nous avons supprimé vos données de nos fichiers.", "I suoi dati sono stati cancellati dai nostri sistemi.", "Hemos eliminado sus datos de nuestros sistemas.")
        check(Guess.NOTHING, "Wir haben keine personenbezogenen Daten zu Ihrer Person gespeichert.", "Nous ne détenons aucune donnée vous concernant.", "Non abbiamo dati che La riguardano.", "No tenemos datos personales suyos.")
        check(Guess.ID, "Bitte senden Sie uns einen Identitätsnachweis.", "Merci de nous transmettre une copie de votre pièce d'identité.", "La preghiamo di inviarci un documento d'identità.", "Le rogamos que nos envíe una copia de su DNI.")
        check(Guess.REFUSED, "Leider können wir Ihre Daten nicht löschen.", "Nous ne pouvons pas donner suite à votre demande.", "Non possiamo accogliere la Sua richiesta.", "No podemos atender su solicitud.")
    }
    /** Longer, messier replies, written separately from the rules. */
    @Test fun readsWholeEmails() {
        val all = listOf(
            Guess.REMOVED to "Good afternoon Alex,\n\nI hope this email finds you well.\n\nFurther to your request dated 5 October, I am writing to let you know that your details have been deleted from our\nmarketing database and from the systems of our processors.\n\nWe originally received your data from a third party supplier. If you are unhappy with our response you have the right to complain to the ICO at ico.org.uk.\n\nYours sincerely\nData Protection Officer\n\nThis email is confidential. If you are not the intended recipient please delete it and notify the sender. We accept no liability. Registered office: 1 High Street. We may monitor emails to comply with our legal obligations.",
            Guess.NOTHING to "Hello,\n\nThanks for your message. We have checked our records using the name, address and email you gave us and we do not have any information about you on file.\n\nWe will keep a copy of this email for our records.\n\nMany thanks,\nCompliance",
            Guess.STOPPED to "Dear Mr Example,\n\nWe have now removed your details from our marketing services and you will not receive marketing based on our data.\n\nPlease note that we are unable to delete information from your credit report. Lenders rely on it and we have a legitimate interest in processing it.\n\nIf you would like a copy of your credit report please visit our website.",
            Guess.ID to "Hi Alex\n\nWe have received your request. In order to protect your data, we need to confirm your identity before we can take this further. Please reply with a copy of one of the following:\n- Passport\n- Driving licence\n- Recent utility bill\n\nWe will respond within one month of receiving this.\n\nThanks",
            Guess.FORM to "This is an automated message. This mailbox is not monitored.\n\nTo exercise your data protection rights, please use our online form: https://example.com/dsar\n\nRegards",
            Guess.RECEIVED to "Your request (ref 88213) has been received and is being reviewed by our support staff. To add additional comments, reply to this email.\n\nWe aim to respond to all requests within 30 days. For more information about how we handle personal data, see our privacy policy.",
            Guess.INFO to "Dear Alex,\n\nThank you for your request. We have searched our database but have been unable to find a record using the information supplied. If you have lived at another address in the last six years, please send us your previous addresses and we will search again.\n\nKind regards",
            Guess.REFUSED to "Dear Alex Example,\n\nWe have considered your request to erase your personal data under Article 17. On this occasion we will not be deleting your data. The information is taken from public sources and we are entitled to process it under our legitimate interests.\n\nYou can complain to the ICO.",
            Guess.LINK to "You requested removal of a listing.\n\nPlease click on the link below to confirm this request. If you did not make this request, ignore this email.\n\nhttps://example.com/confirm/abc",
            Guess.MORE_TIME to "Dear Alex,\n\nWe are still working on your request. Because it is complex, we are extending the time to respond by two months, as Article 12(3) allows. We expect to reply by 5 January 2027.",
        )
        val wrong = all.filter { (g, t) -> guess(t).guess != g }.map { (g, t) -> "wanted $g, got ${guess(t)}" }; assertEquals(wrong.joinToString("\n"), 0, wrong.size)
    }
    /** The user's own letter often sits under the reply. It mentions erasing, refusing and holding nothing, so it must be ignored. */
    @Test fun ignoresTheUsersOwnLetter() {
        val r = first("caci"); val quoted = r.letter.lines().joinToString("\n") { "> $it" }; val auto = "Thank you for contacting us. We will respond within one month."
        listOf("$auto\n\nOn 5 Oct 2026, at 10:12, Alex Example <alex@example.com> wrote:\n\n$quoted", "$auto\n\n-----Original Message-----\nFrom: Alex Example\nSent: 05 October 2026 10:12\n\n${r.letter}", "$auto\n\nFrom: Alex Example <alex@example.com>\nSent: Monday\nTo: CACI\nSubject: Data\n\n${r.letter}",
            "$auto\n\n${r.letter}", "$auto ${r.letter.replace("\n", " ")}", quoted + "\n\n" + auto).forEach { assertEquals(it.take(200), Guess.RECEIVED, guess(it).guess) }
        assertNull(guess(r.letter).guess)
    }
    @Test fun findsWhereTheyGotIt() {
        fun of(t: String, id: String = "caci", p: Profile = ALEX) = ReplyReader.read(t, first(id), firm(id), firms, p)
        val r = of("We obtained your data from Experian and Sagacity, who used the open electoral register. CACI Limited is registered in England."); assertEquals(listOf("experian", "sagacity"), r.sources.map { it.id }); assertTrue(r.register)
        assertEquals(listOf("acxiom"), of("Your data came from Acxiom.").sources.map { it.id }); assertEquals(listOf("acxiom_de"), of("Quelle: Acxiom", "azdirect", eu).sources.map { it.id })
        assertTrue(of("We are not a data broker and have no lusha growth of experiance.").sources.isEmpty()); assertFalse(of("Nothing here").register)
    }
    @Test fun matchesTheRightRequest() {
        val s = AppState(ALEX, true, requests = listOf(first("caci"), first("experian").copy(ref = "DR-XYZ789"), first("192").copy(ref = "DR-QQQ222")).associateBy { it.firm }); fun m(t: String) = ReplyReader.match(t, s, firms)
        assertEquals("experian", m("Re: Data protection request (DR-XYZ789)\n\nHello")); assertEquals("caci", m("From: compliance@caci.co.uk\nHello")); assertEquals("192", m("Thanks from 192.com")); assertNull(m("Hello")); assertNull(m("Experian and CACI"))
    }
    @Test(timeout = 8000) fun hugeOrHostileTextIsFine() { listOf("a ".repeat(60_000), "we have ".repeat(8000), "(".repeat(40_000), "please provide $%{}\\E\\Q".repeat(2000), "from:\n".repeat(9000), "on " + "x".repeat(39_000) + " wrote:").forEach { guess(it) } }

    // ---- Next letters ----
    @Test fun nextLettersAreCompleteInEveryLanguage() {
        for (id in listOf("caci", "experian", "azdirect", "liveramp_fr", "italiaonline", "liveramp_es", "activeleads", "zoominfo")) for (k in Follow.entries) {
            val f = firm(id); val p = if ("GB" in f.countries) ALEX else eu; if (k == Follow.COMPLAINT && !f.uk(p)) continue
            val r = first(id, p).plus(day.plusDays(40), Act.CHASED, "x").plus(day.plusDays(41), Act.REPLY, "y"); val l = FollowUps.write(k, f, p, r, setOf(Detail.PHONE)); val where = "$id $k"
            assertFalse("$where\n${l.body}", '{' in l.body || '{' in l.subject || "null" in l.body); assertTrue(where, "DR-ABC234" in l.subject && l.body.contains("Alex Example")); assertFalse(where, "Alex" in l.subject)
            assertEquals(where, k == Follow.INFO, "960001" in l.body); assertFalse(where, "1980" in l.body || "Old Lane" in l.body)
            assertEquals(where, if (k == Follow.REGULATOR) "" else f.email, l.to); if (f.uk(p) && k != Follow.INFO && k != Follow.COMPLAINT && k != Follow.REGULATOR) assertTrue(where, "UK GDPR" in l.body)
        }
    }
    @Test fun complaintUsesTheRightLaw() {
        val r = first("caci").plus(day.plusDays(35), Act.CHASED, "x"); val uk = FollowUps.write(Follow.COMPLAINT, firm("caci"), ALEX, r).body
        assertTrue("section 164A of the Data Protection Act 2018" in uk && "5 October 2026: I sent my request" in uk && "9 November 2026: I sent a reminder" in uk && "still have not had a full answer" in uk && "My original request" in uk)
        assertTrue("You refused my request." in FollowUps.write(Follow.COMPLAINT, firm("caci"), ALEX, r.plus(day, Act.REFUSED)).body)
        assertEquals("GB", Regulators.of(firm("zoominfo"), ALEX).country); assertEquals("DE", Regulators.of(firm("zoominfo"), eu).country); assertEquals("FR", Regulators.of(firm("liveramp_fr"), ALEX).country)
        val de = FollowUps.write(Follow.REGULATOR, firm("azdirect"), eu, r).body; assertTrue("Art. 77 DSGVO" in de && "5. Oktober 2026: Anfrage gesendet" in de); assertTrue("I sent my request" in FollowUps.write(Follow.REGULATOR, firm("azdirect"), eu, r, english = true).body)
        firms.forEach { assertTrue(Regulators.of(it, ALEX).page.startsWith("https://")) }
    }

    // ---- What comes next ----
    @Test fun stepsInTheUkAndTheEu() {
        val f = firm("caci"); var r = first("caci"); fun st(d: LocalDate, p: Profile = ALEX, x: Firm = f) = Rules.step(x, r, p, d)
        assertEquals(Rules.Step.WAIT, st(r.due)); assertEquals(Rules.Step.CHASE, st(r.due.plusDays(1)))
        r = r.copy(stage = 1, due = day.plusDays(60)); assertEquals(Rules.Step.WAIT, st(day.plusDays(60))); assertEquals(Rules.Step.COMPLAIN, st(day.plusDays(61))); assertEquals(Rules.Step.REGULATOR, st(day.plusDays(61), eu, firm("azdirect")))
        r = r.copy(stage = 2); assertEquals(Rules.Step.REGULATOR, st(day.plusDays(61))); r = r.copy(stage = 3); assertEquals(Rules.Step.WITH_REGULATOR, st(day.plusDays(900)))
        r = first("caci").copy(outcome = Outcome.REFUSED); assertEquals(Rules.Step.COMPLAIN, st(day)); assertEquals(Rules.Step.PUSH, st(day, eu, firm("azdirect"))); r = r.plus(day, Act.PUSHED); assertEquals(Rules.Step.REGULATOR, st(day, eu, firm("azdirect")))
        listOf(Outcome.REMOVED, Outcome.NOTHING_HELD, Outcome.STOPPED, Outcome.CLOSED).forEach { r = r.copy(outcome = it); assertEquals(Rules.Step.DONE, st(day.plusDays(900))) }
    }
    private fun start(vararg r: Request, change: (AppState) -> AppState = { it }) { File(app.noBackupFilesDir, "secure").deleteRecursively(); Repo.reset(); Repo.init(app, FakeSeal()); Repo.update { change(AppState(ALEX, true, mapOf("192" to Lookup.LISTED, "ukphonebook" to Lookup.NOT_LISTED), r.associateBy { it.firm }, day)) } }
    @Test fun everyActionIsRecordedAndSaved() {
        start(first("caci")); fun r() = Repo.state.requests.getValue("caci")
        val d = LocalDate.of(2026, 11, 9)
        Repo.followed("caci", Act.CHASED, "chase", d); assertEquals(1, r().stage); assertEquals(d.plusDays(14), r().due); Repo.replied("caci", null, "Got it", d); assertEquals(Outcome.WAITING, r().outcome)
        Repo.replied("caci", Act.REFUSED, "No", d); assertEquals(Outcome.REFUSED, r().outcome); Repo.followed("caci", Act.COMPLAINED, "complaint", d); assertEquals(2, r().stage); assertEquals(d.plusDays(30), r().due); assertEquals(Outcome.WAITING, r().outcome)
        Repo.followed("caci", Act.REGULATOR, "ico", d); assertEquals(3, r().stage); Repo.replied("caci", Act.REMOVED, "Done", d); assertEquals(Outcome.REMOVED, r().outcome); assertEquals(d, r().closed)
        Repo.replied("caci", Act.REOPENED, "", d); assertEquals(Outcome.WAITING, r().outcome); assertNull(r().closed)
        assertEquals(listOf(Act.SENT, Act.CHASED, Act.REPLY, Act.REPLY, Act.REFUSED, Act.COMPLAINED, Act.REGULATOR, Act.REPLY, Act.REMOVED, Act.REOPENED), r().events.map { it.act }); assertEquals(Repo.state, Codec.read(Codec.write(Repo.state)))
    }
    @Test fun moreTimeMovesTheDeadlineOnlyOnce() { start(first("caci")); Repo.replied("caci", Act.MORE_TIME, "", day); Repo.replied("caci", Act.MORE_TIME, "", day); assertEquals(LocalDate.of(2027, 1, 5), Repo.state.requests.getValue("caci").due) }
    @Test fun addedAndNamedFirms() {
        start(first("caci")); val id = Repo.addFirm(" Acme Data ", "privacy@example.com", null); assertEquals("Acme Data", Repo.firm(id).name); assertEquals(Group.ADDED, Rules.group(Repo.firm(id), Repo.state)); assertTrue(Rules.queue(Repo.firms, Repo.state).any { it.id == id })
        Repo.name("databroker", "caci"); assertEquals(Group.CONFIRMED, Rules.group(Repo.firm("databroker"), Repo.state)); assertEquals(Repo.state, Codec.read(Codec.write(Repo.state))); Repo.removeFirm(id); assertTrue(Repo.firms.none { it.id == id })
        val l = Letters.write(Firm.custom("c1", "Acme", "privacy@example.com", null), ALEX, setOf(Detail.NAME), "R").body; assertTrue("UK GDPR" in l && "Acme" in l)
    }
    @Test fun roundsRepeatOnlyWhereDataWasHeld() {
        val d = LocalDate.of(2027, 2, 10); start(first("192").copy(outcome = Outcome.REMOVED, closed = day), first("caci").copy(outcome = Outcome.NOTHING_HELD, closed = day), first("experian").copy(outcome = Outcome.STOPPED, closed = day))
        assertEquals(setOf("192", "experian"), Rules.again(Repo.state, d).map { it.firm }.toSet()); assertTrue(Rules.again(Repo.state, day.plusMonths(2)).isEmpty()); assertTrue(Rules.again(Repo.state.copy(roundMonths = 0), d).isEmpty())
        Repo.newRound(d); assertEquals(setOf("caci"), Repo.state.requests.keys); assertEquals(2, Repo.state.past.size); assertFalse("192" in Repo.state.lookups); assertEquals(Group.CHECK, Rules.group(firm("192"), Repo.state)); assertTrue(Rules.queue(firms, Repo.state).any { it.id == "experian" }); assertEquals(Repo.state, Codec.read(Codec.write(Repo.state)))
    }
    /** Anything saved by the first test version must still open. */
    @Test fun oldSavedDataStillOpens() {
        val old = """{"v":1,"setUp":true,"theme":"dark","opening":false,"openRegister":"2026-12-01","lookups":{"192":"LISTED"},"requests":[{"firm":"caci","sent":"2026-12-02","due":"2027-01-04","ref":"DR-ABC234","shared":["NAME"],"outcome":"REMOVED","closed":"2026-12-20"}],"profile":{"first":"Alex","last":"Example","address":{"l":"1 Sample Street","t":"Anytown","p":"AB1 2CD"},"email":"alex@example.com","phone":"","workEmail":"","dob":"","pastNames":[],"pastAddresses":[],"workOnline":false,"countries":["GB"]}}"""
        val s = Codec.read(old); val r = s.requests.getValue("caci"); assertEquals(Outcome.REMOVED, r.outcome); assertEquals(0, r.stage); assertEquals(listOf(Event(LocalDate.of(2026, 12, 2), Act.SENT)), r.events); assertEquals(Notify.OFF, s.notify); assertEquals(3, s.roundMonths); assertEquals(s, Codec.read(Codec.write(s)))
        assertThrows(Exception::class.java) { Codec.read(old.replace("\"v\":1", "\"v\":4")) }
    }

    // ---- Reminders ----
    private val notes get() = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications; private val alarm get() = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms
    @Test fun remindersComeOnTheRightDayAndStayDiscreet() {
        app.getSharedPreferences("reminders", 0).edit().clear().commit(); val all = Rules.queue(firms, AppState(ALEX, true, mapOf("192" to Lookup.LISTED, "ukphonebook" to Lookup.NOT_LISTED), openRegister = day)).map { first(it.id) }.toTypedArray(); val due = first("caci").due
        start(*all); Reminders.schedule(app, day.atTime(12, 0)); assertTrue(alarm.isEmpty())
        Repo.update { it.copy(notify = Notify.DISCREET) }; Reminders.schedule(app, day.atTime(12, 0)); val at = java.time.Instant.ofEpochMilli(alarm.single().triggerAtMs).atZone(java.time.ZoneId.systemDefault()).toLocalDateTime(); assertEquals(due.plusDays(1).atTime(10, 0), at)
        Reminders.check(app, due.atTime(10, 0)); assertTrue(notes.isEmpty()); Reminders.check(app, due.plusDays(1).atTime(3, 0)); assertTrue(notes.isEmpty())
        Reminders.check(app, due.plusDays(1).atTime(10, 0)); val n = notes.single(); val said = n.extras.toString(); assertFalse(said, listOf("CACI", "192", "Alex", "data", "remov").any { it in said.substringAfter("android.title") && it != "data" }); assertEquals("A quick reminder", n.extras.getString("android.title"))
        app.getSystemService(NotificationManager::class.java).cancelAll(); Reminders.check(app, due.plusDays(2).atTime(10, 0)); assertTrue("no nagging the next day", notes.isEmpty()); Reminders.check(app, due.plusDays(8).atTime(10, 0)); assertEquals("but once a week", 1, notes.size)
        Repo.update { it.copy(notify = Notify.FULL) }; app.getSystemService(NotificationManager::class.java).cancelAll(); Reminders.check(app, due.plusDays(15).atTime(10, 0)); val f = notes.single(); assertTrue(f.extras.getString("android.title")!!.endsWith("is late")); assertEquals("A quick reminder", f.publicVersion.extras.getString("android.title")); assertEquals(android.app.Notification.VISIBILITY_PRIVATE, f.visibility)
        Repo.update { it.copy(notify = Notify.OFF) }; Reminders.schedule(app, day.atTime(12, 0)); assertTrue(alarm.isEmpty())
    }

    // ---- PDF ----
    @Test fun pdfPagesHoldEverything() {
        val out = File(System.getProperty("shots.dir") ?: "build/shots").apply { mkdirs() }; var r = first("caci"); val f = firm("caci"); fun add(d: LocalDate, k: Follow) { val l = FollowUps.write(k, f, ALEX, r); r = r.plus(d, k.act, "${l.subject}\n\n${l.body}") }
        add(LocalDate.of(2026, 11, 6), Follow.CHASE); r = r.plus(LocalDate.of(2026, 11, 12), Act.REPLY, "Dear Alex,\n\nWe are unable to erase your data because we rely on legitimate interests.\n\nRegards,\nPrivacy Team").plus(LocalDate.of(2026, 11, 12), Act.REFUSED).copy(outcome = Outcome.REFUSED); add(LocalDate.of(2026, 11, 13), Follow.COMPLAINT)
        val pages = Record(app, f, r.copy(outcome = Outcome.WAITING, stage = 2), ALEX, LocalDate.of(2026, 12, 26)).build(); assertTrue("${pages.size} pages", pages.size in 3..7)
        pages.forEachIndexed { i, draw -> val b = Bitmap.createBitmap(Record.W * 2, Record.H * 2, Bitmap.Config.ARGB_8888); Canvas(b).apply { scale(2f, 2f); draw(this) }; File(out, "40_pdf_${i + 1}.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
        assertEquals("192.com data request record.pdf", Record.fileName(firm("192"))); assertEquals("Italiaonline PagineBianche data request record.pdf", Record.fileName(firm("italiaonline"))); assertEquals(1, Record(app, f, Request("caci", day, day, "R", setOf(Detail.NAME)), ALEX).build().size)
    }
}
