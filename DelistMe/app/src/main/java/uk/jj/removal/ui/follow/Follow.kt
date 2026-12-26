// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal.ui.follow

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import uk.jj.removal.Nav
import uk.jj.removal.R
import uk.jj.removal.data.*
import uk.jj.removal.letters.*
import uk.jj.removal.ui.*
import uk.jj.removal.ui.components.*
import uk.jj.removal.ui.mail.Post
import uk.jj.removal.ui.mail.text
import uk.jj.removal.ui.requests.saveRecord
import uk.jj.removal.ui.theme.P

/** The label on the button that starts each next step. */
fun Rules.Step.button() = when (this) { Rules.Step.CHASE -> R.string.go_chase; Rules.Step.PUSH -> R.string.go_push; Rules.Step.COMPLAIN -> R.string.go_complain; else -> R.string.go_regulator }

private fun Follow.title() = when (this) { Follow.CHASE -> R.string.f_chase; Follow.ID -> R.string.f_id; Follow.FORM -> R.string.f_form; Follow.INFO -> R.string.f_info; Follow.REFUSED -> R.string.f_refused; Follow.COMPLAINT -> R.string.f_complaint; Follow.REGULATOR -> R.string.f_regulator }
private fun Follow.why() = when (this) { Follow.CHASE -> R.string.y_chase; Follow.ID -> R.string.y_id; Follow.FORM -> R.string.y_form; Follow.INFO -> R.string.y_info; Follow.REFUSED -> R.string.y_refused; Follow.COMPLAINT -> R.string.y_complaint; Follow.REGULATOR -> R.string.y_regulator }

/** Shows the next letter in full, then hands it to the user's email app. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FollowScreen(k: Follow, r: Request, nav: Nav) {
    val p = P; val c = LocalContext.current; val me = Repo.state.profile; val f = Repo.firm(r.firm); val reg = Regulators.of(f, me)
    var picked by rememberSaveable { mutableStateOf("") }; val share = picked.split(',').filter { it.isNotEmpty() }.map(Detail::valueOf).toSet(); var english by rememberSaveable { mutableStateOf(false) }
    var opened by rememberSaveable { mutableStateOf(false) }; var note by remember { mutableStateOf<Int?>(null) }
    val letter = remember(picked, r) { FollowUps.write(k, f, me, r, share) }; val lang = if (k == Follow.REGULATOR) reg.lang else f.lang; val save = saveRecord(f, r) { note = it }
    val email = f.email != null && k != Follow.REGULATOR; val more = Letters.available(me).filter { it !in r.shared }; val ready = k != Follow.INFO || share.isNotEmpty()
    fun copy() { c.copyPrivately((if (letter.to.isEmpty()) "" else "${letter.to}\n") + "${letter.subject}\n\n${letter.body}"); note = R.string.copied_letter }
    LaunchedEffect(Unit) { Post.clear() }
    fun sent() { Repo.followed(f.id, k.act, "${letter.subject}\n\n${letter.body}", extra = if (k == Follow.INFO) share else emptySet()); if (nav.stack.lastOrNull() != "follow:${k.name}:${f.id}") return; nav.back(); if (nav.stack.lastOrNull() != "req:${f.id}") nav.request(f.id) }
    Page(s(k.title()), nav::back, bottom = {
        if (k == Follow.REGULATOR) PrimaryButton(s(R.string.reg_sent), icon = Icons.Rounded.Check) { sent() }
        else if (opened) {
            Text(s(R.string.ask_sent), style = MaterialTheme.typography.titleMedium, modifier = Modifier.align(Alignment.CenterHorizontally))
            ButtonPair { SecondaryButton(s(R.string.ask_no)) { opened = false }; PrimaryButton(s(R.string.ask_yes), icon = Icons.Rounded.Check) { sent() } }
        } else if (email && Repo.state.connected) {
            if (Post.sending) uk.jj.removal.ui.send.Sending() else { PrimaryButton(s(R.string.send_now), enabled = ready, icon = Icons.AutoMirrored.Rounded.Send) { Post.send(listOf(f.id to letter), { sent() }) }; SecondaryButton(s(R.string.send_open_instead)) { if (ready) { if (c.openMail(Letters.mailto(letter))) opened = true else note = R.string.no_mail } } }
            Post.problems[f.id]?.let { Text(s(if (it == uk.jj.removal.mail.MailError.Why.OFFLINE) R.string.me_dropped else it.text()), style = MaterialTheme.typography.bodySmall, color = p.warn) }
        } else if (email) PrimaryButton(s(R.string.send_open), enabled = ready, icon = Icons.AutoMirrored.Rounded.Send) { if (c.openMail(Letters.mailto(letter))) opened = true else note = R.string.no_mail }
        else PrimaryButton(s(R.string.copy_and_open), enabled = ready, icon = Icons.AutoMirrored.Rounded.OpenInNew) { copy(); if (c.openPage(f.form!!)) opened = true else note = R.string.no_browser }
    }) {
        Text(s(k.why(), f.name), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 12.dp))
        if (k == Follow.ID) { Spacer(Modifier.height(14.dp)); GlassCard(tint = p.warn, onClick = { nav.go("idhelp") }) { Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(s(R.string.id_tip), style = MaterialTheme.typography.titleMedium); Text(s(R.string.id_tip_b), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp)) }; Chevron() } } }
        if (!email && k != Follow.REGULATOR) Text(s(R.string.no_address, f.name), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 12.dp))
        if (k == Follow.INFO) {
            SectionLabel(s(R.string.info_pick))
            if (more.isEmpty()) Text(s(R.string.info_none), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 4.dp, bottom = 12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { more.forEach { d -> ToggleChip(s(d.label()), d in share, enabled = !opened) { picked = (if (d in share) share - d else share + d).joinToString(",") { it.name } } } }
            TextButton({ nav.go("details") }, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 12.dp)) { Text(s(R.string.info_add), style = MaterialTheme.typography.labelMedium, color = p.mint) }
        }
        if (k == Follow.REGULATOR) {
            SectionLabel(reg.name); val page = if (reg.country == "DE") R.string.rg_3_de else R.string.rg_3b
            GlassCard(padding = 10.dp) {
                RowItem(Icons.Rounded.PictureAsPdf, s(R.string.rg_1), s(R.string.rg_1b), onClick = save); RowItem(Icons.Rounded.ContentCopy, s(R.string.rg_2), s(R.string.rg_2b), onClick = ::copy)
                RowItem(Icons.AutoMirrored.Rounded.OpenInNew, s(R.string.rg_3), s(page), onClick = { if (!c.openPage(reg.page)) note = R.string.no_browser })
            }
            if (reg.country == "GB") Text(s(R.string.rg_wait), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp, start = 4.dp))
        }
        note?.let { Text(s(it), style = MaterialTheme.typography.bodyMedium, color = if (it == R.string.copied_letter || it == R.string.pdf_saved) p.mint else p.warn, modifier = Modifier.padding(top = 12.dp, start = 4.dp)) }
        if (!ready) return@Page
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
            SectionLabel(s(if (k == Follow.REGULATOR) R.string.the_wording else R.string.the_letter))
            if (lang != "en") TextButton({ english = !english }) { Text(s(if (english) R.string.show_theirs else R.string.show_english), style = MaterialTheme.typography.labelMedium, color = p.mint) }
        }
        val shown = if (english) remember(picked, r) { FollowUps.write(k, f, me, r, share, true) } else letter
        GlassCard {
            Text(shown.subject, style = MaterialTheme.typography.titleMedium); Box(Modifier.padding(vertical = 12.dp).fillMaxWidth().height(1.dp).background(p.border))
            SelectionContainer { Text(shown.body, style = MaterialTheme.typography.bodyMedium, color = p.text) }
        }
        if (email) SecondaryButton(s(R.string.copy_letter), Modifier.padding(top = 14.dp), Icons.Rounded.ContentCopy) { copy(); opened = true }
    }
}
