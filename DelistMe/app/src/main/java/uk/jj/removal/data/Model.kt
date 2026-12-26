// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate

/** Something about the user that a letter may include. Each firm is sent only the ones it needs. */
enum class Detail { NAME, PAST_NAMES, ADDRESS, PAST_ADDRESSES, EMAIL, PHONE, WORK_EMAIL, DOB }

enum class Kind { PUBLIC, MARKETING, WORK, OTHER, COUNTRY, CUSTOM }
enum class Method { EMAIL, FORM }

/** How a firm's contact details were confirmed. */
enum class Checked { PAGE, SEARCH, DIRECTORY, USER }

data class Firm(
    val id: String, val name: String, val kind: Kind, val method: Method, val needs: List<Detail>, val countries: List<String>,
    val email: String?, val form: String?, val lookup: String?, val lang: String, val credit: Boolean, val confirmLink: Boolean,
    val checked: Checked, val date: String?, val source: String,
) {
    /** Whether UK rules and the ICO apply, for this user. */
    fun uk(p: Profile) = "GB" in countries || ("*" in countries && "GB" in p.countries)
    companion object {
        /** A firm the user added. */
        fun custom(id: String, name: String, email: String?, form: String?) = Firm(id, name, Kind.CUSTOM, if (email != null) Method.EMAIL else Method.FORM, listOf(Detail.NAME, Detail.ADDRESS), listOf("*"), email, form, null, "en", false, false, Checked.USER, null, "")
    }
}

data class Address(val lines: String = "", val town: String = "", val postcode: String = "") {
    val blank get() = lines.isBlank() && town.isBlank() && postcode.isBlank()
    val complete get() = lines.isNotBlank() && postcode.isNotBlank()
    fun oneLine() = listOf(lines.replace('\n', ','), town, postcode).map { it.trim().trim(',') }.filter { it.isNotEmpty() }.joinToString(", ")
}

data class Profile(
    val first: String = "", val last: String = "", val address: Address = Address(), val email: String = "",
    val phone: String = "", val workEmail: String = "", val dob: String = "",
    val pastNames: List<String> = emptyList(), val pastAddresses: List<Address> = emptyList(),
    val workOnline: Boolean = false, val countries: Set<String> = setOf("GB"),
) {
    val fullName get() = "$first $last".trim()
    val ready get() = first.isNotBlank() && last.isNotBlank() && address.complete && looksLikeEmail(email)

    /** The text of one detail, or null if the user hasn't given it. */
    fun value(d: Detail): String? = when (d) {
        Detail.NAME -> fullName
        Detail.PAST_NAMES -> pastNames.filter { it.isNotBlank() }.joinToString("; ")
        Detail.ADDRESS -> address.oneLine()
        Detail.PAST_ADDRESSES -> pastAddresses.filterNot { it.blank }.joinToString("; ") { it.oneLine() }
        Detail.EMAIL -> email
        Detail.PHONE -> phone
        Detail.WORK_EMAIL -> workEmail.ifBlank { if (workOnline) email else "" }
        Detail.DOB -> dob
    }.trim().ifEmpty { null }

    companion object {
        private val EMAIL = Regex("[^\\s@,;<>]+@[^\\s@,;<>]+\\.[^\\s@,;<>.]{2,}")
        fun looksLikeEmail(s: String) = EMAIL.matches(s.trim())
    }
}

enum class Lookup { LISTED, NOT_LISTED }
/** STOPPED: marketing use has ended but some records are kept. CLOSED: the user chose to leave it there. */
enum class Outcome { WAITING, REMOVED, NOTHING_HELD, REFUSED, STOPPED, CLOSED }

/** Everything that can happen to a request. The first eight are things the user sent. */
enum class Act { SENT, CHASED, COMPLAINED, REGULATOR, ID_ANSWER, FORM_ANSWER, INFO_SENT, PUSHED, REPLY, MORE_TIME, REMOVED, SEEN_GONE, NOTHING, REFUSED, STOPPED, CLOSED, REOPENED }
data class Event(val day: LocalDate, val act: Act, val text: String = "")

/** How far things have gone: asked, chased, complained to the firm, complained to the regulator. */
data class Request(
    val firm: String, val sent: LocalDate, val due: LocalDate, val ref: String, val shared: Set<Detail>, val outcome: Outcome = Outcome.WAITING, val closed: LocalDate? = null,
    val stage: Int = 0, val events: List<Event> = emptyList(),
) {
    val open get() = outcome == Outcome.WAITING || outcome == Outcome.REFUSED
    fun overdue(today: LocalDate) = outcome == Outcome.WAITING && stage < 3 && today.isAfter(due)
    fun plus(day: LocalDate, act: Act, text: String = "") = copy(events = events + Event(day, act, text))
    /** The first letter, for quoting in later ones. */
    val letter get() = events.firstOrNull { it.act == Act.SENT }?.text.orEmpty()
    fun has(a: Act) = events.any { it.act == a }
}

enum class Notify { OFF, DISCREET, FULL }

/** The user's own mailbox, connected only if they choose to. The password is an app password, never their main one. */
data class Mail(val provider: String, val address: String, val user: String, val password: String, val imapHost: String, val imapPort: Int, val smtpHost: String, val smtpPort: Int, val startTls: Boolean) {
    override fun toString() = "Mail($provider)" // Never the address or password.
}

/** A reply found in the mailbox, waiting for the user to read it. [sure] means it quotes the request's reference. */
data class Found(val id: String, val firm: String, val from: String, val day: LocalDate, val subject: String, val text: String, val spam: Boolean, val sure: Boolean, val files: Boolean)

data class AppState(
    val profile: Profile = Profile(), val setUp: Boolean = false,
    val lookups: Map<String, Lookup> = emptyMap(), val requests: Map<String, Request> = emptyMap(),
    val openRegister: LocalDate? = null, val theme: String = "system", val opening: Boolean = true,
    /** Firms the user added, firms another firm named (and who named them), and finished rounds. */
    val custom: List<Firm> = emptyList(), val named: Map<String, String> = emptyMap(), val past: List<Request> = emptyList(),
    val notify: Notify = Notify.OFF, val roundMonths: Int = 3,
    /** The internet switch. Off unless the user turns it on. */
    val online: Boolean = false, val mail: Mail? = null, val found: List<Found> = emptyList(), val handled: Set<String> = emptySet(), val lastCheck: Long = 0,
    /** Junk mail and call opt-outs the user has done, and when. */
    val optOuts: Map<String, LocalDate> = emptyMap(),
    /** Whether the phone's own fingerprint or PIN is asked for, and how long the app may be left before it locks. */
    val phoneLock: Boolean = false, val lockMinutes: Int = 5,
) {
    val connected get() = online && mail != null
}

/** What reminders need to know. It holds dates only, so they still work while the app is locked. */
data class Plan(val notify: Notify, val waiting: Boolean, val days: List<LocalDate>) {
    private fun due(today: LocalDate) = waiting || days.any { !it.isAfter(today) }
    /** A last reminder dated in the future means the phone's clock was wrong, so it doesn't count. */
    private fun LocalDate?.real(today: LocalDate) = this?.takeIf { !it.isAfter(today) }
    /** Whether to remind today: something new is ready, or a week has passed since the last nudge. */
    fun remindToday(today: LocalDate, before: LocalDate?): Boolean { val last = before.real(today); return due(today) && (last == null || !today.isBefore(last.plusDays(7)) || days.any { it.isAfter(last) && !it.isAfter(today) }) }
    /** The next day worth looking again. */
    fun next(today: LocalDate, last: LocalDate?): LocalDate? = (days.filter { it.isAfter(today) } + listOfNotNull(if (due(today)) maxOf(last.real(today)?.plusDays(7) ?: today, today) else null)).minOrNull()
}

/** Where a firm sits for this user. The order is the order shown. */
enum class Group { CONFIRMED, ADDED, CHECK, LIKELY, UNLIKELY, CLEAR }

object Rules {
    /** Only firms with a reason to hold this user's data are ever suggested. The rest are "unlikely" and off by default. */
    fun group(f: Firm, s: AppState): Group {
        val here = "*" in f.countries || f.countries.any { it in s.profile.countries }
        if (f.kind != Kind.PUBLIC && f.id in s.named) return Group.CONFIRMED
        return when (f.kind) {
            Kind.PUBLIC -> when (s.lookups[f.id]) { Lookup.LISTED -> Group.CONFIRMED; Lookup.NOT_LISTED -> Group.CLEAR; null -> if (here) Group.CHECK else Group.UNLIKELY }
            Kind.MARKETING, Kind.COUNTRY -> if (here) Group.LIKELY else Group.UNLIKELY
            Kind.WORK -> if (s.profile.workOnline) Group.LIKELY else Group.UNLIKELY
            Kind.OTHER -> Group.UNLIKELY
            Kind.CUSTOM -> Group.ADDED
        }
    }

    private fun LocalDate.workday() = when (dayOfWeek) { DayOfWeek.SATURDAY -> plusDays(2); DayOfWeek.SUNDAY -> plusDays(1); else -> this }

    /** One calendar month from the day it's sent, or the next Monday if that lands on a weekend. */
    fun dueDate(sent: LocalDate): LocalDate = sent.plusMonths(1).workday()
    /** The longest the law allows for a complex request: two more months. */
    fun extendedDate(sent: LocalDate): LocalDate = sent.plusMonths(3).workday()
    fun chaseDate(day: LocalDate): LocalDate = day.plusDays(14).workday()
    fun complaintDate(day: LocalDate): LocalDate = day.plusDays(30).workday()

    /** Firms still to write to, confirmed ones first. */
    fun queue(firms: List<Firm>, s: AppState): List<Firm> = firms.filter { it.id !in s.requests && group(it, s) in setOf(Group.CONFIRMED, Group.ADDED, Group.LIKELY) }.sortedBy { group(it, s).ordinal }

    enum class Step { WAIT, CHASE, PUSH, COMPLAIN, REGULATOR, WITH_REGULATOR, DONE }

    /** What the user can do about one request today. */
    fun step(f: Firm, r: Request, p: Profile, today: LocalDate): Step = when {
        !r.open -> Step.DONE
        r.stage >= 3 -> Step.WITH_REGULATOR
        r.outcome == Outcome.REFUSED -> if (f.uk(p)) { if (r.stage < 2) Step.COMPLAIN else Step.REGULATOR } else if (r.has(Act.PUSHED)) Step.REGULATOR else Step.PUSH
        !r.overdue(today) -> Step.WAIT
        r.stage == 0 -> Step.CHASE
        r.stage == 1 && f.uk(p) -> Step.COMPLAIN
        else -> Step.REGULATOR
    }
    fun needsUser(st: Step) = st == Step.CHASE || st == Step.PUSH || st == Step.COMPLAIN || st == Step.REGULATOR

    /** Only firms that really held the user's data are looked at again. */
    fun roundDue(r: Request, s: AppState): LocalDate? = if (s.roundMonths > 0 && (r.outcome == Outcome.REMOVED || r.outcome == Outcome.STOPPED) && r.closed != null) r.closed.plusMonths(s.roundMonths.toLong()) else null
    fun again(s: AppState, today: LocalDate): List<Request> = s.requests.values.filter { r -> roundDue(r, s)?.let { !today.isBefore(it) } == true }

    sealed interface Next {
        data class Read(val found: Found) : Next
        data class Act(val firm: Firm, val request: Request, val step: Step) : Next
        data object OpenRegister : Next
        data class LookUp(val firm: Firm) : Next
        data class Write(val firms: List<Firm>) : Next
        data class Again(val requests: List<Request>) : Next
        data class Wait(val firstDue: LocalDate?) : Next
    }

    /** The one thing to do next. */
    fun next(firms: List<Firm>, s: AppState, today: LocalDate): Next {
        s.found.minByOrNull { it.day }?.let { return Next.Read(it) }
        s.requests.values.sortedBy { it.due }.forEach { r -> val f = firms.firstOrNull { it.id == r.firm } ?: return@forEach; val st = step(f, r, s.profile, today); if (needsUser(st)) return Next.Act(f, r, st) }
        if ("GB" in s.profile.countries && s.openRegister == null) return Next.OpenRegister
        firms.firstOrNull { group(it, s) == Group.CHECK }?.let { return Next.LookUp(it) }
        queue(firms, s).let { if (it.isNotEmpty()) return Next.Write(it) }
        again(s, today).let { if (it.isNotEmpty()) return Next.Again(it) }
        return Next.Wait(s.requests.values.filter { it.outcome == Outcome.WAITING && it.stage < 3 }.minOfOrNull { it.due })
    }

    /** Days on which something new needs the user: a reply becoming late, or a new round. */
    private fun wakeDays(s: AppState) = s.requests.values.filter { it.outcome == Outcome.WAITING && it.stage < 3 }.map { it.due.plusDays(1) } + s.requests.values.mapNotNull { roundDue(it, s) }
    fun plan(firms: List<Firm>, s: AppState, today: LocalDate) = Plan(s.notify, next(firms, s, today).let { it is Next.Act || it is Next.Again || it is Next.Read }, wakeDays(s))
}

/** Reads the firm list and the saved state. Plain JSON in and out, so it can be tested anywhere. */
object Codec {
    fun firms(json: String): List<Firm> {
        val a = JSONObject(json).getJSONArray("firms")
        return (0 until a.length()).map { a.getJSONObject(it) }.map { o ->
            Firm(
                id = o.getString("id"), name = o.getString("name"), kind = Kind.valueOf(o.getString("kind").uppercase()), method = Method.valueOf(o.getString("method").uppercase()),
                needs = o.getJSONArray("needs").strings().map(Detail::valueOf), countries = o.getJSONArray("countries").strings(),
                email = o.str("email"), form = o.str("form"), lookup = o.str("lookup"), lang = o.str("lang") ?: "en", credit = o.optBoolean("credit"), confirmLink = o.optBoolean("confirmLink"),
                checked = Checked.valueOf(o.getString("checked").uppercase()), date = o.str("date"), source = o.getString("source"),
            )
        }
    }

    private fun JSONObject.str(k: String): String? = if (has(k) && !isNull(k)) getString(k) else null
    private fun JSONArray.strings() = (0 until length()).map { getString(it) }
    private fun Address.json() = JSONObject().put("l", lines).put("t", town).put("p", postcode)
    private fun JSONObject.address() = Address(optString("l"), optString("t"), optString("p"))

    fun write(s: AppState): String = JSONObject().put("v", 3).put("setUp", s.setUp).put("theme", s.theme).put("opening", s.opening)
        .put("openRegister", s.openRegister?.toString())
        .put("lookups", JSONObject().also { o -> s.lookups.forEach { (k, v) -> o.put(k, v.name) } })
        .put("requests", requests(s.requests.values)).put("past", requests(s.past)).put("named", JSONObject(s.named)).put("notify", s.notify.name).put("roundMonths", s.roundMonths)
        .put("custom", JSONArray().also { a -> s.custom.forEach { f -> a.put(JSONObject().put("id", f.id).put("name", f.name).put("email", f.email).put("form", f.form)) } })
        .put("online", s.online).put("lastCheck", s.lastCheck).put("handled", JSONArray(s.handled)).put("phoneLock", s.phoneLock).put("lockMinutes", s.lockMinutes).put("optOuts", JSONObject(s.optOuts.mapValues { it.value.toString() }))
        .put("mail", s.mail?.let { m -> JSONObject().put("provider", m.provider).put("address", m.address).put("user", m.user).put("password", m.password).put("imapHost", m.imapHost).put("imapPort", m.imapPort).put("smtpHost", m.smtpHost).put("smtpPort", m.smtpPort).put("startTls", m.startTls) })
        .put("found", JSONArray().also { a -> s.found.forEach { f -> a.put(JSONObject().put("id", f.id).put("firm", f.firm).put("from", f.from).put("day", f.day.toString()).put("subject", f.subject).put("text", f.text).put("spam", f.spam).put("sure", f.sure).put("files", f.files)) } })
        .put("profile", s.profile.let { p ->
            JSONObject().put("first", p.first).put("last", p.last).put("address", p.address.json()).put("email", p.email).put("phone", p.phone).put("workEmail", p.workEmail).put("dob", p.dob)
                .put("pastNames", JSONArray(p.pastNames)).put("pastAddresses", JSONArray(p.pastAddresses.map { it.json() })).put("workOnline", p.workOnline).put("countries", JSONArray(p.countries.toList()))
        }).toString()

    private fun requests(list: Collection<Request>) = JSONArray().also { a -> list.forEach { r ->
        a.put(JSONObject().put("firm", r.firm).put("sent", r.sent.toString()).put("due", r.due.toString()).put("ref", r.ref).put("shared", JSONArray(r.shared.map { it.name })).put("outcome", r.outcome.name).put("closed", r.closed?.toString()).put("stage", r.stage)
            .put("events", JSONArray().also { e -> r.events.forEach { e.put(JSONObject().put("d", it.day.toString()).put("a", it.act.name).put("t", it.text)) } }))
    } }
    private fun requests(r: JSONArray?): List<Request> = if (r == null) emptyList() else (0 until r.length()).map { r.getJSONObject(it) }.map { q ->
        val sent = LocalDate.parse(q.getString("sent")); val e = q.optJSONArray("events")
        Request(q.getString("firm"), sent, LocalDate.parse(q.getString("due")), q.getString("ref"), q.getJSONArray("shared").strings().map(Detail::valueOf).toSet(), Outcome.valueOf(q.getString("outcome")), q.str("closed")?.let(LocalDate::parse), q.optInt("stage"),
            if (e == null) listOf(Event(sent, Act.SENT)) else (0 until e.length()).map { e.getJSONObject(it) }.map { Event(LocalDate.parse(it.getString("d")), Act.valueOf(it.getString("a")), it.getString("t")) })
    }

    fun read(json: String): AppState {
        val o = JSONObject(json); require(o.getInt("v") in 1..3) { "Saved by a newer version" }
        val p = o.getJSONObject("profile"); val l = o.getJSONObject("lookups"); val n = o.optJSONObject("named"); val c = o.optJSONArray("custom"); val oo = o.optJSONObject("optOuts"); val fo = o.optJSONArray("found"); val pa = p.getJSONArray("pastAddresses")
        return AppState(
            setUp = o.getBoolean("setUp"), theme = o.getString("theme"), opening = o.getBoolean("opening"), openRegister = o.str("openRegister")?.let(LocalDate::parse),
            lookups = l.keys().asSequence().associateWith { Lookup.valueOf(l.getString(it)) },
            requests = requests(o.getJSONArray("requests")).associateBy { it.firm }, past = requests(o.optJSONArray("past")),
            named = n?.keys()?.asSequence()?.associateWith { n.getString(it) }.orEmpty(), notify = Notify.valueOf(o.str("notify") ?: "OFF"), roundMonths = o.optInt("roundMonths", 3),
            custom = if (c == null) emptyList() else (0 until c.length()).map { c.getJSONObject(it) }.map { Firm.custom(it.getString("id"), it.getString("name"), it.str("email"), it.str("form")) },
            online = o.optBoolean("online"), lastCheck = o.optLong("lastCheck"), handled = o.optJSONArray("handled")?.strings()?.toSet().orEmpty(), phoneLock = o.optBoolean("phoneLock"), lockMinutes = o.optInt("lockMinutes", 5),
            optOuts = oo?.keys()?.asSequence()?.associateWith { LocalDate.parse(oo.getString(it)) }.orEmpty(),
            mail = o.optJSONObject("mail")?.let { m -> Mail(m.getString("provider"), m.getString("address"), m.getString("user"), m.getString("password"), m.getString("imapHost"), m.getInt("imapPort"), m.getString("smtpHost"), m.getInt("smtpPort"), m.getBoolean("startTls")) },
            found = if (fo == null) emptyList() else (0 until fo.length()).map { fo.getJSONObject(it) }.map { Found(it.getString("id"), it.getString("firm"), it.getString("from"), LocalDate.parse(it.getString("day")), it.getString("subject"), it.getString("text"), it.getBoolean("spam"), it.getBoolean("sure"), it.getBoolean("files")) },
            profile = Profile(p.getString("first"), p.getString("last"), p.getJSONObject("address").address(), p.getString("email"), p.getString("phone"), p.getString("workEmail"), p.getString("dob"), p.getJSONArray("pastNames").strings(), (0 until pa.length()).map { pa.getJSONObject(it).address() }, p.getBoolean("workOnline"), p.getJSONArray("countries").strings().toSet()),
        )
    }
}
