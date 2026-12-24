package com.menocost.app

import java.time.LocalDate

/** What is due, which spot is next and how long the pack lasts. Pure functions of her records, the same rules as the iPhone app's
 *  Planner.swift; both are held by the same cases (PlannerTest). */
object Planner {
    enum class State { Due, Overdue, Done, Skipped }
    data class Item(val medicine: Medicine, val day: LocalDate, val slot: Int, val state: State, val use: Use? = null) {
        val time get() = medicine.times.getOrNull(slot) ?: TimeOfDay(9, 0)
        val isOpen get() = state == State.Due || state == State.Overdue
    }

    fun runs(m: Medicine, day: LocalDate) = day >= m.startedOn && (m.endedOn == null || day <= m.endedOn)
    fun uses(m: Medicine, all: List<Use>) = all.filter { it.medicine == m.id }.sortedBy { it.at }

    /** Whether the prescription asks for it on `day`. One counted in days goes by the day it was last used. */
    fun isDue(m: Medicine, day: LocalDate, all: List<Use>): Boolean {
        if (!runs(m, day)) return false
        return when (val s = m.schedule) {
            Schedule.Daily -> true
            is Schedule.Weekdays -> day.weekday in s.days
            is Schedule.MonthDays -> day.dayOfMonth in s.from..maxOf(s.from, s.through)
            is Schedule.Every -> {
                val last = uses(m, all).lastOrNull { it.due < day || it.on < day }
                val gap = (last?.on ?: m.startedOn).daysTo(day)
                (if (last == null) gap >= 0 else gap > 0) && gap % maxOf(1, s.days) == 0
            }
        }
    }

    fun nextDue(m: Medicine, after: LocalDate, all: List<Use>): LocalDate? {
        var d = after.plus(1)
        repeat(800) {
            if (m.endedOn != null && d > m.endedOn) return null
            if (isDue(m, d, all)) return d
            d = d.plus(1)
        }
        return null
    }

    /** The latest day it was due before `day`. */
    fun lastDue(m: Medicine, before: LocalDate, all: List<Use>): LocalDate? {
        var d = before.plus(-1)
        while (d >= m.startedOn && d.daysTo(before) <= 400) {
            if (isDue(m, d, all)) return d
            d = d.plus(-1)
        }
        return null
    }

    /** Worn until it is changed, or counted from its last use: it stays on the list until it is done. */
    fun keeps(m: Medicine) = m.schedule is Schedule.Every || m.form == Form.Patch || m.form == Form.Ring

    /** Today's list. A pill missed yesterday is gone: nobody takes yesterday's pill today. A patch or a ring missed on its day stays until
     *  it is changed, since the old one is still on. */
    fun items(day: LocalDate, r: Records): List<Item> {
        val out = mutableListOf<Item>()
        for (m in r.medicines.filter { runs(it, day) }) {
            val mine = uses(m, r.uses)
            if (keeps(m) && !isDue(m, day, mine)) {
                val missed = lastDue(m, day, mine)
                if (missed != null && mine.none { it.due >= missed || it.on >= missed }) { out += Item(m, missed, 0, State.Overdue); continue }
            }
            // Changed late or a little early today, on a day it was not due: it still shows as done today.
            val extra = mine.filter { it.on == day && it.due != day && (keeps(m) || it.due > day) }
            extra.forEach { out += Item(m, it.due, it.slot, if (it.skipped) State.Skipped else State.Done, it) }
            if (!isDue(m, day, mine) || (m.schedule is Schedule.Every && extra.isNotEmpty())) continue
            for (slot in m.times.indices) {
                val use = mine.lastOrNull { it.due == day && it.slot == slot }
                out += Item(m, day, slot, if (use == null) State.Due else if (use.skipped) State.Skipped else State.Done, use)
            }
        }
        return out.sortedWith(compareBy({ !it.isOpen }, { it.time }, { it.medicine.title }))
    }

    data class SpotChoice(val spot: String, val lastUsed: LocalDate?, val restedDays: Int?)

    /** Her spots, the one left alone longest first. A spot rests from the day the patch on it came off, which is the day the next went on. */
    fun spots(m: Medicine, all: List<Use>, today: LocalDate): List<SpotChoice> {
        val mine = uses(m, all).filterNot { it.skipped }
        return m.spots.map { s ->
            val i = mine.indexOfLast { it.spot == s }
            val freed = if (i < 0) null else mine.getOrNull(i + 1)?.on ?: today
            SpotChoice(s, mine.getOrNull(i)?.on, freed?.let { maxOf(0, it.daysTo(today)) })
        }.sortedWith(compareBy<SpotChoice> { it.restedDays != null }.thenByDescending { it.restedDays ?: 0 }.thenBy { it.lastUsed ?: LocalDate.MIN })
    }

    fun nextSpot(m: Medicine, all: List<Use>, today: LocalDate) = if (m.form.hasSpots) spots(m, all, today).firstOrNull()?.spot else null

    fun left(m: Medicine, all: List<Use>): Int? {
        val s = m.supply ?: return null
        return maxOf(0, s.units - all.count { it.medicine == m.id && !it.skipped && it.at > s.asOf } * s.perUse)
    }

    /** The last day the pack covers, walking the prescription forward from today: 8 patches changed twice a week last 28 days. */
    fun lastCovered(m: Medicine, all: List<Use>, today: LocalDate): LocalDate? {
        val s = m.supply ?: return null
        var have = left(m, all) ?: return null
        val mine = uses(m, all)
        var d = today
        var open = if (isDue(m, today, mine)) maxOf(0, m.times.size - mine.filter { it.due == today }.map { it.slot }.toSet().size) else 0
        var anchor = mine.lastOrNull()?.on ?: m.startedOn
        repeat(1200) {
            while (open > 0) {
                if (have < s.perUse) return d.plus(-1)
                have -= s.perUse
                open -= 1
                anchor = d
            }
            d = d.plus(1)
            if (m.endedOn != null && d > m.endedOn) return null
            val due = if (m.schedule is Schedule.Every) anchor.daysTo(d) >= m.schedule.days else isDue(m, d, mine)
            open = if (due) maxOf(1, m.times.size) else 0
        }
        return d
    }

    /** The day the phone says to refill. */
    fun refillOn(m: Medicine, all: List<Use>, today: LocalDate): LocalDate? {
        val s = m.supply ?: return null
        val last = lastCovered(m, all, today) ?: return null
        return last.plus(-s.warnDays).let { if (it < today) today else it }
    }

    fun low(r: Records, today: LocalDate) = r.medicines.filter { m -> m.supply != null && lastCovered(m, r.uses, today)?.let { today.daysTo(it) <= m.supply.warnDays } == true }

    data class Change(val first: Double, val last: Double)

    /** Hot flashes a day in the first two weeks she logged and in the last two, once the two do not overlap. A day without a record is not
     *  counted as a day without hot flashes. */
    fun change(days: List<SymptomDay>, today: LocalDate): Change? {
        val sorted = days.sortedBy { it.day }
        val start = sorted.firstOrNull()?.day ?: return null
        if (start.daysTo(today) < 27) return null
        val first = sorted.filter { start.daysTo(it.day) < 14 }
        val last = sorted.filter { it.day.daysTo(today) < 14 && it.day <= today }
        if (first.size < 5 || last.size < 5) return null
        return Change(first.map { it.hotFlashes }.average(), last.map { it.hotFlashes }.average())
    }

    data class Week(val from: LocalDate, val through: LocalDate, val logged: Int, val flashes: Double, val strong: Double, val sweats: Double, val bleeding: Int)

    /** Weeks back from today, oldest first, only those with a logged day. */
    fun weeks(days: List<SymptomDay>, today: LocalDate, span: Int = 90): List<Week> = (span / 7 * 7 downTo 7 step 7).mapNotNull { back ->
        val from = today.plus(1 - back)
        val through = today.plus(7 - back)
        val mine = days.filter { it.day in from..through }
        if (mine.isEmpty()) null
        else Week(from, through, mine.size, mine.map { it.hotFlashes }.average(), mine.map { it.moderate + it.severe }.average(), mine.map { it.nightSweats }.average(), mine.count { it.bleeding != Bleeding.None })
    }
}
