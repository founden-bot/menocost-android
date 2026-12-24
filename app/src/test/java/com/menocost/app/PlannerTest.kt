package com.menocost.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

private fun day(s: String): LocalDate = LocalDate.parse(s)
private val zone: ZoneId = ZoneId.systemDefault()
private fun LocalDate.at(hour: Int, minute: Int = 0) = atTime(LocalTime.of(hour, minute)).atZone(zone).toInstant().toEpochMilli()
private fun resource(name: String) = PlannerTest::class.java.classLoader!!.getResource(name)!!.readText()

/** The same cases as the iPhone app's PlannerTests.swift. */
class PlannerTest {
    // Thursday, December 24, 2026.
    private val today = day("2026-12-24")
    private val nine = TimeOfDay(9, 0)

    private fun patch(days: Set<Int> = setOf(2, 5), started: String = "2026-12-01") =
        Medicine(catalogId = "vivelle-dot", name = "Vivelle-Dot", strength = "0.05 mg", amounts = listOf(0.05), form = Form.Patch, schedule = Schedule.Weekdays(days), times = listOf(nine), startedOn = day(started), spots = Medicine.PATCH_SPOTS)
    private fun pill(s: Schedule = Schedule.Daily, times: Int = 1, started: String = "2026-12-01") =
        Medicine(catalogId = "progesterone", name = "Progesterone capsules", strength = "100 mg", amounts = listOf(100.0), form = Form.Capsule, schedule = s, times = List(times) { nine }, startedOn = day(started))
    private fun use(m: Medicine, due: String, at: String = due, spot: String? = null, skipped: Boolean = false, slot: Int = 0) =
        Use(medicine = m.id, due = day(due), slot = slot, at = day(at).at(9), skipped = skipped, spot = spot)
    private fun records(m: Medicine, uses: List<Use> = emptyList()) = Records(medicines = listOf(m), uses = uses)

    @Test fun daysCountAcrossTheClockChangeAndTheYear() {
        assertEquals(2, day("2026-10-31").daysTo(day("2026-11-02")))
        assertEquals(day("2027-01-01"), day("2026-12-31").plus(1))
        assertEquals(5, today.weekday)
        assertEquals("tomorrow", today.plus(1).beside(today))
        assertEquals("Monday", today.plus(4).beside(today))
        assertEquals("Dec 17", today.plus(-7).beside(today))
    }

    @Test fun aPatchIsDueOnItsTwoDays() {
        val m = patch()
        assertTrue(Planner.isDue(m, today, emptyList()))
        assertFalse(Planner.isDue(m, today.plus(1), emptyList()))
        assertEquals(day("2026-12-28"), Planner.nextDue(m, today, emptyList()))
        assertFalse(Planner.isDue(patch(started = "2026-12-25"), today, emptyList()))
        assertEquals("Mon and Thu", m.schedule.words)
        assertEquals("Every Monday", Schedule.Weekdays(setOf(2)).words)
        assertEquals("Sun, Tue, and Thu", Schedule.Weekdays(setOf(1, 3, 5)).words)
    }

    @Test fun aMissedPatchStaysUntilItIsChangedAndTheUsualDaysAreKept() {
        val m = patch(setOf(2)) // Mondays
        val r = records(m, listOf(use(m, "2026-12-14")))
        val open = Planner.items(today, r)
        assertEquals(listOf(Planner.State.Overdue), open.map { it.state })
        assertEquals(day("2026-12-21"), open.first().day)
        val after = r.copy(uses = r.uses + use(m, "2026-12-21", at = "2026-12-24"))
        assertEquals(listOf(false), Planner.items(today, after).map { it.isOpen })
        assertEquals(0, Planner.items(today.plus(1), after).size)
        assertEquals(day("2026-12-28"), Planner.nextDue(m, today, after.uses))
    }

    @Test fun aMissedPillIsNotPutOnTodaysList() {
        val items = Planner.items(today, records(pill()))
        assertEquals(listOf(today), items.map { it.day })
        assertEquals(listOf(Planner.State.Due), items.map { it.state })
    }

    @Test fun aPatchChangedADayEarlyIsNotAskedForAgain() {
        val m = patch()
        val r = records(m, listOf(use(m, "2026-12-28", at = "2026-12-27")))
        assertFalse(Planner.items(day("2026-12-28"), r).any { it.isOpen })
        assertEquals(day("2026-12-31"), Planner.nextDue(m, day("2026-12-28"), r.uses))
    }

    @Test fun aPillTakenAfterMidnightIsLastNights() {
        val late = day("2026-12-25").at(0, 30)
        assertEquals(today, lived(late))
        assertEquals(day("2026-12-25"), lived(day("2026-12-25").at(3)))
        val m = pill()
        val r = records(m, listOf(Use(medicine = m.id, due = today, at = late)))
        assertFalse(Planner.items(today, r).any { it.isOpen })
        assertEquals(listOf(Planner.State.Due), Planner.items(today.plus(1), r).map { it.state })
    }

    @Test fun twiceADayHasTwoItems() {
        val m = pill(times = 2)
        assertEquals(listOf(0), Planner.items(today, records(m, listOf(use(m, "2026-12-24", slot = 1)))).filter { it.isOpen }.map { it.slot })
    }

    @Test fun aRingCountsFromTheDayItWasChanged() {
        val ring = pill(Schedule.Every(90), started = "2026-09-01").copy(form = Form.Ring)
        assertTrue(Planner.isDue(ring, day("2026-09-01"), emptyList()))
        val uses = listOf(use(ring, "2026-09-01", at = "2026-09-04"))
        assertEquals(day("2026-12-03"), Planner.nextDue(ring, day("2026-09-04"), uses))
        assertEquals(listOf(Planner.State.Overdue), Planner.items(today, records(ring, uses)).map { it.state })
        val changed = uses + use(ring, "2026-12-03", at = "2026-12-24")
        assertFalse(Planner.items(today, records(ring, changed)).any { it.isOpen })
        assertEquals(today.plus(90), Planner.nextDue(ring, today, changed))
    }

    @Test fun daysOfTheMonth() {
        val m = pill(Schedule.MonthDays(1, 12))
        assertFalse(Planner.isDue(m, today, emptyList()))
        assertEquals(day("2027-01-01"), Planner.nextDue(m, today, emptyList()))
        assertFalse(Planner.isDue(m, day("2027-01-13"), emptyList()))
    }

    @Test fun aStoppedMedicineIsNotDue() {
        val m = patch().copy(endedOn = day("2026-12-20"))
        assertTrue(Planner.items(today, records(m)).isEmpty())
        assertNull(Planner.nextDue(m, today, emptyList()))
    }

    @Test fun spotsTurnAndRestAWeek() {
        val m = patch(started = "2026-11-02")
        val s = Medicine.PATCH_SPOTS
        assertEquals(s[0], Planner.nextSpot(m, emptyList(), today))
        val uses = listOf(use(m, "2026-12-14", spot = s[0]), use(m, "2026-12-17", spot = s[1]), use(m, "2026-12-21", spot = s[2]))
        assertEquals(s[3], Planner.nextSpot(m, uses, today))
        val on28 = Planner.spots(m, uses + use(m, "2026-12-24", spot = s[3]), day("2026-12-28"))
        assertEquals(s[0], on28.first().spot)
        assertEquals("free since the next patch went on, on the 17th", 11, on28.first().restedDays)
        // The usual twice-weekly round of four spots always leaves a week.
        val log = mutableListOf<Use>()
        var d = day("2026-11-02")
        repeat(24) {
            if (Planner.isDue(m, d, log)) {
                val choice = Planner.spots(m, log, d)[0]
                choice.restedDays?.let { rest -> assertTrue(rest >= 7) }
                log += use(m, d.toString(), spot = choice.spot)
            }
            d = d.plus(1)
        }
        assertEquals(4, log.mapNotNull { it.spot }.toSet().size)
    }

    @Test fun aSkippedChangeUsesNoSpotAndNoPatch() {
        val m = patch().copy(supply = Supply(8, day("2026-12-20").at(9)))
        val uses = listOf(use(m, "2026-12-21", skipped = true))
        assertEquals(8, Planner.left(m, uses))
        assertEquals(Medicine.PATCH_SPOTS[0], Planner.nextSpot(m, uses, today))
    }

    @Test fun aBoxOfEightPatchesLastsFourWeeks() {
        val m = patch().copy(supply = Supply(8, today.at(0)))
        // Changes on Dec 24, 28, 31, Jan 4, 7, 11, 14, 18; the ninth is due on the 21st.
        assertEquals(day("2027-01-20"), Planner.lastCovered(m, emptyList(), today))
        assertEquals(day("2027-01-13"), Planner.refillOn(m, emptyList(), today))
        val worn = listOf(use(m, "2026-12-24"))
        assertEquals(7, Planner.left(m, worn))
        assertEquals("marking it done does not move the date", day("2027-01-20"), Planner.lastCovered(m, worn, today))
    }

    @Test fun supplyOfAPillTwiceADayAndTwoAtATime() {
        val m = pill(times = 2).copy(supply = Supply(30, today.at(0)))
        assertEquals(today.plus(14), Planner.lastCovered(m, emptyList(), today))
        assertEquals("28 used in 7 days, 2 left over", today.plus(6), Planner.lastCovered(m.copy(supply = m.supply!!.copy(perUse = 2)), emptyList(), today))
        assertEquals(today.plus(-1), Planner.lastCovered(m.copy(supply = m.supply.copy(units = 0)), emptyList(), today))
    }

    @Test fun aRingInTheDrawerCoversNinetyDays() {
        val ring = pill(Schedule.Every(90), started = "2026-12-24").copy(form = Form.Ring, supply = Supply(1, today.at(0)))
        assertEquals(today.plus(89), Planner.lastCovered(ring, emptyList(), today))
    }

    @Test fun theChangeInHotFlashesNeedsFourWeeksAndCountsOnlyLoggedDays() {
        val first = (0 until 14).map { SymptomDay(day("2026-11-20").plus(it), moderate = 6) }
        val last = (0 until 14 step 2).map { SymptomDay(today.plus(-it), mild = 2) }
        assertEquals(Planner.Change(6.0, 2.0), Planner.change(first + last, today))
        assertNull(Planner.change(last, today))
        val weeks = Planner.weeks((0 until 40).map { SymptomDay(today.plus(-it), moderate = if (it > 20) 6 else 2) }, today)
        assertEquals(6, weeks.size)
        assertEquals(2.0, weeks.last().flashes, 0.0)
    }
}

class RemindersTest {
    private val today = day("2026-12-24")
    private val patch = Medicine(catalogId = "vivelle-dot", name = "Vivelle-Dot", strength = "0.05 mg", form = Form.Patch, schedule = Schedule.Weekdays(setOf(2, 5)), startedOn = today, spots = Medicine.PATCH_SPOTS, supply = Supply(8, today.at(0)))
    private val pill = Medicine(catalogId = "progesterone", name = "Progesterone capsules", strength = "100 mg", form = Form.Capsule, schedule = Schedule.Daily, times = listOf(TimeOfDay(21, 0)), startedOn = today)

    @Test fun theNextRemindersFollowHerRecords() {
        val r = Records(medicines = listOf(patch, pill))
        val now = today.at(8)
        val plan = Reminders.plan(r, now)
        assertEquals("Change your patch", plan[0].title)
        assertEquals("Vivelle-Dot 0.05 mg. Next spot: lower belly, left", plan[0].body)
        assertEquals(today.at(9), plan[0].at)
        assertEquals("Take your Progesterone capsules", plan[1].title)
        val refill = plan.single { it.due == null }
        assertEquals("Time to refill Vivelle-Dot", refill.title)
        assertEquals(day("2027-01-13").at(10), refill.at)
        assertEquals(plan.size, plan.map { it.id }.toSet().size)

        val done = r.copy(uses = listOf(Use(medicine = patch.id, due = today, at = now)))
        assertFalse("nothing rings for what is done", Reminders.plan(done, now).any { it.medicine == patch.id && it.due == today })
        val quiet = done.copy(preferences = Preferences(discreet = true))
        assertFalse(Reminders.plan(quiet, now).any { p -> listOf("Vivelle", "patch", "belly", "Progesterone").any { it in p.title + p.body } })
        assertTrue(Reminders.plan(r.copy(medicines = r.medicines.map { it.copy(reminds = false) }), now).isEmpty())
    }

    @Test fun oneMissedWhileThePhoneWasOffIsStillShownAndOnePutOffRingsOnce() {
        val r = Records(medicines = listOf(patch))
        // The phone was off from 8 to 13: what was due at 9 is in the plan read from 8.
        assertEquals(today.at(9), Reminders.plan(r, today.at(8)).first().at)
        val later = listOf(Reminders.Later(patch.id, today, 0, today.at(14)))
        assertEquals(today.at(14), Reminders.plan(r, today.at(13), later).first().at)
        val done = r.marked(patch, today, 0, null, false, today.at(13))
        assertNotEquals(today.at(14), Reminders.plan(done, today.at(13), later).first().at)
    }
}

class StoreTest {
    private fun folder(): File = Files.createTempDirectory("store").toFile()

    @Test fun everythingIsReadBackAsItWasWritten() {
        val at = folder()
        val a = Store(at)
        val m = Medicine(catalogId = "estring", name = "Estring", strength = "2 mg", amounts = listOf(2.0), form = Form.Ring, schedule = Schedule.Every(90), startedOn = day("2026-12-01"), supply = Supply(1, 1_790_000_000_000), payment = Payment(45.5, 90))
        a.change { it.kept(m).kept(SymptomDay(day("2026-12-02"), moderate = 3).with(Symptom.Sleep, 2)) }
        a.mark(m, day("2026-12-01"), at = 1_796_000_000_000)
        val b = Store(at)
        assertEquals(a.records, b.records)
        assertNull(b.problem)
        assertEquals(a.records, Store.read(a.copyText()))
    }

    @Test fun aCopyFromTheIPhoneAppOpensAndGoesBackTheSame() {
        val r = Store.read(resource("screens.json"))
        assertEquals(listOf("Vivelle-Dot", "Progesterone capsules"), r.medicines.map { it.name })
        assertEquals(Schedule.Weekdays(setOf(2, 5)), r.medicines[0].schedule)
        assertEquals("vivelle-dot", r.medicines[0].catalogId)
        assertTrue(r.days.any { it.level(Symptom.Sleep) > 0 })
        assertEquals(r, Store.read(json.encodeToString(r)))
        assertTrue(json.encodeToString(r).contains("\"catalogID\": \"vivelle-dot\""))
    }

    @Test fun aFileItCannotReadIsKeptAndNeverWrittenOver() {
        val at = folder()
        File(at, Store.FILE).writeText("not json")
        val s = Store(at)
        assertNotNull(s.problem)
        s.change { it.kept(SymptomDay(day("2026-12-24"), mild = 1)) }
        assertEquals("not json", at.listFiles()!!.single { it.name.startsWith("records-unread-") }.readText())
    }

    @Test fun markingTwiceCountsOnceAndARefillAddsToWhatIsLeft() {
        val s = Store(folder())
        val today = livedToday()
        val m = Medicine(name = "Dotti", strength = "0.05 mg", form = Form.Patch, schedule = Schedule.Weekdays(setOf(2, 5)), startedOn = today, supply = Supply(3, System.currentTimeMillis() - 60_000))
        s.change { it.kept(m) }
        s.mark(m, today)
        s.mark(m, today)
        assertEquals(1, s.records.uses.size)
        assertEquals(2, Planner.left(m, s.records.uses))
        s.change { it.refilled(m, 8, System.currentTimeMillis()) }
        assertEquals(10, Planner.left(s.records.medicine(m.id)!!, s.records.uses))
        s.change { it.without(m) }
        assertEquals(Records(), s.records)
    }

    @Test fun savingWithoutChangingTheCountForgetsNothing() {
        val m = Medicine(name = "Dotti", form = Form.Patch, schedule = Schedule.Weekdays(setOf(2, 5)), startedOn = day("2026-12-01"), supply = Supply(8, 1_000))
        val uses = listOf(Use(medicine = m.id, due = day("2026-12-21"), at = 2_000))
        val d = Draft(m, false, uses)
        assertEquals(7, d.left)
        d.warnDays = 10
        assertEquals(Supply(8, 1_000, 1, 10), d.made(uses).supply)
        d.left = 5
        assertEquals(Supply(5, 3_000, 1, 10), d.made(uses, 3_000).supply)
        d.pays = "95,50"
        assertEquals(95.5, d.made(uses).payment!!.usd, 0.0)
    }
}

class CatalogAndPricesTest {
    @Before fun catalog() { CatalogMedicine.all = json.decodeFromString(File("src/main/assets/catalog.json").readText()) }

    @Test fun everyMedicineOpensWithAScheduleAndAForm() {
        assertTrue(CatalogMedicine.all.size > 40)
        assertEquals(CatalogMedicine.all.size, CatalogMedicine.all.map { it.id }.toSet().size)
        for (c in CatalogMedicine.all) {
            assertTrue(c.name, CatalogMedicine.GROUPS.any { it.first == c.group })
            val m = c.fresh(day("2026-12-24"))
            assertNotEquals(c.name, "No day chosen", m.schedule.words)
            assertEquals(c.name, m.form.hasSpots, m.spots.isNotEmpty())
        }
        assertEquals(Medicine.BELLY_SPOTS, CatalogMedicine.named("combipatch")!!.fresh(day("2026-12-24")).spots)
        assertEquals(Schedule.Every(90), CatalogMedicine.named("estring")!!.fresh(day("2026-12-24")).schedule)
        assertEquals(Schedule.Weekdays(setOf(5, 1)), CatalogMedicine.named("vivelle-dot")!!.fresh(day("2026-12-24")).schedule)
    }

    /** Google Play: medicines FDA approved, and nothing else (docs/android-app.md). */
    @Test fun onlyApprovedMedicinesAreListed() {
        assertFalse(CatalogMedicine.all.any { c -> listOf("compounded", "testosterone", "pellet").any { it in "${c.id} ${c.name} ${c.treatment} ${c.pricesPath}".lowercase() } })
    }

    @Test fun aRefillIsMatchedByMedicineAndStrengthOnly() {
        val feed = json.decodeFromString<RefillFeed>(resource("refills.json"))
        val m = CatalogMedicine.named("vivelle-dot")!!.fresh(day("2026-12-24"))
        assertTrue("no strength chosen, no price", feed.matches(m).isEmpty())
        val rows = feed.matches(m.copy(amounts = listOf(0.05)))
        assertTrue(rows.isNotEmpty())
        assertTrue(rows.all { it.wear == "twice-weekly" && it.amounts == listOf(0.05) })
        assertTrue("another pair of hormones with the same numbers", feed.matches(CatalogMedicine.named("angeliq")!!.fresh(day("2026-12-24")).copy(amounts = listOf(1.0, 0.5))).isEmpty())
        assertEquals("/?t=estradiol-patch&type=approved#comparison-results", feed.treatment(m)!!.approvedPath)
        assertEquals("/treatments/fezolinetant", feed.treatments.single { it.treatment == "fezolinetant" }.approvedPath)
        // What cannot ship today never stands above what can.
        for (c in CatalogMedicine.all) for (d in c.doses) {
            val stock = feed.matches(c.fresh(day("2026-12-24")).copy(amounts = d.amounts)).map { it.inStock }
            assertEquals(stock.sortedDescending(), stock)
        }
    }

    @Test fun savingsCompareThirtyDaysWithShipping() {
        val row = json.decodeFromString<RefillFeed>(resource("refills.json")).rows.first().copy(usd = 40.0, packDays = 28, inStock = true)
        // (40 + 5) for 28 days is 48.21 for 30; 95 for 28 days is 101.79.
        assertEquals("About \$54 less than you pay for 30 days, shipping included.", savings(row, 5.0, Payment(95.0, 28)))
        assertEquals("You already pay about \$38 less for 30 days.", savings(row, 5.0, Payment(10.0, 30)))
        assertNull(savings(row.copy(inStock = false), 5.0, Payment(95.0, 28)))
        assertEquals("\$39.18", dollars(39.18))
        assertEquals("\$63", dollars(63.0))
    }
}
