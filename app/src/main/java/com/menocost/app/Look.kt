package com.menocost.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Plum = Color(0xFF9B2F72)

/** True greys and one plum, for filled buttons, what is chosen and the chart. Text and icons stay neutral. */
private val Light = lightColorScheme(
    primary = Plum, onPrimary = Color.White, primaryContainer = Color(0xFFF5E8F0), onPrimaryContainer = Color(0xFF171717),
    secondaryContainer = Color(0xFFF5E8F0), onSecondaryContainer = Color(0xFF171717),
    background = Color(0xFFF5F5F5), onBackground = Color(0xFF171717), surface = Color(0xFFF5F5F5), onSurface = Color(0xFF171717),
    surfaceVariant = Color(0xFFEFEFEF), onSurfaceVariant = Color(0xFF5C5C5C), surfaceTint = Color.White, error = Color(0xFFB3261E),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White, surfaceContainerHighest = Color(0xFFEFEFEF), outline = Color(0xFFBDBDBD), outlineVariant = Color(0xFFE6E6E6),
)
private val Dark = darkColorScheme(
    primary = Color(0xFFB8478C), onPrimary = Color.White, primaryContainer = Color(0xFF4B2A3F), onPrimaryContainer = Color(0xFFEDEDED),
    secondaryContainer = Color(0xFF4B2A3F), onSecondaryContainer = Color(0xFFEDEDED),
    background = Color(0xFF111111), onBackground = Color(0xFFEDEDED), surface = Color(0xFF111111), onSurface = Color(0xFFEDEDED),
    surfaceVariant = Color(0xFF2E2E2E), onSurfaceVariant = Color(0xFFADADAD), surfaceTint = Color(0xFF1C1C1C), error = Color(0xFFF2B8B5),
    surfaceContainerLowest = Color(0xFF1C1C1C), surfaceContainerLow = Color(0xFF1C1C1C), surfaceContainer = Color(0xFF1C1C1C),
    surfaceContainerHigh = Color(0xFF242424), surfaceContainerHighest = Color(0xFF2E2E2E), outline = Color(0xFF5C5C5C), outlineVariant = Color(0xFF2E2E2E),
)

/** The system's own face, without the wide letter spacing Material gives running text. */
private val Type = Typography().run {
    copy(bodyLarge = bodyLarge.copy(letterSpacing = 0.sp), bodyMedium = bodyMedium.copy(letterSpacing = 0.sp), bodySmall = bodySmall.copy(letterSpacing = 0.sp), titleMedium = titleMedium.copy(letterSpacing = 0.sp))
}

@Composable
fun AppTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, typography = Type, content = content)

/** The widest a page of cards gets. */
private val COLUMN = 640.dp

/** One screen: its title, and its cards under each other. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Page(title: String, back: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    val bar = TopAppBarDefaults.pinnedScrollBehavior()
    // On a tablet the title stands over its column, not at the screen's far edge.
    val beside = ((with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() } - COLUMN) / 2).coerceAtLeast(0.dp)
    Scaffold(
        modifier = Modifier.nestedScroll(bar.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold) },
                navigationIcon = { if (back != null) IconButton(onClick = back) { Icon(painterResource(R.drawable.ic_back), "Back") } },
                actions = actions, scrollBehavior = bar, windowInsets = TopAppBarDefaults.windowInsets.add(WindowInsets(left = beside, right = beside)),
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer),
            )
        },
    ) { room ->
        Box(
            Modifier.padding(room).fillMaxSize().imePadding().then(if (back != null) Modifier.navigationBarsPadding() else Modifier)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                Modifier.widthIn(max = COLUMN).fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp), content = content,
            )
        }
    }
}

/** One rounded card on the page. */
@Composable
fun Card(onClick: (() -> Unit)? = null, gap: Dp = 12.dp, content: @Composable ColumnScope.() -> Unit) = Surface(
    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier),
    shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLowest,
) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(gap), content = content) }

/** A card of rows with a line between them. */
@Composable
fun <T> Rows(items: List<T>, inset: Dp = 54.dp, row: @Composable (T) -> Unit) = Surface(
    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLowest,
) {
    Column { items.forEachIndexed { i, item -> if (i > 0) HorizontalDivider(Modifier.padding(start = inset), color = MaterialTheme.colorScheme.outlineVariant); row(item) } }
}

@Composable
fun OpenRow(icon: Int?, title: String, detail: String? = null, opens: Boolean = true, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 12.dp),
    horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
) {
    if (icon != null) Icon(painterResource(icon), null, Modifier.size(24.dp))
    Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        if (detail != null) Soft(detail)
    }
    if (opens) Icon(painterResource(R.drawable.ic_next), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun Heading(words: String) = Text(words, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

@Composable
fun SectionTitle(words: String) = Text(words, Modifier.padding(start = 4.dp, top = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

@Composable
fun Soft(words: String, modifier: Modifier = Modifier) = Text(words, modifier, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
fun Note(words: String, modifier: Modifier = Modifier) = Text(words, modifier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
fun MainButton(words: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) =
    Button(onClick, modifier.heightIn(min = 48.dp), enabled = enabled) { Text(words, textAlign = TextAlign.Center) }

/** The second button beside a filled one: neutral ink on grey. */
@Composable
fun QuietButton(words: String, modifier: Modifier = Modifier, danger: Boolean = false, onClick: () -> Unit) = Button(
    onClick, modifier.heightIn(min = 48.dp),
    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface),
) { Text(words, textAlign = TextAlign.Center) }

/** Words that do something, in the page's own ink. */
@Composable
fun PlainButton(words: String, modifier: Modifier = Modifier, danger: Boolean = false, onClick: () -> Unit) = TextButton(
    onClick, modifier, contentPadding = PaddingValues(end = 8.dp, top = 8.dp, bottom = 8.dp),
    colors = ButtonDefaults.textButtonColors(contentColor = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant),
) { Text(words) }

@Composable
fun BrandMark(size: Dp) = Box(Modifier.size(size).clip(RoundedCornerShape(size / 4)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)), contentAlignment = Alignment.Center) {
    Image(painterResource(R.drawable.ic_mark), null, Modifier.size(size), colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.primary))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> Segments(options: List<Pair<T, String>>, chosen: T, choose: (T) -> Unit) = SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
    options.forEachIndexed { i, (option, words) ->
        SegmentedButton(
            selected = option == chosen, onClick = { choose(option) }, shape = SegmentedButtonDefaults.itemShape(i, options.size), icon = {},
            colors = SegmentedButtonDefaults.colors(inactiveContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        ) { Text(words, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

/** A name, a number, and one more or one less. */
@Composable
fun Counter(name: String, count: Int, detail: String? = null, range: IntRange = 0..99, change: (Int) -> Unit) = Row(
    Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) {
        Text(name, style = MaterialTheme.typography.bodyLarge)
        if (detail != null) Note(detail)
    }
    FilledTonalIconButton({ change(count - 1) }, enabled = count > range.first, colors = quietIcon()) { Icon(painterResource(R.drawable.ic_less), "One less: $name") }
    Text("$count", Modifier.widthIn(min = 32.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    FilledTonalIconButton({ change(count + 1) }, enabled = count < range.last, colors = quietIcon()) { Icon(painterResource(R.drawable.ic_add), "One more: $name") }
}

@Composable
private fun quietIcon() = androidx.compose.material3.IconButtonDefaults.filledTonalIconButtonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurface)

@Composable
fun SwitchRow(name: String, on: Boolean, detail: String? = null, enabled: Boolean = true, change: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.6f).clickable(enabled = enabled, role = Role.Switch) { change(!on) }.semantics(mergeDescendants = true) {},
    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) {
        Text(name, style = MaterialTheme.typography.bodyLarge)
        if (detail != null) Note(detail)
    }
    Switch(on, onCheckedChange = null, enabled = enabled)
}

/** A name and what is chosen for it, which opens the choices. */
@Composable
fun <T> Choice(name: String, chosen: String, options: List<Pair<T, String>>, choose: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).clickable(role = Role.DropdownList) { open = true }.heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) { Note(name); Text(chosen, style = MaterialTheme.typography.bodyLarge) }
            Icon(painterResource(R.drawable.ic_choose), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            options.forEach { (option, words) -> DropdownMenuItem(text = { Text(words, style = MaterialTheme.typography.bodyLarge) }, onClick = { open = false; choose(option) }) }
        }
    }
}

/** The same shape for something a dialog sets, like a time or a day. */
@Composable
fun Setting(name: String, words: String, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).clickable(role = Role.Button, onClick = onClick).heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
) { Column(Modifier.weight(1f)) { Note(name); Text(words, style = MaterialTheme.typography.bodyLarge) } }

@Composable
fun Field(name: String, text: String, modifier: Modifier = Modifier, number: Boolean = false, lines: Int = 1, prefix: String? = null, change: (String) -> Unit) = OutlinedTextField(
    text, change, modifier.fillMaxWidth(), label = { Text(name) }, singleLine = lines == 1, minLines = 1, maxLines = lines, shape = RoundedCornerShape(12.dp), prefix = prefix?.let { { Text(it) } },
    keyboardOptions = if (number) androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal) else androidx.compose.foundation.text.KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences),
    colors = OutlinedTextFieldDefaults.colors(focusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant),
)

/** Days of the week as seven buttons. */
@Composable
fun WeekdayPicker(days: Set<Int>, change: (Set<Int>) -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    for (d in 1..7) {
        val on = d in days
        Box(
            Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp)).background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                .clickable { change(if (on) days - d else days + d) }.semantics(mergeDescendants = true) { contentDescription = Schedule.LONG[d - 1]; selected = on; role = Role.Checkbox },
            contentAlignment = Alignment.Center,
        ) { Text(Schedule.SHORT[d - 1].take(2), color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium, maxLines = 1) }
    }
}

/** None, mild, moderate, severe, as three dots that fill. */
@Composable
fun LevelRow(symptom: Symptom, level: Int, change: (Int) -> Unit) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) {
        Text(symptom.label, style = MaterialTheme.typography.bodyLarge)
        if (level > 0) Note(Symptom.LEVELS[level])
    }
    for (n in 1..3) {
        val on = n <= level
        Box(
            Modifier.size(width = 42.dp, height = 48.dp).clip(CircleShape).clickable { change(if (level == n) 0 else n) }
                .semantics { contentDescription = "${symptom.label}: ${Symptom.LEVELS[n].lowercase()}"; selected = level == n; role = Role.RadioButton },
            contentAlignment = Alignment.Center,
        ) { Box(Modifier.size(26.dp).clip(CircleShape).background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)) }
    }
}

/** A question with the one thing it does and a way out. */
@Composable
fun Ask(title: String, words: String? = null, yes: String, danger: Boolean = true, close: () -> Unit, act: () -> Unit) = AlertDialog(
    onDismissRequest = close, title = { Text(title) }, text = words?.let { { Text(it) } },
    confirmButton = { TextButton({ close(); act() }, colors = ButtonDefaults.textButtonColors(contentColor = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)) { Text(yes) } },
    dismissButton = { TextButton(close, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)) { Text("Cancel") } },
)

@Composable
fun Say(title: String, words: String, close: () -> Unit) = AlertDialog(
    onDismissRequest = close, title = { Text(title) }, text = { Text(words) },
    confirmButton = { TextButton(close, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)) { Text("OK") } },
)
