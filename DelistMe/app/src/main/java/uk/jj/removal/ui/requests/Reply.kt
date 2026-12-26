// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal.ui.requests

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uk.jj.removal.Nav
import uk.jj.removal.R
import uk.jj.removal.data.*
import uk.jj.removal.letters.Follow
import uk.jj.removal.letters.Guess
import uk.jj.removal.letters.ReplyReader
import uk.jj.removal.mail.Mailbox
import uk.jj.removal.ui.*
import uk.jj.removal.ui.components.*
import uk.jj.removal.ui.theme.P

private fun Guess.text() = when (this) {
    Guess.REMOVED -> R.string.q_removed; Guess.STOPPED -> R.string.q_stopped; Guess.NOTHING -> R.string.q_nothing; Guess.ID -> R.string.q_id; Guess.LINK -> R.string.q_link
    Guess.FORM -> R.string.q_form; Guess.INFO -> R.string.q_info; Guess.REFUSED -> R.string.q_refused; Guess.MORE_TIME -> R.string.q_more_time; Guess.RECEIVED -> R.string.q_received
}
private fun Guess.hint() = when (this) {
    Guess.REMOVED -> R.string.h_removed; Guess.STOPPED -> R.string.h_stopped; Guess.NOTHING -> R.string.h_nothing; Guess.ID -> R.string.h_id; Guess.LINK -> R.string.h_link
    Guess.FORM -> R.string.h_form; Guess.INFO -> R.string.h_info; Guess.REFUSED -> R.string.h_refused; Guess.MORE_TIME -> R.string.h_more_time; Guess.RECEIVED -> R.string.h_received
}
private fun Guess.act() = when (this) { Guess.REMOVED -> Act.REMOVED; Guess.STOPPED -> Act.STOPPED; Guess.NOTHING -> Act.NOTHING; Guess.REFUSED -> Act.REFUSED; Guess.MORE_TIME -> Act.MORE_TIME; else -> null }
private fun Guess.follow() = when (this) { Guess.ID -> Follow.ID; Guess.FORM -> Follow.FORM; Guess.INFO -> Follow.INFO; else -> null }

/** Takes in what a firm said, suggests what it means, and lets the user decide. */
@Composable
fun ReplyScreen(id: String, nav: Nav, mail: Found? = null) {
    val p = P; val c = LocalContext.current; val st = Repo.state; val text = mail?.text?.ifBlank { mail.subject } ?: Repo.incoming.orEmpty(); var byHand by rememberSaveable { mutableStateOf(false) }; var empty by remember { mutableStateOf(false) }
    val open = st.requests.values.filter { it.open }
    val firmId = id.ifEmpty { remember(text) { ReplyReader.match(text, st, Repo.firms) } ?: open.singleOrNull()?.firm.orEmpty() }; val r = st.requests[firmId]; val f = r?.let { Repo.firm(it.firm) }
    val reading = remember(text, firmId) { if (text.isBlank()) null else ReplyReader.read(text, r, f, Repo.firms, st.profile) }
    var picked by rememberSaveable(reading) { mutableStateOf(reading?.guess) }; var all by rememberSaveable(reading) { mutableStateOf(reading?.guess == null) }; var whole by remember { mutableStateOf(false) }; var cut by remember(text) { mutableStateOf(false) }
    fun leave() { Repo.incoming = null; nav.back() }
    androidx.activity.compose.BackHandler { leave() }
    val choosing = f != null && (text.isNotBlank() || byHand)
    Page(f?.name ?: s(R.string.rp_title), ::leave, bottom = if (!choosing) null else { {
        PrimaryButton(s(picked?.follow()?.let { R.string.rp_save_next } ?: R.string.rp_save), enabled = picked != null) {
            val g = picked!!; if (mail != null) { Repo.replied(firmId, g.act(), "${mail.subject}\n\n${mail.text}".trim(), mail.day); Repo.handled(mail.id) } else Repo.replied(firmId, g.act(), text); Repo.incoming = null; val k = g.follow(); nav.swap("req:$firmId"); if (k != null) nav.follow(k, firmId)
        }
    } }) {
        if (st.requests.isEmpty()) { Text(s(R.string.rp_none), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 14.dp)); return@Page }
        if (text.isBlank() && !byHand) {
            Text(s(R.string.rp_what), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 12.dp)); Text(s(R.string.rp_body), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp, bottom = 18.dp))
            PrimaryButton(s(R.string.rp_paste), icon = Icons.Rounded.ContentPaste) { val t = c.pasted(); if (t == null) empty = true else { empty = false; Repo.incoming = t.take(40_000) } }
            if (empty) Text(s(R.string.rp_empty), style = MaterialTheme.typography.bodyMedium, color = p.warn, modifier = Modifier.padding(top = 10.dp, start = 4.dp))
            SecondaryButton(s(R.string.rp_hand), Modifier.padding(top = 10.dp)) { byHand = true }
            SectionLabel(s(R.string.rp_share)); GlassCard(padding = 10.dp) { RowItem(Icons.Rounded.TouchApp, s(R.string.rp_share_1), s(R.string.rp_share_1b, s(R.string.app_name)), p.peri); RowItem(Icons.Rounded.Lock, s(R.string.rp_share_2), s(R.string.rp_share_2b)) }
            return@Page
        }
        if (mail != null) {
            val f0 = Repo.firm(mail.firm); val real = Mailbox.belongs(mail.from, f0)
            GlassCard(Modifier.padding(top = 12.dp), tint = if (real) null else p.warn) { Text(mail.subject.ifBlank { f0.name }, style = MaterialTheme.typography.titleMedium); Text(s(R.string.fd_from, mail.from, mail.day.pretty()), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
                listOfNotNull(if (!real) s(R.string.fd_other, f0.name) else null, if (mail.spam) s(R.string.fd_in_spam) else null, if (mail.files) s(R.string.fd_files) else null).forEach { Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp)) } }
        }
        if (text.isNotBlank()) {
            SectionLabel(s(R.string.rp_theirs))
            GlassCard(onClick = if (cut) { { whole = !whole } } else null) { Text(text.trim(), style = MaterialTheme.typography.bodyMedium, color = p.text, maxLines = if (whole) Int.MAX_VALUE else 5, overflow = TextOverflow.Ellipsis, onTextLayout = { if (!whole) cut = it.hasVisualOverflow }); if (cut) Text(s(if (whole) R.string.tl_hide else R.string.rp_all), style = MaterialTheme.typography.labelMedium, color = p.mint, modifier = Modifier.padding(top = 10.dp)) }
        }
        if (f == null) {
            SectionLabel(s(R.string.rp_who))
            GlassCard(padding = 8.dp) { (open.ifEmpty { st.requests.values.toList() }).forEach { q -> val g = Repo.firm(q.firm); RowItem(Icons.Rounded.Business, g.name, s(R.string.sent_on, q.sent.pretty(), q.ref), p.peri, onClick = { nav.swap("reply:${g.id}") }) } }
            return@Page
        }
        SectionLabel(s(if (reading?.guess != null) R.string.rp_looks else R.string.rp_choose))
        reading?.guess?.let { g ->
            GlassCard(tint = p.mint) {
                Text(s(g.text()), style = MaterialTheme.typography.titleLarge); reading.because?.let { Text("“$it”", style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic, modifier = Modifier.padding(top = 8.dp)) }
                Text(s(R.string.rp_check), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp))
            }
            if (!all) { picked?.let { Text(s(it.hint()), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 14.dp, start = 4.dp, end = 4.dp)) }; TextButton({ all = true }, Modifier.padding(top = 4.dp), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp)) { Text(s(R.string.rp_wrong), style = MaterialTheme.typography.labelMedium, color = p.mint) } }
        }
        if (mail != null) TextButton({ Repo.handled(mail.id); nav.back() }, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)) { Text(s(R.string.fd_not), style = MaterialTheme.typography.labelMedium, color = p.muted) }
        if (reading != null && reading.guess == null) Text(s(R.string.rp_unsure), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 4.dp, bottom = 12.dp))
        if (all) {
            if (reading?.guess != null) Spacer(Modifier.height(12.dp))
            GlassCard(padding = 8.dp) { Guess.entries.forEach { g -> val on = picked == g
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).selectable(on, role = Role.RadioButton) { picked = g }.padding(horizontal = 6.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(on, null, colors = RadioButtonDefaults.colors(selectedColor = p.mint, unselectedColor = p.faint)); Spacer(Modifier.width(14.dp))
                    Column { Text(s(g.text()), style = MaterialTheme.typography.titleMedium); if (on) Text(s(g.hint()), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 2.dp)) }
                } } }
        }
        val fresh = reading?.sources.orEmpty(); val register = reading?.register == true && "GB" in st.profile.countries
        SectionLabel(s(R.string.src_title))
        Text(s(if (fresh.isEmpty() && !register) R.string.src_none else R.string.src_body), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 4.dp, bottom = 12.dp))
        GlassCard(padding = 10.dp) {
            fresh.forEach { x -> val on = x.id in st.named || x.id in st.requests
                RowItem(Icons.Rounded.Business, x.name, s(if (x.id in st.requests) R.string.src_asked else if (on) R.string.src_added else R.string.src_add), if (on) p.mint else p.warn, onClick = if (on) null else { { Repo.name(x.id, firmId) } }) { Icon(if (on) Icons.Rounded.CheckCircle else Icons.Rounded.AddCircle, null, tint = if (on) p.mint else p.warn) } }
            if (register) RowItem(Icons.Rounded.HowToVote, s(R.string.src_register), s(if (st.openRegister != null) R.string.src_register_done else R.string.src_register_go), if (st.openRegister != null) p.mint else p.warn, onClick = { nav.go("register") })
            RowItem(Icons.Rounded.Add, s(R.string.src_other), s(R.string.src_other_sub), p.peri, onClick = { nav.go("add:$firmId") })
        }
    }
}
