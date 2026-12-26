// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal.ui.firms

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import uk.jj.removal.Nav
import uk.jj.removal.R
import uk.jj.removal.data.*
import uk.jj.removal.ui.*
import uk.jj.removal.ui.components.*
import uk.jj.removal.ui.theme.P
import java.time.LocalDate

@Composable
fun FirmsTab(nav: Nav) {
    val st = Repo.state; val groups = Repo.firms.groupBy { Rules.group(it, st) }; var more by rememberSaveable { mutableStateOf(false) }
    Page(s(R.string.tab_firms)) {
        Text(s(R.string.firms_body), style = MaterialTheme.typography.bodyMedium)
        val queue = Rules.queue(Repo.firms, st)
        if (queue.isNotEmpty()) PrimaryButton(androidx.compose.ui.res.pluralStringResource(R.plurals.write_all, queue.size, queue.size), Modifier.padding(top = 16.dp), icon = Icons.AutoMirrored.Rounded.Send) { nav.send(queue.map { it.id }) }
        Group.entries.forEach { g ->
            val list = groups[g].orEmpty(); if (list.isEmpty()) return@forEach
            SectionLabel("${s(g.title())} (${list.size})")
            if (g == Group.UNLIKELY) {
                GlassCard(tint = P.warn) {
                    Text(s(R.string.unlikely_warn), style = MaterialTheme.typography.bodyMedium)
                    SecondaryButton(s(if (more) R.string.unlikely_hide else R.string.unlikely_show), Modifier.padding(top = 14.dp)) { more = !more }
                }
                if (!more) return@forEach; Spacer(Modifier.height(12.dp))
            }
            GlassCard(padding = 8.dp) { list.forEach { FirmRow(it, g, st) { nav.firm(it.id) } } }
        }
        SectionLabel(s(R.string.add_section))
        GlassCard(padding = 10.dp) { RowItem(Icons.Rounded.Add, s(R.string.add_title), s(R.string.add_sub), onClick = { nav.go("add:") }) }
    }
}

@Composable
private fun FirmRow(f: Firm, g: Group, st: AppState, onClick: () -> Unit) {
    val p = P; val r = st.requests[f.id]
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onClick).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Monogram(f.name, g.colour()); Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(f.name, style = MaterialTheme.typography.titleMedium)
            Text(if (r != null) statusText(r) else s(kindText(f)), style = MaterialTheme.typography.bodySmall, color = if (r != null) statusColour(r) else p.muted)
        }
        Chevron()
    }
}

fun kindText(f: Firm) = when (f.kind) { Kind.PUBLIC -> R.string.k_public; Kind.WORK -> R.string.k_work; Kind.CUSTOM -> R.string.k_custom; else -> if (f.id in setOf("telefonbuch", "herold", "italiaonline")) R.string.k_public else R.string.k_marketing }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FirmScreen(f: Firm, nav: Nav) {
    val p = P; val c = LocalContext.current; val st = Repo.state; val g = Rules.group(f, st); val r = st.requests[f.id]; val look = st.lookups[f.id]; var note by remember { mutableStateOf<Int?>(null) }
    Page(f.name, nav::back, bottom = {
        if (r == null && g != Group.CHECK && g != Group.CLEAR) PrimaryButton(s(if (f.method == Method.FORM) R.string.firm_go_form else R.string.firm_go), icon = Icons.AutoMirrored.Rounded.Send) { nav.send(listOf(f.id)) }
    }) {
        Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Monogram(f.name, g.colour(), 64.dp); Spacer(Modifier.width(16.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Pill(s(g.tag()), g.colour()); Pill(s(kindText(f)), p.peri) }
        }
        Text(s(f.what()), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 18.dp))
        if (r != null) {
            Spacer(Modifier.height(18.dp))
            GlassCard(tint = statusColour(r), onClick = { nav.request(f.id) }) {
                Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(statusText(r), style = MaterialTheme.typography.titleMedium); Text(s(R.string.sent_on, r.sent.pretty(), r.ref), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp)) }; Chevron() }
            }
        }
        if (f.lookup != null && r == null) {
            SectionLabel(s(R.string.look_title))
            GlassCard {
                Text(s(R.string.look_body, f.name), style = MaterialTheme.typography.bodyMedium)
                SecondaryButton(s(R.string.look_go, f.name), Modifier.padding(top = 14.dp), Icons.AutoMirrored.Rounded.OpenInNew) { if (!c.openPage(f.lookup)) note = R.string.no_browser }
                Text(s(R.string.look_q), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 18.dp, bottom = 10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ToggleChip(s(R.string.look_yes), look == Lookup.LISTED) { Repo.looked(f.id, if (look == Lookup.LISTED) null else Lookup.LISTED) }
                    ToggleChip(s(R.string.look_no), look == Lookup.NOT_LISTED) { Repo.looked(f.id, if (look == Lookup.NOT_LISTED) null else Lookup.NOT_LISTED) }
                }
            }
        }
        note?.let { Text(s(it), style = MaterialTheme.typography.bodyMedium, color = p.warn, modifier = Modifier.padding(top = 12.dp)) }
        SectionLabel(s(R.string.why_title)); val by = st.named[f.id]?.let { id -> Repo.firms.firstOrNull { it.id == id }?.name }; Text(if (by != null) s(R.string.why_named, by) else s(whyText(f, g)), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 4.dp))
        SectionLabel(s(R.string.contact_title))
        GlassCard(padding = 10.dp) {
            if (f.method == Method.EMAIL) RowItem(Icons.Rounded.AlternateEmail, f.email!!, s(R.string.contact_email)) else RowItem(Icons.Rounded.Description, s(R.string.contact_form), s(R.string.contact_form_sub))
            if (f.checked != Checked.USER) RowItem(if (f.checked == Checked.DIRECTORY) Icons.Rounded.History else Icons.Rounded.Verified, when (f.checked) { Checked.PAGE -> s(R.string.chk_page, LocalDate.parse(f.date).pretty()); Checked.SEARCH -> s(R.string.chk_search, LocalDate.parse(f.date).pretty()); else -> s(R.string.chk_dir) }, s(R.string.chk_open), if (f.checked == Checked.DIRECTORY) p.warn else p.mint, onClick = { if (!c.openPage(f.source)) note = R.string.no_browser })
        }
        if (f.kind == Kind.CUSTOM && r == null && st.past.none { it.firm == f.id }) TextButton({ nav.back(); Repo.removeFirm(f.id) }, Modifier.padding(top = 10.dp)) { Text(s(R.string.add_remove), style = MaterialTheme.typography.labelMedium, color = p.danger) }
    }
}

private fun whyText(f: Firm, g: Group) = when (g) {
    Group.CONFIRMED -> R.string.why_confirmed; Group.ADDED -> R.string.why_added; Group.CHECK -> R.string.why_check; Group.CLEAR -> R.string.why_clear; Group.UNLIKELY -> if (f.kind == Kind.WORK) R.string.why_unlikely_work else R.string.why_unlikely
    Group.LIKELY -> if (f.kind == Kind.WORK) R.string.why_work else R.string.why_likely
}

/** Adds a firm the app doesn't know. [by] is the firm that named it, if there was one. */
@Composable
fun AddFirmScreen(by: String, nav: Nav) {
    var name by remember { mutableStateOf("") }; var email by remember { mutableStateOf("") }; var form by remember { mutableStateOf("") }; var tried by remember { mutableStateOf(false) }
    val site = form.trim().let { if (it.isEmpty() || it.startsWith("https://")) it else "https://" + it.removePrefix("http://") }
    val mailOk = email.isBlank() || Profile.looksLikeEmail(email); val siteOk = site.isEmpty() || Regex("https://[^\\s/]+\\.[^\\s/.]{2,}(/\\S*)?").matches(site); val one = email.isNotBlank() || site.isNotEmpty()
    val from = Repo.firms.firstOrNull { it.id == by }
    Page(s(R.string.add_title), nav::back, bottom = {
        PrimaryButton(s(R.string.add_go)) { if (name.isNotBlank() && mailOk && siteOk && one) { val id = Repo.addFirm(name, email.ifBlank { null }, site.ifEmpty { null }); if (from != null) Repo.name(id, by); nav.swap("firm:$id") } else tried = true }
    }) {
        Text(if (from != null) s(R.string.add_body_by, from.name) else s(R.string.add_body), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 10.dp, bottom = 16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(name, { name = it }, s(R.string.add_name), error = if (tried && name.isBlank()) s(R.string.needed) else null)
            Field(email, { email = it }, s(R.string.add_email), type = KeyboardType.Email, caps = KeyboardCapitalization.None, hint = s(R.string.add_email_hint), error = if (tried && !mailOk) s(R.string.f_email_bad) else if (tried && !one) s(R.string.add_one) else null)
            Field(form, { form = it }, s(R.string.add_form), type = KeyboardType.Uri, caps = KeyboardCapitalization.None, hint = s(R.string.add_form_hint), last = true, error = if (tried && !siteOk) s(R.string.add_form_bad) else null)
        }
    }
}
