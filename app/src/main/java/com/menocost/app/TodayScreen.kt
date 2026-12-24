package com.menocost.app

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.google.android.play.core.review.ReviewManagerFactory
import java.time.LocalDate

@Composable
fun TodayScreen(model: Model) {
    val r = model.store.records
    val today = model.today
    val activity = LocalActivity.current
    val items = Planner.items(today, r)
    Page(today.short, actions = { IconButton({ model.open(Place.Add) }) { Icon(painterResource(R.drawable.ic_add), "Add a medicine") } }) {
        if (r.medicines.isEmpty()) {
            Card {
                Heading("Add your patch, pill or gel")
                Soft("You get a reminder on each day it is due, and a warning before you run out.")
                MainButton("Add a medicine") { model.open(Place.Add) }
            }
        } else {
            if (model.allowed != true && r.medicines.any { it.reminds }) Card {
                if (model.allowed == false) {
                    Heading("Reminders are off for this app")
                    Soft("Android is not letting MenoCost send notifications, so nothing will ring.")
                    QuietButton("Open Settings") { activity?.openNotificationSettings() }
                } else {
                    Heading("Reminders are not on yet")
                    Soft("Your records are here, and this phone still has to be allowed to remind you.")
                    QuietButton("Allow reminders") { model.ask() }
                }
            }
            if (items.isEmpty()) Card(gap = 2.dp) {
                Heading("Nothing due today")
                r.medicines.mapNotNull { m -> Planner.nextDue(m, today, r.uses)?.let { m to it } }.minByOrNull { it.second }
                    ?.let { (m, day) -> Soft("Next: ${m.title}, ${day.beside(today)}.") }
            }
            items.forEach { item ->
                key(item.medicine.id, item.day, item.slot) {
                    DueCard(model, item) {
                        // Google decides whether it shows its rating card; nothing here waits for it.
                        if (activity != null && model.mayAskForRating()) ReviewManagerFactory.create(activity).run { requestReviewFlow().addOnSuccessListener { launchReviewFlow(activity, it) } }
                    }
                }
            }
            val low = Planner.low(r, today)
            if (low.isNotEmpty()) Card {
                low.forEach { m ->
                    val left = Planner.left(m, r.uses) ?: 0
                    val last = Planner.lastCovered(m, r.uses, today) ?: today
                    Column {
                        Heading(if (left == 0) "${m.name}: none left" else "${m.name}: $left ${m.form.unit(left)} left")
                        if (left > 0) Soft(if (last < today) "Not enough for today." else "Lasts through ${last.short}.")
                    }
                }
                QuietButton("See refill prices and stock") { model.show(Tab.Refills) }
            }
        }
        val logged = r.days.firstOrNull { it.day == today }
        Card(onClick = { model.show(Tab.Symptoms) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Heading(if (logged == null) "How is today?" else "Logged today")
                    Soft(logged?.let(::summary) ?: "Hot flashes, sleep, mood: about 20 seconds.")
                }
                Icon(painterResource(R.drawable.ic_next), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (r.medicines.isNotEmpty()) {
            SectionTitle("Your medicines")
            Rows(r.medicines) { m -> OpenRow(m.form.icon, m.title, detail(m, r, today)) { model.open(Place.Shown(m.id)) } }
        }
    }
}

fun summary(s: SymptomDay): String {
    val felt = Symptom.entries.filter { s.level(it) > 0 }
    return listOfNotNull(
        "${s.hotFlashes} hot ${if (s.hotFlashes == 1) "flash" else "flashes"}",
        if (s.nightSweats > 0) "${s.nightSweats} night ${if (s.nightSweats == 1) "sweat" else "sweats"}" else null,
        if (felt.isEmpty()) null else if (felt.size == 1) felt[0].label.lowercase() else "${felt.size} other symptoms",
    ).joinToString(", ")
}

private fun detail(m: Medicine, r: Records, today: LocalDate): String {
    if (m.endedOn != null && m.endedOn < today) return "Stopped ${m.endedOn.beside(today)}"
    if (m.schedule == Schedule.Daily) return m.schedule.words
    // One still waiting today has its card above, so naming its next day here would read as if today's were done.
    val waits = Planner.items(today, r).any { it.medicine.id == m.id && it.isOpen }
    return listOfNotNull(m.schedule.words, if (waits) null else Planner.nextDue(m, today, r.uses)?.let { "next ${it.beside(today)}" }).joinToString(", ")
}

@Composable
private fun DueCard(model: Model, item: Planner.Item, marked: () -> Unit) {
    val m = item.medicine
    val today = model.today
    val touch = LocalHapticFeedback.current
    val spots = if (m.form.hasSpots) Planner.spots(m, model.store.records.uses, today) else emptyList()
    var picked by remember { mutableStateOf<String?>(null) }
    val spot = spots.firstOrNull { it.spot == picked } ?: spots.firstOrNull()
    Card {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(when (item.state) { Planner.State.Done -> R.drawable.ic_done; Planner.State.Skipped -> R.drawable.ic_skipped; else -> m.form.icon }), null, Modifier.size(26.dp))
            Column(Modifier.weight(1f)) {
                Heading(m.title)
                Soft(when (item.state) {
                    Planner.State.Due -> "Due today at ${item.time.words}"
                    Planner.State.Overdue -> "Due since ${item.day.beside(today)}"
                    Planner.State.Done -> listOfNotNull("${m.form.done} at ${clock(item.use!!.at)}", item.use.spot?.lowercase()).joinToString(", ")
                    Planner.State.Skipped -> "Skipped"
                })
            }
            if (item.use != null) PlainButton("Undo") { model.store.undo(item.use) }
        }
        if (item.isOpen) {
            if (spot != null) {
                Choice("Next spot", spot.spot, spots.map { s -> s.spot to (s.restedDays?.let { if (it < 7) "${s.spot} (used this week)" else "${s.spot} ($it days ago)" } ?: s.spot) }) { picked = it }
                if (spot.restedDays != null && spot.restedDays < 7) {
                    Note("Used until ${today.plus(-spot.restedDays).beside(today)}. The labels ask for at least a week before a spot is used again.")
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MainButton(m.form.done, Modifier.weight(1f)) { touch.performHapticFeedback(HapticFeedbackType.Confirm); model.mark(item, spot?.spot); marked() }
                QuietButton("Skip") { model.mark(item, null, skipped = true) }
            }
            if (item.state == Planner.State.Overdue && m.form == Form.Patch) Note("The labels say to put on a new patch as soon as possible, then keep your usual days.")
        }
    }
}
