// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal.record

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import uk.jj.removal.R
import uk.jj.removal.data.*
import uk.jj.removal.letters.FollowUps
import uk.jj.removal.letters.Regulators
import uk.jj.removal.ui.Lang
import uk.jj.removal.ui.label
import uk.jj.removal.ui.pretty
import java.io.OutputStream
import java.time.LocalDate
import java.util.Locale

/**
 * A PDF of everything sent and received for one request, ready to give to a regulator, so it is written in the regulator's language.
 * Pages are laid out first and drawn second, so every page can say how many there are.
 */
class Record(private val c: Context, private val firm: Firm, private val r: Request, private val me: Profile, private val today: LocalDate = LocalDate.now()) {
    companion object { const val W = 595; const val H = 842; private const val M = 52f; private const val BOTTOM = 772f; private val INK = Color.rgb(20, 28, 48); private val GREY = Color.rgb(92, 102, 124); private val MINT = Color.rgb(24, 140, 112)
        fun fileName(f: Firm) = f.name.replace(Regex("[^\\p{L}\\d ._-]"), "").trim() + " data request record.pdf" }

    private fun font(id: Int): Typeface = ResourcesCompat.getFont(c, id) ?: Typeface.DEFAULT
    private fun paint(f: Int, size: Float, colour: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = font(f); textSize = size; color = colour }
    private val title = paint(R.font.manrope_extrabold, 21f, INK); private val head = paint(R.font.manrope_bold, 13.5f, INK); private val strong = paint(R.font.manrope_bold, 10.5f, INK)
    private val body = paint(R.font.manrope_regular, 10.5f, INK); private val small = paint(R.font.manrope_medium, 9f, GREY); private val label = paint(R.font.manrope_semibold, 10.5f, GREY)
    private val rule = Paint().apply { color = Color.rgb(214, 219, 230); strokeWidth = 0.8f }; private val bar = Paint().apply { color = MINT; strokeWidth = 2f }

    private val pages = mutableListOf(mutableListOf<(Canvas) -> Unit>()); private var y = M
    private val words = c.createConfigurationContext(Configuration(c.resources.configuration).apply { setLocale(Locale.forLanguageTag(Regulators.of(firm, me).lang.let { if (it == "en") "en-GB" else it })) }); internal val tongue = Lang.spoken(words)
    private fun s(id: Int, vararg a: Any) = words.getString(id, *a)
    private fun turn() { pages += mutableListOf<(Canvas) -> Unit>(); y = M }
    private fun layout(t: CharSequence, p: TextPaint, w: Float) = StaticLayout.Builder.obtain(t, 0, t.length, p, w.toInt()).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0f, 1.22f).setIncludePad(false).build()

    /** Puts text on the page, carrying on to the next one line by line when it runs out of room. */
    private fun text(t: String, p: TextPaint, x: Float = M, w: Float = W - 2 * M, after: Float = 6f, side: Boolean = false) {
        var rest = t.replace("\r", "").trimEnd(); if (rest.isEmpty()) return
        while (rest.isNotEmpty()) {
            val l = layout(rest, p, w); var n = 0; while (n < l.lineCount && y + l.getLineBottom(n) <= BOTTOM) n++
            if (n == 0) { turn(); continue }
            val part = if (n == l.lineCount) l else layout(rest.substring(0, l.getLineEnd(n - 1)).trimEnd('\n'), p, w); val top = y; val bottom = y + l.getLineBottom(n - 1)
            pages.last() += { k -> if (side) k.drawLine(M + 1, top, M + 1, bottom, bar); k.save(); k.translate(x, top); part.draw(k); k.restore() }
            y = bottom; if (n == l.lineCount) { y += after; return }; rest = rest.substring(l.getLineEnd(n - 1)).trimStart('\n'); turn()
        }
    }
    private fun need(h: Float) { if (y + h > BOTTOM) turn() }
    private fun line() { val at = y; pages.last() += { it.drawLine(M, at, W - M, at, rule) }; y += 10f }
    private fun row(k: String, v: String) {
        val a = layout(k, label, 128f); val b = layout(v, body, W - 2 * M - 140f); val h = maxOf(a.height, b.height).toFloat(); need(h + 8); val at = y
        pages.last() += { it.save(); it.translate(M, at); a.draw(it); it.translate(140f, 0f); b.draw(it); it.restore() }; y += h + 7
    }

    /** The record speaks for the user, so it says "I" where the app says "you". */
    private fun mine(a: Act) = when (a) {
        Act.SENT -> R.string.p_sent; Act.CHASED -> R.string.p_chased; Act.COMPLAINED -> R.string.p_complained; Act.REGULATOR -> R.string.p_regulator; Act.ID_ANSWER -> R.string.p_id; Act.FORM_ANSWER -> R.string.p_form; Act.INFO_SENT -> R.string.p_info; Act.PUSHED -> R.string.p_pushed
        Act.REMOVED -> R.string.p_removed; Act.SEEN_GONE -> R.string.p_seen_gone; Act.CLOSED -> R.string.p_closed; Act.REOPENED -> R.string.p_reopened; else -> a.label()
    }
    /** Later letters end with a copy of the first one. It's already in the record, so it isn't printed again. */
    private fun once(e: Event) = if (e.act == Act.SENT || FollowUps.COPY !in e.text) e.text else e.text.substringBefore(FollowUps.COPY).trimEnd() + "\n\n(" + s(R.string.pdf_copy) + ")"

    fun build(): List<(Canvas) -> Unit> {
        text(s(R.string.pdf_title), title, after = 4f); text(s(R.string.pdf_sub, today.pretty(tongue)), small, after = 14f); line()
        row(s(R.string.pdf_firm), firm.name); row(s(R.string.pdf_contact), firm.email ?: firm.form.orEmpty()); row(s(R.string.pdf_me), me.fullName); row(s(R.string.pdf_ref), r.ref)
        row(s(R.string.pdf_sent), r.sent.pretty(tongue)); row(s(R.string.pdf_shared), Detail.entries.filter { it in r.shared }.joinToString(", ") { s(it.label()) })
        row(s(R.string.pdf_now), s(when { r.outcome == Outcome.REMOVED -> R.string.p_removed; r.outcome == Outcome.NOTHING_HELD -> R.string.a_nothing; r.outcome == Outcome.STOPPED -> R.string.a_stopped; r.outcome == Outcome.CLOSED -> R.string.p_closed; r.outcome == Outcome.REFUSED -> R.string.a_refused; r.stage >= 3 -> R.string.p_regulator; else -> R.string.pdf_now_open }))
        y += 8; line(); text(s(R.string.tl_title), head, after = 9f)
        r.events.forEach { row(it.day.pretty(tongue), s(mine(it.act))) }
        y += 10; need(90f); line(); text(s(R.string.pdf_letters), head, after = 3f); text(s(R.string.pdf_letters_sub), small, after = 14f)
        r.events.filter { it.text.isNotBlank() || it.act <= Act.PUSHED }.forEach { e ->
            need(70f); text("${e.day.pretty(tongue)}: ${s(mine(e.act))}", strong, after = 6f)
            text(once(e).ifBlank { s(if (firm.email == null || e.act == Act.SENT && firm.method == Method.FORM) R.string.tl_form else if (e.act == Act.REGULATOR) R.string.tl_regulator else R.string.tl_no_copy) }, body, M + 14, W - 2 * M - 14, 20f, side = true)
        }
        return pages.mapIndexed { i, ops -> { k: Canvas -> k.drawColor(Color.WHITE); ops.forEach { it(k) }; k.drawLine(M, H - 48f, W - M, H - 48f, rule); k.drawText("${firm.name}, ${r.ref}", M, H - 32f, small)
            val n = s(R.string.pdf_page, i + 1, pages.size); k.drawText(n, W - M - small.measureText(n), H - 32f, small) } }
    }

    fun write(out: OutputStream) {
        val d = PdfDocument()
        try { build().forEachIndexed { i, draw -> val p = d.startPage(PdfDocument.PageInfo.Builder(W, H, i + 1).create()); draw(p.canvas); d.finishPage(p) }; d.writeTo(out) } finally { d.close() }
    }
}
