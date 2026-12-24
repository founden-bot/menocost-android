package com.menocost.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun MedicineScreen(model: Model, id: String) {
    val r = model.store.records
    val today = model.today
    val m = r.medicine(id)
    if (m == null) { Page("Medicine", back = model::back) { Soft("This medicine was deleted.") }; return }
    val uses = Planner.uses(m, r.uses).reversed()
    val items = Planner.items(today, r).filter { it.medicine.id == m.id }
    var deleting by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<Use?>(null) }
    Page(m.title, back = model::back, actions = { PlainButton("Edit") { model.open(Place.Edit(Draft(m, false, r.uses))) } }) {
        Card(gap = 10.dp) {
            Line("Schedule", m.schedule.words + if (m.times.isEmpty()) "" else " at " + listed(m.times.map { it.words }))
            val next = Planner.nextDue(m, today, r.uses)
            if (items.any { it.isOpen }) Line("Next", "Today") else if (next != null) Line("Next", next.short)
            Planner.nextSpot(m, r.uses, today)?.let { Line("Next spot", it) }
            Planner.left(m, r.uses)?.let { Line("Left", "$it ${m.form.unit(it)}") }
            m.payment?.let { Line("You pay", "${dollars(it.usd)} for ${it.days} days") }
            Line("Started", m.startedOn.long)
            m.endedOn?.let { Line("Stopped", it.long) }
        }
        val next = Planner.nextDue(m, today, r.uses)
        if (Planner.runs(m, today) && items.isEmpty() && next != null) QuietButton("${m.form.done} it today, early", Modifier.fillMaxWidth()) {
            model.store.mark(m, next, spot = Planner.nextSpot(m, r.uses, today))
        }
        if (uses.isNotEmpty()) {
            SectionTitle("History")
            Card(gap = 0.dp) {
                uses.take(60).forEachIndexed { i, u ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(u.on.short, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        Soft(if (u.skipped) "Skipped" else u.spot ?: clock(u.at))
                        IconButton({ removing = u }) { Icon(painterResource(R.drawable.ic_close), "Delete ${u.on.short}", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
        }
        if (m.form == Form.Patch) {
            SectionTitle("What the labels say")
            Card {
                val belly = CatalogMedicine.named(m.catalogId)?.bellyOnly == true
                Text("Clean, dry skin on the lower belly${if (belly) "" else " or the buttocks"}. Never the breasts, and not at the waistline, where clothes rub it off.")
                Text("It fell off? Put the same patch back on another spot. If it will not stick, use a new one and keep your usual days.")
                Text("Fold a used patch closed on itself, put it in a sturdy child-proof container, and put that in the trash.")
                PlainButton("From the patches' FDA labels. See the sources") { model.open(Place.Sources) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (m.endedOn == null) QuietButton("I stopped using it") { model.store.change { it.kept(m.copy(endedOn = today, reminds = false)) } }
            else QuietButton("Start again") { model.store.change { it.kept(m.copy(endedOn = null, reminds = true)) } }
            QuietButton("Delete", danger = true) { deleting = true }
        }
    }
    if (deleting) Ask("Delete ${m.name} and its history?", yes = "Delete", close = { deleting = false }) { model.delete(m) }
    removing?.let { u -> Ask("Delete ${u.on.short} from the history?", yes = "Delete", close = { removing = null }) { model.store.undo(u) } }
}

@Composable
private fun Line(name: String, words: String) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
    Text(name, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
    Text(words, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.End)
}

/** First which medicine, then how it is used. */
@Composable
fun AddScreen(model: Model) {
    var words by rememberSaveable { mutableStateOf("") }
    fun edit(m: Medicine) = model.open(Place.Edit(Draft(m, true, emptyList())))
    Page("Add a medicine", back = model::back) {
        Field("Name on the box", words) { words = it }
        CatalogMedicine.GROUPS.forEach { (id, name) ->
            val items = CatalogMedicine.all.filter { it.group == id && "${it.name} ${it.form.label}".contains(words.trim(), ignoreCase = true) }
            if (items.isNotEmpty()) {
                SectionTitle(name)
                Rows(items) { c -> OpenRow(c.form.icon, c.name) { edit(c.fresh(model.today)) } }
            }
        }
        Card(onClick = { edit(Medicine(name = words.trim(), form = Form.Tablet, schedule = Schedule.Daily, startedOn = model.today)) }) {
            Text(if (words.isBlank()) "Another medicine" else "Add \u201C${words.trim()}\u201D", style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
fun EditScreen(model: Model, d: Draft) {
    var settingTime by remember { mutableStateOf<Int?>(null) }
    var settingDay by remember { mutableStateOf(false) }
    val title = if (!d.isNew) "Edit ${d.original.name}" else d.original.name.ifEmpty { "New medicine" }
    Page(title, back = model::back, actions = { MainButton("Save", Modifier.padding(end = 12.dp), enabled = d.valid) { model.save(d) } }) {
        Card {
            val doses = d.catalog?.doses.orEmpty()
            if (d.catalog == null) {
                Field("Name", d.name) { d.name = it }
                Field("Strength, as on the box", d.strength) { d.strength = it }
                Choice("Form", d.form.label, Form.entries.map { it to it.label }) { d.form = it }
            } else if (doses.isNotEmpty()) {
                Choice("Strength", d.strength.ifEmpty { "Choose" }, doses.map { it to it.label }) { d.strength = it.label; d.amounts = it.amounts }
                if (doses.size > 1) Note("As printed on your box. Your prescriber decides it.")
            } else Field("Strength, as on the box", d.strength) { d.strength = it }
        }
        SectionTitle("When")
        Card {
            Choice("Repeats", d.kind.words, Draft.Kind.entries.map { it to it.words }) { d.kind = it }
            when (d.kind) {
                Draft.Kind.Daily -> {}
                Draft.Kind.Weekdays -> WeekdayPicker(d.weekdays) { d.weekdays = it }
                Draft.Kind.Every -> Counter("Days between", d.everyDays, range = 2..180) { d.everyDays = it }
                Draft.Kind.Month -> {
                    Counter("From day", d.fromDay, range = 1..28) { d.fromDay = it; d.throughDay = maxOf(d.throughDay, it) }
                    Counter("Through day", d.throughDay, range = d.fromDay..31) { d.throughDay = it }
                }
            }
            val times = if (d.kind == Draft.Kind.Daily) d.times else d.times.take(1)
            times.forEachIndexed { i, time -> Setting(if (times.size == 1) "Time" else "Time ${i + 1}", time.words) { settingTime = i } }
            if (d.kind == Draft.Kind.Daily) Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                if (times.size < 4) PlainButton("Add another time") { d.times = d.times + TimeOfDay(21, 0) }
                if (times.size > 1) PlainButton("Remove the last") { d.times = d.times.dropLast(1) }
            }
            Setting(if (d.isNew) "First day" else "Started", d.startedOn.long) { settingDay = true }
            SwitchRow("Remind me", d.reminds) { d.reminds = it }
        }
        if (d.form.hasSpots) {
            SectionTitle("Spots, in turn")
            Card {
                d.spots.forEachIndexed { i, spot ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Field("Spot ${i + 1}", spot, Modifier.weight(1f)) { words -> d.spots = d.spots.mapIndexed { n, s -> if (n == i) words else s } }
                        IconButton({ d.spots = d.spots.filterIndexed { n, _ -> n != i } }) { Icon(painterResource(R.drawable.ic_close), "Remove spot ${i + 1}") }
                    }
                }
                PlainButton("Add a spot") { d.spots = d.spots + "" }
                Note("The labels ask for a new spot each time and at least a week before one is used again.")
            }
        }
        SectionTitle("Refills")
        Card {
            SwitchRow("Count what I have left", d.counts) { d.counts = it }
            if (d.counts) {
                Counter(d.form.unit(2).replaceFirstChar { it.uppercase() } + " left", d.left, range = 0..400) { d.left = it }
                Counter("Used each time", d.perUse, range = 1..10) { d.perUse = it }
                Counter("Days of warning", d.warnDays, range = 1..30) { d.warnDays = it }
            }
        }
        SectionTitle("Price")
        Card {
            Field("What you pay", d.pays, number = true, prefix = "$") { d.pays = it }
            if (d.pays.isNotBlank()) Counter("For how many days", d.paysDays, range = 1..365) { d.paysDays = it }
            Note("Stays on this phone. Refills compares it with today's cash prices.")
        }
    }
    settingTime?.let { i ->
        TimeDialog(d.times.getOrElse(i) { TimeOfDay(9, 0) }, close = { settingTime = null }) { time -> d.times = d.times.mapIndexed { n, t -> if (n == i) time else t } }
    }
    if (settingDay) DayDialog(d.startedOn, close = { settingDay = false }) { d.startedOn = it }
}

@Composable
private fun DialogButton(words: String, act: () -> Unit) = TextButton(act, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)) { Text(words) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(time: TimeOfDay, close: () -> Unit, set: (TimeOfDay) -> Unit) {
    val state = rememberTimePickerState(time.hour, time.minute, is24Hour = false)
    AlertDialog(
        onDismissRequest = close, text = { TimePicker(state) },
        confirmButton = { DialogButton("Set") { set(TimeOfDay(state.hour, state.minute)); close() } }, dismissButton = { DialogButton("Cancel", close) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayDialog(day: LocalDate, close: () -> Unit, set: (LocalDate) -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    DatePickerDialog(
        onDismissRequest = close,
        confirmButton = { DialogButton("Set") { state.selectedDateMillis?.let { set(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }; close() } },
        dismissButton = { DialogButton("Cancel", close) },
    ) { DatePicker(state) }
}
