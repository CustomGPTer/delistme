// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal.remind

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import uk.jj.removal.MainActivity
import uk.jj.removal.R
import uk.jj.removal.ui.Lang
import uk.jj.removal.data.*
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.concurrent.thread

/** Reminders worked out and shown by the phone itself. Nothing is sent anywhere. */
object Reminders {
    private const val CHANNEL = "due"; private const val ID = 1; private const val HOUR = 10
    private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    private fun manager(c: Context) = c.getSystemService(NotificationManager::class.java)
    // Only the date of the last reminder is kept outside the encrypted file.
    private fun prefs(c: Context) = c.getSharedPreferences("reminders", Context.MODE_PRIVATE)
    private fun last(c: Context) = prefs(c).getLong("last", -1).takeIf { it >= 0 }?.let(LocalDate::ofEpochDay)

    fun allowed(c: Context) = manager(c).areNotificationsEnabled()

    /** Sets one quiet alarm for the next day something will need the user. */
    fun schedule(c: Context, now: LocalDateTime = LocalDateTime.now()) {
        val alarms = c.getSystemService(AlarmManager::class.java); val pi = PendingIntent.getBroadcast(c, 0, Intent(c, ReminderReceiver::class.java), FLAGS)
        val day = Repo.currentPlan(now.toLocalDate())?.next(now.toLocalDate(), last(c))
        if (day == null) { alarms.cancel(pi); if (Repo.load == Repo.Load.READY && Repo.state == AppState()) { prefs(c).edit().clear().apply(); manager(c).cancel(ID) }; return }
        val at = day.atTime(HOUR, 0).let { if (it.isAfter(now)) it else now.toLocalDate().plusDays(1).atTime(HOUR, 0) }
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), pi)
    }

    /** Called by the alarm, and after a restart in case one was missed while the phone was off. */
    fun check(c: Context, now: LocalDateTime = LocalDateTime.now()) {
        val today = now.toLocalDate(); val plan = Repo.currentPlan(today)
        if (plan != null && allowed(c) && now.hour in 8..21 && plan.remindToday(today, last(c))) { show(c, plan, today); prefs(c).edit().putLong("last", today.toEpochDay()).apply() }
        schedule(c, now)
    }

    private fun show(base: Context, plan: Plan, today: LocalDate) {
        val c = Lang.wrap(base); Lang.settle(c)
        manager(c).createNotificationChannel(NotificationChannel(CHANNEL, c.getString(R.string.rem_channel), NotificationManager.IMPORTANCE_DEFAULT))
        fun note(title: String, text: String) = Notification.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_notify).setContentTitle(title).setContentText(text).setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), FLAGS))
        val quiet = note(c.getString(R.string.rem_quiet), c.getString(R.string.rem_quiet_text)).setVisibility(Notification.VISIBILITY_PUBLIC).build()
        // A locked app never names a firm, whatever the setting.
        manager(c).notify(ID, if (plan.notify != Notify.FULL || Repo.load != Repo.Load.READY || Repo.hasLock) quiet else when (val next = Rules.next(Repo.firms, Repo.state, today)) {
            is Rules.Next.Read -> note(c.getString(R.string.next_read, Repo.firm(next.found.firm).name), c.getString(R.string.rem_ready))
            is Rules.Next.Act -> note(c.getString(if (next.request.outcome == Outcome.REFUSED) R.string.next_refused else R.string.next_late, next.firm.name), c.getString(R.string.rem_ready))
            else -> note(c.getString(R.string.next_again), c.getString(R.string.rem_ready))
        }.setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(quiet).build())
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { val done = goAsync(); thread(name = "remind") { try { Repo.init(c.applicationContext); Reminders.check(c.applicationContext) } finally { done.finish() } } }
}
