// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PersistableBundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import uk.jj.removal.R
import uk.jj.removal.data.*
import uk.jj.removal.ui.theme.P
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Today's date and how often the app has been opened to, both kept fresh, so a page left open overnight or over a trip to the phone's settings is never out of date. */
object Now {
    var day: LocalDate by mutableStateOf(LocalDate.now()); private set
    var visits by mutableIntStateOf(0); private set
    fun refresh(today: LocalDate = LocalDate.now()) { day = today; visits++ }
}

fun Detail.label() = when (this) {
    Detail.NAME -> R.string.d_name; Detail.PAST_NAMES -> R.string.d_past_names; Detail.ADDRESS -> R.string.d_address; Detail.PAST_ADDRESSES -> R.string.d_past_addresses
    Detail.EMAIL -> R.string.d_email; Detail.PHONE -> R.string.d_phone; Detail.WORK_EMAIL -> R.string.d_work_email; Detail.DOB -> R.string.d_dob
}

/** One plain sentence on what each firm does. */
fun Firm.what() = when (id) {
    "192" -> R.string.what_192; "ukphonebook" -> R.string.what_ukphonebook; "experian" -> R.string.what_experian; "transunion" -> R.string.what_transunion; "equifax" -> R.string.what_equifax
    "caci" -> R.string.what_caci; "acxiom", "acxiom_de" -> R.string.what_acxiom; "sagacity" -> R.string.what_sagacity; "epsilon" -> R.string.what_epsilon
    "liveramp", "liveramp_fr", "liveramp_it", "liveramp_es", "liveramp_nl" -> R.string.what_liveramp
    "gbg" -> R.string.what_gbg; "telefonbuch", "herold", "italiaonline" -> R.string.what_directory
    else -> when (kind) { Kind.WORK -> R.string.what_work; Kind.CUSTOM -> R.string.what_custom; else -> R.string.what_marketing }
}

fun Group.title() = when (this) { Group.CONFIRMED -> R.string.g_confirmed; Group.ADDED -> R.string.g_added; Group.CHECK -> R.string.g_check; Group.LIKELY -> R.string.g_likely; Group.UNLIKELY -> R.string.g_unlikely; Group.CLEAR -> R.string.g_clear }
fun Group.tag() = if (this == Group.CHECK) R.string.g_check_one else title()
@Composable fun Group.colour(): Color = when (this) { Group.CONFIRMED -> P.warn; Group.ADDED -> P.peri; Group.CHECK -> P.peri; Group.LIKELY -> P.mint; Group.UNLIKELY -> P.faint; Group.CLEAR -> P.mint }

private val YEAR_WORD = Regex("[\\s\u00A0\u202F]г\\.$")
/** Russian dates end in a short word for "year" with its own full stop, which would double up at the end of a sentence. */
fun LocalDate.pretty(l: Locale = Lang.speaks): String = format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(l)).replace(YEAR_WORD, "")
fun country(code: String): String = Locale("", code).getDisplayCountry(Lang.speaks)
@Composable fun s(id: Int, vararg a: Any) = stringResource(id, *a)

fun Act.label() = when (this) {
    Act.SENT -> R.string.a_sent; Act.CHASED -> R.string.a_chased; Act.COMPLAINED -> R.string.a_complained; Act.REGULATOR -> R.string.a_regulator; Act.ID_ANSWER -> R.string.a_id; Act.FORM_ANSWER -> R.string.a_form
    Act.INFO_SENT -> R.string.a_info; Act.PUSHED -> R.string.a_pushed; Act.REPLY -> R.string.a_reply; Act.MORE_TIME -> R.string.a_more_time; Act.REMOVED -> R.string.a_removed; Act.SEEN_GONE -> R.string.a_seen_gone
    Act.NOTHING -> R.string.a_nothing; Act.REFUSED -> R.string.a_refused; Act.STOPPED -> R.string.a_stopped; Act.CLOSED -> R.string.a_closed; Act.REOPENED -> R.string.a_reopened
}

/** Where a request stands today, in one line. */
@Composable fun statusText(r: Request): String = when {
    r.outcome == Outcome.REMOVED -> s(R.string.st_removed, r.closed!!.pretty()); r.outcome == Outcome.NOTHING_HELD -> s(R.string.st_nothing, r.closed!!.pretty()); r.outcome == Outcome.STOPPED -> s(R.string.st_stopped, r.closed!!.pretty())
    r.outcome == Outcome.CLOSED -> s(R.string.st_closed, r.closed!!.pretty()); r.stage >= 3 -> s(R.string.st_regulator); r.outcome == Outcome.REFUSED -> s(R.string.st_refused)
    r.overdue(Now.day) -> s(R.string.st_late, r.due.pretty()); else -> s(R.string.st_waiting, r.due.pretty())
}
@Composable fun statusColour(r: Request) = when { r.outcome == Outcome.CLOSED -> P.muted; r.stage >= 3 && r.open -> P.peri; r.outcome == Outcome.REFUSED -> P.warn; !r.open -> P.mint; r.overdue(Now.day) -> P.warn; else -> P.peri }

/** Copies text and marks it private, so Android hides it in the clipboard preview. */
fun Context.copyPrivately(text: String) {
    val clip = ClipData.newPlainText("", text)
    clip.description.extras = PersistableBundle().apply { putBoolean(if (android.os.Build.VERSION.SDK_INT >= 33) ClipDescription.EXTRA_IS_SENSITIVE else "android.content.extra.IS_SENSITIVE", true) }
    getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
}

private fun Context.start(i: Intent) = try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } catch (_: ActivityNotFoundException) { false } catch (_: SecurityException) { false }
fun Context.go(i: Intent) = start(i)
/** Opens a web page in the phone's own browser. No page address ever includes anything about the user. */
fun Context.openPage(url: String) = start(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
/** The phone's own page for this app's notifications. */
fun Context.openNotificationSettings() = start(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName))
/** What's on the clipboard, read only when the user taps Paste. */
fun Context.pasted(): String? = getSystemService(ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()?.takeIf { it.isNotBlank() }
fun Context.openMail(uri: Uri) = start(Intent(Intent.ACTION_SENDTO, uri))
