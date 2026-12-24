package com.menocost.app

import android.net.Uri
import androidx.core.net.toUri
import kotlinx.serialization.Serializable
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.util.Locale

/** Today's pharmacy list as menocost.com reads it (apps/app/src/lib/meno/refill-feed.ts). The phone asks for the whole list and matches it
 *  here, so what she takes never leaves the phone. */
@Serializable
data class RefillFeed(val version: Int, val readOn: Day, val pharmacy: String, val shippingUsd: Double, val rows: List<Row>, val treatments: List<Treatment>) {
    @Serializable
    data class Row(
        val treatment: String, val product: String, val name: String, val detail: String = "", val wear: String? = null, val strength: String,
        val amounts: List<Double>, val medicines: List<String>, val pack: String, val packDays: Int? = null, val usd: Double, val inStock: Boolean,
        val since: Day? = null, val lastIn: Day? = null,
    )
    @Serializable data class Online(val service: String, val usdPer30Days: Double)
    @Serializable data class Treatment(val treatment: String, val name: String, val pricesPath: String, val approvedOnline: Online? = null) {
        /** Its prices on the site, FDA-approved products only: the board with that filter on, or the page of a medicine only its maker sells. */
        val approvedPath get() = if (pricesPath.endsWith("/cheapest")) "/?t=$treatment&type=approved#comparison-results" else pricesPath
    }

    /** The same medicine in the same strength: what ships today first, then the lowest price. Never another strength or another form. */
    fun matches(m: Medicine): List<Row> =
        if (m.catalogId == null || m.amounts.isEmpty()) emptyList()
        else rows.filter { m.catalogId in it.medicines && it.amounts == m.amounts }.sortedWith(compareBy({ !it.inStock }, { it.usd }, { it.product }))

    fun treatment(m: Medicine) = CatalogMedicine.named(m.catalogId)?.treatment?.let { key -> treatments.firstOrNull { it.treatment == key } }
}

object Site {
    private const val HOME = "https://menocost.com"

    /** A page of the site, tagged as opened from the app and saying nothing about her. */
    fun page(path: String, from: String): Uri = "$HOME$path".toUri().buildUpon()
        .appendQueryParameter("utm_source", "android-app").appendQueryParameter("utm_medium", "app").appendQueryParameter("utm_campaign", from).build()

    /** The one request this app makes. Keeps the answer for a phone without a connection. */
    fun readRefills(keep: File): RefillFeed {
        val c = URL("$HOME/api/v1/refills").openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 20_000
        c.setRequestProperty("User-Agent", "MenoCost-Android/${BuildConfig.VERSION_NAME} (+$HOME)")
        try {
            check(c.responseCode == 200) { "status ${c.responseCode}" }
            val text = c.inputStream.bufferedReader().readText()
            return json.decodeFromString<RefillFeed>(text).also { keep.writeText(text) }
        } finally { c.disconnect() }
    }
}

fun dollars(n: Double): String = if (n == Math.rint(n)) String.format(Locale.US, "$%,.0f", n) else String.format(Locale.US, "$%,.2f", n)
