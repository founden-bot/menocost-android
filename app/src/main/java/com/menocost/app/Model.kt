package com.menocost.app

import android.app.Application
import android.app.KeyguardManager
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

enum class Tab(val words: String, val icon: Int) {
    Today("Today", R.drawable.ic_today), Symptoms("Symptoms", R.drawable.ic_symptoms), Refills("Refills", R.drawable.ic_refills), More("More", R.drawable.ic_more)
}

/** A screen opened over the tabs. */
sealed interface Place {
    data class Shown(val id: String) : Place
    data object Add : Place
    class Edit(val draft: Draft) : Place
    data object Sources : Place
    class Report(val file: File) : Place
}

/** One record of which tab and which screen is open, what her records hold and what the pharmacy list says. */
class Model(app: Application) : AndroidViewModel(app) {
    val store = (app as App).store
    private val kept = app.getSharedPreferences("app", Context.MODE_PRIVATE)
    private val keptFeed = File(app.cacheDir, "refills.json")

    var tab by mutableStateOf(Tab.Today)
    var places by mutableStateOf(listOf<Place>())
        private set
    /** Read again each time the app comes back, which may be another day. */
    var today: LocalDate by mutableStateOf(livedToday())
        private set
    /** A phone whose records came back from a backup is not a new one. */
    var welcomed by mutableStateOf(kept.getBoolean("welcomed", false) || store.records.run { medicines.isNotEmpty() || days.isNotEmpty() })
        private set
    /** Null until she was asked. */
    var allowed by mutableStateOf<Boolean?>(null)
        private set
    var unlocked by mutableStateOf(false)
    val locked get() = store.records.preferences.locks && !unlocked

    var feed by mutableStateOf(runCatching { json.decodeFromString<RefillFeed>(keptFeed.readText()) }.getOrNull())
        private set
    var loading by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set
    private var readAt = 0L

    /** Set by the activity, which alone can ask. */
    var ask: () -> Unit = {}

    fun open(place: Place) { places = places + place }
    fun back() { places = places.dropLast(1) }
    fun close() { places = emptyList() }
    fun show(tab: Tab) { close(); this.tab = tab }

    fun welcome() { kept.edit { putBoolean("welcomed", true) }; welcomed = true }

    fun opened() {
        today = livedToday()
        readAllowed()
        Reminders.tick(getApplication())
        refresh()
    }

    fun readAllowed() {
        val on = Reminders.allowed(getApplication())
        allowed = if (on) true else if (kept.getBoolean("asked", false)) false else null
    }

    fun asked() { kept.edit { putBoolean("asked", true) }; readAllowed(); Reminders.tick(getApplication()) }

    fun mark(item: Planner.Item, spot: String?, skipped: Boolean = false) {
        store.mark(item.medicine, item.day, item.slot, spot, skipped)
        Reminders.clear(getApplication(), item.medicine.id)
    }

    fun save(draft: Draft) {
        val m = draft.made(store.records.uses)
        store.change { it.kept(m) }
        if (draft.isNew) close() else back()
        if (m.reminds && allowed == null) ask()
    }

    fun delete(m: Medicine) {
        close()
        Reminders.clear(getApplication(), m.id)
        store.change { it.without(m) }
    }

    /** Asked once, after two weeks of real use, never on the first days. */
    fun mayAskForRating(): Boolean {
        val r = store.records
        val first = r.uses.minByOrNull { it.due }?.due ?: return false
        if (r.preferences.askedForRating != null || r.uses.count { !it.skipped } < 6 || first.daysTo(today) < 13) return false
        store.prefer { it.copy(askedForRating = today) }
        return true
    }

    /** Reads the pharmacy list at most once an hour unless she asks for it. */
    fun refresh(force: Boolean = false) {
        if (loading || (!force && System.currentTimeMillis() - readAt < 3_600_000)) return
        loading = true
        viewModelScope.launch {
            val fresh = withContext(Dispatchers.IO) { runCatching { Site.readRefills(keptFeed) }.getOrNull() }
            if (fresh != null) { feed = fresh; readAt = System.currentTimeMillis() }
            failed = fresh == null
            loading = false
        }
    }

    val phoneLocks get() = getApplication<App>().getSystemService(KeyguardManager::class.java).isDeviceSecure
}

/** A medicine while it is being typed in, kept through a turn of the phone. */
class Draft(val original: Medicine, val isNew: Boolean, uses: List<Use>) {
    enum class Kind(val words: String) { Daily("Every day"), Weekdays("Certain weekdays"), Every("Every few days"), Month("Days of the month") }

    val catalog = CatalogMedicine.named(original.catalogId)
    var name by mutableStateOf(original.name)
    var strength by mutableStateOf(original.strength)
    var amounts by mutableStateOf(original.amounts)
    var form by mutableStateOf(original.form)
    var kind by mutableStateOf(when (original.schedule) { Schedule.Daily -> Kind.Daily; is Schedule.Weekdays -> Kind.Weekdays; is Schedule.Every -> Kind.Every; is Schedule.MonthDays -> Kind.Month })
    var weekdays by mutableStateOf((original.schedule as? Schedule.Weekdays)?.days ?: setOf(2, 5))
    var everyDays by mutableIntStateOf(((original.schedule as? Schedule.Every)?.days ?: 7).coerceAtLeast(2))
    var fromDay by mutableIntStateOf((original.schedule as? Schedule.MonthDays)?.from ?: 1)
    var throughDay by mutableIntStateOf((original.schedule as? Schedule.MonthDays)?.through ?: 12)
    var times by mutableStateOf(original.times)
    var startedOn: LocalDate by mutableStateOf(original.startedOn)
    var reminds by mutableStateOf(original.reminds)
    var spots by mutableStateOf(original.spots)
    private val had: Int? = Planner.left(original, uses)
    var counts by mutableStateOf(original.supply != null)
    var left: Int by mutableIntStateOf(had ?: original.usualPack)
    var perUse by mutableIntStateOf(original.supply?.perUse ?: 1)
    var warnDays by mutableIntStateOf(original.supply?.warnDays ?: 7)
    var pays by mutableStateOf(original.payment?.usd?.let { if (it == Math.rint(it)) it.toLong().toString() else it.toString() } ?: "")
    var paysDays by mutableIntStateOf(original.payment?.days ?: if (original.form == Form.Patch) 28 else 30)

    val valid get() = name.isNotBlank() && !(kind == Kind.Weekdays && weekdays.isEmpty()) && !((catalog?.doses?.size ?: 0) > 1 && strength.isBlank())

    fun made(uses: List<Use>, now: Long = System.currentTimeMillis()): Medicine {
        val supply = original.supply
        return original.copy(
            name = name.trim(), strength = strength.trim(), amounts = amounts, form = form,
            schedule = when (kind) {
                Kind.Daily -> Schedule.Daily
                Kind.Weekdays -> Schedule.Weekdays(weekdays)
                Kind.Every -> Schedule.Every(everyDays)
                Kind.Month -> Schedule.MonthDays(fromDay, maxOf(fromDay, throughDay))
            },
            times = if (kind == Kind.Daily) times else times.take(1), startedOn = startedOn, reminds = reminds,
            spots = if (form.hasSpots) spots.map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { Medicine.PATCH_SPOTS } else emptyList(),
            supply = when {
                !counts -> null
                // Counted again only when she changed the number, so opening and saving never forgets what was used.
                supply == null || Planner.left(original, uses) != left -> Supply(left, now, perUse, warnDays)
                else -> supply.copy(perUse = perUse, warnDays = warnDays)
            },
            payment = pays.replace(',', '.').trim().toDoubleOrNull()?.takeIf { it >= 0 && it.isFinite() }?.let { Payment(it, paysDays) },
        )
    }
}
