// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal.ui.send

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import uk.jj.removal.Nav
import uk.jj.removal.R
import uk.jj.removal.Tab
import uk.jj.removal.data.*
import uk.jj.removal.letters.Letters
import uk.jj.removal.ui.*
import uk.jj.removal.ui.components.*
import uk.jj.removal.ui.mail.Post
import uk.jj.removal.ui.mail.Steps
import uk.jj.removal.ui.mail.text
import uk.jj.removal.ui.settings.askNotify
import uk.jj.removal.ui.theme.P

/** Works through one or more firms, one at a time. The next one loads by itself. */
@Composable
fun SendScreen(ids: List<String>, nav: Nav) {
    var skipped by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) { Post.clear() }
    val left = ids.filter { it !in Repo.state.requests && it !in skipped.split(',') }
    AnimatedContent(left.firstOrNull(), label = "queue") { id ->
        if (id == null) Finished(ids.count { it in Repo.state.requests }, nav)
        else One(Repo.firm(id), ids.size - left.size + 1, ids.size, nav) { skipped = "$skipped,$id" }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun One(f: Firm, n: Int, of: Int, nav: Nav, onSkip: () -> Unit) {
    val p = P; val c = LocalContext.current; val me = Repo.state.profile
    var picked by rememberSaveable { mutableStateOf(Letters.defaultShare(f, me).joinToString(",") { it.name }) }; val share = picked.split(',').map(Detail::valueOf).toSet(); val ref = rememberSaveable { Letters.newRef() }
    var opened by rememberSaveable { mutableStateOf(false) }; var note by remember { mutableStateOf<Int?>(null) }; var english by rememberSaveable { mutableStateOf(false) }
    val letter = remember(picked) { Letters.write(f, me, share, ref) }; val form = f.method == Method.FORM
    Page(if (of > 1) s(R.string.send_n, n, of) else f.name, nav::back, bottom = {
        if (opened) {
            Text(s(if (form) R.string.ask_form else R.string.ask_sent), style = MaterialTheme.typography.titleMedium, modifier = Modifier.align(Alignment.CenterHorizontally))
            ButtonPair {
                SecondaryButton(s(R.string.ask_no)) { opened = false }
                PrimaryButton(s(R.string.ask_yes), icon = Icons.Rounded.Check) { Repo.sent(f.id, ref, share, if (form) "" else "${letter.subject}\n\n${letter.body}") }
            }
        } else {
            if (form) PrimaryButton(s(R.string.form_open), icon = Icons.AutoMirrored.Rounded.OpenInNew) { if (c.openPage(f.form!!)) opened = true else note = R.string.no_browser }
            else if (Repo.state.connected) {
                if (Post.sending) Sending() else { PrimaryButton(s(R.string.send_now), icon = Icons.AutoMirrored.Rounded.Send) { Post.send(listOf(f.id to letter), { Repo.sent(f.id, ref, share, "${letter.subject}\n\n${letter.body}") }) }; SecondaryButton(s(R.string.send_open_instead)) { if (c.openMail(Letters.mailto(letter))) opened = true else note = R.string.no_mail } }
                Post.problems[f.id]?.let { Text(s(if (it == uk.jj.removal.mail.MailError.Why.OFFLINE) R.string.me_dropped else it.text()), style = MaterialTheme.typography.bodySmall, color = p.warn) }
            }
            else PrimaryButton(s(R.string.send_open), icon = Icons.AutoMirrored.Rounded.Send) { if (c.openMail(Letters.mailto(letter))) opened = true else note = R.string.no_mail }
            if (of > 1) TextButton(onSkip, Modifier.align(Alignment.CenterHorizontally)) { Text(s(R.string.skip), style = MaterialTheme.typography.labelLarge, color = p.muted) }
        }
    }) {
        if (of > 1) LinearProgressIndicator({ (n - 1f) / of }, Modifier.fillMaxWidth().padding(top = 8.dp).height(6.dp).clip(CircleShape), color = p.mint, trackColor = p.muted.copy(alpha = 0.18f), drawStopIndicator = {}, gapSize = 0.dp)
        Row(Modifier.padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Monogram(f.name, p.mint, 54.dp); Spacer(Modifier.width(14.dp))
            Column { Text(f.name, style = MaterialTheme.typography.headlineSmall); Text(if (form) s(R.string.form_only) else letter.to, style = MaterialTheme.typography.bodyMedium) }
        }
        note?.let { Text(s(it), style = MaterialTheme.typography.bodyMedium, color = p.warn, modifier = Modifier.padding(top = 12.dp)) }
        if (form) FormHelp(f, me) else {
            SectionLabel(s(R.string.they_get))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Letters.available(me).forEach { d -> ToggleChip(s(d.label()), d in share, enabled = d != Detail.NAME && !opened) { picked = (if (d in share) share - d else share + d).joinToString(",") { it.name } } }
            }
            Text(s(R.string.they_get_note), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp, start = 4.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
                SectionLabel(s(R.string.the_letter))
                if (f.lang != "en") TextButton({ english = !english }) { Text(s(if (english) R.string.show_theirs else R.string.show_english), style = MaterialTheme.typography.labelMedium, color = p.mint) }
            }
            val shown = if (english) remember(picked) { Letters.write(f.copy(lang = "en"), me, share, ref) } else letter
            GlassCard {
                Text(shown.subject, style = MaterialTheme.typography.titleMedium)
                Box(Modifier.padding(vertical = 12.dp).fillMaxWidth().height(1.dp).background(p.border))
                SelectionContainer { Text(shown.body, style = MaterialTheme.typography.bodyMedium, color = p.text) }
            }
            if (f.lang != "en") Text(s(R.string.their_language), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp, start = 4.dp))
            SecondaryButton(s(R.string.copy_letter), Modifier.padding(top = 14.dp), Icons.Rounded.ContentCopy) { c.copyPrivately("${letter.to}\n${letter.subject}\n\n${letter.body}"); note = R.string.copied_letter; opened = true }
        }
    }
}

@Composable
fun Sending() = Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), Arrangement.Center, Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(24.dp), color = P.mint, strokeWidth = 2.5.dp); Spacer(Modifier.width(12.dp)); Text(s(R.string.sending), style = MaterialTheme.typography.labelLarge, color = P.mint) }

private fun Firm.steps() = when (id) { "192" -> R.array.form_192; "liveramp" -> R.array.form_liveramp; "epsilon" -> R.array.form_epsilon; else -> R.array.form_any }

/** For firms that only take a web form: the form opens in the browser, and each detail is one tap to copy. */
@Composable
private fun FormHelp(f: Firm, me: Profile) {
    val c = LocalContext.current; var copied by remember { mutableStateOf<String?>(null) }
    Text(s(R.string.form_body, f.name), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 18.dp))
    SectionLabel(s(R.string.form_how)); GlassCard { Steps(androidx.compose.ui.res.stringArrayResource(f.steps())) }
    SectionLabel(s(R.string.form_details))
    GlassCard(padding = 10.dp) {
        val rows = buildList {
            f.needs.forEach { d -> if (d == Detail.ADDRESS) { add(s(R.string.f_address) to me.address.lines); add(s(R.string.f_town) to me.address.town); add(s(R.string.f_postcode) to me.address.postcode) } else me.value(d)?.let { add(s(d.label()) to it) } }
        }.filter { it.second.isNotBlank() }
        val ask = Letters.write(f, me, emptySet(), "").body.substringBefore("\n\n" + Letters.findLine(f)).substringAfter("\n\n"); val asked = s(R.string.form_message)
        RowItem(if (copied == asked) Icons.Rounded.Check else Icons.Rounded.EditNote, asked, s(if (copied == asked) R.string.copied else R.string.form_message_sub), P.peri, onClick = { c.copyPrivately(ask); copied = asked }) { Text(s(R.string.copy), style = MaterialTheme.typography.labelMedium, color = P.mint) }
        rows.forEach { (k, v) -> RowItem(if (copied == k) Icons.Rounded.Check else Icons.Rounded.ContentCopy, v, if (copied == k) s(R.string.copied) else k, onClick = { c.copyPrivately(v); copied = k }) { Text(s(R.string.copy), style = MaterialTheme.typography.labelMedium, color = P.mint) } }
    }
    if (f.confirmLink) { Spacer(Modifier.height(12.dp)); GlassCard(tint = P.warn) { Text(s(R.string.form_confirm, f.name), style = MaterialTheme.typography.bodyMedium, color = P.text) } }
}

@Composable
private fun Finished(sent: Int, nav: Nav) = Page(null, bottom = { PrimaryButton(s(R.string.fin_go)) { nav.tab(Tab.REQUESTS) }; SecondaryButton(s(R.string.fin_home)) { nav.tab(Tab.HOME) } }) {
    Column(Modifier.fillMaxWidth().padding(top = 90.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(112.dp).background(P.mint.copy(alpha = 0.14f), CircleShape), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.TaskAlt, null, tint = P.mint, modifier = Modifier.size(56.dp)) }
        Text(s(if (sent > 0) R.string.fin_title else R.string.fin_none), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 24.dp))
        Text(if (sent > 0) androidx.compose.ui.res.pluralStringResource(R.plurals.fin_body, sent, sent) else s(R.string.fin_none_body), style = MaterialTheme.typography.bodyLarge, color = P.muted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp))
    }
    if (sent > 0) RemindMe()
}

/** Offered once letters have gone out, when a reminder first means something. */
@Composable
internal fun RemindMe() {
    var asked by rememberSaveable { mutableStateOf(false) }; val on = Repo.state.notify != Notify.OFF; val ask = askNotify()
    if (on && !asked) return
    Spacer(Modifier.height(28.dp))
    GlassCard(tint = P.peri) {
        Row(verticalAlignment = Alignment.CenterVertically) { IconTile(if (on) Icons.Rounded.NotificationsActive else Icons.Rounded.Notifications, P.peri); Spacer(Modifier.width(14.dp)); Column(Modifier.weight(1f)) { Text(s(if (on) R.string.rem_on else R.string.rem_title), style = MaterialTheme.typography.titleMedium); Text(s(R.string.rem_body), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 3.dp)) } }
        if (!on) SecondaryButton(s(R.string.rem_go), Modifier.padding(top = 14.dp), tint = P.peri) { asked = true; ask(Notify.DISCREET) }
        if (!on && asked) Text(s(R.string.rem_blocked), style = MaterialTheme.typography.bodySmall, color = P.warn, modifier = Modifier.padding(top = 10.dp))
    }
}
