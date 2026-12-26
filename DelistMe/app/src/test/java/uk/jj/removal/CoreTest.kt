// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal

import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uk.jj.removal.data.*
import uk.jj.removal.letters.Letters
import uk.jj.removal.security.DeviceSeal
import uk.jj.removal.security.SecureFile
import java.io.File
import java.time.LocalDate

/** Stands in for the security chip. */
class FakeSeal : DeviceSeal { var alive = true
    override fun seal(data: ByteArray) = ByteArray(40) { 7 } + data.map { (it.toInt() xor 0x5a).toByte() }
    override fun open(sealed: ByteArray): ByteArray { check(alive); return sealed.drop(40).map { (it.toInt() xor 0x5a).toByte() }.toByteArray() }
    override fun forget() { alive = false } }

val ALEX = Profile("Alex", "Example", Address("1 Sample Street", "Anytown", "AB1 2CD"), "alex@example.com", phone = "01632 960001", workEmail = "alex.example@example.org", dob = "1 January 1980",
    pastNames = listOf("Alex Former"), pastAddresses = listOf(Address("2 Old Lane", "Oldtown", "ZZ9 9ZZ")))

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class CoreTest {
    @get:Rule val tmp = TemporaryFolder()
    private val app = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val firms = Codec.firms(app.assets.open("firms.json").use { it.readBytes().decodeToString() })
    private fun firm(id: String) = firms.first { it.id == id }
    private val today = LocalDate.of(2026, 12, 28)
    private fun request(id: String, sent: LocalDate) = Request(id, sent, Rules.dueDate(sent), "DR-ABC234", setOf(Detail.NAME))

    @Test fun everyFirmCanBeReached() {
        assertTrue(firms.size >= 30); assertEquals(firms.size, firms.map { it.id }.toSet().size)
        firms.forEach { f ->
            if (f.method == Method.EMAIL) assertTrue(f.name, Profile.looksLikeEmail(f.email!!)) else assertTrue(f.name, f.form!!.startsWith("https://"))
            assertTrue(f.name, f.source.startsWith("https://")); assertTrue(f.name, Detail.NAME in f.needs); assertFalse(f.name, Detail.DOB in f.needs)
            if (f.checked != Checked.DIRECTORY) LocalDate.parse(f.date)
            if (f.kind == Kind.PUBLIC) assertNotNull(f.name, f.lookup)
        }
    }

    @Test fun lettersOnlyHoldWhatWasChosen() {
        val secrets = mapOf(Detail.PHONE to "960001", Detail.DOB to "1980", Detail.PAST_NAMES to "Former", Detail.PAST_ADDRESSES to "Old Lane", Detail.WORK_EMAIL to "example.org", Detail.ADDRESS to "Sample Street", Detail.EMAIL to "alex@example.com")
        firms.filter { it.method == Method.EMAIL }.forEach { f ->
            val share = Letters.defaultShare(f, ALEX); val l = Letters.write(f, ALEX, share, "DR-ABC234"); val all = l.subject + l.body
            secrets.forEach { (d, text) -> assertEquals("${f.name} $d", d in share, text in all) }
            assertFalse(f.name, '{' in all || "null" in all); assertTrue(f.name, "Alex Example" in l.body && "DR-ABC234" in l.subject && f.name in l.body)
            assertFalse("${f.name} subject must not name the user", "Alex" in l.subject)
        }
    }
    @Test fun lettersUseTheRightLawAndLanguage() {
        fun body(id: String, p: Profile = ALEX) = Letters.write(firm(id), p, setOf(Detail.NAME), "R").body
        assertTrue("UK GDPR" in body("caci")); assertTrue("DSGVO" in body("azdirect")); assertTrue("RGPD" in body("liveramp_fr")); assertTrue("RGPD" in body("liveramp_es")); assertTrue("Cordiali" in body("italiaonline"))
        assertTrue("under the GDPR" in body("cognism", ALEX.copy(countries = setOf("DE")))); assertTrue("under the UK GDPR" in body("cognism"))
        assertTrue("credit file" in body("experian")); assertFalse("credit file" in body("caci"))
    }
    @Test fun nobodyCanSlipExtraLinesIntoALetter() {
        val l = Letters.write(firm("caci"), ALEX.copy(first = "Alex\r\nBcc: someone@example.com"), setOf(Detail.NAME), "R")
        assertFalse(l.body.lines().any { it.startsWith("Bcc") })
    }
    @Test fun mailLinkSurvivesAwkwardCharacters() {
        val l = Letters.write(firm("telefonbuch"), ALEX.copy(last = "O'Néill & Söhne? 100%"), setOf(Detail.NAME, Detail.ADDRESS), "DR-X"); val u = Letters.mailto(l).toString()
        assertTrue(u.startsWith("mailto:datenschutzbeauftragter@dastelefonbuch-marketing.de?subject=")); assertEquals(1, u.count { it == '&' }); assertEquals(1, u.count { it == '?' })
        assertEquals(l.body.replace("\n", "\r\n"), android.net.Uri.decode(u.substringAfter("&body=")))
    }
    @Test fun referencesDiffer() = assertEquals(300, (1..300).map { Letters.newRef() }.toSet().size)

    @Test fun deadlines() {
        assertEquals(LocalDate.of(2027, 1, 28), Rules.dueDate(today))
        assertEquals(LocalDate.of(2027, 3, 1), Rules.dueDate(LocalDate.of(2027, 1, 31))) // 28 Feb 2027 is a Sunday
        val r = request("caci", today); assertFalse(r.overdue(r.due)); assertTrue(r.overdue(r.due.plusDays(1))); assertFalse(r.copy(outcome = Outcome.REMOVED).overdue(r.due.plusDays(9)))
    }

    @Test fun onlyFirmsWithAReasonAreSuggested() {
        val s = AppState(ALEX); val q = Rules.queue(firms, s)
        assertEquals(setOf(Kind.MARKETING), q.map { it.kind }.toSet())
        assertTrue(Rules.queue(firms, s.copy(profile = ALEX.copy(workOnline = true))).any { it.id == "zoominfo" })
        assertTrue(Rules.queue(firms, s.copy(profile = ALEX.copy(countries = setOf("GB", "DE")))).any { it.id == "azdirect" })
        assertFalse(Rules.queue(firms, s.copy(profile = ALEX.copy(countries = setOf("DE")))).any { it.id == "experian" })
        assertEquals("192", Rules.queue(firms, s.copy(lookups = mapOf("192" to Lookup.LISTED))).first().id)
        assertFalse(Rules.queue(firms, s.copy(lookups = mapOf("192" to Lookup.NOT_LISTED))).any { it.id == "192" })
    }
    @Test fun nextStepOrder() {
        var s = AppState(ALEX); fun next() = Rules.next(firms, s, today)
        assertEquals(Rules.Next.OpenRegister, next()); s = s.copy(openRegister = today)
        assertEquals("192", (next() as Rules.Next.LookUp).firm.id); s = s.copy(lookups = mapOf("192" to Lookup.LISTED, "ukphonebook" to Lookup.NOT_LISTED))
        assertEquals("192", (next() as Rules.Next.Write).firms.first().id)
        s = s.copy(requests = Rules.queue(firms, s).associate { it.id to request(it.id, today) }); assertEquals(LocalDate.of(2027, 1, 28), (next() as Rules.Next.Wait).firstDue)
        s = s.copy(requests = s.requests + ("caci" to request("caci", today.minusMonths(2)))); assertEquals("caci", (next() as Rules.Next.Act).firm.id); assertEquals(Rules.Step.CHASE, (next() as Rules.Next.Act).step)
    }

    @Test fun savedStateRoundTrips() {
        val s = AppState(ALEX.copy(workOnline = true, countries = setOf("GB", "FR")), true, mapOf("192" to Lookup.LISTED), mapOf("caci" to request("caci", today).copy(outcome = Outcome.REMOVED, closed = today)), today, "dark", false)
        assertEquals(s, Codec.read(Codec.write(s))); assertEquals(AppState(), Codec.read(Codec.write(AppState())))
    }
    @Test fun nothingReadableIsWrittenToDisk() {
        val dir = tmp.newFolder(); val f = SecureFile(dir, FakeSeal()); assertNull(f.read()); f.write(Codec.write(AppState(ALEX)).encodeToByteArray())
        dir.listFiles()!!.forEach { file -> val t = file.readBytes().decodeToString(); listOf("Alex", "Sample", "AB1", "example").forEach { assertFalse(it in t) } }
        assertEquals(2, dir.listFiles()!!.size); val a = File(dir, "data.bin").readBytes(); f.write(f.read()!!); assertFalse(a.contentEquals(File(dir, "data.bin").readBytes()))
        assertEquals(ALEX, Codec.read(SecureFile(dir, FakeSeal()).read()!!.decodeToString()).profile)
    }
    @Test fun damageIsNeverMistakenForAnEmptyApp() {
        fun broken(hurt: (File, FakeSeal) -> Unit) { val dir = tmp.newFolder(); val seal = FakeSeal(); SecureFile(dir, seal).write("x".toByteArray()); hurt(dir, seal)
            try { SecureFile(dir, seal).read(); fail() } catch (_: SecureFile.Unreadable) { } }
        broken { d, _ -> File(d, "data.bin").run { writeBytes(readBytes().also { it[it.size - 1] = (it.last() + 1).toByte() }) } }; broken { d, _ -> File(d, "data.bin").writeBytes(ByteArray(3)) }
        broken { d, _ -> File(d, "data.key").delete() }; broken { _, s -> s.alive = false }
    }
    @Test fun eraseLeavesNothing() { val dir = tmp.newFolder(); val seal = FakeSeal(); val f = SecureFile(dir, seal); f.write("x".toByteArray()); f.erase(); assertEquals(0, dir.listFiles()!!.size); assertFalse(seal.alive) }

    @Test fun torusTagAndOnlyThePermissionsExplained() {
        assertEquals(1, app.packageManager.queryIntentActivities(Intent("uk.jj.torusapps.TORUS_APP").setPackage(app.packageName), 0).size)
        val asked = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty().filterNot { it.startsWith(app.packageName) }
        // Reminders, the app lock, and the internet switch, which starts off. Anything more here means something has gone wrong.
        assertEquals(setOf("android.permission.POST_NOTIFICATIONS", "android.permission.RECEIVE_BOOT_COMPLETED", "android.permission.INTERNET", "android.permission.USE_BIOMETRIC"), asked.toSet()); assertFalse(AppState().online)
    }
}
