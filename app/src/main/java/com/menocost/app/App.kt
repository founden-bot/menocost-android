package com.menocost.app

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.time.LocalDate

class App : Application() {
    lateinit var store: Store
        private set

    override fun onCreate() {
        super.onCreate()
        CatalogMedicine.all = json.decodeFromString(assets.open("catalog.json").bufferedReader().use { it.readText() })
        store = Store(filesDir)
        store.changed = { Reminders.tick(this) }
        Reminders.createChannels(this)
    }
}

/** Her records, in one file on this phone and nowhere else. Every change is written at once, and the reminders follow it. */
class Store(private val folder: File) {
    private val file = File(folder, FILE)
    var records by mutableStateOf(Records())
        private set
    /** Set when the file could not be read or written, so nothing is ever lost silently. */
    var problem by mutableStateOf<String?>(null)
    var changed: () -> Unit = {}

    init {
        if (file.exists()) {
            try { records = read(file.readText()) } catch (_: Exception) {
                // Never write over a file this version cannot read: it is set aside under its own name first.
                val aside = File(folder, "records-unread-${System.currentTimeMillis() / 1000}.json")
                file.renameTo(aside)
                problem = "Your earlier records could not be opened. They are kept on this phone as ${aside.name}."
            }
        }
    }

    fun change(edit: (Records) -> Records) {
        val next = edit(records)
        if (next == records) return
        records = next
        try {
            // Written beside the old file and then put in its place, so a phone that dies halfway keeps the old one.
            val fresh = File(folder, "$FILE.new")
            fresh.outputStream().use { out -> out.write(copyText().toByteArray()); out.fd.sync() }
            check(fresh.renameTo(file)) { "the file could not be replaced" }
        } catch (e: Exception) { problem = "Your last change could not be saved: ${e.message}" }
        changed()
    }

    fun mark(m: Medicine, due: LocalDate, slot: Int = 0, spot: String? = null, skipped: Boolean = false, at: Long = System.currentTimeMillis()) =
        change { it.marked(m, due, slot, spot, skipped, at) }
    fun undo(use: Use) = change { r -> r.copy(uses = r.uses.filterNot { it.id == use.id }) }
    fun prefer(edit: (Preferences) -> Preferences) = change { it.copy(preferences = edit(it.preferences)) }

    /** The file as she can keep it herself, and back. The iPhone app writes and reads the same one. */
    fun copyText(): String = json.encodeToString(records)

    companion object {
        const val FILE = "records.json"
        fun read(text: String): Records = json.decodeFromString(text)
    }
}

/** Opens a page of menocost.com in her own browser. */
fun Context.browse(page: Uri) = try { startActivity(Intent(Intent.ACTION_VIEW, page)) } catch (_: ActivityNotFoundException) {
    Toast.makeText(this, "No browser on this phone opens $page", Toast.LENGTH_LONG).show()
}
