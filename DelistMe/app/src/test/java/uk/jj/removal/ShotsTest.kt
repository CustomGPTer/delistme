// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uk.jj.removal.data.*
import uk.jj.removal.ui.lock.LockScreen
import uk.jj.removal.ui.opening.OpeningCanvas
import uk.jj.removal.ui.setup.*
import uk.jj.removal.ui.theme.*
import java.io.File
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "en-rGB-w400dp-h860dp-xxhdpi", application = android.app.Application::class)
class ShotsTest : Samples() {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val out = File(System.getProperty("shots.dir") ?: "build/shots").apply { mkdirs() }

    private fun show(s: AppState = fresh, dark: Boolean = true, content: @Composable () -> Unit) {
        uk.jj.removal.ui.Lang.settle(rule.activity); uk.jj.removal.ui.mail.Post.clear(); Repo.preview(s, Codec.firms(app.assets.open("firms.json").use { it.readBytes().decodeToString() })); rule.setContent { RemovalTheme(dark) { content() } }; rule.mainClock.advanceTimeBy(1500); rule.waitForIdle() }
    private fun save(name: String) { val v = rule.activity.window.decorView; val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); rule.runOnUiThread { v.draw(Canvas(b)) }; File(out, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
    private fun shot(name: String, s: AppState = fresh, dark: Boolean = true, content: @Composable () -> Unit) { show(s, dark, content); save(name) }

    private fun open(t: Float, dark: Boolean = true) = shot("01_open_${if (dark) "d" else "l"}_${t.toInt()}", dark = dark) { Backdrop { OpeningCanvas({ t }, Modifier.fillMaxSize()) } }
    @Test fun open0300() = open(300f); @Test fun open0700() = open(700f); @Test fun open1000() = open(1000f); @Test fun open1200() = open(1200f); @Test fun open1450() = open(1450f); @Test fun open2000() = open(2000f)
    @Test fun openLight1000() = open(1000f, false); @Test fun openLight2000() = open(2000f, false)
    @Test fun welcome() = shot("02_welcome") { Backdrop { Welcome {} } }
    @Test fun you() = shot("03_you") { Backdrop { YouStep(ALEX, {}, {}) {} } }
    @Test fun narrow() { show(AppState()) { Backdrop { Setup() } }; rule.onNodeWithText("Get started").performClick(); rule.onNodeWithText("Next").performClick(); rule.waitForIdle(); rule.onNodeWithText("Check this email address").assertExists(); save("04_errors") }
    @Test fun homeFresh() = shot("05_home_fresh") { Shell() }
    @Test fun homeBusy() = shot("06_home_busy", busy) { Shell() }
    @Test fun homeLight() = shot("07_home_light", busy, false) { Shell() }
    @Test fun firmsList() = shot("08_firms", busy.copy(requests = emptyMap())) { Shell(Tab.FIRMS) }
    @Test fun firmsLight() = shot("09_firms_light", fresh, false) { Shell(Tab.FIRMS) }
    @Test fun firm192() = shot("10_firm_192") { Shell(start = listOf("firm:192")) }
    @Test fun firmGerman() = shot("11_firm_de") { Shell(start = listOf("firm:azdirect")) }
    @Test fun send() = shot("12_send") { Shell(start = listOf("send:caci,experian,transunion")) }
    @Test fun sendLight() = shot("13_send_light", dark = false) { Shell(start = listOf("send:azdirect")) }
    @Test fun form() = shot("14_form", busy.copy(requests = emptyMap())) { Shell(start = listOf("send:192")) }
    @Test fun register() = shot("15_register") { Shell(start = listOf("register")) }
    @Test fun requests() = shot("16_requests", busy) { Shell(Tab.REQUESTS) }
    @Test fun requestLate() = shot("25_request_late", busy) { Shell(start = listOf("req:acxiom")) }
    @Test fun requestLong() = shot("26_request_long", long) { Shell(start = listOf("req:caci")) }
    @Test fun requestLongLight() = shot("27_request_long_light", long, false) { Shell(start = listOf("req:caci")) }
    @Test fun requestDone() = shot("28_request_done", busy) { Shell(start = listOf("req:experian")) }
    @Test fun replyEmpty() = shot("29_reply_empty", busy) { Shell(start = listOf("reply:")) }
    @Test fun replyRead() { Repo.incoming = refused; shot("30_reply_read", busy) { Shell(start = listOf("reply:caci")) } }
    @Test fun replyReadLight() { Repo.incoming = "We've now deleted your personal data from our systems."; shot("31_reply_light", busy, false) { Shell(start = listOf("reply:transunion")) } }
    @Test fun replyWho() { Repo.incoming = "Hello, please see attached."; shot("32_reply_who", busy) { Shell(start = listOf("reply:")) } }
    @Test fun replyUnsure() { Repo.incoming = "Hello, please see attached."; shot("33_reply_unsure", busy) { Shell(start = listOf("reply:caci")) } }
    @Test fun followChase() = shot("34_chase", busy) { Shell(start = listOf("follow:CHASE:acxiom")) }
    @Test fun followId() = shot("35_id", busy, false) { Shell(start = listOf("follow:ID:caci")) }
    @Test fun followInfo() { show(busy) { Shell(start = listOf("follow:INFO:caci")) }; rule.onNodeWithText("Previous addresses").performClick(); rule.waitForIdle(); save("36_info") }
    @Test fun followRegulator() = shot("37_regulator", long) { Shell(start = listOf("follow:REGULATOR:caci")) }
    @Test fun addFirm() = shot("38_add_firm", busy) { Shell(start = listOf("add:caci")) }
    @Test fun homeAgain() = shot("39_home_again", AppState(me, true, mapOf("192" to Lookup.NOT_LISTED, "ukphonebook" to Lookup.NOT_LISTED), Rules.queue(Codec.firms(app.assets.open("firms.json").use { it.readBytes().decodeToString() }), fresh).associate { it.id to req(it.id, 120, Outcome.REMOVED).copy(closed = today.minusDays(100)) }, today)) { Shell() }
    @Test @Config(qualifiers = "en-rGB-w360dp-h640dp-xhdpi", fontScale = 1.3f) fun smallRequest() = shot("41_small_request", long) { Shell(start = listOf("req:caci")) }
    @Test fun requestsNone() = shot("17_requests_none") { Shell(Tab.REQUESTS) }
    @Test fun settings() = shot("18_settings") { Shell(Tab.SETTINGS) }
    @Test fun details() = shot("19_details") { Shell(start = listOf("details")) }
    @Test fun protection() = shot("20_protection") { Shell(start = listOf("protection")) }
    @Test fun about() = shot("21_about", dark = false) { Shell(start = listOf("about")) }
    @Test @Config(qualifiers = "en-rGB-w900dp-h1200dp-xhdpi") fun tablet() = shot("22_tablet", busy) { Shell() }
    @Test @Config(qualifiers = "en-rGB-w1280dp-h800dp-land-xhdpi") fun tabletWide() = shot("90_tablet_wide", busy) { Shell() }
    @Test @Config(qualifiers = "en-rGB-w1280dp-h800dp-land-xhdpi") fun tabletWideFirm() = shot("91_tablet_firm", busy.copy(requests = emptyMap()), false) { Shell(Tab.FIRMS, listOf("firm:192")) }
    @Test @Config(qualifiers = "en-rGB-w1280dp-h800dp-land-xhdpi") fun tabletWideSettings() = shot("92_tablet_settings", busy) { Shell(Tab.SETTINGS) }
    @Test @Config(qualifiers = "en-rGB-w1280dp-h800dp-land-xhdpi") fun tabletWideRequest() = shot("93_tablet_request", busy) { Shell(Tab.REQUESTS, listOf("req:acxiom")) }
    @Test @Config(qualifiers = "en-rGB-w690dp-h830dp-xhdpi") fun foldOpen() = shot("94_fold_open", busy) { Shell() }
    @Test @Config(qualifiers = "en-rGB-w860dp-h380dp-land-xhdpi") fun phoneSideways() = shot("95_sideways", busy) { Shell() }
    @Test @Config(qualifiers = "en-rGB-w1280dp-h800dp-land-xhdpi") fun choosingInTheListReplacesThePage() { show(busy) { Shell(Tab.REQUESTS) }; rule.onNodeWithText("Acxiom").performClick(); rule.waitForIdle(); rule.onNodeWithText("CACI").performClick(); rule.waitForIdle(); rule.onNodeWithContentDescription("Back").performClick(); rule.waitForIdle(); rule.onNodeWithText("Choose something to see it here").assertExists() }
    @Test @Config(qualifiers = "en-rGB-w400dp-h1100dp-xxhdpi") fun languages() = shot("96_languages") { Shell(start = listOf("language")) }
    @Test @Config(qualifiers = "en-rGB-w360dp-h640dp-xhdpi", fontScale = 1.3f) fun smallBigText() = shot("23_small_bigtext", busy) { Shell() }
    @Test @Config(qualifiers = "en-rGB-w360dp-h640dp-xhdpi", fontScale = 1.3f) fun smallSend() = shot("24_small_send") { Shell(start = listOf("send:caci,experian")) }

    /** Presses the real buttons: the letter must reach the email app exactly as shown. */
    @Test fun emailAppGetsTheLetter() {
        shadowOf(app.packageManager).addResolveInfoForIntent(android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:")), android.content.pm.ResolveInfo())
        show { Shell(start = listOf("send:caci,experian")) }; rule.onNodeWithText("Open in my email app").performClick(); rule.waitForIdle()
        val i = shadowOf(app).nextStartedActivity; assertEquals(android.content.Intent.ACTION_SENDTO, i.action); val u = android.net.Uri.decode(i.data.toString())
        assertTrue(u.startsWith("mailto:compliance@caci.co.uk?subject=Data protection request")); assertTrue("1 Sample Street" in u); assertFalse("960001" in u || "1980" in u)
        rule.onNodeWithText("Did you send it?").assertExists()
    }

    @Test fun icon() { val d = androidx.core.content.ContextCompat.getDrawable(app, R.mipmap.ic_launcher)!!; val b = Bitmap.createBitmap(432, 432, Bitmap.Config.ARGB_8888); d.setBounds(0, 0, 432, 432); d.draw(Canvas(b)); File(out, "00_icon.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }

    /** Taps through everything a new user does, with real encrypted saving, and checks what was stored at the end. */
    @Test fun wholeJourney() {
        val pm = shadowOf(app.packageManager); val any = android.content.pm.ResolveInfo()
        pm.addResolveInfoForIntent(android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:")), any)
        File(app.noBackupFilesDir, "secure").deleteRecursively(); val seal = FakeSeal(); Repo.reset(); Repo.init(app, seal); assertEquals(Repo.Load.READY, Repo.load); assertFalse(Repo.state.setUp)
        rule.setContent { RemovalTheme(true) { if (Repo.state.setUp) Shell() else Backdrop { Setup() } } }
        fun tap(t: String) { rule.waitForIdle(); rule.onAllNodesWithText(t).onFirst().performScrollToIfNeeded().performClick(); rule.waitForIdle() }
        fun type(l: String, v: String) = rule.onNodeWithText(l).performTextInput(v)
        tap("Get started"); type("First name", " Alex "); type("Last name", "Example"); type("House and street", "1 Sample Street"); type("Town or city", "Anytown"); type("Postcode", "ab1 2cd"); type("Email", "alex@example.com")
        tap("Next"); tap("Next"); assertFalse(Repo.state.setUp); rule.onAllNodesWithText("Stay offline").onLast().performClick(); rule.waitForIdle(); assertFalse(Repo.state.online); assertEquals("AB1 2CD", Repo.state.profile.address.postcode); assertEquals("Alex", Repo.state.profile.first)
        tap("Show me how"); tap("I've opted out"); assertNotNull(Repo.state.openRegister)
        tap("Check now"); tap("Yes, I'm listed"); rule.onNodeWithContentDescription("Back").performClick(); tap("Check now"); tap("No, I'm not there"); rule.onNodeWithContentDescription("Back").performClick()
        tap("Start sending"); rule.onNodeWithText("Request 1 of 9").assertExists(); tap("Open their form"); tap("Yes, it's sent"); assertTrue("192" in Repo.state.requests)
        tap("Skip this one"); rule.onNodeWithText("TransUnion").assertExists(); tap("Address"); tap("Open in my email app"); tap("Not yet"); tap("Open in my email app"); tap("Yes, it's sent")
        assertEquals(setOf(Detail.NAME), Repo.state.requests.getValue("transunion").shared); assertFalse("experian" in Repo.state.requests)
        repeat(6) { rule.waitForIdle(); if (rule.onAllNodesWithText("Open in my email app").fetchSemanticsNodes().isNotEmpty()) tap("Open in my email app") else tap("Open their form"); tap("Yes, it's sent") }
        rule.onNodeWithText("All sent").assertExists(); assertEquals(8, Repo.state.requests.size); save("42_finished")
        // Without permission Android refuses; the choice is only saved once it's allowed.
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS); tap("Turn on reminders"); assertEquals(Notify.DISCREET, Repo.state.notify)
        tap("See my requests"); tap("CACI"); tap("They've replied"); tap("Choose it myself"); tap("They've removed my details"); tap("Save"); assertEquals(Outcome.REMOVED, Repo.state.requests.getValue("caci").outcome)
        // A reply shared from the email app finds its own request, names its source, and leads to the right letter.
        rule.onNodeWithContentDescription("Back").performClick(); val ref = Repo.state.requests.getValue("transunion").ref
        rule.runOnIdle { Repo.incoming = "Re: request ($ref)\n\nWe got your details from Merkle. Please send a copy of your passport."; Repo.arrived = true }; rule.waitForIdle()
        rule.onNodeWithText("They want proof of who I am").assertExists(); tap("Merkle UK"); assertEquals("transunion", Repo.state.named["merkle"]); tap("Save and see my answer"); rule.onNodeWithText("They want ID").assertExists(); assertNull(Repo.incoming)
        while (shadowOf(app).nextStartedActivity != null) Unit
        tap("Open in my email app"); val sent = android.net.Uri.decode(shadowOf(app).nextStartedActivity.data.toString()); assertTrue(sent, "ukconsumer@transunion.com" in sent && "Article 12(6)" in sent); tap("Yes, it's sent")
        assertEquals(listOf(Act.SENT, Act.REPLY, Act.ID_ANSWER), Repo.state.requests.getValue("transunion").events.map { it.act }); rule.onNodeWithText("You questioned their need for ID").assertExists()
        // Close the app and open it again: everything is still there.
        val before = Repo.state; Repo.reset(); Repo.init(app, seal); assertEquals(before, Repo.state)
        Repo.erase(); assertEquals(AppState(), Repo.state); assertEquals(0, File(app.noBackupFilesDir, "secure").listFiles()!!.size)
    }
    private fun SemanticsNodeInteraction.performScrollToIfNeeded() = apply { runCatching { performScrollTo() } }

    // ---- Stage 3 ----
    @Test fun welcomeNew() = shot("50_welcome") { Backdrop { Welcome({}) {} } }
    @Test fun onlineStep() = shot("51_online_step") { Backdrop { OnlineStep({}) {} } }
    @Test fun onlineStepLight() = shot("52_online_step_light", dark = false) { Backdrop { OnlineStep({}) {} } }
    @Test fun internetOff() = shot("53_internet_off") { Shell(start = listOf("internet")) }
    @Test fun internetPick() = shot("54_internet_pick", fresh.copy(online = true, profile = me.copy(email = "alex@gmail.com"))) { Shell(start = listOf("internet")) }
    @Test @Config(qualifiers = "en-rGB-w400dp-h1200dp-xxhdpi") fun internetOn() = shot("55_internet_on", online) { Shell(start = listOf("internet")) }
    @Test @Config(qualifiers = "en-rGB-w400dp-h1200dp-xxhdpi") fun connectGmail() = shot("56_connect_gmail", fresh.copy(online = true, profile = me.copy(email = "alex@gmail.com"))) { Shell(start = listOf("connect:GMAIL")) }
    @Test @Config(qualifiers = "en-rGB-w400dp-h1400dp-xxhdpi") fun connectOther() = shot("57_connect_other", fresh.copy(online = true), false) { Shell(start = listOf("connect:OTHER")) }
    @Test fun sendAll() { show(fresh.copy(online = true, mail = gmail)) { Shell(start = listOf("all:192,caci,experian,transunion,azdirect")) }; save("58_send_all"); rule.onNodeWithText("CACI").performClick(); rule.waitForIdle(); save("59_send_all_open") }
    @Test fun lockScreenPassword() { File(app.noBackupFilesDir, "secure").deleteRecursively(); Repo.reset(); Repo.init(app, FakeSeal()); Repo.preview(fresh, emptyList()); Repo.previewLock(true); rule.setContent { RemovalTheme(true) { Backdrop { LockScreen() } } }; rule.waitForIdle(); save("61_lock_password") }
    @Test fun lockScreenPhone() { Repo.preview(fresh.copy(phoneLock = true), emptyList()); Repo.previewLock(false); rule.setContent { RemovalTheme(false) { Backdrop { LockScreen() } } }; rule.waitForIdle(); save("62_lock_phone") }
    @Test fun lockSettings() = shot("63_lock_settings", fresh.copy(phoneLock = true)) { Shell(start = listOf("lock")) }
    @Test fun newPassword() { show { Shell(start = listOf("password")) }; rule.onNodeWithText("New password").performTextInput("purple kettle marathon"); rule.onNodeWithText("Type it again").performTextInput("purple kettle marathon"); rule.waitForIdle(); save("64_password") }
    @Test @Config(qualifiers = "en-rGB-w400dp-h1100dp-xxhdpi") fun backup() = shot("65_backup") { Shell(start = listOf("backup")) }
    @Test fun restore() = shot("66_restore", dark = false) { Shell(start = listOf("restore")) }
    @Test @Config(qualifiers = "en-rGB-w400dp-h2300dp-xhdpi") fun optOuts() = shot("67_optouts", fresh.copy(optOuts = mapOf("MPS" to today.minusDays(3), "ROYAL_MAIL" to today.minusDays(3)))) { Shell(start = listOf("optouts")) }
    @Test @Config(qualifiers = "en-rGB-w400dp-h1300dp-xxhdpi") fun idHelp() = shot("68_idhelp") { Shell(start = listOf("idhelp")) }
    @Test fun homeReply() = shot("69_home_reply", withReply) { Shell() }
    @Test fun requestsReply() = shot("70_requests_reply", withReply) { Shell(Tab.REQUESTS) }
    @Test fun mailReply() = shot("71_mail_reply", withReply) { Shell(start = listOf("mail:i1-7")) }
    @Test fun mailReplyOdd() = shot("72_mail_reply_odd", withReply, false) { Shell(start = listOf("mail:s1-3")) }
    @Test fun followOnline() = shot("73_follow_online", online) { Shell(start = listOf("follow:CHASE:acxiom")) }
    @Test @Config(qualifiers = "en-rGB-w400dp-h1700dp-xhdpi") fun formSteps() = shot("74_form_steps", busy.copy(requests = emptyMap())) { Shell(start = listOf("send:192")) }
    @Test @Config(qualifiers = "en-rGB-w400dp-h1400dp-xxhdpi") fun settingsNew() = shot("75_settings", online) { Shell(Tab.SETTINGS) }
    @Test fun protectionOnline() = shot("76_protection_online", online) { Shell(start = listOf("protection")) }
    @Test @Config(qualifiers = "en-rGB-w360dp-h640dp-xhdpi", fontScale = 1.3f) fun smallOnlineStep() = shot("77_small_online") { Backdrop { OnlineStep({}) {} } }
    @Test @Config(qualifiers = "en-rGB-w360dp-h640dp-xhdpi", fontScale = 1.3f) fun smallSendAll() = shot("78_small_sendall", fresh.copy(online = true, mail = gmail)) { Shell(start = listOf("all:caci,experian,transunion")) }
    @Test @Config(qualifiers = "en-rGB-w360dp-h640dp-xhdpi", fontScale = 1.3f) fun smallLock() = shot("79_small_lock", fresh.copy(phoneLock = true)) { Shell(start = listOf("lock")) }
    @Test fun homeBottom() { show(busy) { Shell() }; rule.onNodeWithText("Junk mail and calls").performScrollTo(); rule.waitForIdle(); save("80_home_bottom") }
}
