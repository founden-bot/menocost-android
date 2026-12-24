package com.menocost.app

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** The phone's own notifications for what is due and for a pack that runs low. Only the next one is set as an alarm; each time it goes off,
 *  she changes something or the app opens, what has come due since is shown and the next is set, so nothing rings after she is done. */
object Reminders {
    data class Planned(val id: String, val at: Long, val title: String, val body: String, val medicine: String, val due: LocalDate? = null, val slot: Int = 0)
    /** One put off for an hour. */
    @Serializable data class Later(val medicine: String, val due: Day, val slot: Int, val at: Long)

    private const val USE = "use"
    private const val REFILL = "refill"
    private const val HOUR = 3_600_000L

    private fun LocalDate.at(time: LocalTime, zone: ZoneId) = atTime(time).atZone(zone).toInstant().toEpochMilli()

    /** What rings after a moment, at most `each` for one medicine. Pure, so it is tested without a phone. */
    fun plan(r: Records, after: Long, later: List<Later> = emptyList(), each: Int = 12, zone: ZoneId = ZoneId.systemDefault()): List<Planned> {
        val today = lived(after, zone)
        val discreet = r.preferences.discreet
        val out = mutableListOf<Planned>()
        for (m in r.medicines.filter { it.reminds }) {
            val mine = Planner.uses(m, r.uses)
            fun one(id: String, at: Long, due: LocalDate, slot: Int, spot: String?) = Planned(
                id, at, medicine = m.id, due = due, slot = slot,
                title = if (discreet) "Reminder" else "${m.form.verb} your ${when (m.form) { Form.Patch -> "patch"; Form.Ring -> "ring"; else -> m.name }}",
                body = if (discreet) "Open to see what is due." else listOfNotNull(m.title, spot?.let { "Next spot: ${it.lowercase()}" }).joinToString(". "),
            )
            var planned = 0
            val simulated = mine.toMutableList()
            for (offset in 0 until 370) {
                if (planned >= each) break
                val day = today.plus(offset)
                if (!Planner.isDue(m, day, simulated)) continue
                m.times.forEachIndexed { slot, time ->
                    if (mine.any { it.due == day && it.slot == slot }) return@forEachIndexed
                    val at = day.at(time.local, zone)
                    if (at <= after) return@forEachIndexed
                    out += one("use-${m.id}-$day-$slot", at, day, slot, if (planned == 0) Planner.nextSpot(m, r.uses, today) else null)
                    planned += 1
                }
                // One counted from its last use is planned as if each is done on its day.
                if (m.schedule is Schedule.Every) simulated += Use(medicine = m.id, due = day, at = day.at(LocalTime.NOON, zone))
            }
            later.filter { l -> l.medicine == m.id && l.at > after && mine.none { it.due == l.due && it.slot == l.slot } }
                .forEach { out += one("later-${m.id}-${it.due}-${it.slot}", it.at, it.due, it.slot, Planner.nextSpot(m, r.uses, today)) }
            val refill = Planner.refillOn(m, r.uses, today)
            val last = Planner.lastCovered(m, r.uses, today)
            if (refill != null && last != null) {
                val at = refill.at(LocalTime.of(10, 0), zone)
                if (at > after) out += Planned(
                    "refill-${m.id}-$refill", at, medicine = m.id,
                    title = if (discreet) "Reminder" else "Time to refill ${m.name}",
                    body = if (discreet) "Open to see what is due." else "What you have lasts through ${last.short}. See today's price and stock.",
                )
            }
        }
        return out.sortedWith(compareBy({ it.at }, { it.id }))
    }

    private fun kept(context: Context) = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)
    private fun later(context: Context): List<Later> = kept(context).getString("later", null)?.let { runCatching { json.decodeFromString<List<Later>>(it) }.getOrNull() }.orEmpty()

    /** Shows what came due since the last time, at most a day back, and sets the alarm for the next one. */
    fun tick(context: Context) {
        val app = context.applicationContext as App
        val now = System.currentTimeMillis()
        val from = kept(app).getLong("through", now).coerceIn(now - 24 * HOUR, now)
        val later = later(app)
        val plan = plan(app.store.records, from, later)
        if (allowed(app)) plan.filter { it.at <= now }.groupBy { it.medicine to (it.due == null) }.values.forEach { show(app, it.last()) }
        kept(app).edit { putLong("through", now).putString("later", json.encodeToString(later.filter { it.at > now })) }
        set(app, plan.firstOrNull { it.at > now }?.at)
    }

    /** Two alarms for the same moment: one within ten minutes while the phone is awake or charging, one that also reaches a phone asleep on a
     *  table. The first to arrive shows the reminder and sets the next, so the second finds nothing to do. */
    private fun set(app: App, at: Long?) {
        val alarms = app.getSystemService(AlarmManager::class.java)
        val near = PendingIntent.getBroadcast(app, 1, Intent(app, ReminderReceiver::class.java), PendingIntent.FLAG_IMMUTABLE)
        val asleep = PendingIntent.getBroadcast(app, 2, Intent(app, ReminderReceiver::class.java), PendingIntent.FLAG_IMMUTABLE)
        alarms.cancel(near)
        alarms.cancel(asleep)
        if (at == null) return
        alarms.setWindow(AlarmManager.RTC_WAKEUP, at, 10 * 60_000L, near)
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, asleep)
    }

    fun createChannels(context: Context) = NotificationManagerCompat.from(context).createNotificationChannels(listOf(
        NotificationChannel(USE, "Patch and pill days", NotificationManager.IMPORTANCE_HIGH),
        NotificationChannel(REFILL, "Refills", NotificationManager.IMPORTANCE_DEFAULT),
    ))

    fun allowed(context: Context) = NotificationManagerCompat.from(context).areNotificationsEnabled()

    private fun number(medicine: String, refill: Boolean) = medicine.hashCode() * 2 + if (refill) 1 else 0

    @Suppress("MissingPermission") // tick asks allowed() first
    private fun show(app: App, p: Planned) {
        val refill = p.due == null
        val number = number(p.medicine, refill)
        val open = Intent(app, MainActivity::class.java).putExtra("tab", if (refill) Tab.Refills.name else Tab.Today.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val note = NotificationCompat.Builder(app, if (refill) REFILL else USE)
            .setSmallIcon(R.drawable.ic_mark).setColor(app.getColor(R.color.brand))
            .setContentTitle(p.title).setContentText(p.body).setStyle(NotificationCompat.BigTextStyle().bigText(p.body))
            .setContentIntent(PendingIntent.getActivity(app, number, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .setAutoCancel(true).setCategory(NotificationCompat.CATEGORY_REMINDER)
            // A lock screen set to hide private content shows this instead.
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(NotificationCompat.Builder(app, USE).setSmallIcon(R.drawable.ic_mark).setContentTitle("Reminder").build())
        if (p.due != null) {
            note.addAction(0, "Done", press(app, DONE, p, number)).addAction(0, "Remind me in an hour", press(app, LATER, p, number))
        }
        NotificationManagerCompat.from(app).notify(number, note.build())
    }

    private fun press(app: App, action: String, p: Planned, number: Int): PendingIntent = PendingIntent.getBroadcast(
        app, number, Intent(app, ReminderReceiver::class.java).setAction(action).putExtra("medicine", p.medicine).putExtra("due", p.due.toString()).putExtra("slot", p.slot),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** What was shown for a medicine now marked goes away with it. */
    fun clear(context: Context, medicine: String) = NotificationManagerCompat.from(context).cancel(number(medicine, false))

    fun putOff(context: Context, medicine: String, due: LocalDate, slot: Int) {
        val at = Instant.now().toEpochMilli() + HOUR
        val all = later(context).filterNot { it.medicine == medicine && it.due == due && it.slot == slot } + Later(medicine, due, slot, at)
        kept(context).edit { putString("later", json.encodeToString(all)) }
        clear(context, medicine)
        tick(context)
    }

    const val DONE = "com.menocost.app.DONE"
    const val LATER = "com.menocost.app.LATER"
}

/** The alarm, a restart of the phone, a change of its clock or zone, an update of the app, and the two buttons on a reminder. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as App
        val medicine = intent.getStringExtra("medicine")
        val due = intent.getStringExtra("due")?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val slot = intent.getIntExtra("slot", 0)
        when (intent.action) {
            Reminders.DONE -> app.store.records.medicine(medicine ?: return)?.let { m ->
                app.store.mark(m, due ?: return, slot, Planner.nextSpot(m, app.store.records.uses, livedToday()))
                Reminders.clear(app, m.id)
            }
            Reminders.LATER -> Reminders.putOff(app, medicine ?: return, due ?: return, slot)
            else -> Reminders.tick(app)
        }
    }
}
