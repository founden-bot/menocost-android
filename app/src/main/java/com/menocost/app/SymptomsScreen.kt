package com.menocost.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.util.Locale

@Composable
fun SymptomsScreen(model: Model) {
    var history by rememberSaveable { mutableStateOf(false) }
    Page("Symptoms") {
        Segments(listOf(false to "Log", true to "History"), history) { history = it }
        if (history) History(model) else Log(model)
    }
}

@Composable
private fun Log(model: Model) {
    val r = model.store.records
    val today = model.today
    var back by rememberSaveable { mutableIntStateOf(0) }
    val day = today.plus(-back)
    val s = r.on(day)
    fun keep(next: SymptomDay) = model.store.change { it.kept(next) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton({ back += 1 }) { Icon(painterResource(R.drawable.ic_previous), "Day before") }
        Text(when (back) { 0 -> "Today"; 1 -> "Yesterday"; else -> day.short }, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        IconButton({ back -= 1 }, enabled = back > 0) { Icon(painterResource(R.drawable.ic_next), "Day after") }
    }
    Card {
        Heading("Hot flashes")
        Counter("Mild", s.mild, "Heat without sweating") { keep(s.copy(mild = it)) }
        Counter("Moderate", s.moderate, "Sweating, and you can carry on") { keep(s.copy(moderate = it)) }
        Counter("Severe", s.severe, "Sweating that makes you stop") { keep(s.copy(severe = it)) }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Counter("Night sweats", s.nightSweats) { keep(s.copy(nightSweats = it)) }
    }
    Card(gap = 4.dp) {
        Heading("Everything else")
        Note("First dot mild, second moderate, third severe.")
        Symptom.entries.forEach { symptom -> LevelRow(symptom, s.level(symptom)) { keep(s.with(symptom, it)) } }
    }
    Card {
        Heading("Bleeding")
        Segments(Bleeding.entries.map { it to it.label }, s.bleeding) { keep(s.copy(bleeding = it)) }
        if (s.bleeding != Bleeding.None && r.preferences.pastMenopause) Text("Any bleeding after 12 months without a period is a reason to call your doctor.")
        else if (s.bleeding == Bleeding.Heavy) Text("Very heavy bleeding, or a period that lasts more than a week, is a reason to call your doctor.")
        SwitchRow("My last period was over 12 months ago", r.preferences.pastMenopause) { on -> model.store.prefer { it.copy(pastMenopause = on) } }
    }
    Card {
        Heading("Note")
        Field("A bad night, a stressful week, a new dose", s.note, lines = 6) { keep(s.copy(note = it)) }
    }
    if (r.days.any { it.day == day }) PlainButton("Clear this day", Modifier.fillMaxWidth()) { model.store.change { it.copy(days = it.days.filterNot { d -> d.day == day }) } }
    else QuietButton("No symptoms", Modifier.fillMaxWidth()) { keep(s) }
}

private fun figure(n: Double) = String.format(Locale.US, "%.1f", n).removeSuffix(".0")

@Composable
private fun History(model: Model) {
    val r = model.store.records
    val today = model.today
    var span by rememberSaveable { mutableIntStateOf(30) }
    val from = today.plus(1 - span)
    val days = r.days.filter { it.day >= from && it.day <= today }
    Segments(listOf(30 to "30 days", 90 to "90 days", 365 to "1 year"), span) { span = it }
    if (days.isEmpty()) {
        Card(gap = 2.dp) {
            Heading("Nothing logged in this period")
            Soft("Two to four weeks of short daily notes is enough to show a pattern at a visit.")
        }
        return
    }
    Planner.change(r.days, today)?.let { c ->
        Card {
            Soft("Hot flashes a day")
            Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                listOf(c.first to "in your first two weeks", c.last to "in the last two weeks").forEach { (n, words) ->
                    Column(Modifier.weight(1f)) {
                        Text(figure(n), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.SemiBold)
                        Note(words)
                    }
                }
            }
        }
    }
    // Two medicines started on one day share its line.
    val starts = r.medicines.filter { it.startedOn >= from && it.startedOn <= today }.groupBy { it.startedOn }.map { (day, all) -> day to all.joinToString(", ") { it.name } }
    Card {
        Heading("Hot flashes")
        HotFlashChart(days, starts, from, today)
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            listOf("Mild" to 0.3f, "Moderate" to 0.62f, "Severe" to 1f).forEach { (name, depth) ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(9.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = depth)))
                    Note(name)
                }
            }
        }
        if (starts.isNotEmpty()) Note("Lines mark the day a medicine started.")
    }
    Card {
        Heading("Days with each symptom")
        Soft("Out of ${days.size} ${if (days.size == 1) "day" else "days"} you logged.")
        val felt = (listOf("Night sweats" to days.count { it.nightSweats > 0 }) + Symptom.entries.map { s -> s.label to days.count { it.level(s) > 0 } } + ("Bleeding" to days.count { it.bleeding != Bleeding.None }))
            .filter { it.second > 0 }.sortedByDescending { it.second }
        if (felt.isEmpty()) Soft("None logged.")
        felt.forEach { (name, n) ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row { Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge); Soft("$n") }
                Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)) {
                    Box(Modifier.fillMaxWidth(n.toFloat() / days.size).height(6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                }
            }
        }
    }
}

/** One bar a day, mild at the foot and severe on top. A day without a record has no bar. */
@Composable
private fun HotFlashChart(days: List<SymptomDay>, starts: List<Pair<LocalDate, String>>, from: LocalDate, today: LocalDate) {
    val plum = MaterialTheme.colorScheme.primary
    val soft = MaterialTheme.colorScheme.onSurfaceVariant
    val line = MaterialTheme.colorScheme.outlineVariant
    val small = MaterialTheme.typography.labelSmall.copy(color = soft)
    val measurer = rememberTextMeasurer()
    val most = days.maxOf { it.hotFlashes }
    val step = listOf(1, 2, 5, 10, 20, 50).first { it * 4 >= most || it == 50 }
    val top = maxOf(step, (most + step - 1) / step * step)
    val said = "Hot flashes a day from ${from.short} to ${today.short}: ${figure(days.map { it.hotFlashes }.average())} on average, $most at most."
    Canvas(Modifier.fillMaxWidth().height(210.dp).padding(top = 4.dp).semantics { contentDescription = said }) {
        val left = 24.dp.toPx()
        // The words grow with the phone's own text size, and the chart makes room for them.
        val words = measurer.measure("0", small).size.height
        val head = if (starts.isEmpty()) words / 2f + 1.dp.toPx() else words * 1.5f + 2.dp.toPx()
        val foot = size.height - words - 6.dp.toPx()
        val count = from.daysTo(today) + 1
        val slot = (size.width - left) / count
        fun y(n: Int) = foot - (foot - head) * n / top
        for (n in 0..top step step) {
            drawLine(line, Offset(left, y(n)), Offset(size.width, y(n)), 1.dp.toPx())
            val t = measurer.measure("$n", small)
            drawText(t, topLeft = Offset(left - t.size.width - 6.dp.toPx(), y(n) - t.size.height / 2))
        }
        val wide = (slot * 0.72f).coerceAtLeast(1f)
        days.forEach { d ->
            val x = left + slot * from.daysTo(d.day) + (slot - wide) / 2
            var below = 0
            listOf(d.mild to 0.3f, d.moderate to 0.62f, d.severe to 1f).forEach { (n, depth) ->
                if (n > 0) drawRect(plum.copy(alpha = depth), Offset(x, y(below + n)), Size(wide, y(below) - y(below + n)))
                below += n
            }
        }
        starts.forEach { (day, names) ->
            val x = left + slot * from.daysTo(day)
            drawLine(soft, Offset(x, head), Offset(x, foot), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())))
            val t = measurer.measure(names, small, maxLines = 1)
            drawText(t, topLeft = Offset(x.coerceIn(left, maxOf(left, size.width - t.size.width)), 0f))
        }
        listOf(0, count / 2, count - 1).forEach { i ->
            val t = measurer.measure(from.plus(i).format(java.time.format.DateTimeFormatter.ofPattern("MMM d", Locale.US)), small)
            drawText(t, topLeft = Offset((left + slot * i + slot / 2 - t.size.width / 2).coerceIn(left, size.width - t.size.width), foot + 5.dp.toPx()))
        }
    }
}
