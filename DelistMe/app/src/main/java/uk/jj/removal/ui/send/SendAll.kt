// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal.ui.send

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import uk.jj.removal.Nav
import uk.jj.removal.R
import uk.jj.removal.data.*
import uk.jj.removal.letters.Letters
import uk.jj.removal.ui.*
import uk.jj.removal.ui.components.*
import uk.jj.removal.ui.mail.Post
import uk.jj.removal.ui.mail.text
import uk.jj.removal.ui.theme.P

/** With the mailbox connected: every letter on one page, each open to check and change, then sent in one go. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SendAllScreen(ids: List<String>, nav: Nav) {
    val p = P; val me = Repo.state.profile; val all = remember { ids.map(Repo::firm) }; val mail = all.filter { it.method == Method.EMAIL }; val forms = all.filter { it.method == Method.FORM }
    val refs = rememberSaveable { mail.map { Letters.newRef() } }; var off by rememberSaveable { mutableStateOf("") }; val left = off.split(',').toSet(); var changed by rememberSaveable { mutableStateOf("") }; var open by rememberSaveable { mutableStateOf("") }; var started by rememberSaveable { mutableStateOf(false) }
    // "caci=NAME+ADDRESS;..." – which details each changed letter carries. Names of details only, never the details themselves.
    val shares = remember(changed) { changed.split(';').filter { '=' in it }.associate { x -> x.substringBefore('=') to x.substringAfter('=').split('+').filter { it.isNotEmpty() }.map(Detail::valueOf).toSet() } }
    fun share(f: Firm) = shares[f.id] ?: Letters.defaultShare(f, me)
    fun ref(f: Firm) = refs[mail.indexOf(f)]
    fun letter(f: Firm) = Letters.write(f, me, share(f), ref(f))
    fun gone(f: Firm) = f.id in Repo.state.requests
    val chosen = mail.filter { it.id !in left && !gone(it) }
    LaunchedEffect(Unit) { if (!Post.sending && !started) Post.clear() }
    val finished = started && !Post.sending; val good = mail.count(::gone); val bad = finished && chosen.any { Post.marks[it.id] == Post.Mark.FAILED }
    Page(s(if (!finished) R.string.all_title else if (bad) R.string.all_part else R.string.all_done), nav::back, bottom = {
        when {
            Post.sending -> Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), Arrangement.Center, Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(24.dp), color = p.mint, strokeWidth = 2.5.dp); Spacer(Modifier.width(12.dp)); Text(s(R.string.all_sending, Post.marks.values.count { it == Post.Mark.SENT }, Post.marks.size), style = MaterialTheme.typography.labelLarge, color = p.mint) }
            bad -> { PrimaryButton(s(R.string.all_retry), icon = Icons.Rounded.Refresh) { Post.clear(); started = false }; SecondaryButton(s(R.string.fin_go)) { nav.tab(uk.jj.removal.Tab.REQUESTS) } }
            finished && forms.any { it.id !in Repo.state.requests } -> PrimaryButton(pluralStringResource(R.plurals.all_forms_go, forms.size, forms.size)) { nav.swap("send:" + forms.joinToString(",") { it.id }) }
            finished -> PrimaryButton(s(R.string.fin_go)) { nav.tab(uk.jj.removal.Tab.REQUESTS) }
            else -> PrimaryButton(pluralStringResource(R.plurals.all_go, chosen.size, chosen.size), enabled = chosen.isNotEmpty(), icon = Icons.AutoMirrored.Rounded.Send) {
                val letters = chosen.map { it.id to letter(it) }; val details = chosen.associate { it.id to Triple(ref(it), share(it), letters.first { l -> l.first == it.id }.second) }; started = true; open = ""
                Post.send(letters, { id -> details[id]?.let { (r, sh, l) -> Repo.sent(id, r, sh, "${l.subject}\n\n${l.body}") } })
            }
        }
    }) {
        Text(if (Post.sending) s(R.string.all_wait) else if (finished) pluralStringResource(R.plurals.all_result, good, good) else s(R.string.all_body), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 10.dp, bottom = 14.dp))
        mail.forEach { f -> val on = f.id !in left; val mark = if (gone(f)) Post.Mark.SENT else Post.marks[f.id].takeIf { started || Post.sending }
            GlassCard(Modifier.padding(bottom = 10.dp).animateContentSize(), padding = 14.dp, tint = if (mark == Post.Mark.FAILED) p.warn else null) {
                Row(Modifier.fillMaxWidth().clickable(enabled = !started && !gone(f)) { open = if (open == f.id) "" else f.id }, verticalAlignment = Alignment.CenterVertically) {
                    Monogram(f.name, if (on) p.mint else p.muted, 42.dp); Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) { Text(f.name, style = MaterialTheme.typography.titleMedium); Text(Post.problems[f.id]?.takeIf { mark == Post.Mark.FAILED }?.let { s(if (it == uk.jj.removal.mail.MailError.Why.OFFLINE) R.string.me_dropped else it.text()) } ?: Detail.entries.filter { it in share(f) }.map { s(it.label()) }.joinToString(", "), style = MaterialTheme.typography.bodySmall) }
                    Spacer(Modifier.width(8.dp))
                    when (mark) {
                        Post.Mark.SENT -> Icon(Icons.Rounded.CheckCircle, s(R.string.all_sent), tint = p.mint); Post.Mark.FAILED -> Icon(Icons.Rounded.ErrorOutline, s(R.string.all_failed), tint = p.warn); Post.Mark.WAITING -> CircularProgressIndicator(Modifier.size(20.dp), color = p.peri, strokeWidth = 2.dp)
                        null -> if (!started) Checkbox(on, { off = (if (on) left + f.id else left - f.id).filter { it.isNotEmpty() }.joinToString(",") }, Modifier.semantics { contentDescription = f.name }, colors = CheckboxDefaults.colors(checkedColor = p.mint, checkmarkColor = p.onMint, uncheckedColor = p.faint))
                    }
                }
                if (open == f.id && !started && !gone(f)) {
                    FlowRow(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Letters.available(me).forEach { d -> val has = d in share(f); ToggleChip(s(d.label()), has, enabled = d != Detail.NAME) { changed = (shares + (f.id to if (has) share(f) - d else share(f) + d)).entries.joinToString(";") { (k, v) -> "$k=" + v.joinToString("+") { it.name } } } } }
                    val l = letter(f); Box(Modifier.padding(vertical = 14.dp).fillMaxWidth().height(1.dp).background(p.border)); Text(l.subject, style = MaterialTheme.typography.titleSmall); Text(l.body, style = MaterialTheme.typography.bodyMedium, color = p.text, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
        if (finished && good > 0) RemindMe()
        if (forms.isNotEmpty() && !finished) Text(pluralStringResource(R.plurals.all_forms, forms.size, forms.size, forms.joinToString(", ") { it.name }), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp, start = 4.dp, end = 4.dp))
    }
}
