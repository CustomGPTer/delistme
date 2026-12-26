// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal

import android.app.NotificationManager
import android.app.LocaleManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.LocaleList
import androidx.activity.ComponentActivity
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uk.jj.removal.data.*
import uk.jj.removal.letters.*
import uk.jj.removal.record.Record
import uk.jj.removal.remind.Reminders
import uk.jj.removal.ui.*
import java.io.File
import java.time.LocalDate
import java.util.Locale

/** Choosing a language: it sticks, everything follows it, and what goes to a firm or regulator stays in theirs. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "en-rGB", application = android.app.Application::class)
class LangChoiceTest : Samples() {
    private val day = LocalDate.of(2027, 1, 5)
    private fun saved() = File(app.noBackupFilesDir, "language")

    @Test @Config(sdk = [29]) fun olderPhonesKeepTheChoiceInAFile() {
        val a = Robolectric.buildActivity(ComponentActivity::class.java).setup().get(); assertEquals("", Lang.chosen(a)); assertEquals("Next", Lang.wrap(app).getString(R.string.next))
        Lang.choose(a, "de"); assertEquals("de", Lang.chosen(a)); val c = Lang.wrap(app); assertEquals("Weiter", c.getString(R.string.next)); Lang.settle(c); assertEquals("05.01.2027", day.pretty()); assertEquals("Deutschland", country("DE"))
        Lang.choose(a, ""); assertFalse(saved().exists()); assertEquals("Next", Lang.wrap(app).getString(R.string.next))
    }
    @Test @Config(sdk = [33, 34]) fun newerPhonesKeepItThemselves() {
        val a = Robolectric.buildActivity(ComponentActivity::class.java).setup().get(); val m = a.getSystemService(LocaleManager::class.java)
        Lang.choose(a, "zh-Hans-CN"); assertEquals("zh-Hans-CN", m.applicationLocales.toLanguageTags()); assertEquals("zh-Hans-CN", Lang.chosen(a)); assertFalse(saved().exists())
        // The phone's own settings can hand back a close relative of a language on the list.
        m.applicationLocales = LocaleList.forLanguageTags("pt-PT"); assertEquals("pt-BR", Lang.chosen(a)); Lang.choose(a, ""); assertEquals("", Lang.chosen(a))
    }
    @Test @Config(qualifiers = "pl") fun aPhoneInAnotherLanguageGetsEnglishThroughout() { assertEquals("Next", app.getString(R.string.next)); Lang.settle(app); assertEquals("5 Jan 2027", day.pretty()); assertEquals("Germany", country("DE")) }
    /** The real opening of the app sets the language again, whatever was in use before. */
    @Test @Config(qualifiers = "en-rGB") fun openingTheAppResetsTheDates() {
        Lang.settle(app.createConfigurationContext(android.content.res.Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag("zh-Hans-CN")) })); assertTrue("月" in day.pretty())
        val a = Robolectric.buildActivity(MainActivity::class.java).create(); assertEquals("5 Jan 2027", day.pretty()); a.destroy() // left open, it keeps the test clock busy for every test after it
    }
    @Test @Config(qualifiers = "ru") fun russianDatesDoNotDoubleTheFullStop() { Lang.settle(app); val t = app.getString(R.string.next_wait_body, day.pretty()); assertTrue(t, t.endsWith("2027.")) }
    @Test fun everyListedLanguageHasItsOwnWords() {
        val seen = Lang.ALL.map { (tag, _) -> val c = app.createConfigurationContext(android.content.res.Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) }); assertEquals(Locale.forLanguageTag(tag).language, Locale.forLanguageTag(c.getString(R.string.locale_tag)).language); c.getString(R.string.welcome_body) }
        assertEquals(11, seen.toSet().size)
    }

    @Test @Config(sdk = [29]) fun remindersUseTheChosenLanguage() {
        app.getSharedPreferences("reminders", 0).edit().clear().commit(); saved().writeText("fr"); File(app.noBackupFilesDir, "secure").deleteRecursively(); Repo.reset(); Repo.init(app, FakeSeal()); val due = busy.requests.getValue("transunion").due
        Repo.update { busy.copy(notify = Notify.FULL, requests = mapOf("transunion" to busy.requests.getValue("transunion"))) }; Reminders.check(app, due.plusDays(1).atTime(10, 0))
        val n = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications.single(); assertTrue(n.extras.getString("android.title"), "TransUnion" in n.extras.getString("android.title")!!); assertEquals("Petit rappel", n.publicVersion.extras.getString("android.title")); saved().delete()
    }

    /** A user reading the app in Turkish still hands a German regulator a German record, and the ICO an English one. */
    @Test @Config(qualifiers = "tr") fun recordsStayInTheRegulatorsLanguage() {
        val out = File(System.getProperty("shots.dir") ?: "build/shots").apply { mkdirs() }; val german = me.copy(countries = setOf("DE")); Lang.settle(app); assertEquals("tr", Lang.speaks.language)
        fun rec(id: String, p: Profile) = Record(app, firms().first { it.id == id }, Request(id, day.minusDays(40), day, "DR-7KQ2MX", setOf(Detail.NAME), events = listOf(Event(day.minusDays(40), Act.SENT, "Text"))), p, day)
        assertEquals("de", rec("azdirect", german).tongue.language); assertEquals("en", rec("caci", me).tongue.language)
        rec("azdirect", german).build().first().let { draw -> val b = Bitmap.createBitmap(Record.W * 2, Record.H * 2, Bitmap.Config.ARGB_8888); Canvas(b).apply { scale(2f, 2f); draw(this) }; File(out, "43_pdf_german.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
    }
}
