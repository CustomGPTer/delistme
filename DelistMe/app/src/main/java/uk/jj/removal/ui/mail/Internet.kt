// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal.ui.mail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import uk.jj.removal.Nav
import uk.jj.removal.R
import uk.jj.removal.data.Profile
import uk.jj.removal.data.Repo
import uk.jj.removal.mail.MailError
import uk.jj.removal.mail.Provider
import uk.jj.removal.ui.*
import uk.jj.removal.ui.components.*
import uk.jj.removal.ui.theme.P
import java.text.DateFormat
import java.util.Date

/** The two ways to use the app, explained the first time and again in Settings. */
@Composable
fun TwoWays() {
    val p = P
    GlassCard(padding = 10.dp) { RowItem(Icons.Rounded.CloudOff, s(R.string.net_a), s(R.string.net_a_sub), p.mint); RowItem(Icons.Rounded.MarkEmailRead, s(R.string.net_b), s(R.string.net_b_sub), p.peri) }
    Spacer(Modifier.height(14.dp))
    GlassCard(tint = p.mint) { Text(s(R.string.net_safe), style = MaterialTheme.typography.titleMedium); Text(s(R.string.net_safe_body), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp)); Text(s(R.string.net_why), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 10.dp)) }
}

@Composable
fun InternetScreen(nav: Nav) {
    val p = P; val st = Repo.state; val m = st.mail; val c = LocalContext.current
    Page(s(R.string.net_title), nav::back) {
        GlassCard(Modifier.padding(top = 12.dp), tint = if (st.online) p.peri else p.mint) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(s(R.string.net_switch), style = MaterialTheme.typography.titleLarge); Text(s(if (!st.online) R.string.net_off else if (m == null) R.string.net_on_empty else R.string.net_on), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp)) }
                Spacer(Modifier.width(12.dp)); Toggle(st.online, s(R.string.net_switch)) { on -> Repo.update { it.copy(online = on) }; Post.clear() }
            }
        }
        if (!st.online) { Spacer(Modifier.height(14.dp)); TwoWays(); return@Page }
        if (m == null) {
            SectionLabel(s(R.string.net_pick)); val mine = Provider.of(st.profile.email)
            GlassCard(padding = 10.dp) { Provider.entries.sortedByDescending { it == mine }.forEach { x -> RowItem(if (x == Provider.OTHER) Icons.Rounded.MoreHoriz else Icons.Rounded.AlternateEmail, if (x == Provider.OTHER) s(R.string.net_other) else x.title, if (x == mine) s(R.string.net_yours) else null, if (x == mine) p.mint else p.peri, onClick = { nav.go("connect:${x.name}") }) } }
            Spacer(Modifier.height(14.dp)); GlassCard(tint = p.warn) { Text(s(R.string.net_ms), style = MaterialTheme.typography.titleMedium); Text(s(R.string.net_ms_body), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp)) }
            return@Page
        }
        SectionLabel(s(R.string.net_box))
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) { IconTile(Icons.Rounded.MarkEmailRead); Spacer(Modifier.width(14.dp)); Column(Modifier.weight(1f)) { Text(m.address, style = MaterialTheme.typography.titleMedium); Text(lastCheck(), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 2.dp)) } }
            if (st.requests.values.any { it.open }) CheckButton(Modifier.padding(top = 14.dp))
        }
        SectionLabel(s(R.string.net_does))
        GlassCard(padding = 10.dp) {
            RowItem(Icons.AutoMirrored.Rounded.Send, s(R.string.net_d1), s(R.string.net_d1b)); RowItem(Icons.Rounded.Search, s(R.string.net_d2), s(R.string.net_d2b)); RowItem(Icons.Rounded.DoNotDisturbOn, s(R.string.net_d3), s(R.string.net_d3b))
            RowItem(Icons.Rounded.Key, s(R.string.net_d4), s(R.string.net_d4b), p.warn)
        }
        val x = Provider.entries.firstOrNull { it.name == m.provider } ?: Provider.OTHER; var ask by remember { mutableStateOf(false) }
        Spacer(Modifier.height(14.dp)); GlassCard(padding = 10.dp) { RowItem(Icons.Rounded.LinkOff, s(R.string.net_forget), s(R.string.net_forget_sub), p.danger, onClick = { ask = true }) }
        if (ask) Confirm(s(R.string.net_forget), s(if (x.page.isEmpty()) R.string.net_forget_ask_other else R.string.net_forget_ask, x.title), s(R.string.net_forget_yes), { ask = false }, p.danger) { ask = false; Repo.disconnect(); if (x.page.isNotEmpty()) c.openPage(x.page) }
    }
}

@Composable
fun lastCheck(): String { val t = Repo.state.lastCheck; return if (Post.checking) s(R.string.net_checking) else if (t == 0L) s(R.string.net_never) else s(R.string.net_checked, DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Lang.speaks).format(Date(t))) }

@Composable
fun CheckButton(modifier: Modifier = Modifier) = Column(modifier) {
    if (Post.checking) Row(Modifier.fillMaxWidth().heightIn(min = 54.dp), Arrangement.Center, Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(22.dp), color = P.mint, strokeWidth = 2.5.dp); Spacer(Modifier.width(12.dp)); Text(s(R.string.net_checking), style = MaterialTheme.typography.labelLarge, color = P.mint) }
    else SecondaryButton(s(R.string.net_check), icon = Icons.Rounded.Refresh) { Post.check(true) }
    Post.trouble?.let { Text(s(it.text()), style = MaterialTheme.typography.bodySmall, color = P.warn, modifier = Modifier.padding(top = 10.dp, start = 4.dp)) }
}

/** Walks the user through making an app password, then checks it works before saving anything. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConnectScreen(x: Provider, nav: Nav) {
    val p = P; val c = LocalContext.current; val st = Repo.state; val name = if (x == Provider.OTHER) s(R.string.net_other) else x.title
    var address by remember { mutableStateOf(st.profile.email.takeIf { Provider.of(it) == x || x == Provider.OTHER && !Provider.microsoft(it) }.orEmpty()) }; var password by remember { mutableStateOf("") }
    var imap by remember { mutableStateOf("") }; var smtp by remember { mutableStateOf("") }; var late by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }; var tried by remember { mutableStateOf(false) }; var error by remember { mutableStateOf<MailError.Why?>(null) }; var note by remember { mutableStateOf<Int?>(null) }
    fun host(h: String) = Regex("[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+").matches(h.trim())
    // Google's page puts no-break spaces between the groups of an app password, and they come along when it's copied.
    val secret = if (x == Provider.OTHER) password.replace('\u00a0', ' ') else password.filterNot { it.isWhitespace() }; val plain = secret.all { it.code in 32..126 }
    val here = remember { booleanArrayOf(true) }; DisposableEffect(Unit) { onDispose { here[0] = false } }
    val ready = Profile.looksLikeEmail(address) && secret.isNotBlank() && plain && (x != Provider.OTHER || host(imap) && host(smtp)); val ms = Provider.microsoft(address)
    Page(name, nav::back, bottom = {
        if (busy) Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), Arrangement.Center, Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(24.dp), color = p.mint, strokeWidth = 2.5.dp); Spacer(Modifier.width(12.dp)); Text(s(R.string.con_testing), style = MaterialTheme.typography.labelLarge, color = p.mint) }
        else PrimaryButton(s(R.string.con_go), icon = Icons.Rounded.Link) {
            tried = true; error = null
            if (ready && !ms) { busy = true; val m = x.mail(address, secret).let { if (x == Provider.OTHER) it.copy(imapHost = imap.trim(), smtpHost = smtp.trim(), smtpPort = if (late) 587 else 465, startTls = late) else it }
                // Nothing is saved, and the switch isn't touched, if the user has gone back or the app has locked in the meantime.
                Post.test(m) { e -> if (!here[0] || nav.stack.lastOrNull() != "connect:${x.name}") return@test; busy = false; error = e; if (e == null) { Repo.connect(m); nav.back(); Post.check(true) } } }
        }
    }) {
        GlassCard(Modifier.padding(top = 12.dp), tint = p.mint) { Text(s(R.string.con_what), style = MaterialTheme.typography.titleMedium); Text(s(R.string.con_what_body), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp)) }
        SectionLabel(s(R.string.con_make))
        GlassCard { Steps(stringArrayResource(x.steps())); if (x.page.isNotEmpty()) SecondaryButton(s(R.string.con_open, name), Modifier.padding(top = 16.dp), Icons.AutoMirrored.Rounded.OpenInNew) { if (!c.openPage(x.page)) note = R.string.no_browser } }
        x.note()?.let { Text(s(it), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp, start = 4.dp, end = 4.dp)) }
        note?.let { Text(s(it), style = MaterialTheme.typography.bodyMedium, color = p.warn, modifier = Modifier.padding(top = 10.dp, start = 4.dp)) }
        SectionLabel(s(R.string.con_paste))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(address, { address = it }, s(R.string.con_address), type = KeyboardType.Email, caps = KeyboardCapitalization.None, error = if (ms) s(R.string.con_ms) else if (tried && !Profile.looksLikeEmail(address)) s(R.string.f_email_bad) else null)
            Field(password, { password = it }, s(R.string.con_password), type = KeyboardType.Password, caps = KeyboardCapitalization.None, last = x != Provider.OTHER, hint = s(R.string.con_password_hint), error = if (tried && password.isBlank()) s(R.string.needed) else if (tried && !plain) s(R.string.con_password_bad) else null)
            if (password.isBlank()) TextButton({ c.pasted()?.trim()?.take(200)?.let { password = it } }, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)) { Text(s(R.string.con_paste_go), style = MaterialTheme.typography.labelMedium, color = p.mint) }
            if (x == Provider.OTHER) {
                Field(imap, { imap = it }, s(R.string.con_imap), type = KeyboardType.Uri, caps = KeyboardCapitalization.None, hint = s(R.string.con_imap_hint), error = if (tried && !host(imap)) s(R.string.con_host_bad) else null)
                Field(smtp, { smtp = it }, s(R.string.con_smtp), type = KeyboardType.Uri, caps = KeyboardCapitalization.None, hint = s(R.string.con_smtp_hint), last = true, error = if (tried && !host(smtp)) s(R.string.con_host_bad) else null)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { ToggleChip(s(R.string.con_port, 465), !late) { late = false }; ToggleChip(s(R.string.con_port, 587), late) { late = true } }
            }
        }
        error?.let { Spacer(Modifier.height(14.dp)); GlassCard(tint = p.warn) { Text(s(it.text()), style = MaterialTheme.typography.bodyMedium, color = p.text) } }
        Row(Modifier.padding(top = 18.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) { androidx.compose.material3.Icon(Icons.Rounded.Lock, null, tint = p.mint, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(10.dp)); Text(s(R.string.con_kept), style = MaterialTheme.typography.bodySmall) }
    }
}

private fun Provider.steps() = when (this) { Provider.GMAIL -> R.array.steps_gmail; Provider.YAHOO -> R.array.steps_yahoo; Provider.ICLOUD -> R.array.steps_icloud; Provider.VIRGIN -> R.array.steps_virgin; Provider.AOL -> R.array.steps_aol; Provider.FASTMAIL -> R.array.steps_fastmail; Provider.OTHER -> R.array.steps_other }
private fun Provider.note() = when (this) { Provider.GMAIL -> R.string.note_gmail; Provider.YAHOO, Provider.AOL -> R.string.note_yahoo; Provider.ICLOUD -> R.string.note_icloud; Provider.FASTMAIL -> R.string.note_fastmail; else -> null }

/** Numbered steps in plain words. */
@Composable
fun Steps(list: Array<String>) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    list.forEachIndexed { i, t -> Row(verticalAlignment = Alignment.Top) {
        Box(Modifier.size(28.dp).background(P.mint.copy(alpha = 0.16f), CircleShape), contentAlignment = Alignment.Center) { InShape { Text("${i + 1}", style = MaterialTheme.typography.labelMedium, color = P.mint) } }
        Spacer(Modifier.width(12.dp)); Text(t, style = MaterialTheme.typography.bodyMedium, color = P.text, modifier = Modifier.weight(1f).padding(top = 3.dp))
    } }
}
