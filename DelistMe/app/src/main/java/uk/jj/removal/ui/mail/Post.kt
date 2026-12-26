// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal.ui.mail

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import uk.jj.removal.R
import uk.jj.removal.data.Mail
import uk.jj.removal.data.Repo
import uk.jj.removal.letters.Letter
import uk.jj.removal.mail.MailError
import uk.jj.removal.mail.Mailbox
import uk.jj.removal.security.Lock
import kotlin.concurrent.thread

fun MailError.Why.text() = when (this) {
    MailError.Why.OFFLINE -> R.string.me_offline; MailError.Why.SWITCHED_OFF -> R.string.me_off; MailError.Why.SIGN_IN -> R.string.me_sign_in; MailError.Why.REFUSED -> R.string.me_refused; MailError.Why.NOT_SAFE -> R.string.me_not_safe; MailError.Why.OTHER -> R.string.me_other
}

/** Mail work that carries on if the user moves to another screen. */
object Post {
    enum class Mark { WAITING, SENT, FAILED }
    private val main = Handler(Looper.getMainLooper())
    /** How each letter in this batch is getting on. */
    val marks = mutableStateMapOf<String, Mark>(); val problems = mutableStateMapOf<String, MailError.Why>()
    var sending by mutableStateOf(false); private set
    var checking by mutableStateOf(false); private set
    var trouble by mutableStateOf<MailError.Why?>(null); private set

    /** [accepted] records a letter as sent, on the main thread, once the provider has taken it. */
    fun send(letters: List<Pair<String, Letter>>, accepted: (String) -> Unit, finished: () -> Unit = {}) {
        val m = Repo.state.mail ?: return; if (sending || letters.isEmpty()) return
        sending = true; Lock.busy = { sending }; marks.clear(); problems.clear(); letters.forEach { marks[it.first] = Mark.WAITING }; val name = Repo.state.profile.fullName; val era = Repo.era
        thread(name = "post") {
            try { Mailbox.send(m, name, letters, { id -> main.post { if (Repo.era == era) accepted(id); marks[id] = Mark.SENT } }, { id, e -> main.post { marks[id] = Mark.FAILED; problems[id] = e.why } }) }
            catch (_: Exception) { main.post { letters.forEach { if (marks[it.first] == Mark.WAITING) { marks[it.first] = Mark.FAILED; problems[it.first] = MailError.Why.OTHER } } } }
            finally { main.post { sending = false; finished() } }
        }
    }

    /** Looks for replies. By itself no more than once an hour, and only while the app is open. */
    fun check(asked: Boolean) {
        val s = Repo.state; val m = s.mail; val now = System.currentTimeMillis(); if (checking || !s.online || m == null || (!asked && now - s.lastCheck in 0..3_600_000)) return
        if (s.requests.values.none { it.open }) return
        checking = true; trouble = null; val firms = Repo.firms
        thread(name = "check") {
            val r = try { Result.success(Mailbox.find(m, s, firms)) } catch (e: Exception) { Result.failure(e) }
            main.post { checking = false; r.onSuccess { if (Repo.state.mail == m) Repo.checked(it, now) }.onFailure { val why = (it as? MailError)?.why ?: MailError.Why.OTHER; if (Repo.state.mail == m && (why != MailError.Why.SWITCHED_OFF || !Repo.state.online)) trouble = why } } // The app locking part way through also stops a check, and that's not worth a message.
        }
    }

    /** Swapped only by the tests. */
    internal var trial: (Mail) -> Unit = Mailbox::test
    fun test(m: Mail, done: (MailError.Why?) -> Unit) = thread(name = "test") { val e = try { trial(m); null } catch (e: MailError) { e.why } catch (_: Exception) { MailError.Why.OTHER }; main.post { done(e) } }
    fun clear() { if (!sending) { marks.clear(); problems.clear() }; trouble = null }
}
