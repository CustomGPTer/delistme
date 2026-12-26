// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal.ui.optout

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.unit.dp
import uk.jj.removal.Nav
import uk.jj.removal.R
import uk.jj.removal.data.Repo
import uk.jj.removal.letters.Letter
import uk.jj.removal.letters.Letters
import uk.jj.removal.ui.*
import uk.jj.removal.ui.components.*
import uk.jj.removal.ui.mail.Steps
import uk.jj.removal.ui.theme.P
import java.time.LocalDate

/** One official opt-out list. [years] is how long it lasts, or 0 if it doesn't run out. [page] is the scheme's own site. */
enum class OptOut(val country: String, val icon: ImageVector, val title: Int, val body: Int, val page: String, val years: Int = 0) {
    MPS("GB", Icons.Rounded.Mail, R.string.oo_mps, R.string.oo_mps_b, "https://mpsonline.org.uk/"),
    TPS("GB", Icons.Rounded.PhoneDisabled, R.string.oo_tps, R.string.oo_tps_b, "https://www.tpsonline.org.uk/"),
    ROYAL_MAIL("GB", Icons.Rounded.Newspaper, R.string.oo_rm, R.string.oo_rm_b, "https://www.citizensadvice.org.uk/consumer/post/stop-getting-junk-mail/", 2),
    YOUR_CHOICE("GB", Icons.Rounded.DoorFront, R.string.oo_yc, R.string.oo_yc_b, "https://mpsonline.org.uk/your-choice", 2),
    CHARITY("GB", Icons.Rounded.VolunteerActivism, R.string.oo_fps, R.string.oo_fps_b, "https://www.fundraisingregulator.org.uk/fundraising-preference-service/public"),
    DE_POST("DE", Icons.Rounded.Mail, R.string.oo_de1, R.string.oo_de1_b, "https://www.ichhabediewahl.de/", 5),
    DE_CALLS("DE", Icons.Rounded.PhoneDisabled, R.string.oo_de2, R.string.oo_de2_b, "https://www.robinsonliste.de/"),
    AT("AT", Icons.Rounded.Mail, R.string.oo_at, R.string.oo_at_b, "https://www.wko.at/robinsonliste"),
    FR("FR", Icons.Rounded.PhoneDisabled, R.string.oo_fr, R.string.oo_fr_b, "https://www.service-public.gouv.fr/particuliers/actualites/A19003"),
    IT("IT", Icons.Rounded.PhoneDisabled, R.string.oo_it, R.string.oo_it_b, "https://registrodelleopposizioni.it/"),
    ES("ES", Icons.Rounded.PhoneDisabled, R.string.oo_es, R.string.oo_es_b, "https://www.listarobinson.es/"),
    NL("NL", Icons.Rounded.Mail, R.string.oo_nl, R.string.oo_nl_b, "https://www.postfilter.nl/", 2),
    BE("BE", Icons.Rounded.PhoneDisabled, R.string.oo_be, R.string.oo_be_b, "https://www.dncm.be/"),
    SE("SE", Icons.Rounded.PhoneDisabled, R.string.oo_se, R.string.oo_se_b, "https://nixtelefon.org/"),
}

@Composable
fun OptOutScreen(nav: Nav) {
    val p = P; val c = LocalContext.current; val st = Repo.state; val me = st.profile; var note by remember { mutableStateOf<Int?>(null) }; val list = OptOut.entries.filter { it.country in me.countries }
    Page(s(R.string.oo_title), nav::back) {
        Text(s(R.string.oo_body), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 12.dp, bottom = 16.dp))
        list.forEachIndexed { i, o -> val done = st.optOuts[o.name]
            if (list.any { it.country != o.country } && (i == 0 || list[i - 1].country != o.country)) SectionLabel(country(o.country))
            GlassCard(Modifier.padding(bottom = 12.dp), tint = if (done != null) p.mint else null) {
                Row(verticalAlignment = Alignment.Top) { IconTile(o.icon, if (done != null) p.mint else p.peri); Spacer(Modifier.width(14.dp)); Column(Modifier.weight(1f)) {
                    Text(s(o.title), style = MaterialTheme.typography.titleMedium); Text(if (done == null) s(o.body) else if (o.years > 0) s(R.string.oo_done_until, done.pretty(), done.plusYears(o.years.toLong()).pretty()) else s(R.string.oo_done, done.pretty()), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp)) } }
                if (done == null) Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // The text and email are only prepared. The user sees them and presses send.
                    if (o == OptOut.TPS) SecondaryButton(s(R.string.oo_text), icon = Icons.Rounded.Sms) { if (!c.go(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:85095")).putExtra("sms_body", "TPS ${me.email}"))) note = R.string.oo_no_text }
                    if (o == OptOut.ROYAL_MAIL) SecondaryButton(s(R.string.oo_rm_mail), icon = Icons.AutoMirrored.Rounded.Send) { if (!c.openMail(Letters.mailto(Letters.royalMail(me)))) note = R.string.no_mail }
                    SecondaryButton(s(if (o == OptOut.ROYAL_MAIL || o == OptOut.FR) R.string.oo_more else R.string.oo_open), icon = Icons.AutoMirrored.Rounded.OpenInNew) { if (!c.openPage(o.page)) note = R.string.no_browser }
                    if (o != OptOut.FR) SecondaryButton(s(R.string.oo_did), icon = Icons.Rounded.Check, tint = p.peri) { Repo.update { it.copy(optOuts = it.optOuts + (o.name to LocalDate.now())) } }
                } else TextButton({ Repo.update { it.copy(optOuts = it.optOuts - o.name) } }, contentPadding = PaddingValues(vertical = 8.dp)) { Text(s(R.string.oo_undo), style = MaterialTheme.typography.labelMedium, color = p.muted) }
            }
        }
        note?.let { Text(s(it), style = MaterialTheme.typography.bodyMedium, color = p.warn, modifier = Modifier.padding(bottom = 12.dp, start = 4.dp)) }
        if ("GB" in me.countries) { SectionLabel(s(R.string.oo_texts)); Text(s(R.string.oo_texts_b), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 4.dp)) }
        SectionLabel(s(R.string.oo_limits)); Text(s(R.string.oo_limits_b), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 4.dp))
    }
}

/** How to cover what a firm doesn't need on a photo of ID, using Torus Gallery exactly as it is. */
@Composable
fun IdHelpScreen(nav: Nav) {
    val p = P; val c = LocalContext.current; val open = remember(Now.visits) { c.packageManager.getLaunchIntentForPackage("uk.jj.torusgallery") }; var note by remember { mutableStateOf<Int?>(null) }
    Page(s(R.string.id_title), nav::back, bottom = { PrimaryButton(s(if (open != null) R.string.id_open else R.string.id_get), icon = if (open != null) Icons.Rounded.Photo else Icons.Rounded.Download) { if (!(if (open != null) c.go(open) else c.openPage("https://torusapps.com/torus-gallery/"))) note = R.string.no_browser } }) {
        Text(s(R.string.id_body), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 12.dp, bottom = 16.dp))
        GlassCard(tint = p.mint) { Text(s(R.string.id_first), style = MaterialTheme.typography.titleMedium); Text(s(R.string.id_first_b), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp)) }
        SectionLabel(s(R.string.id_cover)); GlassCard(padding = 10.dp) { RowItem(Icons.Rounded.VisibilityOff, s(R.string.id_c1), s(R.string.id_c1b), p.warn); RowItem(Icons.Rounded.Visibility, s(R.string.id_c2), s(R.string.id_c2b)) }
        SectionLabel(s(R.string.id_how)); GlassCard { Steps(stringArrayResource(R.array.steps_id)) }
        Text(s(R.string.id_blur), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp, start = 4.dp, end = 4.dp))
        note?.let { Text(s(it), style = MaterialTheme.typography.bodyMedium, color = p.warn, modifier = Modifier.padding(top = 10.dp)) }
    }
}
