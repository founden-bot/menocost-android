package com.menocost.app

import android.Manifest
import android.app.Activity
import android.app.KeyguardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    private val model: Model by viewModels()
    private var asking = false
    private var declined = false

    private val confirm = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        asking = false
        if (it.resultCode == Activity.RESULT_OK) model.unlocked = true else declined = true
    }
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { model.asked() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        model.ask = { if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS) else model.asked() }
        if (savedInstanceState == null) follow(intent)
        setContent {
            AppTheme {
                val locks = model.store.records.preferences.locks
                // With the lock on, the list of recent apps and screenshots show nothing of her records.
                LaunchedEffect(locks) { if (locks) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
                if (model.locked) LockScreen(::unlock) else Root(model)
            }
        }
    }

    /** A reminder opens the list it is about. */
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); follow(intent) }
    private fun follow(intent: Intent) { intent.getStringExtra("tab")?.let { name -> Tab.entries.firstOrNull { it.name == name } }?.let(model::show) }

    override fun onStart() { super.onStart(); model.opened() }
    override fun onResume() { super.onResume(); if (model.locked && !asking && !declined) unlock() }
    override fun onStop() {
        super.onStop()
        if (isChangingConfigurations) return
        if (!asking) declined = false
        model.unlocked = false
    }

    /** The phone's own screen lock: her fingerprint, face, PIN or pattern. */
    @Suppress("DEPRECATION") // the one way that takes any of them on every Android version this app runs on
    private fun unlock() {
        val question = getSystemService(KeyguardManager::class.java).createConfirmDeviceCredentialIntent("MenoCost", "Open your records")
        if (question == null) model.unlocked = true else { asking = true; confirm.launch(question) }
    }
}

/** The phone's own page with this app's notification settings. */
fun Activity.openNotificationSettings() = startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))

@Composable
private fun Root(model: Model) {
    val problem = model.store.problem
    if (problem != null) Say("Records", problem) { model.store.problem = null }
    if (!model.welcomed) {
        WelcomeScreen { adds ->
            model.welcome()
            if (adds) model.open(Place.Add) else model.tab = Tab.Symptoms
        }
        return
    }
    val holder = rememberSaveableStateHolder()
    val place = model.places.lastOrNull()
    BackHandler(enabled = place != null || model.tab != Tab.Today) { if (place != null) model.back() else model.tab = Tab.Today }
    if (place != null) {
        when (place) {
            is Place.Shown -> MedicineScreen(model, place.id)
            Place.Add -> AddScreen(model)
            is Place.Edit -> EditScreen(model, place.draft)
            Place.Sources -> SourcesScreen(model)
            is Place.Report -> ReportScreen(model, place.file)
        }
        return
    }
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                Tab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = tab == model.tab, onClick = { model.tab = tab },
                        icon = { Icon(painterResource(tab.icon), contentDescription = null) }, label = { Text(tab.words) },
                        colors = NavigationBarItemDefaults.colors(selectedTextColor = MaterialTheme.colorScheme.onSurface),
                    )
                }
            }
        },
    ) { room ->
        Box(Modifier.padding(bottom = room.calculateBottomPadding())) {
            // Each tab keeps its place in its page while another is open.
            holder.SaveableStateProvider(model.tab.name) {
                when (model.tab) {
                    Tab.Today -> TodayScreen(model)
                    Tab.Symptoms -> SymptomsScreen(model)
                    Tab.Refills -> RefillsScreen(model)
                    Tab.More -> MoreScreen(model)
                }
            }
        }
    }
}

@Composable
private fun LockScreen(unlock: () -> Unit) = Column(
    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerLowest), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
) {
    BrandMark(72.dp)
    MainButton("Unlock", onClick = unlock)
}

@Composable
private fun WelcomeScreen(start: (Boolean) -> Unit) = Surface(color = MaterialTheme.colorScheme.surfaceContainerLowest) {
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 560.dp).padding(horizontal = 24.dp)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(22.dp)) {
                Spacer(Modifier.height(20.dp))
                BrandMark(64.dp)
                Text("Your patch days, symptoms and refills in one place", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
                Point(R.drawable.ic_bell, "A reminder on every patch or pill day, with the spot to use next")
                Point(R.drawable.ic_symptoms, "A short daily log of hot flashes and other symptoms, and a report to take to your visit")
                Point(R.drawable.ic_refills, "A warning before you run out, with today's pharmacy stock and price")
                Point(R.drawable.ic_lock, "No account. What you log stays on this phone")
                Note("MenoCost keeps records and compares prices. It is not a medical device, it does not diagnose, and it never tells you what dose to take. Follow your prescriber and the label.")
            }
            MainButton("Add my first medicine", Modifier.fillMaxWidth().padding(top = 16.dp)) { start(true) }
            QuietButton("Only track symptoms", Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp)) { start(false) }
        }
    }
}

@Composable
private fun Point(icon: Int, words: String) = Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
    Icon(painterResource(icon), null, Modifier.size(24.dp))
    Text(words, style = MaterialTheme.typography.bodyLarge)
}
