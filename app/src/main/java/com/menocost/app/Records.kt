package com.menocost.app

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.UUID

/** A day on the calendar without a time or a zone, kept as "2026-12-24": a record made in New York says the same day in California. */
object DayText : KSerializer<LocalDate> {
    override val descriptor = PrimitiveSerialDescriptor("Day", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: LocalDate) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): LocalDate = LocalDate.parse(decoder.decodeString())
}
typealias Day = @Serializable(DayText::class) LocalDate

/** A moment, kept as "2026-12-24T14:05:00Z" to the second, the way the iPhone app writes it: a saved copy opens on either phone. */
object MomentText : KSerializer<Long> {
    override val descriptor = PrimitiveSerialDescriptor("Moment", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: Long) = encoder.encodeString(Instant.ofEpochSecond(Math.floorDiv(value, 1000L)).toString())
    override fun deserialize(decoder: Decoder): Long = Instant.parse(decoder.decodeString()).toEpochMilli()
}
typealias Moment = @Serializable(MomentText::class) Long

/** The day a moment belongs to as she lives it: until 3 in the morning it is still the evening before. */
fun lived(at: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate = Instant.ofEpochMilli(at).minus(3, ChronoUnit.HOURS).atZone(zone).toLocalDate()
fun livedToday(): LocalDate = lived(System.currentTimeMillis())

fun LocalDate.daysTo(other: LocalDate): Int = ChronoUnit.DAYS.between(this, other).toInt()
fun LocalDate.plus(days: Int): LocalDate = plusDays(days.toLong())
/** 1 is Sunday and 7 is Saturday. */
val LocalDate.weekday: Int get() = dayOfWeek.value % 7 + 1

private fun LocalDate.said(pattern: String) = format(DateTimeFormatter.ofPattern(pattern, Locale.US))
/** "Thu, Dec 24". */
val LocalDate.short get() = said("EEE, MMM d")
/** "Dec 24, 2026". */
val LocalDate.long get() = said("MMM d, yyyy")
/** "today", "yesterday", "Monday" within a week, else "Dec 24". */
fun LocalDate.beside(today: LocalDate): String = when (today.daysTo(this)) {
    0 -> "today"
    -1 -> "yesterday"
    1 -> "tomorrow"
    in 2..6, in -6..-2 -> said("EEEE")
    else -> said("MMM d")
}

@Serializable
data class TimeOfDay(val hour: Int, val minute: Int) : Comparable<TimeOfDay> {
    override fun compareTo(other: TimeOfDay) = compareValuesBy(this, other, { it.hour }, { it.minute })
    val local: LocalTime get() = LocalTime.of(hour, minute)
    val words: String get() = local.format(DateTimeFormatter.ofPattern("h:mm a", Locale.US))
}
fun clock(at: Long): String = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalTime().format(DateTimeFormatter.ofPattern("h:mm a", Locale.US))

@Serializable
enum class Form(val label: String, private val one: String, val icon: Int, val done: String, val verb: String) {
    @SerialName("patch") Patch("Patch", "patch", R.drawable.ic_patch, "Changed", "Change"),
    @SerialName("gel") Gel("Gel", "dose", R.drawable.ic_drop, "Applied", "Apply"),
    @SerialName("spray") Spray("Spray", "dose", R.drawable.ic_spray, "Used", "Use"),
    @SerialName("tablet") Tablet("Tablet", "tablet", R.drawable.ic_pill, "Taken", "Take"),
    @SerialName("capsule") Capsule("Capsule", "capsule", R.drawable.ic_capsule, "Taken", "Take"),
    @SerialName("insert") Insert("Vaginal insert", "insert", R.drawable.ic_capsule, "Used", "Use"),
    @SerialName("cream") Cream("Cream", "dose", R.drawable.ic_drop, "Applied", "Apply"),
    @SerialName("ring") Ring("Vaginal ring", "ring", R.drawable.ic_ring, "Changed", "Change"),
    @SerialName("injection") Injection("Injection", "dose", R.drawable.ic_dose, "Used", "Use"),
    @SerialName("other") Other("Something else", "dose", R.drawable.ic_other, "Used", "Use");

    fun unit(count: Int) = if (count == 1) one else if (this == Patch) "patches" else "${one}s"
    /** Whether it goes on a spot of skin that has to change each time. */
    val hasSpots get() = this == Patch
}

/** When a medicine is due, as its prescription says it. */
@Serializable(ScheduleText::class)
sealed interface Schedule {
    val words: String

    data object Daily : Schedule { override val words get() = "Every day" }

    /** 1 is Sunday. */
    data class Weekdays(val days: Set<Int>) : Schedule {
        override val words get() = when (days.size) {
            0 -> "No day chosen"
            1 -> "Every ${LONG[days.first() - 1]}"
            7 -> "Every day"
            else -> listed(days.sorted().map { SHORT[it - 1] })
        }
    }

    /** Counted from the day it was last used: a ring every 90 days, a patch every 3. */
    data class Every(val days: Int) : Schedule { override val words get() = if (days == 1) "Every day" else "Every $days days" }

    /** Progesterone on days 1 to 12 of each month. */
    data class MonthDays(val from: Int, val through: Int) : Schedule { override val words get() = "Days $from to $through of each month" }

    companion object {
        val SHORT = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
        val LONG = listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
    }
}

/** {"daily":{}}, {"weekdays":{"_0":[2,5]}}, {"every":{"days":90}} and {"monthDays":{"from":1,"through":12}}: Swift's own way of writing it. */
object ScheduleText : KSerializer<Schedule> {
    override val descriptor = JsonObject.serializer().descriptor
    override fun serialize(encoder: Encoder, value: Schedule) = (encoder as JsonEncoder).encodeJsonElement(buildJsonObject {
        when (value) {
            Schedule.Daily -> putJsonObject("daily") {}
            is Schedule.Weekdays -> putJsonObject("weekdays") { putJsonArray("_0") { value.days.sorted().forEach { add(it) } } }
            is Schedule.Every -> putJsonObject("every") { put("days", value.days) }
            is Schedule.MonthDays -> putJsonObject("monthDays") { put("from", value.from); put("through", value.through) }
        }
    })
    override fun deserialize(decoder: Decoder): Schedule {
        val (kind, held) = (decoder as JsonDecoder).decodeJsonElement().jsonObject.entries.first()
        val o = held.jsonObject
        fun n(key: String) = o.getValue(key).jsonPrimitive.int
        return when (kind) {
            "daily" -> Schedule.Daily
            "weekdays" -> Schedule.Weekdays(o.getValue("_0").jsonArray.map { it.jsonPrimitive.int }.toSet())
            "every" -> Schedule.Every(n("days"))
            "monthDays" -> Schedule.MonthDays(n("from"), n("through"))
            else -> throw SerializationException("a schedule this version does not know: $kind")
        }
    }
}
fun listed(words: List<String>): String = if (words.size < 3) words.joinToString(" and ") else words.dropLast(1).joinToString(", ") + ", and " + words.last()

/** How many were left at `asOf`, how many one use takes, and how many days before the last one the phone says so. */
@Serializable
data class Supply(val units: Int, val asOf: Moment, val perUse: Int = 1, val warnDays: Int = 7)

/** What she says she pays, for the pack she says it buys. */
@Serializable
data class Payment(val usd: Double, val days: Int = 30) { val per30Days get() = if (days > 0) usd / days * 30 else usd }

@Serializable
data class Medicine(
    val id: String = UUID.randomUUID().toString(),
    /** Its id in catalog.json; null for one she typed herself. */
    @SerialName("catalogID") val catalogId: String? = null,
    val name: String,
    val strength: String = "",
    val amounts: List<Double> = emptyList(),
    val form: Form,
    val schedule: Schedule,
    val times: List<TimeOfDay> = listOf(TimeOfDay(9, 0)),
    val startedOn: Day,
    val endedOn: Day? = null,
    val reminds: Boolean = true,
    val spots: List<String> = emptyList(),
    val supply: Supply? = null,
    val payment: Payment? = null,
) {
    val title get() = if (strength.isEmpty()) name else "$name $strength"
    /** The pack a pharmacy usually fills it in: 8 patches changed twice a week, 4 changed once, 1 ring, else 30. */
    val usualPack: Int get() = when (form) {
        Form.Patch -> if (schedule is Schedule.Weekdays && schedule.days.size < 2) 4 else 8
        Form.Ring, Form.Injection -> 1
        Form.Insert -> if (schedule == Schedule.Daily) 28 else 8
        else -> 30
    }

    companion object {
        val PATCH_SPOTS = listOf("Lower belly, left", "Lower belly, right", "Upper buttock, left", "Upper buttock, right")
        /** For CombiPatch, whose label names the lower belly only. */
        val BELLY_SPOTS = listOf("Lower belly, left, higher", "Lower belly, right, lower", "Lower belly, left, lower", "Lower belly, right, higher")
    }
}

/** One use, or one she decided to skip: the day it was due, which of that day's times, and when it was really done. */
@Serializable
data class Use(val id: String = UUID.randomUUID().toString(), val medicine: String, val due: Day, val slot: Int = 0, val at: Moment, val skipped: Boolean = false, val spot: String? = null) {
    val on: LocalDate get() = lived(at)
}

@Serializable
enum class Bleeding(val label: String) { @SerialName("none") None("None"), @SerialName("spotting") Spotting("Spotting"), @SerialName("light") Light("Light"), @SerialName("heavy") Heavy("Heavy") }

enum class Symptom(val key: String, val label: String) {
    Sleep("sleep", "Poor sleep"), Mood("mood", "Irritable, mood swings"), Anxiety("anxiety", "Anxious"), LowMood("lowMood", "Low mood"),
    Fog("fog", "Brain fog"), Joints("joints", "Aching joints"), Headache("headache", "Headache"), Dryness("dryness", "Vaginal dryness, pain"),
    Bladder("bladder", "Bladder"), Tired("tired", "Tired"), Heart("heart", "Heart pounding"), Desire("desire", "Low desire");
    companion object { val LEVELS = listOf("None", "Mild", "Moderate", "Severe") }
}

@Serializable
data class SymptomDay(
    val day: Day, val mild: Int = 0, val moderate: Int = 0, val severe: Int = 0, val nightSweats: Int = 0,
    val levels: Map<String, Int> = emptyMap(), val bleeding: Bleeding = Bleeding.None, val note: String = "",
) {
    val hotFlashes get() = mild + moderate + severe
    fun level(s: Symptom) = levels[s.key] ?: 0
    fun with(s: Symptom, level: Int) = copy(levels = if (level == 0) levels - s.key else levels + (s.key to level))
}

@Serializable
data class Preferences(
    val discreet: Boolean = false, val locks: Boolean = false,
    /** Twelve months without a period: what makes any bleeding worth a call. */
    val pastMenopause: Boolean = false,
    val askedForRating: Day? = null,
)

/** Everything the app keeps, in one file on this phone. */
@Serializable
data class Records(
    val version: Int = 1, val medicines: List<Medicine> = emptyList(), val uses: List<Use> = emptyList(),
    val days: List<SymptomDay> = emptyList(), val preferences: Preferences = Preferences(),
) {
    fun medicine(id: String) = medicines.firstOrNull { it.id == id }
    fun on(day: LocalDate) = days.firstOrNull { it.day == day } ?: SymptomDay(day)

    /** A second press on the same one replaces the first, so a reminder and the screen never count it twice. */
    fun marked(m: Medicine, due: LocalDate, slot: Int, spot: String?, skipped: Boolean, at: Long) = copy(
        uses = uses.filterNot { it.medicine == m.id && it.due == due && it.slot == slot } +
            Use(medicine = m.id, due = due, slot = slot, at = at, skipped = skipped, spot = if (skipped) null else spot))

    fun refilled(m: Medicine, adding: Int, at: Long) = copy(medicines = medicines.map {
        if (it.id != m.id || it.supply == null) it else it.copy(supply = it.supply.copy(units = (Planner.left(it, uses) ?: 0) + adding, asOf = at))
    })

    fun kept(day: SymptomDay) = copy(days = (days.filterNot { it.day == day.day } + day).sortedBy { it.day })
    fun kept(m: Medicine) = copy(medicines = if (medicines.any { it.id == m.id }) medicines.map { if (it.id == m.id) m else it } else medicines + m)
    fun without(m: Medicine) = copy(medicines = medicines.filterNot { it.id == m.id }, uses = uses.filterNot { it.medicine == m.id })
}

val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }

/** One medicine of catalog.json, the same file the iPhone app holds (ios/scripts/build-catalog.mts writes it from the site's records). */
@Serializable
data class CatalogMedicine(
    val id: String, val name: String, val group: String, val form: Form, val doses: List<Dose>, val every: Every,
    val treatment: String? = null, val wear: String? = null, val bellyOnly: Boolean = false, val brandPath: String? = null, val pricesPath: String? = null,
) {
    @Serializable data class Dose(val label: String, val amounts: List<Double>)
    /** `days` is a list of weekdays, or a number of days between two uses. */
    @Serializable data class Every(val kind: String, val days: JsonElement? = null, val evening: Boolean = false)

    /** A new one starts today: a patch on today's weekday and the one three days on, so the first change is never a surprise. */
    fun fresh(today: LocalDate): Medicine {
        val w = today.weekday
        val schedule = when (every.kind) {
            "weekdays" -> Schedule.Weekdays(if (every.days!!.jsonArray.size == 2) setOf(w, (w + 2) % 7 + 1) else setOf(w))
            "every" -> Schedule.Every(every.days!!.jsonPrimitive.int)
            else -> Schedule.Daily
        }
        val one = doses.singleOrNull()
        return Medicine(
            catalogId = id, name = name.removeSuffix(", twice a week").removeSuffix(", once a week"), strength = one?.label ?: "", amounts = one?.amounts ?: emptyList(),
            form = form, schedule = schedule, times = listOf(if (every.evening) TimeOfDay(21, 0) else TimeOfDay(9, 0)), startedOn = today,
            spots = if (!form.hasSpots) emptyList() else if (bellyOnly) Medicine.BELLY_SPOTS else Medicine.PATCH_SPOTS,
        )
    }

    companion object {
        val GROUPS = listOf("whole-body" to "Estrogen", "progestogen" to "Progesterone", "with-progestogen" to "Two in one", "vaginal" to "For vaginal dryness", "no-hormones" to "Hot flashes, no hormones")
        var all: List<CatalogMedicine> = emptyList()
        fun named(id: String?) = id?.let { i -> all.firstOrNull { it.id == i } }
    }
}
