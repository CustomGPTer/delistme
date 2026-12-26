// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import uk.jj.removal.BuildConfig
import uk.jj.removal.Nav
import uk.jj.removal.R
import uk.jj.removal.data.Address
import uk.jj.removal.data.Notify
import uk.jj.removal.data.Repo
import uk.jj.removal.ui.components.*
import uk.jj.removal.remind.Reminders
import uk.jj.removal.ui.Lang
import uk.jj.removal.ui.Now
import uk.jj.removal.ui.openNotificationSettings
import uk.jj.removal.ui.openPage
import uk.jj.removal.ui.s
import uk.jj.removal.ui.setup.BasicFields
import uk.jj.removal.ui.setup.NarrowFields
import uk.jj.removal.ui.setup.tidy
import uk.jj.removal.ui.theme.P

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsTab(nav: Nav) {
    val st = Repo.state; val c = LocalContext.current; var ask by remember { mutableStateOf(false) }
    Page(s(R.string.tab_settings)) {
        SectionLabel(s(R.string.set_you), Modifier.padding(top = 0.dp))
        GlassCard(padding = 10.dp) { RowItem(Icons.Rounded.Person, s(R.string.set_details), s(R.string.set_details_sub), onClick = { nav.go("details") }); RowItem(Icons.Rounded.Lock, s(R.string.set_protect), s(R.string.set_protect_sub), onClick = { nav.go("protection") }) }
        SectionLabel(s(R.string.set_safe))
        GlassCard(padding = 10.dp) {
            RowItem(if (st.online) Icons.Rounded.Wifi else Icons.Rounded.CloudOff, s(R.string.net_title), if (!st.online) s(R.string.set_net_off) else st.mail?.address ?: s(R.string.set_net_on), if (st.online) P.peri else P.mint, onClick = { nav.go("internet") })
            RowItem(Icons.Rounded.Fingerprint, s(R.string.set_lock), s(if (Repo.guarded) R.string.lk_own else if (st.phoneLock) R.string.lk_phone else R.string.lk_off), onClick = { nav.go("lock") })
            RowItem(Icons.Rounded.Save, s(R.string.set_backup), s(R.string.set_backup_sub), onClick = { nav.go("backup") })
            RowItem(Icons.Rounded.NotificationsOff, s(R.string.oo_title), s(R.string.oo_home), onClick = { nav.go("optouts") })
        }
        SectionLabel(s(R.string.set_remind))
        GlassCard {
            var refused by remember(Now.visits, st.notify) { mutableStateOf(false) }; val ask = askNotify { refused = true }; val blocked = remember(Now.visits, st.notify) { st.notify != Notify.OFF && !Reminders.allowed(c) }
            Text(s(R.string.set_remind_q), style = MaterialTheme.typography.titleMedium)
            FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { listOf(Notify.OFF to R.string.rem_off, Notify.DISCREET to R.string.rem_discreet, Notify.FULL to R.string.rem_full).forEach { (k, t) -> ToggleChip(s(t), st.notify == k) { ask(k) } } }
            Text(s(when (st.notify) { Notify.OFF -> R.string.rem_off_sub; Notify.DISCREET -> R.string.rem_discreet_sub; Notify.FULL -> R.string.rem_full_sub }), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp))
            if (refused) Text(s(R.string.rem_blocked), style = MaterialTheme.typography.bodySmall, color = P.warn, modifier = Modifier.padding(top = 10.dp))
            if (blocked || refused) SecondaryButton(s(R.string.rem_unblock), Modifier.padding(top = 12.dp), tint = P.warn) { c.openNotificationSettings() }
            Text(s(R.string.set_round_q), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 20.dp))
            FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { listOf(3, 6, 0).forEach { m -> ToggleChip(if (m == 0) s(R.string.round_never) else s(R.string.round_months, m), st.roundMonths == m) { Repo.update { it.copy(roundMonths = m) } } } }
            Text(s(R.string.set_round_sub), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp))
        }
        SectionLabel(s(R.string.set_look))
        GlassCard(Modifier.padding(bottom = 14.dp), padding = 10.dp) { RowItem(Icons.Rounded.Translate, s(R.string.set_lang), Lang.chosen(c).let { t -> Lang.ALL.firstOrNull { it.first == t }?.second ?: s(R.string.theme_system) }, onClick = { nav.go("language") }) }
        GlassCard {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { listOf("system" to R.string.theme_system, "light" to R.string.theme_light, "dark" to R.string.theme_dark).forEach { (k, t) -> ToggleChip(s(t), st.theme == k) { Repo.update { it.copy(theme = k) } } } }
            Row(Modifier.padding(top = 14.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) { Text(s(R.string.set_opening), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f)); Toggle(st.opening, s(R.string.set_opening)) { on -> Repo.update { it.copy(opening = on) } } }
        }
        SectionLabel(s(R.string.set_more))
        GlassCard(padding = 10.dp) {
            RowItem(Icons.Rounded.Info, s(R.string.set_about, s(R.string.app_name)), s(R.string.version, BuildConfig.VERSION_NAME), onClick = { nav.go("about") })
            RowItem(Icons.Rounded.Apps, s(R.string.set_apps), "torusapps.com", onClick = { c.openPage("https://torusapps.com/") })
        }
        Spacer(Modifier.height(18.dp))
        GlassCard(padding = 10.dp) { RowItem(Icons.Rounded.DeleteForever, s(R.string.erase), s(R.string.erase_sub), P.danger, onClick = { ask = true }) }
    }
    if (ask) EraseDialog { ask = false }
}

/** Asks Android for permission the first time reminders are switched on, then saves the choice. [onNo] runs if Android refuses, which it does without asking once the user has said no twice. */
@Composable
fun askNotify(onNo: () -> Unit = {}): (Notify) -> Unit {
    val c = LocalContext.current; var want by remember { mutableStateOf(Notify.OFF) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) Repo.update { it.copy(notify = want) } else onNo() }
    return { n -> if (n == Notify.OFF || Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) Repo.update { it.copy(notify = n) } else { want = n; launcher.launch(Manifest.permission.POST_NOTIFICATIONS) } }
}

@Composable
private fun EraseDialog(onClose: () -> Unit) { val c = LocalContext.current; AlertDialog(onClose, { TextButton({ onClose(); uk.jj.removal.security.PhoneCheck.forget(c); Repo.erase() }) { Text(s(R.string.erase_yes), color = P.danger, style = MaterialTheme.typography.labelLarge) } }, dismissButton = { TextButton(onClose) { Text(s(R.string.cancel), color = P.text, style = MaterialTheme.typography.labelLarge) } },
    title = { Text(s(R.string.erase), style = MaterialTheme.typography.headlineSmall) }, text = { Text(s(R.string.erase_ask), style = MaterialTheme.typography.bodyMedium) }, containerColor = P.solid) }

@Composable
fun UnreadableScreen() { var ask by remember { mutableStateOf(false) }
    Page(null, bottom = { SecondaryButton(s(R.string.bad_reset), tint = P.danger) { ask = true } }) {
        Spacer(Modifier.height(80.dp)); IconTile(Icons.Rounded.LockReset, P.warn, 76.dp)
        Text(s(R.string.bad_title), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 20.dp)); Text(s(R.string.bad_body), style = MaterialTheme.typography.bodyLarge, color = P.muted, modifier = Modifier.padding(top = 10.dp))
    }
    if (ask) EraseDialog { ask = false } }

/** Everything the app holds about the user, all on one page. */
@Composable
fun DetailsScreen(nav: Nav) {
    // The names are kept as typed while they're being edited. Tidying them on every key moved the cursor and scrambled the next letters.
    var d by remember { mutableStateOf(Repo.state.profile) }; var names by remember { mutableStateOf(d.pastNames.joinToString(", ")) }; var tried by remember { mutableStateOf(false) }
    Page(s(R.string.set_details), nav::back, bottom = { PrimaryButton(s(R.string.save), enabled = d != Repo.state.profile) { if (d.ready) { Repo.update { it.copy(profile = d.tidy()) }; nav.back() } else tried = true } }) {
        Text(s(R.string.det_body), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 10.dp, bottom = 16.dp))
        BasicFields(d, { d = it }, tried)
        SectionLabel(s(R.string.det_optional)); Text(s(R.string.det_optional_body), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 4.dp, bottom = 12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(d.phone, { d = d.copy(phone = it) }, s(R.string.d_phone), type = KeyboardType.Phone)
            Field(d.dob, { d = d.copy(dob = it) }, s(R.string.d_dob), hint = s(R.string.det_dob_hint))
            Field(names, { v -> names = v; d = d.copy(pastNames = v.split(',').map { it.trim() }.filter { it.isNotEmpty() }) }, s(R.string.d_past_names), hint = s(R.string.det_names_hint))
            d.pastAddresses.forEachIndexed { i, a -> fun set(n: Address) { d = d.copy(pastAddresses = d.pastAddresses.toMutableList().also { it[i] = n }) }
                GlassCard { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Field(a.lines, { set(a.copy(lines = it)) }, s(R.string.det_old_address, i + 1))
                    FieldPair(1.25f, { Field(a.town, { set(a.copy(town = it)) }, s(R.string.f_town), it) }) { Field(a.postcode, { set(a.copy(postcode = it)) }, s(R.string.f_postcode), it, caps = KeyboardCapitalization.Characters) }
                    TextButton({ d = d.copy(pastAddresses = d.pastAddresses.filterIndexed { j, _ -> j != i }) }) { Text(s(R.string.remove), color = P.danger, style = MaterialTheme.typography.labelMedium) }
                } } }
            if (d.pastAddresses.size < 5) SecondaryButton(s(R.string.det_add_address), icon = Icons.Rounded.Add) { d = d.copy(pastAddresses = d.pastAddresses + Address()) }
        }
        NarrowFields(d) { d = it }
    }
}

@Composable
fun ProtectionScreen(nav: Nav) = Page(s(R.string.set_protect), nav::back) {
    Spacer(Modifier.height(10.dp))
    GlassCard(padding = 10.dp) {
        RowItem(Icons.Rounded.Key, s(R.string.pr_1), s(R.string.pr_1b)); val st = Repo.state; if (st.online) RowItem(Icons.Rounded.Wifi, s(R.string.pr_2on), s(R.string.pr_2onb), P.peri) else RowItem(Icons.Rounded.CloudOff, s(R.string.pr_2), s(R.string.pr_2b)); RowItem(Icons.Rounded.Visibility, s(R.string.pr_3), s(R.string.pr_3b))
        RowItem(Icons.Rounded.Keyboard, s(R.string.pr_4), s(R.string.pr_4b)); RowItem(Icons.Rounded.Fingerprint, s(R.string.pr_6), s(if (Repo.hasLock) R.string.pr_6on else R.string.pr_6off), onClick = { nav.go("lock") }); RowItem(Icons.Rounded.DoNotDisturbOn, s(R.string.pr_5), s(R.string.pr_5b))
    }
}

@Composable
fun AboutScreen(nav: Nav) { val c = LocalContext.current; val name = s(R.string.app_name)
    Page(s(R.string.set_about, name), nav::back) {
        Text(name, style = MaterialTheme.typography.displaySmall, modifier = Modifier.padding(top = 18.dp)); Text(s(R.string.version, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodyMedium)
        Text(s(R.string.about_dev), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 18.dp)); Text(s(R.string.about_body), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp, bottom = 16.dp))
        GlassCard(padding = 10.dp) {
            RowItem(Icons.Rounded.Apps, s(R.string.set_apps), "torusapps.com", onClick = { c.openPage("https://torusapps.com/") })
            RowItem(Icons.Rounded.Code, s(R.string.about_src), "github.com/CustomGPTer/delistme", onClick = { c.openPage("https://github.com/CustomGPTer/delistme") })
        }
        SectionLabel(s(R.string.about_legal)); Text(s(R.string.about_legal_body), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 4.dp))
        SectionLabel(s(R.string.about_lic)); Text(s(R.string.about_lic_body), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 4.dp))
    }
}
