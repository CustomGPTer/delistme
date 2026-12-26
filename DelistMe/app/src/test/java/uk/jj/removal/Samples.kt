// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal

import androidx.test.core.app.ApplicationProvider
import uk.jj.removal.data.*
import java.time.LocalDate

/** Made-up people, requests and replies for the tests that draw screens. */
abstract class Samples {
    protected val app = ApplicationProvider.getApplicationContext<android.app.Application>()
    protected val today = LocalDate.now()
    protected val me = ALEX.copy(workOnline = true, countries = setOf("GB", "DE"))
    protected fun req(id: String, days: Long, o: Outcome = Outcome.WAITING) = today.minusDays(days).let { Request(id, it, Rules.dueDate(it), "DR-7KQ2MX", setOf(Detail.NAME, Detail.ADDRESS), o, if (o == Outcome.WAITING) null else today.minusDays(2), events = letterFor(id)?.let { l -> listOf(Event(it, Act.SENT, l)) } ?: listOf(Event(it, Act.SENT))) }
    protected fun letterFor(id: String) = Codec.firms(app.assets.open("firms.json").use { it.readBytes().decodeToString() }).first { it.id == id }.takeIf { it.method == Method.EMAIL }?.let { f -> uk.jj.removal.letters.Letters.write(f, me, setOf(Detail.NAME, Detail.ADDRESS), "DR-7KQ2MX").let { "${it.subject}\n\n${it.body}" } }
    protected val fresh = AppState(me, true); protected val busy = fresh.copy(openRegister = today.minusDays(20), lookups = mapOf("192" to Lookup.LISTED, "ukphonebook" to Lookup.NOT_LISTED),
        requests = listOf(req("192", 18, Outcome.REMOVED), req("experian", 18, Outcome.REMOVED), req("transunion", 12), req("caci", 6), req("equifax", 5, Outcome.NOTHING_HELD), req("acxiom", 45)).associateBy { it.firm })
    protected val refused = "Dear Alex,\n\nThank you for your request. We obtained your details from Experian and from the open register.\n\nWe are unable to erase your data because we rely on legitimate interests.\n\nKind regards,\nPrivacy Team"
    protected val long = busy.copy(requests = busy.requests + ("caci" to req("caci", 80).copy(stage = 2, due = today.plusDays(11)).let { r -> r.copy(events = r.events + Event(today.minusDays(48), Act.CHASED, "Letter") + Event(today.minusDays(40), Act.REPLY, refused) + Event(today.minusDays(40), Act.REFUSED) + Event(today.minusDays(19), Act.COMPLAINED, "Letter")) }))
    protected val gmail = Mail("GMAIL", "alex@gmail.com", "alex@gmail.com", "x", "imap.gmail.com", 993, "smtp.gmail.com", 465, false)
    protected val replies = listOf(Found("i1-7", "transunion", "privacy@transunion.com", today, "RE: Data protection request (DR-7KQ2MX)", "Dear Alex,\n\nThank you for your request. We confirm that we have deleted your personal data from our marketing systems.\n\nKind regards,\nPrivacy Team", false, true, true),
        Found("s1-3", "caci", "help@desk.example", today.minusDays(1), "Your request DR-7KQ2MX", "Please send a copy of your passport so we can confirm who you are.", true, true, false))
    protected val online = busy.copy(online = true, mail = gmail, lastCheck = System.currentTimeMillis()); protected val withReply = online.copy(found = replies)
    protected fun firms() = Codec.firms(app.assets.open("firms.json").use { it.readBytes().decodeToString() })
}
