// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uk.jj.removal.data.*
import uk.jj.removal.mail.Net
import uk.jj.removal.security.Argon2
import uk.jj.removal.security.PasswordBox
import uk.jj.removal.ui.lock.LockScreen
import uk.jj.removal.ui.mail.Post
import uk.jj.removal.ui.theme.*

/** Taps through the stage 3 screens as a user would, with real saving and, where it matters, a real mail server. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "en-rGB-w400dp-h860dp-xxhdpi", application = android.app.Application::class)
class JourneyTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val app = ApplicationProvider.getApplicationContext<android.app.Application>(); private val seal = FakeSeal(); private val normal = PasswordBox.choices; private val t = TestMail()
    @Before fun start() { PasswordBox.choices = listOf(Argon2.Params(8192, 1, 1)); app.noBackupFilesDir.listFiles()?.forEach { it.deleteRecursively() }; Repo.onChange = {}; Repo.reset(); Repo.init(app, seal); Post.clear() }
    @After fun stop() { PasswordBox.choices = normal; runCatching { t.stop() }; Repo.reset(); Net.on = { false } }

    private fun tap(x: String, last: Boolean = false) { rule.waitForIdle(); val n = rule.onAllNodesWithText(x).let { if (last) it.onLast() else it.onFirst() }; runCatching { n.performScrollTo() }; n.performClick(); rule.waitForIdle() }
    private fun see(x: String) = rule.onAllNodesWithText(x, substring = true).onFirst().assertExists(x)
    /** Real work happens on other threads, so this waits for the screen to catch up. */
    private fun until(what: String, ok: () -> Boolean) { val end = System.currentTimeMillis() + 20_000; while (System.currentTimeMillis() < end) { shadowOf(Looper.getMainLooper()).idle(); rule.waitForIdle(); if (ok()) return; Thread.sleep(30) }; fail("Waited too long for: $what") }
    private fun shown(x: String) = rule.onAllNodesWithText(x, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun open(place: List<String> = emptyList()) { rule.setContent { RemovalTheme(true) { if (Repo.locked) Backdrop { LockScreen() } else Shell(start = place) } }; rule.waitForIdle() }

    @Test fun sendsEverythingThenFindsAndSavesTheReply() {
        t.start(); val firms = Repo.firms; Repo.update { AppState(ALEX, true, mapOf("192" to Lookup.NOT_LISTED, "ukphonebook" to Lookup.NOT_LISTED), openRegister = java.time.LocalDate.now()) }; Repo.connect(t.box()); Net.on = { Repo.state.online }
        val ids = Rules.queue(firms, Repo.state).filter { it.method == Method.EMAIL }.map { it.id }.take(4); assertEquals(4, ids.size); val names = ids.map { Repo.firm(it).name }
        open(listOf("all:" + ids.joinToString(",")))
        // One firm is unticked and one letter loses the address before anything goes.
        rule.onAllNodes(isToggleable())[1].performClick(); tap(names[2]); tap("Address"); assertEquals(0, t.gm.receivedMessages.size); tap("Send 3 letters")
        until("letters sent") { !Post.sending && shown("3 letters sent") }; assertEquals(3, t.gm.receivedMessages.size); assertEquals(ids.toSet() - ids[1], Repo.state.requests.keys)
        assertFalse(Detail.ADDRESS in Repo.state.requests.getValue(ids[2]).shared); val bodies = t.gm.receivedMessages.map { it.subject + it.content }; assertTrue("1 Sample Street" in bodies.first { Repo.state.requests.getValue(ids[0]).ref in it }); assertFalse("1 Sample Street" in bodies.first { Repo.state.requests.getValue(ids[2]).ref in it })
        // The firm answers.
        val r = Repo.state.requests.getValue(ids[0]); t.arrive(t.raw("Privacy <${Repo.firm(ids[0]).email}>", "Re: request (${r.ref})", "Dear Alex,\r\n\r\nWe have deleted your personal data from our systems."))
        tap("See my requests"); tap("Check for replies"); until("a reply") { shown("${names[0]} has replied") }; tap("${names[0]} has replied"); see("We have deleted your personal data"); see("They've removed my details"); tap("Save")
        val done = Repo.state.requests.getValue(ids[0]); assertEquals(Outcome.REMOVED, done.outcome); assertTrue(done.events.any { it.act == Act.REPLY && "deleted your personal data" in it.text }); assertTrue(Repo.state.found.isEmpty())
        rule.runOnIdle { Post.check(true) }; until("second check") { !Post.checking }; assertTrue("not offered twice", Repo.state.found.isEmpty())
    }
    @Test fun aProblemIsExplainedAndNothingIsMarkedSent() {
        t.start(); Repo.update { AppState(ALEX, true) }; Repo.connect(t.box("changed at the provider")); Net.on = { Repo.state.online }; open(listOf("all:caci,experian")); tap("Send 2 letters"); until("an answer") { !Post.sending && shown("Some didn't go") }
        see("didn't accept the address or app password"); assertTrue(Repo.state.requests.isEmpty()); Repo.connect(t.box()); tap("Try those again"); tap("Send 2 letters"); until("sent") { !Post.sending && Repo.state.requests.size == 2 }; assertEquals(2, t.gm.receivedMessages.size)
    }
    @Test fun oneLetterGoesStraightFromTheApp() { t.start(); Repo.update { AppState(ALEX, true) }; Repo.connect(t.box()); Net.on = { Repo.state.online }; open(listOf("send:caci")); tap("Send now"); until("sent") { "caci" in Repo.state.requests }; assertEquals(1, t.gm.receivedMessages.size); until("finished page") { shown("See my requests") } }

    @Test fun connectingChecksBeforeSavingAnything() {
        Repo.update { AppState(ALEX.copy(email = "alex@gmail.com"), true) }; Net.on = { false }; open(listOf("internet")); assertTrue(shown("Stay offline")); rule.onAllNodes(isToggleable()).onFirst().performClick(); rule.waitForIdle(); assertTrue(Repo.state.online); see("Outlook, Hotmail or Live?"); tap("Gmail"); see("16 letters")
        tap("Connect"); see("Needed"); rule.onNodeWithText("App password").performTextInput("abcd efgh ijkl mnop"); tap("Connect"); until("an answer") { shown("internet switch is off") }; assertNull(Repo.state.mail)
        rule.onNodeWithText("Email address").performTextReplacement("alex@hotmail.co.uk"); see("Microsoft addresses can't connect")
    }
    @Test fun disconnectingClearsThePassword() {
        shadowOf(app.packageManager).addResolveInfoForIntent(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://example.com")).addCategory(android.content.Intent.CATEGORY_BROWSABLE), android.content.pm.ResolveInfo())
        Repo.update { AppState(ALEX, true) }; Repo.connect(uk.jj.removal.mail.Provider.GMAIL.mail("alex@gmail.com", "secretpass")); Net.on = { false }; open(listOf("internet")); tap("Disconnect my mailbox"); tap("Disconnect"); assertNull(Repo.state.mail); assertFalse(Repo.state.online); see("fully offline")
    }

    @Test fun settingAPasswordLocksAndUnlocks() {
        Repo.update { AppState(ALEX, true) }; open(listOf("lock")); tap("Its own password"); tap("Save"); see("Too easy to guess"); rule.onNodeWithText("New password").performTextInput("purple kettle marathon"); rule.onNodeWithText("Type it again").performTextInput("purple kettle marathom"); tap("Save"); see("don't match"); assertFalse(Repo.guarded)
        rule.onNodeWithText("Type it again").performTextReplacement("purple kettle marathon"); tap("I understand it can't be recovered if I forget it"); tap("Save"); until("a password") { Repo.guarded }; assertFalse(Repo.locked)
        rule.runOnIdle { Repo.lock() }; see("Delist Me is locked"); assertFalse(shown("Alex")); rule.onNodeWithText("Password").performTextInput("not it at all"); tap("Unlock"); until("an error") { shown("isn't right") }; assertTrue(Repo.locked)
        rule.onNodeWithText("Password").performTextInput("purple kettle marathon"); tap("Unlock"); until("unlocked") { !Repo.locked }; assertEquals("Alex", Repo.state.profile.first)
    }
    @Test fun turningTheLockOffNeedsThePassword() {
        Repo.update { AppState(ALEX, true) }; Repo.setPassword("purple kettle marathon".toCharArray()); open(listOf("lock")); tap("Off"); see("First, your current password"); assertTrue(Repo.guarded); rule.onNodeWithText("Password").performTextInput("wrong one here"); tap("Next"); until("an error") { shown("isn't right") }; assertTrue(Repo.guarded)
        rule.onNodeWithText("Password").performTextInput("purple kettle marathon"); tap("Next"); until("off") { !Repo.guarded }; assertFalse(Repo.hasLock)
    }
    @Test fun forgettingItOffersAFreshStart() { Repo.update { AppState(ALEX, true) }; Repo.setPassword("purple kettle marathon".toCharArray()); Repo.lock(); open(); tap("Forgot your password?"); see("can't be reset"); tap("Erase and start again"); assertFalse(Repo.locked); assertEquals(AppState(), Repo.state) }

    @Test fun optOutsAreRememberedAndTheTextIsReady() {
        shadowOf(app.packageManager).addResolveInfoForIntent(android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:85095")), android.content.pm.ResolveInfo())
        Repo.update { AppState(ALEX, true) }; open(listOf("optouts")); tap("Text it for free"); val i = shadowOf(app).nextStartedActivity; assertEquals("smsto:85095", i.data.toString()); assertEquals("TPS alex@example.com", i.getStringExtra("sms_body"))
        tap("I've done this"); assertEquals(java.time.LocalDate.now(), Repo.state.optOuts["MPS"]); see("Done on"); tap("Mark as not done"); assertTrue(Repo.state.optOuts.isEmpty())
    }
    /** About opens the source code page, and only when it's tapped. */
    @Test fun aboutOpensTheSourceCode() {
        Repo.update { AppState(ALEX, true) }; open(listOf("about")); assertNull(shadowOf(app).nextStartedActivity); tap("Source code")
        val i = shadowOf(app).nextStartedActivity; assertEquals(android.content.Intent.ACTION_VIEW, i.action); assertEquals("https://github.com/CustomGPTer/delistme", i.data.toString())
    }
}
