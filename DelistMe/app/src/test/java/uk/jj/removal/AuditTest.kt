// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal

import android.app.NotificationManager
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uk.jj.removal.data.*
import uk.jj.removal.letters.Letter
import uk.jj.removal.mail.*
import uk.jj.removal.remind.Reminders
import uk.jj.removal.security.*
import uk.jj.removal.ui.Lang
import uk.jj.removal.ui.lock.LockScreen
import uk.jj.removal.ui.mail.Post
import uk.jj.removal.ui.theme.*
import java.io.File
import java.time.LocalDate
import kotlin.concurrent.thread

/** Faults found by trying to break the app. Each test failed before its fix, apart from a few that check a fix hasn't gone too far. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "en-rGB-w400dp-h860dp-xxhdpi", application = android.app.Application::class)
class AuditTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val app = ApplicationProvider.getApplicationContext<android.app.Application>(); private val seal = FakeSeal(); private val normal = PasswordBox.choices; private val t = TestMail(); private val today = LocalDate.now()
    @Before fun start() { PasswordBox.choices = listOf(Argon2.Params(8192, 1, 1)); app.noBackupFilesDir.listFiles()?.forEach { it.deleteRecursively() }; Repo.onChange = {}; Repo.reset(); Repo.init(app, seal); Post.clear(); Lock.busy = { false } }
    @After fun stop() { PasswordBox.choices = normal; runCatching { t.stop() }; Repo.reset(); Repo.onChange = {}; Net.on = { false }; Post.trial = Mailbox::test }

    private fun tap(x: String) { rule.waitForIdle(); val n = rule.onAllNodesWithText(x).onFirst(); runCatching { n.performScrollTo() }; n.performClick(); rule.waitForIdle() }
    private fun shown(x: String) = rule.onAllNodesWithText(x, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun until(what: String, ok: () -> Boolean) { val end = System.currentTimeMillis() + 15_000; while (System.currentTimeMillis() < end) { shadowOf(Looper.getMainLooper()).idle(); rule.waitForIdle(); if (ok()) return; Thread.sleep(30) }; fail("Waited too long for: $what") }
    private fun later(ms: Long) = org.robolectric.shadows.ShadowLooper.idleMainLooper(ms, java.util.concurrent.TimeUnit.MILLISECONDS)
    private fun open(vararg place: String, tab: Tab = Tab.HOME) { rule.setContent { RemovalTheme(true) { Shell(tab, place.toList()) } }; rule.waitForIdle() }
    private fun req(id: String, days: Long = 5, ref: String = "DR-AAAAAA") = Request(id, today.minusDays(days), Rules.dueDate(today.minusDays(days)), ref, setOf(Detail.NAME, Detail.ADDRESS), events = listOf(Event(today.minusDays(days), Act.SENT, "Letter")))
    private fun with(vararg r: Request) = AppState(ALEX, true, requests = r.associateBy { it.firm }, openRegister = today, lookups = mapOf("192" to Lookup.NOT_LISTED, "ukphonebook" to Lookup.NOT_LISTED))
    private val box = Mail("GMAIL", "alex@gmail.com", "alex@gmail.com", "x", "imap.gmail.com", 993, "smtp.gmail.com", 465, false)
    private fun emailApp() = shadowOf(app.packageManager).addResolveInfoForIntent(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")), android.content.pm.ResolveInfo())
    /** Answers Android's own screens (files, permissions) the way a user would. */
    private class Answers(val now: Any?) : ActivityResultRegistryOwner { var asked = 0; var code = 0
        override val activityResultRegistry = object : ActivityResultRegistry() { override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) { asked++; code = requestCode; if (now != null) dispatchResult(requestCode, now) } } }

    @Test fun a_symbolsOnlyFirmName() { Repo.update { with().copy(custom = listOf(Firm.custom("c1", "...", "a@b.example", null), Firm.custom("c2", "&", "a@b.example", null))) }; open(tab = Tab.FIRMS); assertTrue(shown("Know another one?")) }

    @Test fun b_passwordCopiedWithNoBreakSpaces() {
        Repo.update { with().copy(online = true, profile = ALEX.copy(email = "alex@gmail.com")) }; var got: Mail? = null; Post.trial = { got = it; throw MailError(MailError.Why.SIGN_IN) }; open("connect:GMAIL")
        rule.onNodeWithText("App password").performTextInput("abcd\u00a0efgh\u00a0ijkl\u00a0mnop"); tap("Connect"); until("a check") { got != null }; assertEquals("abcdefghijklmnop", got!!.password)
    }
    @Test fun b_passwordTheMailboxCannotTakeIsExplained() {
        Repo.update { with().copy(online = true) }; open("connect:OTHER"); rule.onNodeWithText("App password").performTextInput("pässword"); rule.onNodeWithText("Incoming mail server (IMAP)").performTextInput("imap.example.com"); rule.onNodeWithText("Outgoing mail server (SMTP)").performTextInput("smtp.example.com")
        tap("Connect"); assertTrue(rule.onAllNodes(hasText("letters, numbers", substring = true)).fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun c_namesTypedOneLetterAtATime() {
        Repo.update { with().copy(profile = ALEX.copy(pastNames = emptyList())) }; open("details"); val f = rule.onNodeWithText("Previous names"); f.performScrollTo(); "Smith,Jones".forEach { f.performTextInput(it.toString()); rule.waitForIdle() }; tap("Save"); assertEquals(listOf("Smith", "Jones"), Repo.state.profile.pastNames)
    }
    @OptIn(ExperimentalTestApi::class)
    @Test fun c_aCommaCanBeDeleted() {
        Repo.update { with().copy(profile = ALEX.copy(pastNames = emptyList())) }; open("details"); val f = rule.onNodeWithText("Previous names"); f.performScrollTo(); f.performTextInput("Smith"); f.performTextInput(","); f.performTextInput(" "); rule.waitForIdle(); repeat(2) { f.performKeyInput { pressKey(androidx.compose.ui.input.key.Key.Backspace) }; rule.waitForIdle() }; f.assertTextContains("Smith")
    }

    @Test fun d_aDoubleTapSavesOnce() {
        Repo.update { with(req("caci")) }; open("reply:caci"); tap("Choose it myself"); tap("They've removed my details"); rule.mainClock.autoAdvance = false; val n = rule.onNodeWithText("Save"); n.performClick(); repeat(3) { rule.mainClock.advanceTimeByFrame() }; runCatching { n.performClick() }; rule.mainClock.autoAdvance = true; rule.waitForIdle()
        assertEquals(1, Repo.state.requests.getValue("caci").events.count { it.act == Act.REMOVED })
    }
    @Test fun e_removingARequestGoesBackOnePage() { Repo.update { with(req("caci")) }; open("firm:caci", "req:caci"); tap("I didn't send this"); tap("Remove"); assertTrue(Repo.state.requests.isEmpty()); assertTrue("the firm's page is still there", shown("How to reach them")) }

    @Test fun f_lockingKeepsTheQuestionAndTheReference() {
        emailApp(); Repo.update { with().copy(phoneLock = true) }; rule.setContent { RemovalTheme(true) { Root(false) } }; rule.waitForIdle(); tap("Start sending"); tap("Open in my email app"); assertTrue(shown("Did you send it?")); val sent = Uri.decode(shadowOf(app).nextStartedActivity.data.toString())
        rule.runOnIdle { Repo.lock() }; rule.waitForIdle(); assertTrue(shown("is locked")); rule.runOnIdle { Repo.phoneUnlock() }; rule.waitForIdle(); assertTrue("asked again after unlocking", shown("Did you send it?")); tap("Yes, it's sent"); assertTrue(Repo.state.requests.values.single().ref in sent)
    }
    @Test fun g_backReturnsToTheSamePlaceInAList() { Repo.update { with() }; open(tab = Tab.FIRMS); tap("Show them anyway"); tap("GBG"); rule.onNodeWithContentDescription("Back").performClick(); rule.waitForIdle(); assertTrue(shown("Hide them")) }
    @Test fun g_choosingByHandSurvivesASubPage() { Repo.update { with(req("caci")) }; open("reply:caci"); tap("Choose it myself"); tap("They've refused"); tap("Someone else"); rule.onNodeWithContentDescription("Back").performClick(); rule.waitForIdle(); assertFalse(shown("Paste their reply")); rule.onNodeWithText("Save").assertIsEnabled() }
    @Test fun g_aNewVisitStartsFresh() { emailApp(); Repo.update { with() }; open("firm:caci"); tap("Write my request"); tap("Open in my email app"); assertTrue(shown("Did you send it?")); rule.onNodeWithContentDescription("Back").performClick(); rule.waitForIdle(); tap("Write my request"); assertFalse(shown("Did you send it?")) }

    @Test fun h_refusedNotificationsAreExplained() {
        Repo.update { with() }; val no = Answers(false); rule.setContent { CompositionLocalProvider(LocalActivityResultRegistryOwner provides no) { RemovalTheme(true) { Shell(Tab.SETTINGS) } } }; rule.waitForIdle(); tap("Discreet"); assertEquals(1, no.asked); assertTrue("says what to do", shown("Allow notifications"))
    }

    // ---- When the phone is full ----
    private fun full() { val d = File(app.noBackupFilesDir, "secure"); d.deleteRecursively(); d.writeText("x") }
    @Test fun i_aFullPhoneDoesNotStopTheApp() { Repo.update { with() }; full(); Repo.update { it.copy(openRegister = null) }; assertNull(Repo.state.openRegister) }
    @Test fun i_theRightPasswordStillOpensAFullPhone() { Repo.update { with() }; Repo.setPassword("correct horse battery".toCharArray()); Repo.lock(); File(app.noBackupFilesDir, "tries").let { it.delete(); it.mkdir(); File(it, "x").writeText("x") }; Repo.unlock("correct horse battery".toCharArray()); assertFalse(Repo.locked) }
    @Test fun i_wrongTriesCountOnAFullPhone() { val f = File(app.noBackupFilesDir, "blocked").apply { writeText("x") }; val w = WrongTries(File(f, "t"), { 1000L }, { 1L }); runCatching { w.clear() }; repeat(5) { runCatching { w.failed() } }; assertEquals(60_000L, w.left()) }

    @Test fun j_theCountNeverPassesTheTotal() {
        t.start(); Repo.update { with().copy(custom = listOf(Firm.custom("c1", "Odd Address Ltd", "jürgen@example.org", null))) }; Repo.connect(t.box()); Net.on = { Repo.state.online }; open("all:caci,experian,c1"); tap("Send 3 letters"); until("the end") { !Post.sending && shown("Some didn't go") }; tap("Try those again")
        rule.mainClock.autoAdvance = false; rule.onNodeWithText("Send 1 letter").performClick(); rule.mainClock.advanceTimeByFrame(); rule.mainClock.advanceTimeByFrame(); val said = rule.onAllNodes(hasText("Sending", substring = true)).fetchSemanticsNodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }.joinToString { it.text }; rule.mainClock.autoAdvance = true; assertTrue(said, "0 of 1" in said)
        until("sent") { !Post.sending }
    }

    // ---- Mailbox ----
    private val a = Firm.custom("c1", "Small Data France", "smalldata@gmail.com", null); private val b = Firm.custom("c2", "Small Data Italia", "smalldata@gmail.com", null)
    @Test fun k_aReplyGoesToTheRequestItQuotes() { t.start(); t.arrive(t.raw("Data <smalldata@gmail.com>", "Re: request (DR-BBBBBB)", "We have erased your personal data from our systems.")); val x = Mailbox.find(t.box(), with(req("c1", ref = "DR-AAAAAA"), req("c2", ref = "DR-BBBBBB")), listOf(a, b)).single(); assertEquals("c2", x.firm); assertTrue(x.sure) }
    @Test fun l_adsDoNotPushOutTheRealReply() { t.start(); t.arrive(t.raw("Data <smalldata@gmail.com>", "Re: request (DR-AAAAAA)", "We have erased your personal data.")); repeat(21) { t.arrive(t.raw("Data <smalldata@gmail.com>", "Spring offers $it", "Join our webinar.")) }; assertTrue(Mailbox.find(t.box(), with(req("c1")), listOf(a)).single().sure) }
    @Test fun m_switchingOffStopsTheRest() { t.start(); val ok = mutableListOf<String>(); val bad = mutableListOf<MailError.Why>(); Mailbox.send(t.box(), "Alex", listOf("1", "2", "3").map { it to Letter("$it@example.org", "S", "B") }, { ok += it; Net.on = { false } }, { _, e -> bad += e.why }); assertEquals(listOf("1"), ok); assertEquals(1, t.gm.receivedMessages.size); assertTrue(bad.all { it == MailError.Why.SWITCHED_OFF }) }
    /** Stopping work under way must not leave "the internet switch is off" on the screen after a lock. */
    @Test fun m_lockingDuringACheckIsNotAnError() {
        t.start(); Repo.update { with(req("caci")) }; Repo.connect(t.box()); Repo.setPassword("a long pass phrase".toCharArray()); val asked = java.util.concurrent.atomic.AtomicInteger(); Net.on = { if (asked.incrementAndGet() == 3) Repo.lock(); Repo.state.online }
        Post.check(true); until("the check") { !Post.checking }; assertTrue(Repo.locked); assertTrue(asked.get() >= 3); assertNull(Post.trouble)
    }
    @Test fun n_leavingWhileItChecksCancelsTheConnection() {
        Repo.update { with().copy(online = true, profile = ALEX.copy(email = "alex@gmail.com")) }; val go = java.util.concurrent.CountDownLatch(1); var done = false; Post.trial = { go.await(); done = true }; open("internet", "connect:GMAIL"); rule.onNodeWithText("App password").performTextInput("abcdefghijklmnop"); rule.mainClock.autoAdvance = false; rule.onNodeWithText("Connect").performClick(); repeat(3) { rule.mainClock.advanceTimeByFrame() }
        rule.onNodeWithContentDescription("Back").performClick(); rule.mainClock.advanceTimeBy(1000); rule.mainClock.autoAdvance = true; rule.waitForIdle(); rule.runOnIdle { Repo.update { it.copy(online = false) } }; go.countDown(); until("the check") { done }; Thread.sleep(200); shadowOf(Looper.getMainLooper()).idle(); rule.waitForIdle(); assertNull("not saved", Repo.state.mail); assertFalse("stays off", Repo.state.online); assertTrue("same page", shown("Internet switch"))
    }
    @Test fun o_checkingWithNothingOpenIsNotOffered() { Repo.update { with().copy(online = true, mail = box) }; open("internet"); assertFalse(shown("Check for replies")) }
    @Test fun p_aWrongDateOnAnEmailIsNotBelieved() { t.start(); t.arrive(t.raw("Data <smalldata@gmail.com>", "Re: request (DR-AAAAAA)", "We have erased your personal data.").replace(Regex("Date: [^\r]+"), "Date: Mon, 6 Jan 2042 10:00:00 +0000")); assertEquals(today, Mailbox.find(t.box(), with(req("c1")), listOf(a)).single().day) }

    @Test fun ff_aNewRoundTakesItsUnreadRepliesWithIt() {
        val old = req("caci", 400).copy(outcome = Outcome.REMOVED, closed = today.minusDays(380)); Repo.update { with(old, req("acxiom")).copy(roundMonths = 6, found = listOf(Found("x1", "caci", "data@caci.co.uk", today.minusDays(390), "Re: request", "We have received your request.", false, true, false), Found("x2", "acxiom", "data@acxiom.com", today, "Re: request", "We have received your request.", false, true, false))) }
        Repo.newRound(); assertEquals(1, Repo.state.past.size); assertEquals("a reply nobody can open any more", listOf("x2"), Repo.state.found.map { it.id })
    }

    @Test fun gg_aFirmWithForeignLettersInItsAddressDoesNotStopTheCheck() {
        t.start(); val m = Firm.custom("c3", "M\u00fcller", "info@m\u00fcller.de", null); val j = Firm.custom("c4", "J\u00f6rg", "j\u00f6rg@gmail.com", null); val w = Firm.custom("c5", "Web", null, "https://m\u00fcller.de/form")
        t.arrive(t.raw("Data <smalldata@gmail.com>", "Re: request (DR-AAAAAA)", "We have erased your personal data.")); t.arrive(t.raw("Info <info@xn--mller-kva.de>", "Re: request (DR-CCCCCC)", "We have erased your personal data."))
        assertEquals(setOf("c1", "c3"), Mailbox.find(t.box(), with(req("c1"), req("c3", ref = "DR-CCCCCC"), req("c4", ref = "DR-DDDDDD"), req("c5", ref = "DR-EEEEEE")), listOf(a, m, j, w)).map { it.firm }.toSet()); assertTrue("known as the firm's own", Mailbox.belongs("info@xn--mller-kva.de", m))
    }

    // ---- Deleting everything ----
    @Test fun q_deletingClearsTheReminder() {
        Repo.onChange = { Reminders.schedule(app) }; Repo.update { with(req("caci", 60)).copy(notify = Notify.FULL) }; Reminders.check(app, today.atTime(12, 0)); val m = app.getSystemService(NotificationManager::class.java); assertEquals(1, m.activeNotifications.size); Repo.erase(); assertEquals(0, m.activeNotifications.size)
    }
    @Test fun q_deletingWhileSendingLeavesNothing() { t.start(); Repo.update { with() }; Repo.connect(t.box()); Post.send(listOf("caci" to Letter("a@example.org", "S", "B")), { Repo.sent(it, "DR-AAAAAA", setOf(Detail.NAME), "private") }); Repo.erase(); until("the end") { !Post.sending }; assertEquals(AppState(), Repo.state) }

    @Test fun r_usePasswordDoesNotKeepTheAppOpen() { Repo.update { with().copy(phoneLock = true, lockMinutes = 0) }; Lock.hold(); PhoneCheck.cancel(); Lock.left(); later(1); assertTrue(Repo.locked); Lock.back() }
    @Test fun s_twoChangesAtOnceAreBothKept() { Repo.update { with() }; val w = listOf("x", "y").map { n -> thread { repeat(120) { i -> Repo.update { s -> s.copy(lookups = s.lookups + ("$n$i" to Lookup.LISTED)) } } } }; w.forEach { it.join() }; assertEquals(242, Repo.state.lookups.size) }
    /** An email dealt with before the backup stays dealt with. One dealt with after it isn't in the restored record, so it has to come back. */
    @Test fun t_restoringKeepsRepliesAlreadyDealtWith() {
        val pw = { "correct horse battery".toCharArray() }; Repo.update { with(req("caci")).copy(online = true, mail = box, handled = setOf("i1-1")) }; val b = Backup.write(Repo.state, pw()); Repo.handled("i1-2")
        Repo.restore(Backup.read(b, pw())); assertEquals(setOf("i1-1"), Repo.state.handled); assertEquals(box, Repo.state.mail)
    }
    @Test fun u_extraDetailsAreAddedToTheRecord() { emailApp(); Repo.update { with(req("caci")).copy(profile = ALEX.copy(phone = "01632 960001")) }; open("follow:INFO:caci"); tap("Phone"); tap("Open in my email app"); tap("Yes, it's sent"); assertTrue(Detail.PHONE in Repo.state.requests.getValue("caci").shared) }
    @Test fun v_aClockThatWasWrongDoesNotStopReminders() = assertTrue(Plan(Notify.FULL, true, emptyList()).remindToday(today, today.plusYears(2)))

    /** Anything set here beats the phone's own later changes, so it must hold the language and nothing else. */
    @Test @Config(sdk = [30]) fun w_aChosenLanguageStillFollowsThePhone() {
        File(app.noBackupFilesDir, "language").writeText("de"); var set: Configuration? = null; val c = Lang.wrap(object : android.content.ContextWrapper(app) { override fun createConfigurationContext(o: Configuration): android.content.Context { set = o; return super.createConfigurationContext(o) } })
        assertEquals("Weiter", c.getString(R.string.next)); assertEquals("dark mode", 0, set!!.uiMode); assertEquals("text size", 0f, set!!.fontScale); assertEquals("turning the phone", Configuration.ORIENTATION_UNDEFINED, set!!.orientation)
    }

    @Test fun x_everySwitchHasAName() {
        Repo.update { with().copy(online = true, mail = box) }; val at = androidx.compose.runtime.mutableStateOf("internet"); rule.setContent { RemovalTheme(true) { androidx.compose.runtime.key(at.value) { Shell(if (at.value.isEmpty()) Tab.SETTINGS else Tab.HOME, listOf(at.value).filter { it.isNotEmpty() }) } } }
        val bad = mutableListOf<String>(); listOf("internet", "", "details", "all:caci,experian").forEach { p -> rule.runOnIdle { at.value = p }; rule.waitForIdle(); rule.onAllNodes(isToggleable()).fetchSemanticsNodes().forEach { n -> if (n.config.getOrNull(SemanticsProperties.Text).isNullOrEmpty() && n.config.getOrNull(SemanticsProperties.ContentDescription).isNullOrEmpty()) bad += p } }; assertEquals(emptyList<String>(), bad)
    }
    @Test fun y_oneMinuteIsNotOneMinutes() { Repo.update { with() }; Repo.setPassword("correct horse battery".toCharArray()); Repo.lock(); repeat(5) { Repo.tries.failed() }; rule.setContent { RemovalTheme(true) { Backdrop { LockScreen() } } }; until("the wait") { shown("Too many wrong tries") }; assertFalse(shown("1 minutes") && !shown("11 minutes")) }

    @Test fun z_aBackupInterruptedByAndroidSaysSo() {
        Repo.update { with() }; val file = Answers(null); val s = StateRestorationTester(rule); s.setContent { CompositionLocalProvider(LocalActivityResultRegistryOwner provides file) { RemovalTheme(true) { Shell(start = listOf("backup")) } } }; rule.waitForIdle()
        rule.onNodeWithText("New password").performTextInput("purple kettle marathon"); rule.onNodeWithText("Type it again").performTextInput("purple kettle marathon"); tap("Choose where to save it"); until("the file picker") { file.asked == 1 }; s.emulateSavedInstanceStateRestore(); rule.runOnIdle { file.activityResultRegistry.dispatchResult(file.code, Uri.parse("content://x/y")) }; until("a message") { shown("couldn't be saved") }
    }

    // ---- Screens ----
    @Test fun aa_pagesEndAboveThePhonesButtons() {
        Repo.update { with() }; rule.runOnUiThread { androidx.core.view.WindowCompat.setDecorFitsSystemWindows(rule.activity.window, false) }; open("optouts"); val root = rule.activity.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0)
        rule.runOnUiThread { androidx.core.view.ViewCompat.dispatchApplyWindowInsets(root, androidx.core.view.WindowInsetsCompat.Builder().setInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars(), androidx.core.graphics.Insets.of(0, 0, 0, 144)).build()) }; rule.waitForIdle()
        val last = rule.onNodeWithText("Scammers ignore these lists", substring = true); rule.onAllNodes(hasScrollAction()).onLast().performTouchInput { repeat(12) { swipeUp(durationMillis = 60) } }; rule.waitForIdle(); val b = last.fetchSemanticsNode().boundsInRoot; val h = rule.onRoot().fetchSemanticsNode().size.height; assertTrue("${b.bottom} of $h", b.bottom <= h - 144)
    }
    @Test fun bb_aPageLeftOpenMovesOnToTheNewDay() { Repo.update { with(req("caci")) }; open(); assertTrue(shown("You're up to date") || shown("Write to")); assertFalse(shown("CACI is late")); try { rule.runOnIdle { uk.jj.removal.ui.Now.refresh(today.plusDays(40)) }; rule.waitForIdle(); assertTrue(shown("CACI is late")) } finally { uk.jj.removal.ui.Now.refresh() } }
    @Test @Config(sdk = [30]) fun cc_theAppSwitcherHidesALockedApp() {
        Repo.update { with().copy(phoneLock = true) }; Repo.phoneUnlock(); val c = org.robolectric.Robolectric.buildActivity(MainActivity::class.java).create().start().resume(); fun secret() = c.get().window.attributes.flags.and(android.view.WindowManager.LayoutParams.FLAG_SECURE) != 0
        assertFalse("screenshots still work", secret()); c.pause(); assertTrue(secret()); c.resume(); assertFalse(secret()); Repo.update { it.copy(phoneLock = false) }; c.pause(); assertFalse("nothing to hide without a lock", secret()); c.stop().destroy()
    }
    @Test fun dd_nothingDeletedIsNotGoodNews() {
        val r = req("caci"); val f = Repo.firm("caci"); val gone = uk.jj.removal.letters.Guess.REMOVED
        fun guess(t: String) = uk.jj.removal.letters.ReplyReader.read(t, r, f, Repo.firms, ALEX).guess
        listOf("Your data was never deleted.", "No data has been deleted.", "Nothing has been deleted at this stage.", "None of your records have been erased.", "The deletion of your data is not complete.", "Es wurden keine Daten gelöscht.", "Aucune donnée n'a été supprimée.", "Nessun dato è stato cancellato.", "Sus datos no han sido suprimidos.").forEach { assertNotEquals(it, gone, guess(it)) }
        listOf("Your data has been deleted and no copies remain.", "We have deleted your data and hold nothing further.", "The deletion of your data is now complete.", "Wir haben Ihre Daten gelöscht und speichern keine weiteren Daten.", "Vos données ont été supprimées.", "Sus datos han sido suprimidos.").forEach { assertEquals(it, gone, guess(it)) }
    }
    @Test @Config(qualifiers = "en-rGB-w360dp-h640dp-xhdpi", fontScale = 2f) fun ee_theOpeningFitsWithTheLargestText() {
        rule.setContent { RemovalTheme(true) { Backdrop { uk.jj.removal.ui.opening.OpeningCanvas({ 2000f }, Modifier.fillMaxSize()) } } }; rule.waitForIdle(); val v = rule.activity.window.decorView; val b = android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888); rule.runOnUiThread { v.draw(android.graphics.Canvas(b)) }
        // The background changes smoothly from top to bottom, so a jump at the very edge can only be a letter running off the screen.
        for (x in listOf(1, b.width - 2)) for (y in b.height / 3 until b.height - 1) { val p = b.getPixel(x, y); val q = b.getPixel(x, y + 1); assertTrue("$x,$y", listOf(16, 8, 0).all { kotlin.math.abs(((p shr it) and 255) - ((q shr it) and 255)) < 10 }) }
    }
}
