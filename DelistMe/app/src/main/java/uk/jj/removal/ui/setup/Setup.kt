// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal.ui.setup

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import uk.jj.removal.R
import uk.jj.removal.data.Profile
import uk.jj.removal.data.Repo
import uk.jj.removal.ui.backup.RestoreScreen
import uk.jj.removal.ui.components.*
import uk.jj.removal.ui.mail.TwoWays
import uk.jj.removal.ui.country
import uk.jj.removal.ui.opening.mark
import uk.jj.removal.ui.s
import uk.jj.removal.ui.theme.P

val COUNTRIES = listOf("GB", "DE", "AT", "FR", "IT", "ES", "NL", "BE", "SE")

@Composable
fun Setup() {
    var step by remember { mutableIntStateOf(0) }; var draft by remember { mutableStateOf(Profile()) }
    BackHandler(step > 0) { step = if (step == 9) 0 else step - 1 }
    AnimatedContent(step, label = "setup") { n ->
        when (n) {
            0 -> Welcome({ step = 9 }) { step = 1 }
            9 -> RestoreScreen({ step = 0 }) { Repo.restore(it) }
            1 -> YouStep(draft, { draft = it }, { step = 0 }) { step = 2 }
            2 -> NarrowStep(draft, { draft = it }, { step = 1 }) { step = 3 }
            else -> OnlineStep({ step = 2 }) { connect -> Repo.after = if (connect) "internet" else null; Repo.update { s -> s.copy(profile = draft.tidy(), setUp = true, online = connect) } }
        }
    }
}

fun Profile.tidy() = copy(first = first.trim(), last = last.trim(), email = email.trim(), phone = phone.trim(), workEmail = workEmail.trim(), dob = dob.trim(),
    address = address.copy(lines = address.lines.trim(), town = address.town.trim(), postcode = address.postcode.trim().uppercase()), pastNames = pastNames.map { it.trim() }.filter { it.isNotEmpty() },
    pastAddresses = pastAddresses.filterNot { it.blank }.map { it.copy(lines = it.lines.trim(), town = it.town.trim(), postcode = it.postcode.trim().uppercase()) })

@Composable
fun Welcome(onRestore: () -> Unit = {}, onStart: () -> Unit) {
    val p = P
    Page(null, bottom = { PrimaryButton(s(R.string.welcome_start), onClick = onStart); TextButton(onRestore, Modifier.align(Alignment.CenterHorizontally)) { Text(s(R.string.welcome_restore), style = MaterialTheme.typography.labelMedium, color = p.muted) } }) {
        Canvas(Modifier.padding(top = 40.dp).size(92.dp)) { mark(p, Offset(size.width / 2, size.height / 2), size.width) }
        Text(s(R.string.welcome_title), style = MaterialTheme.typography.displaySmall, modifier = Modifier.padding(top = 18.dp))
        Text(s(R.string.welcome_body), style = MaterialTheme.typography.bodyLarge, color = p.muted, modifier = Modifier.padding(top = 12.dp, bottom = 26.dp))
        GlassCard(padding = 10.dp) {
            RowItem(Icons.Rounded.TrackChanges, s(R.string.welcome_1), s(R.string.welcome_1b), p.peri)
            RowItem(Icons.Rounded.AutoAwesome, s(R.string.welcome_2), s(R.string.welcome_2b), p.mint)
            RowItem(Icons.Rounded.Lock, s(R.string.welcome_3), s(R.string.welcome_3b), p.warn)
        }
    }
}

@Composable
fun YouStep(d: Profile, set: (Profile) -> Unit, onBack: () -> Unit, onNext: () -> Unit) {
    var tried by remember { mutableStateOf(false) }
    Page(s(R.string.step_of, 1, 3), onBack, bottom = { PrimaryButton(s(R.string.next)) { if (d.ready) onNext() else tried = true } }) {
        Text(s(R.string.you_title), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 10.dp))
        Text(s(R.string.you_body), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp, bottom = 18.dp))
        BasicFields(d, set, tried)
    }
}

@Composable
fun BasicFields(d: Profile, set: (Profile) -> Unit, tried: Boolean) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    val need = s(R.string.needed); fun err(bad: Boolean) = if (tried && bad) need else null
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Field(d.first, { set(d.copy(first = it)) }, s(R.string.f_first), Modifier.weight(1f), error = err(d.first.isBlank()))
        Field(d.last, { set(d.copy(last = it)) }, s(R.string.f_last), Modifier.weight(1f), error = err(d.last.isBlank()))
    }
    Field(d.address.lines, { set(d.copy(address = d.address.copy(lines = it))) }, s(R.string.f_address), error = err(d.address.lines.isBlank()))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Field(d.address.town, { set(d.copy(address = d.address.copy(town = it))) }, s(R.string.f_town), Modifier.weight(1.25f))
        Field(d.address.postcode, { set(d.copy(address = d.address.copy(postcode = it))) }, s(R.string.f_postcode), Modifier.weight(1f), caps = KeyboardCapitalization.Characters, error = err(d.address.postcode.isBlank()))
    }
    Field(d.email, { set(d.copy(email = it)) }, s(R.string.f_email), type = KeyboardType.Email, caps = KeyboardCapitalization.None, hint = s(R.string.f_email_hint), last = true,
        error = if (tried && !Profile.looksLikeEmail(d.email)) s(R.string.f_email_bad) else null)
}

@Composable
private fun NarrowStep(d: Profile, set: (Profile) -> Unit, onBack: () -> Unit, onDone: () -> Unit) =
    Page(s(R.string.step_of, 2, 3), onBack, bottom = { PrimaryButton(s(R.string.next), onClick = onDone) }) {
        Text(s(R.string.narrow_title), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 10.dp))
        Text(s(R.string.narrow_body), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
        NarrowFields(d, set)
    }

/** Asked once, with offline as the easy choice, and changeable in Settings. */
@Composable
fun OnlineStep(onBack: () -> Unit, onDone: (Boolean) -> Unit) = Page(s(R.string.step_of, 3, 3), onBack, bottom = { PrimaryButton(s(R.string.net_stay), icon = Icons.Rounded.Lock) { onDone(false) }; SecondaryButton(s(R.string.net_connect)) { onDone(true) } }) {
    Text(s(R.string.net_q), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 10.dp, bottom = 16.dp)); TwoWays()
    Text(s(R.string.net_change), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 12.dp, start = 4.dp))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NarrowFields(d: Profile, set: (Profile) -> Unit) {
    SectionLabel(s(R.string.narrow_countries))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        COUNTRIES.forEach { c -> val on = c in d.countries; ToggleChip(country(c), on, enabled = !on || d.countries.size > 1) { set(d.copy(countries = if (on) d.countries - c else d.countries + c)) } }
    }
    SectionLabel(s(R.string.narrow_work))
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text(s(R.string.narrow_work_q), style = MaterialTheme.typography.titleMedium); Text(s(R.string.narrow_work_why), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 3.dp)) }
            Spacer(Modifier.width(12.dp)); Toggle(d.workOnline) { set(d.copy(workOnline = it)) }
        }
        if (d.workOnline) Field(d.workEmail, { set(d.copy(workEmail = it)) }, s(R.string.f_work_email), Modifier.padding(top = 12.dp), KeyboardType.Email, KeyboardCapitalization.None, last = true)
    }
}
