package com.menocost.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.StaticLayout
import android.text.TextPaint
import java.io.File
import java.time.LocalDate
import java.util.Locale

/** Two pages for a visit, on US Letter: what she takes and how it went, then the symptoms week by week. It states what was logged and draws
 *  no conclusion from it. */
object Report {
    private const val SPAN = 90
    private const val WIDTH = 612
    private const val HEIGHT = 792

    fun make(context: Context, r: Records, today: LocalDate): File? = runCatching {
        val folder = File(context.cacheDir, "reports").apply { mkdirs() }
        val file = File(folder, "Menopause report $today.pdf")
        val pdf = PdfDocument()
        try {
            Pen(pdf).apply { begin(); draw(r, today); end() }
            file.outputStream().use(pdf::writeTo)
        } finally { pdf.close() }
        file
    }.getOrNull()

    private fun n(x: Double) = String.format(Locale.US, "%.1f", x).removeSuffix(".0")

    private fun Pen.draw(r: Records, today: LocalDate) {
        val from = today.plus(1 - SPAN)
        text("Menopause report", Style.Title)
        text("${from.long} to ${today.long}. Kept by the patient in the MenoCost app.", Style.Small)
        gap(10f)

        text("Medicines", Style.Heading)
        val medicines = r.medicines.filter { it.endedOn == null || it.endedOn >= from }
        if (medicines.isEmpty()) text("None entered.", Style.Body)
        for (m in medicines) {
            text(m.title, Style.Strong)
            val facts = mutableListOf("${m.form.label}. ${m.schedule.words}. Started ${m.startedOn.long}.")
            if (m.endedOn != null) facts += "Stopped ${m.endedOn.long}."
            val first = if (m.startedOn > from) m.startedOn else from
            val last = if (m.endedOn != null && m.endedOn < today) m.endedOn else today
            val mine = r.uses.filter { it.medicine == m.id && it.due >= first && it.due <= today }
            val done = mine.count { !it.skipped }
            val due = (0..first.daysTo(last)).count { Planner.isDue(m, first.plus(it), r.uses) } * maxOf(1, m.times.size)
            if (m.schedule is Schedule.Every) facts += "${m.form.done} $done times in this period."
            else if (due > 0) facts += "Marked ${m.form.done.lowercase()} ${minOf(done, due)} of $due times due."
            if (m.form.hasSpots) {
                val spots = mine.mapNotNull { it.spot }.groupingBy { it }.eachCount().map { "${it.key.lowercase()} ${it.value}" }.sorted()
                if (spots.isNotEmpty()) facts += "Spots: ${spots.joinToString("; ")}."
            }
            text(facts.joinToString(" "), Style.Body)
            gap(4f)
        }
        gap(8f)

        text("Hot flashes, night sweats and bleeding, by week", Style.Heading)
        val weeks = Planner.weeks(r.days, today, SPAN)
        if (weeks.isEmpty()) text("Nothing logged in this period.", Style.Body) else {
            row(listOf("Week", "Days logged", "Hot flashes a day", "Moderate or severe", "Night sweats a day", "Days with bleeding"), head = true)
            weeks.forEach { row(listOf("${it.from.short} to ${it.through.short}", "${it.logged}", n(it.flashes), n(it.strong), n(it.sweats), "${it.bleeding}")) }
            gap(4f)
            text("Mild is heat without sweating, moderate is heat with sweating while carrying on, severe is heat with sweating that makes her stop: the definitions FDA gives for studies of hot flash medicines.", Style.Small)
        }
        gap(8f)

        val logged = r.days.filter { it.day >= from && it.day <= today }
        val felt = Symptom.entries.map { s -> s to logged.map { it.level(s) }.filter { it > 0 } }.filter { it.second.isNotEmpty() }.sortedByDescending { it.second.size }
        if (felt.isNotEmpty()) {
            text("Other symptoms", Style.Heading)
            row(listOf("Symptom", "Days", "Mild", "Moderate", "Severe", ""), head = true)
            felt.forEach { (s, levels) -> row(listOf(s.label, "${levels.size} of ${logged.size}") + (1..3).map { l -> "${levels.count { it == l }}" } + "") }
            gap(8f)
        }
        val bled = logged.filter { it.bleeding != Bleeding.None }
        if (bled.isNotEmpty()) {
            text("Bleeding", Style.Heading)
            if (r.preferences.pastMenopause) text("Last period more than 12 months ago, by her own note.", Style.Strong)
            text(bled.joinToString("; ") { "${it.day.short}, ${it.bleeding.label.lowercase()}" } + ".", Style.Body)
            gap(8f)
        }
        val notes = logged.filter { it.note.isNotBlank() }
        if (notes.isNotEmpty()) {
            text("Notes", Style.Heading)
            notes.forEach { text("${it.day.short}: ${it.note.trim()}", Style.Body) }
        }
    }

    private enum class Style(val size: Float, val bold: Boolean, val color: Int, val after: Float) {
        Title(22f, true, Color.BLACK, 4f), Heading(13f, true, Color.BLACK, 6f), Strong(10.5f, true, Color.BLACK, 1f), Body(10f, false, Color.BLACK, 3f),
        Small(8.5f, false, Color.DKGRAY, 3f), Head(8.5f, true, Color.BLACK, 0f), Cell(9.5f, false, Color.BLACK, 0f)
    }

    /** Writes down the page and turns it when it is full. */
    private class Pen(private val pdf: PdfDocument) {
        private var page: PdfDocument.Page? = null
        private var count = 0
        private var y = 0f
        private val left = 54f
        private val width = WIDTH - left * 2
        private val bottom = 736f
        private val canvas: Canvas get() = page!!.canvas

        fun begin() {
            end()
            count += 1
            page = pdf.startPage(PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, count).create())
            y = 54f
            // The company's mark: four quarter circles, 22 points wide.
            val u = 22f / 32
            canvas.save()
            canvas.translate(left + width - 22, 48f)
            canvas.scale(u, u)
            val plum = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0x9B, 0x2F, 0x72) }
            listOf(8f to 16f, 16f to 8f, 24f to 16f, 16f to 24f).forEachIndexed { i, (x, at) ->
                canvas.drawPath(Path().apply { moveTo(x, at); arcTo(x - 8, at - 8, x + 8, at + 8, i * 90f - 90, 90f, false); close() }, plum)
            }
            canvas.restore()
            draw(layout("MenoCost, page $count. A record kept by the patient, not a medical device or a diagnosis.", Style.Small, width), left, 752f)
        }
        fun end() { page?.let(pdf::finishPage); page = null }
        fun gap(h: Float) { y += h }

        private fun layout(words: String, style: Style, wide: Float): StaticLayout {
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = style.size; color = style.color; typeface = if (style.bold) Typeface.create("sans-serif-medium", Typeface.NORMAL) else Typeface.SANS_SERIF }
            return StaticLayout.Builder.obtain(words, 0, words.length, paint, wide.toInt()).setLineSpacing(1.5f, 1f).setIncludePad(false).build()
        }
        private fun draw(l: StaticLayout, x: Float, at: Float) { canvas.save(); canvas.translate(x, at); l.draw(canvas); canvas.restore() }

        fun text(words: String, style: Style) {
            val l = layout(words, style, if (style == Style.Title) width - 40 else width)
            // A heading is never the last line of a page.
            if (y + l.height + (if (style == Style.Heading) 44 else 0) > bottom) begin()
            draw(l, left, y)
            y += l.height + style.after
        }

        fun row(cells: List<String>, head: Boolean = false) {
            val shares = listOf(0.32f, 0.12f, 0.14f, 0.14f, 0.14f, 0.14f)
            val drawn = cells.mapIndexed { i, s -> layout(s, if (head) Style.Head else Style.Cell, shares[i] * width - 6) }
            val h = drawn.maxOf { it.height }
            if (y + h + 8 > bottom) begin()
            var x = left
            drawn.forEachIndexed { i, l -> draw(l, x, y + 3); x += shares[i] * width }
            y += h + 7
            canvas.drawRect(left, y, left + width, y + 0.5f, Paint().apply { color = if (head) Color.rgb(115, 115, 115) else Color.rgb(217, 217, 217) })
        }
    }
}
