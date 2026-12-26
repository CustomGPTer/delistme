// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal.data

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import uk.jj.removal.security.ChipSeal
import uk.jj.removal.security.DeviceSeal
import uk.jj.removal.security.PasswordBox
import uk.jj.removal.security.SecureFile
import uk.jj.removal.security.WrongTries
import java.io.File
import java.time.LocalDate

/** The app's one source of truth. Every change is saved, encrypted, straight away. */
object Repo {
    enum class Load { LOADING, LOCKED, READY, UNREADABLE }

    var state by mutableStateOf(AppState()); private set
    var load by mutableStateOf(Load.LOADING); private set
    private var builtIn: List<Firm> = emptyList()
    val firms: List<Firm> get() = builtIn + state.custom
    /** A firm's reply while the user is looking at it. Held in memory only until they choose to save it. */
    var incoming by mutableStateOf<String?>(null)
    /** A page to open once set-up is finished. */
    var after: String? = null
    /** Set when a reply is shared from another app, so the right screen opens. */
    var arrived by mutableStateOf(false)
    /** Called after every change, so reminders stay right. */
    var onChange: () -> Unit = {}
    /** Set when a change couldn't be written, usually because the phone is full. The user is told, and the change stays on screen until the app closes. */
    var unsaved by mutableStateOf(false)
    /** Goes up each time everything is deleted, so work started before that can tell. */
    var era = 0; private set
    private lateinit var file: SecureFile
    lateinit var tries: WrongTries; private set
    /** The theme and opening choice, kept separately so the lock screen looks right before anything is unlocked. */
    private lateinit var look: File
    private var phoneLocked by mutableStateOf(false)
    /** Locked either by a password (nothing can be read) or by the phone's own check. */
    val locked: Boolean get() = load == Load.LOCKED || phoneLocked && load == Load.READY
    var guarded by mutableStateOf(false); private set
    val hasLock: Boolean get() = guarded || state.phoneLock

    @Synchronized fun init(c: Context, seal: DeviceSeal = ChipSeal("removal-data-v1")) {
        if (load != Load.LOADING) return
        builtIn = Codec.firms(c.assets.open("firms.json").use { it.readBytes().decodeToString() })
        look = File(c.noBackupFilesDir, "look"); runCatching { look.readText().split(',').let { state = state.copy(theme = it[0], opening = it[1].toBoolean()) } }
        file = SecureFile(File(c.noBackupFilesDir, "secure"), seal)
        tries = WrongTries(File(c.noBackupFilesDir, "tries"), { SystemClock.elapsedRealtime() }) { runCatching { Settings.Global.getInt(c.contentResolver, Settings.Global.BOOT_COUNT, -1).toLong() }.getOrDefault(-1L) }
        guarded = runCatching { file.guarded }.getOrDefault(false); if (guarded) { load = Load.LOCKED; return }
        open(first = true)
    }
    /** The phone's lock is put in place before anything counts as ready, so nothing can show for a moment first. */
    private fun open(first: Boolean = false) { load = try { file.read()?.let { state = Codec.read(it.decodeToString()) }; if (first) phoneLocked = state.phoneLock; Load.READY } catch (_: Exception) { Load.UNREADABLE } }

    /** A firm that's gone (while the app is locking, say) gives an empty stand-in rather than an error. */
    fun firm(id: String) = firms.firstOrNull { it.id == id } ?: Firm.custom(id, "–", null, null)

    @Synchronized fun update(change: (AppState) -> AppState) {
        if (load == Load.LOCKED) return
        check(load == Load.READY)
        val s = change(state); unsaved = try { file.write(Codec.write(s).encodeToByteArray()); false } catch (_: Exception) { true }; if (s.theme != state.theme || s.opening != state.opening || !look.exists()) runCatching { look.writeText("${s.theme},${s.opening}") }
        state = s; plan(); onChange()
    }

    // ---- App lock ----
    /** Opens a password-locked app. Slow on purpose, so call it off the main thread. */
    fun unlock(password: CharArray) { try { file.unlock(password); tries.clear() } catch (e: PasswordBox.Wrong) { tries.failed(); throw e }; open() }
    fun unlockWith(key: ByteArray): Boolean = try { file.unlockWith(key); tries.clear(); open(); true } catch (_: Exception) { false }
    fun phoneUnlock() { phoneLocked = false }
    /** Wipes the key and everything read with it, or hides the app if the phone's own check is used. */
    @Synchronized fun lock() { if (load != Load.READY) return; if (guarded) { file.lock(); load = Load.LOCKED; state = AppState(theme = state.theme, opening = state.opening) } else if (state.phoneLock) phoneLocked = true }
    /** Sets or changes the password, or removes it with null. Also slow on purpose. */
    fun setPassword(password: CharArray?) { check(load == Load.READY); if (state.setUp) update { it.copy(phoneLock = false) }; file.setPassword(password); if (password == null) tries.delete() else tries.clear(); guarded = password != null; plan() }
    /** Checks the password while the app is open. Wrong ones count, exactly as they do on the lock screen. */
    fun check(password: CharArray) { try { file.matches(password); tries.clear() } catch (e: PasswordBox.Wrong) { tries.failed(); throw e } }
    fun copyKey() = file.copyKey()
    private fun plan() { runCatching { file.savePlan(if (guarded && state.setUp && state.notify != Notify.OFF) Rules.plan(firms, state, LocalDate.now()).let { p -> "${p.notify},${p.waiting},${p.days.joinToString(";")}".toByteArray() } else null) } }
    /** What reminders need, whether or not the app is locked. */
    fun currentPlan(today: LocalDate): Plan? = when (load) {
        Load.READY -> if (state.setUp && state.notify != Notify.OFF) Rules.plan(firms, state, today) else null
        Load.LOCKED -> runCatching { file.plan()?.decodeToString()?.split(',')?.let { Plan(Notify.valueOf(it[0]), it[1].toBoolean(), it[2].split(';').filter { d -> d.isNotEmpty() }.map(LocalDate::parse)) } }.getOrNull()
        else -> null
    }

    // ---- Mailbox ----
    fun connect(m: Mail) = update { it.copy(online = true, mail = m) }
    /** Forgets the mailbox and its password, and turns the internet switch off. Letters and replies already saved stay. */
    fun disconnect() = update { it.copy(online = false, mail = null, found = emptyList(), lastCheck = 0) }
    fun checked(found: List<Found>, at: Long) = update { s -> s.copy(found = (s.found + found).distinctBy { it.id }.filter { it.id !in s.handled && it.firm in s.requests }, lastCheck = at) }
    fun handled(id: String) = update { it.copy(found = it.found.filter { f -> f.id != id }, handled = (it.handled + id).toList().takeLast(500).toSet()) }

    /** Swaps in a backup. The app's look and lock stay as they are. Emails dealt with since the backup was made count as new again, because the restored record doesn't have them. */
    fun restore(b: AppState) = update { s -> b.copy(theme = s.theme, opening = s.opening, online = s.online, mail = s.mail, phoneLock = s.phoneLock, lockMinutes = s.lockMinutes) }

    private fun change(id: String, f: (Request) -> Request) = update { s -> val r = s.requests[id] ?: return@update s; s.copy(requests = s.requests + (id to f(r))) }

    fun looked(id: String, l: Lookup?) = update { it.copy(lookups = if (l == null) it.lookups - id else it.lookups + (id to l)) }
    fun sent(id: String, ref: String, shared: Set<Detail>, text: String = "", today: LocalDate = LocalDate.now()) = update { it.copy(requests = it.requests + (id to Request(id, today, Rules.dueDate(today), ref, shared, events = listOf(Event(today, Act.SENT, text))))) }
    fun forgetRequest(id: String) = update { it.copy(requests = it.requests - id, found = it.found.filter { f -> f.firm != id }) }

    /** Records a follow-up letter and starts its clock. [extra] is anything about the user it gave that the first letter didn't. */
    fun followed(id: String, act: Act, text: String, today: LocalDate = LocalDate.now(), extra: Set<Detail> = emptySet()) = change(id) { r ->
        val n = r.plus(today, act, text).copy(outcome = Outcome.WAITING, closed = null, shared = r.shared + extra)
        when (act) {
            Act.CHASED -> n.copy(stage = maxOf(r.stage, 1), due = Rules.chaseDate(today)); Act.COMPLAINED -> n.copy(stage = maxOf(r.stage, 2), due = Rules.complaintDate(today)); Act.REGULATOR -> n.copy(stage = 3)
            Act.PUSHED -> n.copy(stage = maxOf(r.stage, 1), due = Rules.chaseDate(today))
            Act.INFO_SENT -> n.copy(due = maxOf(r.due, Rules.dueDate(today))); else -> n.copy(due = maxOf(r.due, Rules.chaseDate(today)))
        }
    }

    /** Records what a firm said, or how the user closed the request. */
    fun replied(id: String, act: Act?, text: String, today: LocalDate = LocalDate.now()) = change(id) { r ->
        var n = if (text.isBlank() && act != null) r else r.plus(today, Act.REPLY, text.trim().take(20_000)); if (act != null) n = n.plus(today, act)
        when (act) {
            Act.REMOVED, Act.SEEN_GONE -> n.copy(outcome = Outcome.REMOVED, closed = today); Act.NOTHING -> n.copy(outcome = Outcome.NOTHING_HELD, closed = today)
            Act.STOPPED -> n.copy(outcome = Outcome.STOPPED, closed = today); Act.CLOSED -> n.copy(outcome = Outcome.CLOSED, closed = today)
            Act.REFUSED -> n.copy(outcome = Outcome.REFUSED, closed = null); Act.MORE_TIME -> n.copy(due = maxOf(r.due, Rules.extendedDate(r.sent))); Act.REOPENED -> n.copy(outcome = Outcome.WAITING, closed = null); else -> n
        }
    }

    fun addFirm(name: String, email: String?, form: String?): String { val id = "c" + java.util.UUID.randomUUID().toString().take(8); update { it.copy(custom = it.custom + Firm.custom(id, name.trim(), email?.trim(), form?.trim())) }; return id }
    fun removeFirm(id: String) = update { it.copy(custom = it.custom.filter { f -> f.id != id || id in it.requests || it.past.any { r -> r.firm == id } }, named = it.named - id) }
    /** One firm told the user that another has their data. */
    fun name(id: String, by: String) = update { it.copy(named = it.named + (id to by)) }

    /** Starts another round: finished requests move to the history, and sites that listed the user are checked afresh. */
    fun newRound(today: LocalDate = LocalDate.now()) = update { s -> val old = Rules.again(s, today); val ids = old.map { it.firm }.toSet(); s.copy(requests = s.requests - ids, past = s.past + old, lookups = s.lookups - ids, found = s.found.filter { it.firm !in ids }) }

    /** Deletes everything and starts again. */
    @Synchronized fun erase() { era++; unsaved = false; file.erase(); tries.delete(); look.delete(); guarded = false; phoneLocked = false; incoming = null; arrived = false; state = AppState(); load = Load.READY; onChange() }

    /** For tests only. */
    internal fun reset() { state = AppState(); load = Load.LOADING; guarded = false; phoneLocked = false; unsaved = false }
    internal fun preview(s: AppState, f: List<Firm>) { state = s; builtIn = f; load = Load.READY; phoneLocked = false; guarded = false }
    internal fun previewLock(password: Boolean) { if (password) { guarded = true; load = Load.LOCKED } else phoneLocked = true }
}
