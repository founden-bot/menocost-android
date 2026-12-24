package com.menocost.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import java.time.LocalDate

@Composable
fun RefillsScreen(model: Model) {
    val r = model.store.records
    val today = model.today
    val running = r.medicines.filter { Planner.runs(it, today) || it.startedOn > today }
    LaunchedEffect(Unit) { model.refresh() }
    Page("Refills") {
        if (running.isEmpty()) Card {
            Heading("See what a refill costs today")
            Soft("Add your medicine and its strength, and this page shows which packs a US pharmacy ships today and at what cash price.")
            MainButton("Add a medicine") { model.open(Place.Add) }
        }
        running.forEach { m -> key(m.id) { RefillCard(model, m) } }
        val feed = model.feed
        if (feed != null) {
            if (running.isNotEmpty()) Note("Cash prices without insurance, read ${feed.readOn.beside(today)}. A pack listed here has your strength and is ${if (running.any { it.form == Form.Patch }) "changed as often as yours" else "taken the same way"}; your pharmacist can say whether your prescription may be filled with it.")
        } else if (model.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        else if (model.failed) Card {
            Heading("Prices could not be loaded")
            Soft("Check your connection. Everything else works without one.")
            QuietButton("Try again") { model.refresh(force = true) }
        }
    }
}

@Composable
private fun RefillCard(model: Model, m: Medicine) {
    val r = model.store.records
    val today = model.today
    val context = LocalContext.current
    val feed = model.feed
    val rows = feed?.matches(m).orEmpty()
    val treatment = feed?.treatment(m)
    val known = CatalogMedicine.named(m.catalogId)
    var all by rememberSaveable { mutableStateOf(false) }
    var refilling by rememberSaveable { mutableStateOf(false) }
    fun edit() = model.open(Place.Edit(Draft(m, false, r.uses)))
    Card {
        Column {
            Heading(m.title)
            Soft(supply(m, r, today))
        }
        if (m.supply == null) QuietButton("Count what I have left") { edit() } else QuietButton("I got a refill") { refilling = true }
        if (rows.isNotEmpty()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Pack(rows[0], feed!!.shippingUsd, m.payment, today)
            if (all) rows.drop(1).forEach { Pack(it, feed.shippingUsd, null, today) }
            else if (rows.size > 1) PlainButton("${rows.size - 1} more ${if (rows.size == 2) "pack" else "packs"} in your strength") { all = true }
        }
        treatment?.approvedOnline?.let {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column {
                Text("No prescription, or time to compare?", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Soft("Online clinics start at ${dollars(it.usdPer30Days)} for 30 days, medicine included.")
            }
        }
        (treatment?.approvedPath ?: known?.brandPath)?.let { path ->
            MainButton("Compare all prices", Modifier.fillMaxWidth()) { context.browse(Site.page(path, "refill")) }
        }
        if (m.payment == null && rows.isNotEmpty()) PlainButton("Add what I pay, to compare") { edit() }
    }
    if (refilling) {
        var count by rememberSaveable { mutableIntStateOf(m.usualPack) }
        AlertDialog(
            onDismissRequest = { refilling = false }, title = { Text("How many are in the new pack?") },
            text = { Counter(m.form.unit(2).replaceFirstChar { it.uppercase() }, count, range = 1..400) { count = it } },
            confirmButton = { MainButton("Add to what I have") { model.store.change { it.refilled(m, count, System.currentTimeMillis()) }; refilling = false } },
            dismissButton = { PlainButton("Cancel") { refilling = false } },
        )
    }
}

private fun supply(m: Medicine, r: Records, today: LocalDate): String {
    val left = Planner.left(m, r.uses) ?: return m.schedule.words
    if (left == 0) return "None left"
    val count = "$left ${m.form.unit(left)} left"
    val last = Planner.lastCovered(m, r.uses, today) ?: return count
    return "$count, " + if (last < today) "not enough for today" else "through ${last.short}"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Pack(row: RefillFeed.Row, shipping: Double, payment: Payment?, today: LocalDate) = Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(4.dp)) {
    // One line where it fits, one under the other at the largest text sizes.
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, fontSize = MaterialTheme.typography.titleLarge.fontSize)) { append(dollars(row.usd)) }
            withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)) { append(" for ${row.pack}") }
        })
        Text(if (row.inStock) "In stock" else "Out of stock", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = if (row.inStock) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Soft("${row.name} ${row.strength} at Mark Cuban Cost Plus Drugs, plus ${dollars(shipping)} shipping")
    if (!row.inStock && row.since != null) Soft("Out since ${row.since.beside(today)}.")
    savings(row, shipping, payment)?.let { Text(it, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium) }
}

/** What she pays now beside this pack, both for 30 days and with its shipping. Nothing within a dollar. */
fun savings(row: RefillFeed.Row, shipping: Double, payment: Payment?): String? {
    if (!row.inStock || payment == null || row.packDays == null) return null
    val saved = payment.per30Days - (row.usd + shipping) / row.packDays * 30
    return if (saved >= 1) "About ${dollars(Math.rint(saved))} less than you pay for 30 days, shipping included."
    else if (saved <= -1) "You already pay about ${dollars(Math.rint(-saved))} less for 30 days." else null
}
