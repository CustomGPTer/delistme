// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal.ui.backup

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.jj.removal.Nav
import uk.jj.removal.R
import uk.jj.removal.data.AppState
import uk.jj.removal.data.Backup
import uk.jj.removal.data.Repo
import uk.jj.removal.security.Lock
import uk.jj.removal.security.PasswordBox
import uk.jj.removal.security.Strength
import uk.jj.removal.ui.components.*
import uk.jj.removal.ui.lock.NewPassword
import uk.jj.removal.ui.s
import uk.jj.removal.ui.theme.P

@Composable
fun BackupScreen(nav: Nav) {
    val p = P; val c = LocalContext.current; val scope = rememberCoroutineScope(); var a by remember { mutableStateOf("") }; var b by remember { mutableStateOf("") }; var tried by remember { mutableStateOf(false) }; var busy by remember { mutableStateOf(false) }; var note by remember { mutableStateOf<Int?>(null) }
    // The file is locked before Android asks where to put it, so nothing readable ever leaves the app.
    var ready by remember { mutableStateOf<ByteArray?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri: Uri? -> Lock.release(); val bytes = ready; ready = null; if (uri != null && bytes == null) note = R.string.bk_failed // Android closed the app while the user was choosing, so there's nothing left to write.
        if (uri != null && bytes != null) scope.launch { note = withContext(Dispatchers.IO) { try { c.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(bytes) }; R.string.bk_saved } catch (_: Exception) { R.string.bk_failed } }; if (note == R.string.bk_saved) { a = ""; b = ""; tried = false } } }
    Page(s(R.string.set_backup), nav::back, bottom = {
        if (busy) Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), Arrangement.Center, Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(24.dp), color = p.mint, strokeWidth = 2.5.dp) }
        else PrimaryButton(s(R.string.bk_go), icon = Icons.Rounded.Save) { tried = true; note = null; if (Strength.of(a) > 0 && a == b) { busy = true; val t = a.toCharArray(); val st = Repo.state
            scope.launch { val out = withContext(Dispatchers.Default) { try { Backup.write(st, t) } catch (_: Exception) { null } finally { t.fill('\u0000') } }; busy = false; if (out == null) note = R.string.lk_memory else { ready = out; Lock.hold(); try { save.launch(Backup.FILE) } catch (_: android.content.ActivityNotFoundException) { Lock.release(); note = R.string.bk_failed } } } } }
    }) {
        Text(s(R.string.bk_body), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 12.dp, bottom = 16.dp)); NewPassword(a, b, { a = it; note = null }, { b = it }, tried)
        note?.let { Text(s(it), style = MaterialTheme.typography.bodyMedium, color = if (it == R.string.bk_saved) p.mint else p.warn, modifier = Modifier.padding(top = 12.dp, start = 4.dp)) }
        Spacer(Modifier.height(16.dp)); GlassCard(padding = 10.dp) { RowItem(Icons.Rounded.Inventory2, s(R.string.bk_in), s(R.string.bk_in_sub)); RowItem(Icons.Rounded.MailLock, s(R.string.bk_out), s(R.string.bk_out_sub), p.peri); RowItem(Icons.Rounded.WarningAmber, s(R.string.bk_warn), s(R.string.bk_warn_sub), p.warn) }
        SectionLabel(s(R.string.bk_back)); GlassCard(padding = 10.dp) { RowItem(Icons.Rounded.SettingsBackupRestore, s(R.string.bk_restore), s(R.string.bk_restore_sub), onClick = { nav.go("restore") }) }
    }
}

private fun load(c: Context, u: Uri): ByteArray? = try { c.contentResolver.openInputStream(u)!!.use { i -> val o = java.io.ByteArrayOutputStream(); val b = ByteArray(65_536); while (true) { val n = i.read(b); if (n < 0) break; o.write(b, 0, n); if (o.size() > Backup.MAX) return null }; o.toByteArray() } } catch (_: Exception) { null }

/** Used on a new phone at set-up, and from Settings, where it says plainly that it replaces what's there. */
@Composable
fun RestoreScreen(onBack: () -> Unit, onDone: (AppState) -> Unit) {
    val p = P; val c = LocalContext.current; val scope = rememberCoroutineScope(); var file by remember { mutableStateOf<ByteArray?>(null) }; var pw by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }; var error by remember { mutableStateOf<Int?>(null) }; val replaces = Repo.state.setUp
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u: Uri? -> Lock.release(); if (u != null) scope.launch { val b = withContext(Dispatchers.IO) { load(c, u) }; error = if (b == null) R.string.bk_unread else null; file = b } }
    fun go() { val b = file ?: return; if (busy || pw.isEmpty()) return; busy = true; error = null; val t = pw.toCharArray()
        scope.launch { val r = withContext(Dispatchers.Default) { try { Result.success(Backup.read(b, t)) } catch (e: Exception) { Result.failure(e) } finally { t.fill('\u0000') } }; busy = false
            r.onSuccess(onDone).onFailure { error = when (it) { is PasswordBox.Wrong -> R.string.bk_wrong; is PasswordBox.NoMemory -> R.string.lk_memory; else -> { file = null; R.string.bk_not } } } } }
    Page(s(R.string.bk_restore), onBack, bottom = {
        if (busy) Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), Arrangement.Center, Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(24.dp), color = p.mint, strokeWidth = 2.5.dp) }
        else if (file == null) PrimaryButton(s(R.string.bk_choose), icon = Icons.Rounded.FolderOpen) { Lock.hold(); try { pick.launch(arrayOf("*/*")) } catch (_: android.content.ActivityNotFoundException) { Lock.release(); error = R.string.bk_unread } } else PrimaryButton(s(if (replaces) R.string.bk_replace else R.string.bk_restore), enabled = pw.isNotEmpty(), onClick = ::go)
    }) {
        Text(s(R.string.bk_restore_body), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 12.dp, bottom = 16.dp))
        if (replaces) { GlassCard(tint = p.warn) { Text(s(R.string.bk_replaces), style = MaterialTheme.typography.bodyMedium, color = p.text) }; Spacer(Modifier.height(16.dp)) }
        if (file != null) { GlassCard(padding = 10.dp) { RowItem(Icons.Rounded.CheckCircle, s(R.string.bk_got), s(R.string.bk_got_sub)) }; Spacer(Modifier.height(12.dp)); SecretField(pw, { pw = it; error = null }, s(R.string.bk_password), error = error?.let { s(it) }, onDone = ::go) }
        else error?.let { Text(s(it), style = MaterialTheme.typography.bodyMedium, color = p.warn) }
    }
}
