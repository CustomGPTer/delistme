// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import uk.jj.removal.Nav
import uk.jj.removal.R
import uk.jj.removal.Tab
import uk.jj.removal.data.*
import uk.jj.removal.letters.Letters
import uk.jj.removal.letters.follow
import uk.jj.removal.ui.follow.button
import uk.jj.removal.ui.*
import uk.jj.removal.ui.components.*
import uk.jj.removal.ui.opening.mark
import uk.jj.removal.ui.theme.Manrope
import uk.jj.removal.ui.theme.P
import java.time.LocalDate

@Composable
fun HomeTab(nav: Nav) {
    val p = P; val st = Repo.state; val today = Now.day; val firms = Repo.firms
    val next = Rules.next(firms, st, today)
    Page(null) {
        Row(Modifier.padding(top = 16.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(44.dp)) { mark(p, Offset(size.width / 2, size.height / 2), size.width) }
            Spacer(Modifier.width(10.dp))
            Column { Text(s(R.string.hello, st.profile.first), style = MaterialTheme.typography.headlineSmall); Text(s(R.string.app_name), style = MaterialTheme.typography.bodySmall) }
        }
        ProgressCard(st, firms, today)
        Spacer(Modifier.height(14.dp))
        NextCard(next, nav)
        if ("GB" in st.profile.countries) {
            SectionLabel(s(R.string.wins))
            GlassCard(padding = 10.dp) {
                Win(Icons.Rounded.HowToVote, s(R.string.win_register), if (st.openRegister != null) s(R.string.win_register_done, st.openRegister.pretty()) else s(R.string.win_register_sub), st.openRegister != null) { nav.go("register") }
                firms.filter { it.kind == Kind.PUBLIC }.forEach { f ->
                    val r = st.requests[f.id]; val l = st.lookups[f.id]
                    Win(Icons.Rounded.PersonSearch, f.name, when { r != null -> if (r.open) s(R.string.win_sent, r.sent.pretty()) else statusText(r); l == Lookup.NOT_LISTED -> s(R.string.win_not_listed); l == Lookup.LISTED -> s(R.string.win_listed); else -> s(R.string.win_check) }, r != null || l == Lookup.NOT_LISTED) { if (r != null) nav.request(f.id) else nav.firm(f.id) }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        GlassCard(padding = 10.dp) { RowItem(Icons.Rounded.NotificationsOff, s(R.string.oo_title), s(R.string.oo_home), P.peri, onClick = { nav.go("optouts") }) }
        Spacer(Modifier.height(14.dp))
        GlassCard(onClick = { nav.go("protection") }) {
            Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.Lock, null, tint = p.mint, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(12.dp)); Text(s(R.string.home_private), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f)); Chevron() }
        }
    }
}

@Composable
private fun Win(icon: ImageVector, title: String, sub: String, done: Boolean, onClick: () -> Unit) = RowItem(icon, title, sub, if (done) P.mint else P.peri, onClick) {
    if (done) Icon(Icons.Rounded.CheckCircle, s(R.string.done), tint = P.mint) else Chevron()
}

@Composable
private fun NextCard(next: Rules.Next, nav: Nav) {
    val p = P; val act = next as? Rules.Next.Act; val months = Repo.state.roundMonths
    val (icon, title, body) = when (next) {
        is Rules.Next.Act -> { val n = next.firm.name; val refused = next.request.outcome == Outcome.REFUSED
            Triple(Icons.Rounded.NotificationImportant, if (refused) s(R.string.next_refused, n) else if (next.step == Rules.Step.CHASE) s(R.string.next_late, n) else s(R.string.next_still, n), when (next.step) {
                Rules.Step.CHASE -> s(R.string.next_chase_body, next.request.due.pretty()); Rules.Step.PUSH -> s(R.string.next_push_body); Rules.Step.COMPLAIN -> s(if (refused) R.string.next_push_body else R.string.next_complain_body); else -> s(R.string.next_regulator_body)
            }) }
        is Rules.Next.Read -> Triple(Icons.Rounded.MarkEmailUnread, s(R.string.next_read, Repo.firm(next.found.firm).name), s(R.string.next_read_body))
        Rules.Next.OpenRegister -> Triple(Icons.Rounded.HowToVote, s(R.string.next_register), s(R.string.next_register_body))
        is Rules.Next.LookUp -> Triple(Icons.Rounded.PersonSearch, s(R.string.next_lookup, next.firm.name), s(R.string.next_lookup_body))
        is Rules.Next.Write -> Triple(Icons.AutoMirrored.Rounded.Send, androidx.compose.ui.res.pluralStringResource(R.plurals.next_write, next.firms.size, next.firms.size), s(R.string.next_write_body))
        is Rules.Next.Again -> Triple(Icons.Rounded.Replay, s(R.string.next_again), s(R.string.next_again_body, months))
        is Rules.Next.Wait -> Triple(Icons.Rounded.TaskAlt, s(R.string.next_wait), next.firstDue?.let { s(R.string.next_wait_body, it.pretty()) } ?: s(R.string.next_wait_none))
    }
    GlassCard(tint = if (act != null) p.warn else p.mint) {
        Text(s(R.string.next_label), style = MaterialTheme.typography.labelMedium, color = if (act != null) p.warn else p.mint)
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.Top) {
            IconTile(icon, if (act != null) p.warn else p.mint, 46.dp); Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.titleLarge); Text(body, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp)) }
        }
        Spacer(Modifier.height(16.dp))
        when (next) {
            is Rules.Next.Act -> { PrimaryButton(s(next.step.button())) { nav.follow(next.step.follow()!!, next.firm.id) }; Spacer(Modifier.height(10.dp)); SecondaryButton(s(R.string.next_replied)) { nav.reply(next.firm.id) } }
            is Rules.Next.Read -> PrimaryButton(s(R.string.next_read_go)) { nav.go("mail:${next.found.id}") }
            Rules.Next.OpenRegister -> PrimaryButton(s(R.string.next_register_go)) { nav.go("register") }
            is Rules.Next.LookUp -> PrimaryButton(s(R.string.next_lookup_go)) { nav.firm(next.firm.id) }
            is Rules.Next.Write -> PrimaryButton(s(R.string.next_write_go)) { nav.send(next.firms.map { it.id }) }
            is Rules.Next.Again -> PrimaryButton(s(R.string.next_again_go), icon = Icons.Rounded.Replay) { Repo.newRound() }
            is Rules.Next.Wait -> SecondaryButton(s(R.string.next_wait_go)) { nav.tab(Tab.REQUESTS) }
        }
    }
}

/** Real counts only. There is no invented "privacy score". */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProgressCard(st: AppState, firms: List<Firm>, today: LocalDate) {
    val p = P; val rs = st.requests.values
    val closed = rs.count { !it.open }; val late = rs.count { r -> firms.firstOrNull { it.id == r.firm }?.let { Rules.needsUser(Rules.step(it, r, st.profile, today)) } == true }; val waiting = rs.size - closed - late
    val left = Rules.queue(firms, st).size; val total = (rs.size + left).coerceAtLeast(1)
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
    val said = s(R.string.ring_said, rs.size, total, closed, waiting, late)
    GlassCard {
        // With the largest text sizes the counts go under the ring, where there's room for them.
        FlowRow(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = said }) {
            Box(Modifier.size(128.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize().padding(8.dp)) {
                    val st0 = Stroke(12.dp.toPx(), cap = StrokeCap.Round); drawArc(p.muted.copy(alpha = 0.16f), 0f, 360f, false, style = st0)
                    var a = -90f
                    listOf(closed to listOf(p.mint, p.mintDeep), waiting to listOf(p.peri, p.peri), late to listOf(p.warn, p.warn)).filter { it.first > 0 }.forEach { (n, c) ->
                        val sweep = 360f * n / total * grow.value; val inset = if (rs.size == total && listOf(closed, waiting, late).count { it > 0 } == 1) 0f else 6f
                        drawArc(Brush.linearGradient(c, Offset.Zero, Offset(size.width, size.height)), a + inset, (sweep - inset * 2).coerceAtLeast(0.5f), false, Offset.Zero, Size(size.width, size.height), style = st0); a += sweep
                    }
                }
                InShape { Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${rs.size}", fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 36.sp, lineHeight = 38.sp, color = p.text)
                    Text(s(R.string.ring_of, total), style = MaterialTheme.typography.bodySmall.copy(lineHeight = 16.sp), textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 84.dp))
                } }
            }
            Column(Modifier.align(Alignment.CenterVertically), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text(s(R.string.ring_title), style = MaterialTheme.typography.titleMedium)
                Count(p.mint, closed, s(R.string.ring_closed)); Count(p.peri, waiting, s(R.string.ring_waiting)); Count(p.warn, late, s(R.string.ring_late))
            }
        }
    }
}
@Composable
private fun Count(c: Color, n: Int, label: String) = Row(verticalAlignment = Alignment.CenterVertically) {
    Canvas(Modifier.size(10.dp)) { drawCircle(c) }; Spacer(Modifier.width(9.dp))
    Text("$n", style = MaterialTheme.typography.titleSmall); Spacer(Modifier.width(6.dp)); Text(label, style = MaterialTheme.typography.bodySmall)
}

@Composable
fun OpenRegisterScreen(nav: Nav) {
    val c = LocalContext.current; val done = Repo.state.openRegister; var note by remember { mutableStateOf<Int?>(null) }
    Page(s(R.string.reg_title), nav::back, bottom = {
        if (done == null) PrimaryButton(s(R.string.reg_done)) { Repo.update { it.copy(openRegister = LocalDate.now()) }; nav.back() } else SecondaryButton(s(R.string.reg_undo)) { Repo.update { it.copy(openRegister = null) } }
    }) {
        Text(s(R.string.reg_what), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 12.dp))
        Row(Modifier.padding(top = 14.dp)) { Pill(s(R.string.reg_vote), icon = Icons.Rounded.CheckCircle) }
        SectionLabel(s(R.string.reg_how))
        GlassCard {
            Text(s(R.string.reg_1), style = MaterialTheme.typography.titleMedium); Text(s(R.string.reg_1b), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp, bottom = 14.dp))
            SecondaryButton(s(R.string.reg_1go), icon = Icons.AutoMirrored.Rounded.OpenInNew) { if (!c.openPage("https://www.gov.uk/electoral-register/opt-out-of-the-open-register")) note = R.string.no_browser }
        }
        Spacer(Modifier.height(12.dp))
        GlassCard {
            Text(s(R.string.reg_2), style = MaterialTheme.typography.titleMedium); Text(s(R.string.reg_2b), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp, bottom = 14.dp))
            ButtonPair {
                SecondaryButton(s(R.string.reg_copy), icon = Icons.Rounded.ContentCopy) { c.copyPrivately(Letters.openRegister(Repo.state.profile)); note = R.string.copied_letter }
                SecondaryButton(s(R.string.reg_find), icon = Icons.AutoMirrored.Rounded.OpenInNew) { if (!c.openPage("https://www.gov.uk/contact-electoral-registration-office")) note = R.string.no_browser }
            }
        }
        note?.let { Text(s(it), style = MaterialTheme.typography.bodyMedium, color = P.mint, modifier = Modifier.padding(top = 14.dp, start = 4.dp)) }
        Text(s(R.string.reg_note), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 18.dp, start = 4.dp))
    }
}
