// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal

import androidx.test.core.app.ApplicationProvider
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uk.jj.removal.data.*
import uk.jj.removal.security.*
import java.io.File
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class LockTest {
    @get:Rule val tmp = TemporaryFolder()
    private val app = ApplicationProvider.getApplicationContext<android.app.Application>(); private val seal = FakeSeal(); private val normal = PasswordBox.choices; private val today = LocalDate.now()
    private val pw get() = "correct horse battery".toCharArray(); private val bad get() = "wrong horse battery".toCharArray()
    private val full = AppState(ALEX, true, mapOf("192" to Lookup.LISTED), mapOf("caci" to Request("caci", today, Rules.dueDate(today), "DR-AAAAAA", setOf(Detail.NAME))), online = true, mail = Mail("GMAIL", "alex@gmail.com", "alex@gmail.com", "topsecretapppass", "i", 993, "s", 465, false), found = listOf(Found("i1-2", "caci", "x@caci.co.uk", today, "S", "T", false, true, false)), handled = setOf("i1-1"), lastCheck = 5, optOuts = mapOf("MPS" to today))
    @Before fun quick() { PasswordBox.choices = listOf(Argon2.Params(8192, 1, 1)); app.noBackupFilesDir.listFiles()?.forEach { it.deleteRecursively() }; Repo.onChange = {}; Repo.reset(); Repo.init(app, seal) }
    @After fun back() { PasswordBox.choices = normal; Repo.reset() }
    private fun reopen() { Repo.reset(); Repo.init(app, seal) }
    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }

    /** The published example from RFC 9106, section 5.3. */
    @Test fun argonMatchesTheStandard() = assertEquals("0d640df58d78766c08c037a34a8b53c9d01ef0452d75b65eb52520e96b01e659", hex(Argon2.hash(ByteArray(32) { 1 }, ByteArray(16) { 2 }, Argon2.Params(32, 3, 4), 32, ByteArray(8) { 3 }, ByteArray(12) { 4 })))

    @Test fun savedStateIncludesTheNewParts() = assertEquals(full, Codec.read(Codec.write(full)))
    @Test fun aPasswordReallyLocksTheData() {
        Repo.update { full }; Repo.setPassword(pw); assertTrue(Repo.hasLock); reopen(); assertTrue(Repo.locked); assertEquals("", Repo.state.profile.first); assertFalse(Repo.state.setUp)
        // Even with the phone's own chip key, the files give nothing away.
        File(app.noBackupFilesDir, "secure").listFiles()!!.forEach { val t = String(it.readBytes(), Charsets.ISO_8859_1); listOf("Alex", "topsecret", "caci").forEach { x -> assertFalse(x in t) } }; assertThrows(Exception::class.java) { SecureFile(File(app.noBackupFilesDir, "secure"), seal).read() }
        Repo.update { AppState() }; assertThrows(PasswordBox.Wrong::class.java) { Repo.unlock(bad) }; assertTrue(Repo.locked); Repo.unlock(pw); assertFalse(Repo.locked); assertEquals(full, Repo.state)
        Repo.lock(); assertTrue(Repo.locked); assertEquals("", Repo.state.profile.first); Repo.unlock(pw)
        Repo.setPassword("another good phrase".toCharArray()); reopen(); assertThrows(PasswordBox.Wrong::class.java) { Repo.unlock(pw) }; Repo.unlock("another good phrase".toCharArray()); Repo.setPassword(null); reopen(); assertFalse(Repo.locked); assertEquals(full, Repo.state)
    }
    @Test fun theFingerprintKeyOpensItToo() { Repo.update { full }; Repo.setPassword(pw); val k = Repo.copyKey(); reopen(); assertFalse(Repo.unlockWith(ByteArray(32))); assertTrue(Repo.locked); assertTrue(Repo.unlockWith(k)); assertEquals(full, Repo.state) }
    @Test fun thePhoneLockHidesButKeepsTheData() { Repo.update { full.copy(phoneLock = true) }; reopen(); assertTrue(Repo.locked); Repo.phoneUnlock(); assertFalse(Repo.locked); assertEquals(ALEX, Repo.state.profile); Repo.lock(); assertTrue(Repo.locked) }
    @Test fun choosingAPasswordReplacesThePhoneLock() { Repo.update { full.copy(phoneLock = true) }; Repo.setPassword(pw); assertFalse(Repo.state.phoneLock); reopen(); Repo.unlock(pw); assertFalse(Repo.locked) }
    @Test fun forgettingThePasswordMeansStartingAgain() { Repo.update { full }; Repo.setPassword(pw); reopen(); Repo.erase(); assertFalse(Repo.locked); assertEquals(AppState(), Repo.state); assertEquals(emptyList<String>(), app.noBackupFilesDir.walk().filter { it.isFile }.map { it.name }.toList()) }
    @Test fun theLockScreenKeepsTheChosenLook() { Repo.update { full.copy(theme = "dark", opening = false) }; Repo.setPassword(pw); reopen(); assertEquals("dark", Repo.state.theme); assertFalse(Repo.state.opening) }

    @Test fun wrongTriesWaitLongerEachTime() {
        var now = 1_000L; var boot = 1L; val f = File(tmp.root, "t"); val t = WrongTries(f, { now }, { boot }); t.clear(); repeat(3) { t.failed(); assertEquals(0, t.left()) }; t.failed(); assertEquals(30_000, t.left()); now += 10_000; assertEquals(20_000, t.left())
        now = 5; boot = 2; assertEquals("a restart starts the wait again", 30_000, t.left()); now += 30_000; assertEquals(0, t.left()); t.failed(); assertEquals(60_000, t.left()); f.delete(); assertEquals("deleting the record gains nothing", 3_600_000, t.left()); t.clear(); assertEquals(0, t.left())
    }
    @Test fun weakPasswordsAreTurnedAway() { listOf("password1", "12345678", "qwertyuiop", "aaaaaaaaaaaa", "short", "Liverpool1", "abcdefgh").forEach { assertEquals(it, 0, Strength.of(it)) }; assertEquals(1, Strength.of("purple kettle")); assertEquals(2, Strength.of("purple kettle marathon")); assertEquals(3, Strength.of("purple kettle marathon window")); assertEquals(1, Strength.of("purplekettle")); assertEquals(3, Strength.of("vR7#qTz2!mKp")) }

    @Test fun backupBringsEverythingBackExceptTheMailbox() {
        val b = Backup.write(full, pw); val t = String(b, Charsets.ISO_8859_1); listOf("Alex", "topsecret", "caci").forEach { assertFalse(it in t) }
        val r = Backup.read(b, pw); assertEquals(full.profile, r.profile); assertEquals(full.requests, r.requests); assertEquals(full.optOuts, r.optOuts); assertNull(r.mail); assertFalse(r.online); assertTrue(r.found.isEmpty())
        assertThrows(PasswordBox.Wrong::class.java) { Backup.read(b, bad) }; assertThrows(Backup.NotABackup::class.java) { Backup.read("hello".repeat(50).toByteArray(), pw) }; assertThrows(Backup.NotABackup::class.java) { Backup.read(ByteArray(0), pw) }
        assertThrows(Exception::class.java) { Backup.read(b.copyOf(b.size - 3), pw) }; assertThrows(Exception::class.java) { Backup.read(b.clone().also { it[60] = (it[60] + 1).toByte() }, pw) }
        assertFalse("mailbox password must never be in a backup", "topsecret" in String(PasswordBox.open(b.copyOfRange(9, b.size), pw, "delist-backup-v1")))
        // Restoring keeps this phone's own lock and mailbox.
        Repo.update { AppState(theme = "light", phoneLock = true, lockMinutes = 1) }; Repo.restore(r); assertEquals("light", Repo.state.theme); assertTrue(Repo.state.phoneLock); assertEquals(1, Repo.state.lockMinutes); assertEquals(ALEX, Repo.state.profile); assertTrue(Repo.state.setUp)
    }
    @Test fun remindersStillWorkWhileLocked() {
        Repo.update { full.copy(notify = Notify.DISCREET) }; Repo.setPassword(pw); val open = Repo.currentPlan(today)!!; reopen(); assertTrue(Repo.locked); assertEquals(open, Repo.currentPlan(today)); assertTrue(open.days.isNotEmpty())
        Repo.unlock(pw); Repo.update { it.copy(notify = Notify.OFF) }; reopen(); assertNull(Repo.currentPlan(today))
    }
    @Test fun disconnectingForgetsThePassword() { Repo.update { full }; Repo.update { it.copy(online = false) }; Repo.disconnect(); assertNull(Repo.state.mail); assertFalse("topsecret" in Codec.write(Repo.state)) }
    @Test fun aNewReplyComesFirstOnTheHomePage() { val firms = Repo.firms; val s = full.copy(openRegister = today); assertEquals("caci", (Rules.next(firms, s, today) as Rules.Next.Read).found.firm); Repo.update { full }; Repo.replied("caci", Act.REMOVED, "x", today.minusDays(1)); Repo.handled("i1-2"); assertTrue(Repo.state.found.isEmpty()); assertEquals(today.minusDays(1), Repo.state.requests.getValue("caci").closed); Repo.checked(full.found, 9); assertTrue("not offered twice", Repo.state.found.isEmpty()) }

    // ---- Leaving and coming back ----
    private fun later(ms: Long) = org.robolectric.shadows.ShadowLooper.idleMainLooper(ms, java.util.concurrent.TimeUnit.MILLISECONDS)
    @Test fun locksAfterTheChosenTimeAway() {
        Repo.update { full.copy(phoneLock = true, lockMinutes = 5) }; Lock.busy = { false }
        Lock.left(); later(60_000); Lock.back(); assertFalse("back within the time", Repo.locked); Lock.left(); later(301_000); assertTrue("locks while away", Repo.locked); Lock.back(); Repo.phoneUnlock()
        Repo.update { it.copy(lockMinutes = 0) }; Lock.left(); later(1); assertTrue("straight away", Repo.locked); Lock.back(); Repo.phoneUnlock()
        // Choosing a file covers the app, but isn't leaving it.
        Lock.hold(); Lock.left(); later(120_000); Lock.release(); Lock.back(); assertFalse(Repo.locked); Lock.left(); later(1); assertTrue("the allowance is used once", Repo.locked); Lock.back(); Repo.phoneUnlock()
        // Letters still going out are finished and recorded first.
        var sending = true; Lock.busy = { sending }; Lock.left(); later(10_000); assertFalse("waits for the letters", Repo.locked); sending = false; later(4_000); assertTrue("then locks", Repo.locked); Lock.busy = { false }; Lock.back()
    }
    @Test fun withNoLockSetNothingEverLocks() { Repo.update { full.copy(lockMinutes = 0) }; Lock.left(); later(3_600_000); Lock.back(); assertFalse(Repo.locked) }
    @Test fun passwordCheckIsSlowButBearable() { PasswordBox.choices = normal; val t = System.nanoTime(); val b = PasswordBox.seal(ByteArray(32), pw, "t"); println("ONE CHECK MS " + (System.nanoTime() - t) / 1_000_000); assertEquals(32, PasswordBox.open(b, pw, "t").size) }
}
