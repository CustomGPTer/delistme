// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal.ui.lock

import android.app.Activity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.jj.removal.Nav
import uk.jj.removal.R
import uk.jj.removal.data.Repo
import uk.jj.removal.security.PasswordBox
import uk.jj.removal.security.PhoneCheck
import uk.jj.removal.security.Strength
import uk.jj.removal.ui.components.*
import uk.jj.removal.ui.opening.mark
import uk.jj.removal.ui.Now
import uk.jj.removal.ui.s
import uk.jj.removal.ui.theme.P

@Composable
private fun wait(ms: Long): String { val sec = maxOf((ms + 999) / 1000, 2); return if (sec < 120) s(R.string.lk_wait_s, sec) else s(R.string.lk_wait_m, (sec + 59) / 60) }

/** Counts down any wait after wrong passwords. */
@Composable
private fun waitLeft(again: Int): Long { var left by remember { mutableLongStateOf(0L) }; LaunchedEffect(again) { while (true) { left = withContext(Dispatchers.IO) { Repo.tries.left() }; if (left <= 0) break; delay(1000) } }; return left }

@Composable
fun LockScreen() {
    val p = P; val a = LocalContext.current as? Activity; val scope = rememberCoroutineScope(); var pw by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }; var error by remember { mutableStateOf<Int?>(null) }; var round by remember { mutableIntStateOf(0) }; var forgot by remember { mutableStateOf(false) }
    val phone = !Repo.guarded; val finger = !phone && a != null && remember(round) { PhoneCheck.enrolled(a) && PhoneCheck.fingerprint(a) }; val left = if (phone) 0L else waitLeft(round)
    fun askPhone() { if (a == null) return; if (!PhoneCheck.secure(a)) Repo.phoneUnlock() else PhoneCheck.ask(a) { ok -> if (ok) Repo.phoneUnlock() } }
    fun askFinger() { if (a != null) PhoneCheck.open(a) { k, gone -> if (k != null) { if (!Repo.unlockWith(k)) error = R.string.lk_finger_gone } else if (gone) { error = R.string.lk_finger_gone; round++ } } }
    fun go() { if (busy || pw.isEmpty() || left > 0) return; busy = true; error = null; val t = pw.toCharArray()
        scope.launch { val r = withContext(Dispatchers.Default) { try { Repo.unlock(t); null } catch (_: PasswordBox.Wrong) { R.string.lk_wrong } catch (_: PasswordBox.NoMemory) { R.string.lk_memory } catch (_: Exception) { R.string.lk_broken } finally { t.fill('\u0000') } }; busy = false; error = r; if (r != null) { pw = ""; round++ } } }
    LaunchedEffect(Unit) { delay(250); if (phone) askPhone() else if (finger) askFinger() }
    Page(null, bottom = {
        if (phone) PrimaryButton(s(R.string.lk_open), icon = Icons.Rounded.Fingerprint) { askPhone() }
        else {
            if (busy) Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), Arrangement.Center, Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(24.dp), color = p.mint, strokeWidth = 2.5.dp) } else PrimaryButton(s(R.string.lk_open), enabled = pw.isNotEmpty() && left <= 0) { go() }
            if (finger) SecondaryButton(s(R.string.lk_finger), icon = Icons.Rounded.Fingerprint) { askFinger() }
        }
    }) {
        Column(Modifier.fillMaxWidth().padding(top = 70.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.size(96.dp)) { mark(p, Offset(size.width / 2, size.height / 2), size.width) }
            Text(s(R.string.lk_title, s(R.string.app_name)), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 20.dp, bottom = 26.dp))
        }
        if (!phone) {
            SecretField(pw, { pw = it; error = null }, s(R.string.lk_password), error = if (left > 0) s(R.string.lk_too_many, wait(left)) else error?.let { s(it) }, onDone = ::go)
            TextButton({ forgot = true }, Modifier.align(Alignment.CenterHorizontally).padding(top = 10.dp)) { Text(s(R.string.lk_forgot), style = MaterialTheme.typography.labelMedium, color = p.muted) }
        }
        if (Repo.arrived) Text(s(R.string.lk_waiting), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 14.dp))
    }
    if (forgot) Confirm(s(R.string.lk_forgot), s(R.string.lk_forgot_body), s(R.string.lk_erase), { forgot = false }, p.danger) { forgot = false; if (a != null) PhoneCheck.forget(a); Repo.erase() }
}

/** Off, the phone's own check, or a separate password. Off unless the user turns it on. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LockSettings(nav: Nav) {
    val p = P; val a = LocalContext.current as? Activity; val st = Repo.state; val now = if (Repo.guarded) 2 else if (st.phoneLock) 1 else 0
    var note by remember { mutableStateOf<Int?>(null) }; var need by remember { mutableStateOf<(() -> Unit)?>(null) }; var finger by remember { mutableStateOf(a != null && PhoneCheck.enrolled(a)) }
    // Any change to a lock that's on needs the lock opened first.
    fun first(then: () -> Unit) { note = null; when (now) { 0 -> then(); 1 -> if (a != null && PhoneCheck.secure(a)) PhoneCheck.ask(a) { if (it) then() } else then(); else -> need = then } }
    fun passwordOff(then: () -> Unit = {}) = try { Repo.setPassword(null); a?.let(PhoneCheck::forget); finger = false; then() } catch (_: Exception) { Repo.unsaved = true }
    fun phoneOn() { if (a == null || !PhoneCheck.secure(a)) note = R.string.lk_no_screen_lock else if (now == 2) nav.back() else PhoneCheck.ask(a) { ok -> if (ok) Repo.update { it.copy(phoneLock = true) } } }
    need?.let { then -> AskPassword({ need = null }) { need = null; then() }; return }
    Page(s(R.string.set_lock), nav::back) {
        Text(s(R.string.lk_body), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 12.dp, bottom = 16.dp))
        GlassCard(padding = 8.dp) {
            Choice(s(R.string.lk_off), s(R.string.lk_off_sub), now == 0) { if (now != 0) first { if (now == 2) passwordOff() else Repo.update { it.copy(phoneLock = false) } } }
            Choice(s(R.string.lk_phone), s(R.string.lk_phone_sub), now == 1) { when (now) { 0 -> phoneOn(); 2 -> if (a == null || !PhoneCheck.secure(a)) note = R.string.lk_no_screen_lock else first { passwordOff { Repo.update { it.copy(phoneLock = true) } } } } }
            Choice(s(R.string.lk_own), s(R.string.lk_own_sub), now == 2) { if (now != 2) first { nav.go("password") } }
        }
        note?.let { Text(s(it), style = MaterialTheme.typography.bodyMedium, color = p.warn, modifier = Modifier.padding(top = 12.dp, start = 4.dp)) }
        if (now == 2) {
            Spacer(Modifier.height(14.dp))
            GlassCard(padding = 10.dp) {
                if (a != null && remember(Now.visits) { PhoneCheck.fingerprint(a) }) RowItem(Icons.Rounded.Fingerprint, s(R.string.lk_finger_on), s(R.string.lk_finger_on_sub), trailing = { Toggle(finger, s(R.string.lk_finger_on)) { on -> if (on) PhoneCheck.enrol(a, Repo.copyKey()) { finger = it; if (!it) note = R.string.lk_finger_failed } else { PhoneCheck.forget(a); finger = false } } })
                RowItem(Icons.Rounded.Password, s(R.string.lk_change), onClick = { first { nav.go("password") } })
            }
        }
        if (now != 0) {
            SectionLabel(s(R.string.lk_when)); FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { listOf(0, 1, 5, 15).forEach { m -> ToggleChip(if (m == 0) s(R.string.lk_now) else s(R.string.lk_mins, m), st.lockMinutes == m) { Repo.update { it.copy(lockMinutes = m) } } } }
            Text(s(R.string.lk_when_sub), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp, start = 4.dp))
        }
    }
}

@Composable
private fun Choice(title: String, sub: String, on: Boolean, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).selectable(on, role = Role.RadioButton, onClick = onClick).padding(horizontal = 8.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
    RadioButton(on, null, colors = RadioButtonDefaults.colors(selectedColor = P.mint, unselectedColor = P.faint)); Spacer(Modifier.width(14.dp)); Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.titleMedium); Text(sub, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 2.dp)) }
}

/** Asks for the current password before a change. Wrong tries count here too. */
@Composable
private fun AskPassword(onNo: () -> Unit, onYes: () -> Unit) {
    val scope = rememberCoroutineScope(); var pw by remember { mutableStateOf("") }; var wrong by remember { mutableStateOf(false) }; var busy by remember { mutableStateOf(false) }; var round by remember { mutableIntStateOf(0) }; val left = waitLeft(round)
    fun go() { if (busy || pw.isEmpty() || left > 0) return; busy = true; val t = pw.toCharArray(); scope.launch { val ok = withContext(Dispatchers.Default) { try { Repo.check(t); true } catch (_: Exception) { false } finally { t.fill('\u0000') } }; busy = false; if (ok) onYes() else { wrong = true; pw = ""; round++ } } }
    androidx.activity.compose.BackHandler(onBack = onNo)
    Page(s(R.string.set_lock), onNo, bottom = { if (busy) Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), Arrangement.Center, Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(24.dp), color = P.mint, strokeWidth = 2.5.dp) } else PrimaryButton(s(R.string.next), enabled = pw.isNotEmpty() && left <= 0, onClick = ::go) }) {
        Text(s(R.string.lk_current), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 18.dp, bottom = 16.dp))
        SecretField(pw, { pw = it; wrong = false }, s(R.string.lk_password), error = if (left > 0) s(R.string.lk_too_many, wait(left)) else if (wrong) s(R.string.lk_wrong) else null, onDone = ::go)
    }
}

/** Two matching fields with an honest strength check. Shared by the app lock and backups. */
@Composable
fun NewPassword(a: String, b: String, onA: (String) -> Unit, onB: (String) -> Unit, tried: Boolean) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    val n = Strength.of(a)
    SecretField(a, onA, s(R.string.lk_new), hint = if (a.isEmpty()) s(R.string.lk_new_hint) else s(listOf(R.string.str_0, R.string.str_1, R.string.str_2, R.string.str_3)[n]), error = if (tried && n == 0) s(R.string.str_0) else null)
    SecretField(b, onB, s(R.string.lk_again), error = if ((tried || b.length >= a.length && b.isNotEmpty()) && a != b) s(R.string.lk_differ) else null)
}

@Composable
fun PasswordScreen(nav: Nav) {
    val p = P; val c = LocalContext.current; val scope = rememberCoroutineScope(); var a by remember { mutableStateOf("") }; var b by remember { mutableStateOf("") }; var sure by remember { mutableStateOf(false) }; var tried by remember { mutableStateOf(false) }; var busy by remember { mutableStateOf(false) }; var bad by remember { mutableStateOf(false) }
    Page(s(if (Repo.guarded) R.string.lk_change else R.string.lk_own), nav::back, bottom = {
        if (busy) Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), Arrangement.Center, Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(24.dp), color = p.mint, strokeWidth = 2.5.dp) }
        else PrimaryButton(s(R.string.save)) { tried = true; if (Strength.of(a) > 0 && a == b && sure) { busy = true; bad = false; val t = a.toCharArray()
            scope.launch { val ok = withContext(Dispatchers.Default) { try { Repo.setPassword(t); true } catch (_: Exception) { false } finally { t.fill('\u0000') } }; busy = false; if (ok) { PhoneCheck.forget(c); nav.back() } else bad = true } } }
    }) {
        Text(s(R.string.lk_own_body), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 12.dp, bottom = 16.dp)); NewPassword(a, b, { a = it }, { b = it }, tried)
        Row(Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(12.dp)).selectable(sure, role = Role.Checkbox) { sure = !sure }, verticalAlignment = Alignment.CenterVertically) { Checkbox(sure, null, Modifier.padding(12.dp), colors = CheckboxDefaults.colors(checkedColor = p.mint, checkmarkColor = p.onMint, uncheckedColor = if (tried && !sure) p.danger else p.faint)); Text(s(R.string.lk_sure), style = MaterialTheme.typography.bodyMedium, color = if (tried && !sure) p.danger else p.text) }
        if (bad) Text(s(R.string.lk_memory), style = MaterialTheme.typography.bodyMedium, color = p.warn, modifier = Modifier.padding(top = 10.dp))
        Spacer(Modifier.height(14.dp)); GlassCard(onClick = { nav.go("backup") }) { Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.Save, null, tint = p.peri); Spacer(Modifier.width(12.dp)); Text(s(R.string.lk_backup), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f)); Chevron() } }
    }
}
