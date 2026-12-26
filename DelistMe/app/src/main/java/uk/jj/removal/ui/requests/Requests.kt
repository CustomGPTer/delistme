// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal.ui.requests

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.jj.removal.Nav
import uk.jj.removal.R
import uk.jj.removal.Tab
import uk.jj.removal.data.*
import uk.jj.removal.letters.Regulators
import uk.jj.removal.letters.follow
import uk.jj.removal.record.Record
import uk.jj.removal.security.Lock
import uk.jj.removal.ui.*
import uk.jj.removal.ui.components.*
import uk.jj.removal.ui.follow.button
import uk.jj.removal.ui.mail.CheckButton
import uk.jj.removal.ui.theme.P
import java.time.LocalDate
import java.time.temporal.ChronoUnit

@Composable
fun RequestsTab(nav: Nav) {
    val today = LocalDate.now(); val st = Repo.state
    fun rank(r: Request) = when { Rules.needsUser(Rules.step(Repo.firm(r.firm), r, st.profile, today)) -> 0; r.open -> 1; else -> 2 }
    val list = st.requests.values.sortedWith(compareBy({ rank(it) }, { it.due }))
    Page(s(R.string.tab_requests)) {
        if (list.isEmpty() && st.past.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(top = 70.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                IconTile(Icons.Rounded.MarkEmailRead, P.mint, 84.dp)
                Text(s(R.string.req_none), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 20.dp)); Text(s(R.string.req_none_body), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp, bottom = 22.dp))
                PrimaryButton(s(R.string.req_none_go)) { nav.tab(Tab.HOME) }
            }
        } else {
            Text(s(R.string.req_body), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 14.dp))
            st.found.sortedBy { it.day }.forEach { x -> GlassCard(Modifier.padding(bottom = 12.dp), tint = P.mint, onClick = { nav.go("mail:${x.id}") }) { Row(verticalAlignment = Alignment.CenterVertically) { IconTile(Icons.Rounded.MarkEmailUnread); Spacer(Modifier.width(14.dp)); Column(Modifier.weight(1f)) { Text(s(R.string.next_read, Repo.firm(x.firm).name), style = MaterialTheme.typography.titleMedium); Text(if (x.spam) s(R.string.fd_spam, x.day.pretty()) else x.day.pretty(), style = MaterialTheme.typography.bodySmall) }; Chevron() } } }
            if (list.any { it.open }) { if (st.connected) CheckButton(Modifier.padding(bottom = 10.dp)); if (st.connected) SecondaryButton(s(R.string.req_reply), Modifier.padding(bottom = 16.dp), Icons.Rounded.ContentPaste) { nav.reply() } else PrimaryButton(s(R.string.req_reply), Modifier.padding(bottom = 16.dp), icon = Icons.Rounded.MarkEmailUnread) { nav.reply() } }
        }
        list.forEach { r ->
            val f = Repo.firm(r.firm); val c = statusColour(r); val from = r.events.lastOrNull { it.act <= Act.PUSHED }?.day ?: r.sent; val span = ChronoUnit.DAYS.between(from, r.due).coerceAtLeast(1); val gone = ChronoUnit.DAYS.between(from, today).coerceIn(0, span)
            GlassCard(Modifier.padding(bottom = 12.dp), onClick = { nav.request(r.firm) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Monogram(f.name, c); Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) { Text(f.name, style = MaterialTheme.typography.titleMedium); Text(statusText(r), style = MaterialTheme.typography.bodySmall, color = c) }
                    Chevron()
                }
                if (r.outcome == Outcome.WAITING && r.stage < 3) LinearProgressIndicator({ gone.toFloat() / span }, Modifier.fillMaxWidth().padding(top = 14.dp).height(6.dp).clip(CircleShape), color = c, trackColor = P.muted.copy(alpha = 0.18f), drawStopIndicator = {}, gapSize = 0.dp)
            }
        }
        if (st.past.isNotEmpty()) {
            SectionLabel(s(R.string.past_title))
            GlassCard(padding = 10.dp) { st.past.withIndex().reversed().forEach { (i, r) -> RowItem(Icons.Rounded.History, Repo.firm(r.firm).name, statusText(r), P.muted, onClick = { nav.go("past:$i") }) } }
        }
    }
}

/** One request: where it stands, what to do next, and everything that has happened. [live] is false for an earlier round. */
@Composable
fun RequestScreen(r: Request, live: Boolean, nav: Nav) {
    val p = P; val c = LocalContext.current; val f = Repo.firm(r.firm); val me = Repo.state.profile; val uk = f.uk(me); val step = if (live) Rules.step(f, r, me, LocalDate.now()) else Rules.Step.DONE
    var ask by remember { mutableStateOf<Ask?>(null) }; var note by remember { mutableStateOf<Int?>(null) }; val save = saveRecord(f, r) { note = it }
    Page(f.name, nav::back, bottom = {
        val k = step.follow()
        if (k != null) { PrimaryButton(s(step.button())) { nav.follow(k, f.id) }; SecondaryButton(s(R.string.next_replied)) { nav.reply(f.id) } }
        else if (live && r.open) PrimaryButton(s(R.string.next_replied), icon = Icons.Rounded.MarkEmailUnread) { nav.reply(f.id) }
    }) {
        GlassCard(Modifier.padding(top = 12.dp), tint = statusColour(r)) {
            Text(statusText(r), style = MaterialTheme.typography.titleLarge); Text(s(R.string.sent_on, r.sent.pretty(), r.ref), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
            if (r.open) { Track(r.stage, uk, statusColour(r)); Text(s(explain(step, r, uk)), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 14.dp)) }
        }
        note?.let { Text(s(it), style = MaterialTheme.typography.bodyMedium, color = if (it == R.string.pdf_saved) p.mint else p.warn, modifier = Modifier.padding(top = 12.dp, start = 4.dp)) }
        SectionLabel(s(R.string.tl_title)); GlassCard { r.events.forEachIndexed { i, e -> Moment(e, f, i == r.events.lastIndex) } }
        SectionLabel(s(R.string.more_title))
        GlassCard(padding = 10.dp) {
            RowItem(Icons.Rounded.PictureAsPdf, s(R.string.pdf_save), s(R.string.pdf_save_sub), onClick = save)
            if (live && r.open) {
                if (f.lookup != null) RowItem(Icons.Rounded.PersonSearch, s(R.string.seen_check, f.name), s(R.string.seen_check_sub), p.peri, onClick = { if (c.openPage(f.lookup)) ask = Ask.GONE else note = R.string.no_browser })
                RowItem(Icons.Rounded.DoNotDisturbOn, s(R.string.close_it), s(R.string.close_it_sub), p.muted, onClick = { ask = Ask.CLOSE })
            } else if (live) RowItem(Icons.Rounded.Replay, s(R.string.reopen), s(R.string.reopen_sub), p.peri, onClick = { Repo.replied(f.id, Act.REOPENED, "") })
            if (live && r.open && r.events.size == 1) RowItem(Icons.Rounded.DeleteOutline, s(R.string.req_undo), s(R.string.req_undo_sub), p.muted, onClick = { ask = Ask.UNDO })
        }
    }
    ask?.let { a -> Dialog(a, f.name, { ask = null }) { ask = null; when (a) { Ask.GONE -> Repo.replied(f.id, Act.SEEN_GONE, ""); Ask.CLOSE -> Repo.replied(f.id, Act.CLOSED, ""); Ask.UNDO -> { nav.back(); Repo.forgetRequest(f.id) } } } }
}

private enum class Ask(val title: Int, val text: Int, val yes: Int, val no: Int) {
    GONE(R.string.seen_q, R.string.seen_q_body, R.string.seen_yes, R.string.seen_no), CLOSE(R.string.close_it, R.string.close_q, R.string.close_yes, R.string.cancel), UNDO(R.string.req_undo, R.string.undo_q, R.string.remove, R.string.cancel)
}
@Composable
private fun Dialog(a: Ask, name: String, onNo: () -> Unit, onYes: () -> Unit) = AlertDialog(onNo, { TextButton(onYes) { Text(s(a.yes), color = if (a == Ask.UNDO) P.danger else P.mint, style = MaterialTheme.typography.labelLarge) } }, dismissButton = { TextButton(onNo) { Text(s(a.no), color = P.text, style = MaterialTheme.typography.labelLarge) } },
    title = { Text(s(a.title), style = MaterialTheme.typography.headlineSmall) }, text = { Text(s(a.text, name), style = MaterialTheme.typography.bodyMedium) }, containerColor = P.solid)

private fun explain(step: Rules.Step, r: Request, uk: Boolean) = when (step) {
    Rules.Step.CHASE -> R.string.ex_chase; Rules.Step.PUSH -> R.string.ex_push; Rules.Step.COMPLAIN -> if (r.outcome == Outcome.REFUSED) R.string.ex_push else R.string.ex_complain; Rules.Step.REGULATOR -> R.string.ex_regulator
    Rules.Step.WITH_REGULATOR -> R.string.ex_with; else -> when { r.stage == 0 -> R.string.ex_wait; r.stage == 1 -> if (uk) R.string.ex_wait_chased else R.string.ex_wait_chased_eu; else -> R.string.ex_wait_complained }
}

/** Shows how far things have gone. Firms outside the UK have no separate complaint step. */
@Composable
private fun Track(stage: Int, uk: Boolean, c: Color) {
    val p = P; val steps = if (uk) listOf(R.string.tr_asked, R.string.tr_chased, R.string.tr_complained, R.string.tr_regulator) else listOf(R.string.tr_asked, R.string.tr_chased, R.string.tr_regulator); val at = if (uk || stage < 2) stage else 2
    val said = s(R.string.tr_said, at + 1, steps.size, s(steps[at])); val names = steps.map { s(it) }; val style = MaterialTheme.typography.bodySmall.copy(textAlign = TextAlign.Center); val measure = rememberTextMeasurer(); val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 18.dp).semantics(mergeDescendants = true) { contentDescription = said }) {
        // With large text or a longer language the names may not fit side by side, so only the current one is shown.
        val fits = remember(names, maxWidth, style) { names.all { with(density) { measure.measure(it, style).size.width.toDp() } <= maxWidth / steps.size - 2.dp } }
        Column {
            Row {
                names.forEachIndexed { i, t -> val on = i <= at
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(Modifier.height(18.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f).height(3.dp).background(if (i == 0) Color.Transparent else if (on) c else p.muted.copy(alpha = 0.22f)))
                            Box(Modifier.size(if (i == at) 18.dp else 12.dp).background(if (on) c else p.muted.copy(alpha = 0.3f), CircleShape))
                            Box(Modifier.weight(1f).height(3.dp).background(if (i == steps.lastIndex) Color.Transparent else if (i < at) c else p.muted.copy(alpha = 0.22f)))
                        }
                        if (fits) Text(t, style = style, color = if (i == at) p.text else p.muted, maxLines = 1, modifier = Modifier.padding(top = 7.dp))
                    }
                }
            }
            if (!fits) Text(said, style = MaterialTheme.typography.bodySmall, color = p.text, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

/** One thing that happened. Letters and replies open to show every word. */
@Composable
private fun Moment(e: Event, f: Firm, last: Boolean) {
    val p = P; val out = e.act <= Act.PUSHED; val c = when { out -> p.peri; e.act == Act.REFUSED -> p.warn; e.act == Act.CLOSED || e.act == Act.REOPENED -> p.muted; else -> p.mint }; var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Column(Modifier.width(20.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) { Box(Modifier.padding(top = 5.dp).size(12.dp).background(c, CircleShape)); if (!last) Box(Modifier.padding(top = 4.dp).width(2.dp).weight(1f).background(p.muted.copy(alpha = 0.22f))) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).padding(bottom = if (last) 0.dp else 18.dp).animateContentSize()) {
            Text(s(e.act.label()), style = MaterialTheme.typography.titleMedium); Text(e.day.pretty(), style = MaterialTheme.typography.bodySmall)
            if (e.act == Act.SENT && f.method == Method.FORM && e.text.isBlank()) Text(s(R.string.tl_form), style = MaterialTheme.typography.bodySmall)
            if (e.text.isNotBlank()) {
                if (open) SelectionContainer { Text(e.text, style = MaterialTheme.typography.bodyMedium, color = p.text, modifier = Modifier.padding(top = 8.dp)) }
                TextButton({ open = !open }, contentPadding = PaddingValues(vertical = 8.dp)) { Text(s(if (open) R.string.tl_hide else if (out) R.string.tl_letter else R.string.tl_reply), style = MaterialTheme.typography.labelMedium, color = p.mint) }
            }
        }
    }
}

/** Lets the user choose where the PDF goes. The app keeps no copy. */
@Composable
fun saveRecord(f: Firm, r: Request, onDone: (Int) -> Unit): () -> Unit {
    val c = LocalContext.current; val scope = rememberCoroutineScope(); val me = Repo.state.profile
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri: Uri? -> Lock.release()
        if (uri != null) scope.launch { onDone(withContext(Dispatchers.IO) { try { c.contentResolver.openOutputStream(uri, "wt")!!.use { Record(c, f, r, me).write(it) }; R.string.pdf_saved } catch (_: Exception) { R.string.pdf_failed } }) }
    }
    return { Lock.hold(); try { launcher.launch(Record.fileName(f)) } catch (_: android.content.ActivityNotFoundException) { onDone(R.string.pdf_failed) } }
}
