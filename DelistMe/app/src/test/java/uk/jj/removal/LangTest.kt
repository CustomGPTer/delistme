// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uk.jj.removal.data.*
import uk.jj.removal.ui.Lang
import uk.jj.removal.ui.lock.LockScreen
import uk.jj.removal.ui.opening.OpeningCanvas
import uk.jj.removal.ui.setup.*
import uk.jj.removal.ui.theme.*
import java.io.File

/** Opens every screen in every language and checks that no words are cut off, squashed or split in the middle. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class)
class LangTest(private val tag: String) : Samples() {
    companion object { @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "{0}") fun languages() = listOf("en-rGB", "de", "es", "fr", "in", "it", "pt-rBR", "ru", "tr", "hi", "b+zh+Hans+CN") }
    private val rule = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val chain: RuleChain = RuleChain.outerRule(object : ExternalResource() { override fun before() = RuntimeEnvironment.setQualifiers("+$tag") }).around(rule)
    private val out = File(System.getProperty("shots.dir") ?: "build/shots", "lang").apply { mkdirs() }

    private class Look(val name: String, val state: AppState, val before: () -> Unit = {}, val content: @Composable () -> Unit)
    private fun page(route: String, s: AppState = busy, before: () -> Unit = {}) = Look(route.replace(Regex("[:,]"), "_").take(28), s, before) { Shell(start = listOf(route)) }
    private fun looks(): List<Look> {
        val none = busy.copy(requests = emptyMap())
        return listOf(
            Look("opening", fresh) { Backdrop { OpeningCanvas({ 2000f }, Modifier.fillMaxSize()) } }, Look("welcome", AppState()) { Backdrop { Welcome({}) {} } }, Look("you", AppState()) { Backdrop { YouStep(Profile(), {}, {}) {} } }, Look("online", fresh) { Backdrop { OnlineStep({}) {} } },
            Look("home", busy) { Shell() }, Look("home_fresh", fresh) { Shell() }, Look("home_reply", withReply) { Shell() }, Look("firms", none) { Shell(Tab.FIRMS) }, Look("requests", busy) { Shell(Tab.REQUESTS) }, Look("requests_none", fresh) { Shell(Tab.REQUESTS) }, Look("settings", online) { Shell(Tab.SETTINGS) },
            page("firm:192"), page("firm:192", none), page("firm:azdirect"), page("send:caci,experian,transunion", fresh), page("send:192", none), page("send:liveramp", none), page("register"),
            page("req:acxiom"), page("req:caci", long), page("req:experian"), page("reply:"), page("reply:caci", busy, { Repo.incoming = refused }), page("reply:", busy, { Repo.incoming = "Hello" }),
            page("follow:CHASE:acxiom"), page("follow:ID:caci"), page("follow:INFO:caci"), page("follow:REFUSED:caci"), page("follow:COMPLAINT:caci"), page("follow:FORM:caci"), page("follow:REGULATOR:caci", long), page("add:caci"), page("mail:s1-3", withReply),
            page("all:192,caci,experian,transunion,azdirect", fresh.copy(online = true, mail = gmail)), page("internet", fresh), page("internet", fresh.copy(online = true)), page("internet", online), page("connect:GMAIL", fresh.copy(online = true)), page("connect:OTHER", fresh.copy(online = true)), page("connect:VIRGIN", fresh.copy(online = true)),
            page("lock", fresh.copy(phoneLock = true)), page("password", fresh), page("backup", fresh), page("restore", fresh), page("optouts", fresh.copy(countries())), page("idhelp"), page("details"), page("protection", online), page("language"), page("about"))
    }
    private fun AppState.copy(all: Set<String>) = copy(profile = me.copy(countries = all))
    private fun countries() = setOf("GB", "DE", "AT", "FR", "IT", "ES", "NL", "BE", "SE")

    private fun walk(n: SemanticsNode, f: (SemanticsNode) -> Unit) { f(n); n.children.forEach { walk(it, f) } }
    private fun problems(): List<String> {
        val bad = mutableListOf<String>()
        rule.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes().forEach { root -> walk(root) { n ->
            val got = mutableListOf<TextLayoutResult>(); n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(got)
            got.forEach { r ->
                val t = r.layoutInput.text.text; val say = "“${t.take(70)}”"
                // The reported size is rounded, so only a loss of more than a pixel counts.
                val m = r.multiParagraph; val wide = (0 until r.lineCount).any { r.getLineRight(it) - r.getLineLeft(it) > r.size.width + 1.5f }
                if (m.didExceedMaxLines && r.layoutInput.maxLines == 5) Unit // a long reply is folded up on purpose, with "Show all of it" below
                else if (m.didExceedMaxLines) bad += "cut to ${r.layoutInput.maxLines} line(s): $say"
                else if (m.height > r.size.height + 1.5f || wide) bad += "cut off: $say"
                else if (n.size.height + 2 < m.height || n.size.width + 2 < (0 until r.lineCount).maxOf { r.getLineRight(it) - r.getLineLeft(it) }) bad += "squashed: $say in ${n.size}"
                if (r.lineCount > 1) for (i in 0 until r.lineCount - 1) { val e = r.getLineEnd(i); if ('@' !in t && e in 1 until t.length && t[e - 1].isLetter() && t[e].isLetter() && t[e].code < 0x2E80 && t[e - 1].code < 0x2E80) bad += "split word: $say after “${t.substring(0, e).takeLast(14)}”" }
            }
        } }
        return bad.distinct()
    }

    private fun check(size: String) {
        val all = looks(); var at by mutableIntStateOf(-1); val firms = firms(); val bad = mutableListOf<String>()
        Lang.settle(rule.activity); rule.setContent { RemovalTheme(at % 2 == 0) { if (at >= 0) key(at) { all[at].content() } } }
        all.forEachIndexed { i, look ->
            uk.jj.removal.ui.mail.Post.clear(); Repo.incoming = null; rule.runOnUiThread { Repo.preview(look.state, firms); look.before(); at = i }
            rule.mainClock.advanceTimeBy(1500); rule.waitForIdle(); problems().filter { size != "largest" || it.startsWith("cut") }.forEach { bad += "$tag $size ${look.name}: $it" }
            if (size == "phone") { val v = rule.activity.window.decorView; val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); rule.runOnUiThread { v.draw(Canvas(b)) }; File(out, "${tag}_${"%02d".format(i)}_${look.name}.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
        }
        Repo.incoming = null; File(out, "problems_${tag}_$size.txt").writeText(bad.joinToString("\n") + "\n"); assertTrue(bad.joinToString("\n", "\n"), bad.isEmpty())
    }
    @Test @Config(qualifiers = "w400dp-h860dp-xhdpi") fun phone() = check("phone")
    @Test @Config(qualifiers = "w360dp-h640dp-xhdpi", fontScale = 1.3f) fun smallPhoneBigText() = check("small")
    /** At twice the size, long words may have to break, but nothing may be lost. */
    @Test @Config(qualifiers = "w360dp-h640dp-xhdpi", fontScale = 2f) fun largestText() = check("largest")
    @Test @Config(qualifiers = "w1280dp-h800dp-land-mdpi") fun tablet() = check("tablet")
}
