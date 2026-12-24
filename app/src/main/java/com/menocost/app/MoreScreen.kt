package com.menocost.app

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun MoreScreen(model: Model) {
    val r = model.store.records
    val context = LocalContext.current
    val activity = LocalActivity.current
    var deleting by remember { mutableStateOf(false) }
    var incoming by remember { mutableStateOf<Records?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    val saving = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { to ->
        if (to != null) runCatching { context.contentResolver.openOutputStream(to, "wt")!!.use { it.write(model.store.copyText().toByteArray()) } }
            .onFailure { problem = "The copy was not saved: ${it.message}" }
    }
    val opening = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { from ->
        if (from != null) runCatching { Store.read(context.contentResolver.openInputStream(from)!!.bufferedReader().use { it.readText() }) }
            .onSuccess { incoming = it }.onFailure { problem = "That file is not a MenoCost copy." }
    }
    Page("More") {
        Rows(listOf(Unit)) {
            OpenRow(R.drawable.ic_report, "Report for my visit", "Medicines, changes and symptoms of the last 90 days, as a PDF") {
                val file = Report.make(context, r, model.today)
                if (file == null) problem = "The report could not be written on this phone." else model.open(Place.Report(file))
            }
        }
        SectionTitle("Reminders")
        Card {
            SwitchRow("Private wording", r.preferences.discreet, "Notifications never name a medicine") { on -> model.store.prefer { it.copy(discreet = on) } }
            if (model.allowed == null) QuietButton("Allow reminders") { model.ask() }
            if (model.allowed == false) QuietButton("Reminders are off: open Settings") { activity?.openNotificationSettings() }
        }
        SectionTitle("Your records")
        Card {
            val can = model.phoneLocks
            SwitchRow("Lock with the phone's screen lock", r.preferences.locks, if (can) "Fingerprint, face, PIN or pattern" else "Set a screen lock in the phone's settings first", enabled = can || r.preferences.locks) { on ->
                model.unlocked = true
                model.store.prefer { it.copy(locks = on) }
            }
        }
        Rows(listOf(0, 1, 2), inset = 16.dp) {
            when (it) {
                0 -> OpenRow(null, "Save a copy", opens = false) { saving.launch("MenoCost records ${model.today}.json") }
                1 -> OpenRow(null, "Open a saved copy", "From this phone or from the iPhone app", opens = false) { opening.launch(arrayOf("application/json", "text/*", "application/octet-stream")) }
                else -> OpenRow(null, "Delete everything", opens = false) { deleting = true }
            }
        }
        SectionTitle("menocost.com")
        Rows(listOf("Privacy policy" to "/legal/privacy", "Help and contact" to "/contact", "Free printable sheets" to "/printables", "Sources" to null), inset = 16.dp) { (name, path) ->
            OpenRow(null, name) { if (path == null) model.open(Place.Sources) else context.browse(Site.page(path, "more")) }
        }
        Note("What you log is kept in one file on this phone. There is no account, and MenoCost never receives it. If you back up your phone, Android keeps the file in your own Google backup, encrypted with your screen lock. The app reads the public price list from menocost.com and sends nothing about you with the request.")
        Note("MenoCost keeps records and compares prices. It is not a medical device, it does not diagnose, and it never tells you what dose to take. Follow your prescriber and the label.")
        Note("Version ${BuildConfig.VERSION_NAME}")
    }
    if (deleting) Ask("Delete every medicine, reminder and symptom?", "This cannot be undone. Save a copy first if you may want it back.", "Delete everything", close = { deleting = false }) { model.store.change { Records() } }
    incoming?.let { next ->
        val held = "${next.medicines.size} ${if (next.medicines.size == 1) "medicine" else "medicines"} and ${next.days.size} logged ${if (next.days.size == 1) "day" else "days"}"
        Ask("Replace what is on this phone?", "The copy holds $held.", "Replace", close = { incoming = null }) { model.store.change { next } }
    }
    problem?.let { Say("Records", it) { problem = null } }
}

/** Where each medical fact and price in the app was read. Addresses are written out, never links (docs/iphone-app.md), and she can copy one. */
@Composable
fun SourcesScreen(model: Model) = Page("Sources", back = model::back) {
    listOf(
        Triple("Where a patch goes, one that falls off or is missed, a week before a spot is used again, throwing one away", "FDA labels of Vivelle-Dot, Climara, Minivelle, Dotti and CombiPatch: Dosage and Administration, and Patient Information. DailyMed, US National Library of Medicine.", "dailymed.nlm.nih.gov"),
        Triple("Medicines, strengths and how often each is used", "Each medicine's FDA label, and FDA's National Drug Code Directory.", "accessdata.fda.gov/scripts/cder/ndc"),
        Triple("Mild, moderate and severe hot flashes", "FDA draft guidance, Estrogen and Estrogen/Progestin Drug Products to Treat Vasomotor Symptoms and Vulvar and Vaginal Atrophy Symptoms, January 2003.", "fda.gov/media/71359/download"),
        Triple("The list of symptoms, and bleeding to call a doctor about", "Office on Women's Health, US Department of Health and Human Services, Menopause symptoms and relief. National Institute on Aging, What Is Menopause?", "womenshealth.gov/menopause\nnia.nih.gov/health/menopause"),
        Triple("Prices and stock", "Mark Cuban Cost Plus Drugs, read every day. Online clinics' prices, from each clinic's own page.", "menocost.com/method"),
    ).forEach { (fact, from, address) ->
        SelectionContainer { Card(gap = 4.dp) { Text(fact, style = MaterialTheme.typography.bodyLarge); Note(from); Note(address) } }
    }
    Note("Read on December 24, 2026. The leaflet in your own box comes first.")
}

@Composable
fun ReportScreen(model: Model, file: File) {
    val context = LocalContext.current
    val pages by produceState(emptyList<Bitmap>(), file) {
        value = withContext(Dispatchers.IO) {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { held ->
                PdfRenderer(held).use { pdf ->
                    List(pdf.pageCount) { i ->
                        pdf.openPage(i).use { page ->
                            Bitmap.createBitmap(page.width * 2, page.height * 2, Bitmap.Config.ARGB_8888).also { it.eraseColor(android.graphics.Color.WHITE); page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY) }
                        }
                    }
                }
            }
        }
    }
    Page("Report for my visit", back = model::back, actions = {
        IconButton({
            val at = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
            val send = Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, at).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            send.clipData = android.content.ClipData.newRawUri("", at)
            context.startActivity(Intent.createChooser(send, "Report for my visit"))
        }) { Icon(painterResource(R.drawable.ic_share), "Share or print") }
    }) {
        pages.forEachIndexed { i, page -> Image(page.asImageBitmap(), "Page ${i + 1} of the report", Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth) }
    }
}
