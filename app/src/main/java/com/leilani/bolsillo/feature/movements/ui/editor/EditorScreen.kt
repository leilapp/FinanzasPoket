package com.leilani.bolsillo.feature.movements.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.leilani.bolsillo.R
import com.leilani.bolsillo.core.designsystem.AmountStyle
import com.leilani.bolsillo.core.designsystem.BolsilloTheme
import com.leilani.bolsillo.core.time.DateTexts
import com.leilani.bolsillo.core.ui.CategoryBadge
import com.leilani.bolsillo.core.ui.Keypad
import com.leilani.bolsillo.core.ui.label
import com.leilani.bolsillo.core.ui.toLocalDate
import com.leilani.bolsillo.core.ui.toUtcMillis
import com.leilani.bolsillo.feature.categories.domain.Category
import com.leilani.bolsillo.feature.categories.domain.CategoryGroup
import com.leilani.bolsillo.feature.movements.domain.MovementType
import com.leilani.bolsillo.feature.movements.domain.PaymentMethod
import com.leilani.bolsillo.feature.movements.domain.Profile
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(onClose: () -> Unit, viewModel: EditorViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val groups by viewModel.groups.collectAsStateWithLifecycle()
    var sheetGroup by remember { mutableStateOf<CategoryGroup?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }

    LaunchedEffect(state.finished) { if (state.finished) onClose() }

    val accent = if (state.type == MovementType.INCOME) BolsilloTheme.colors.income else BolsilloTheme.colors.expense

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(stringResource(if (state.isEdit) R.string.editor_edit else R.string.editor_new)) },
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, stringResource(R.string.back)) }
                },
                actions = {
                    if (state.isEdit && !state.isAutomatic) {
                        IconButton(onClick = viewModel::delete) {
                            Icon(Icons.Outlined.DeleteOutline, stringResource(R.string.editor_delete))
                        }
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().imePadding()) {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (state.isAutomatic) {
                    Text(
                        stringResource(R.string.editor_automatic),
                        style = MaterialTheme.typography.bodyMedium,
                        color = BolsilloTheme.colors.info,
                        modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(BolsilloTheme.colors.infoSoft).padding(12.dp),
                    )
                }
                TypeToggle(state.type, viewModel::setType)
                Text(
                    text = state.amount.display,
                    style = AmountStyle,
                    color = accent,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    maxLines = 1,
                )
                CategoryPicker(
                    selected = state.category,
                    frequent = state.frequent,
                    groups = groups,
                    onSelect = viewModel::selectCategory,
                    onOpenGroup = { sheetGroup = it },
                )
                ChipRow(stringResource(R.string.editor_payment)) {
                    PaymentMethod.entries.forEach { p ->
                        FilterChip(selected = state.paymentMethod == p, onClick = { viewModel.setPayment(p) }, label = { Text(stringResource(p.label)) })
                    }
                }
                ChipRow(stringResource(R.string.editor_profile)) {
                    Profile.entries.forEach { p ->
                        FilterChip(selected = state.profile == p, onClick = { viewModel.setProfile(p) }, label = { Text(stringResource(p.label)) })
                    }
                    FilterChip(
                        selected = true,
                        onClick = { showDatePicker = true },
                        leadingIcon = { Icon(Icons.Outlined.CalendarToday, null, Modifier.size(18.dp)) },
                        label = { Text(dateLabel(state.date)) },
                    )
                }
                OutlinedTextField(
                    value = state.note,
                    onValueChange = viewModel::setNote,
                    label = { Text(stringResource(R.string.editor_note)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(4.dp))
            }
            Keypad(
                onKey = viewModel::press,
                onBackspace = viewModel::backspace,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Button(
                onClick = viewModel::save,
                enabled = state.canSave,
                colors = ButtonDefaults.buttonColors(containerColor = accent),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding().height(56.dp),
            ) {
                Text(
                    when {
                        state.isAutomatic -> stringResource(R.string.editor_automatic_short)
                        state.amount.cents <= 0 -> stringResource(R.string.editor_need_amount)
                        state.category == null -> stringResource(R.string.editor_need_category)
                        else -> stringResource(R.string.editor_save)
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }

    sheetGroup?.let { group ->
        ModalBottomSheet(onDismissRequest = { sheetGroup = null }) {
            Text(
                stringResource(R.string.editor_choose_sub, group.main.name),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            Column(Modifier.padding(bottom = 24.dp)) {
                group.subcategories.forEach { sub ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                viewModel.selectCategory(sub)
                                sheetGroup = null
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CategoryBadge(sub.icon, sub.color ?: group.main.color ?: 0xFF5A6B65)
                        Spacer(Modifier.width(12.dp))
                        Text(sub.name, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val dpState = rememberDatePickerState(initialSelectedDateMillis = state.date.toUtcMillis())
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    dpState.selectedDateMillis?.let { viewModel.setDate(it.toLocalDate()) }
                    showDatePicker = false
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text(stringResource(R.string.cancel)) } },
        ) { DatePicker(state = dpState) }
    }
}

@Composable
private fun dateLabel(date: LocalDate): String {
    val today = LocalDate.now(com.leilani.bolsillo.core.time.MEXICO_CITY)
    return when (date) {
        today -> stringResource(R.string.period_today)
        today.minusDays(1) -> stringResource(R.string.period_yesterday)
        else -> DateTexts.dayMonthYear(date)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TypeToggle(type: MovementType, onChange: (MovementType) -> Unit) {
    val colors = BolsilloTheme.colors
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        listOf(MovementType.EXPENSE, MovementType.INCOME).forEachIndexed { i, t ->
            val selectedColor = if (t == MovementType.INCOME) colors.incomeSoft else colors.expenseSoft
            val selectedText = if (t == MovementType.INCOME) colors.incomeText else colors.expenseText
            SegmentedButton(
                selected = type == t,
                onClick = { onChange(t) },
                shape = SegmentedButtonDefaults.itemShape(i, 2),
                colors = SegmentedButtonDefaults.colors(activeContainerColor = selectedColor, activeContentColor = selectedText),
                icon = {},
                label = { Text(stringResource(t.label), style = MaterialTheme.typography.titleSmall) },
            )
        }
    }
}

@Composable
private fun ChipRow(title: String, content: @Composable () -> Unit) {
    Column {
        Text(title, style = MaterialTheme.typography.labelMedium, color = BolsilloTheme.colors.textSecondary)
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) { content() }
    }
}

@Composable
private fun CategoryPicker(
    selected: Category?,
    frequent: List<Category>,
    groups: List<CategoryGroup>,
    onSelect: (Category) -> Unit,
    onOpenGroup: (CategoryGroup) -> Unit,
) {
    val mainById = remember(groups) { groups.associateBy { it.main.id } }
    fun colorOf(c: Category): Long = c.color ?: mainById[c.parentId]?.main?.color ?: 0xFF5A6B65

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (selected != null && frequent.none { it.id == selected.id }) {
            Text(stringResource(R.string.editor_category), style = MaterialTheme.typography.labelMedium, color = BolsilloTheme.colors.textSecondary)
            CategoryTile(selected.name, selected.icon, colorOf(selected), true, Modifier.fillMaxWidth(0.25f)) {}
        }
        if (frequent.isNotEmpty()) {
            Text(stringResource(R.string.editor_frequent), style = MaterialTheme.typography.labelMedium, color = BolsilloTheme.colors.textSecondary)
            TileGrid(frequent) { c, m -> CategoryTile(c.name, c.icon, colorOf(c), selected?.id == c.id, m) { onSelect(c) } }
        }
        Text(stringResource(R.string.editor_all_categories), style = MaterialTheme.typography.labelMedium, color = BolsilloTheme.colors.textSecondary)
        TileGrid(groups) { g, m ->
            val isSelectedGroup = selected?.parentId == g.main.id
            CategoryTile(g.main.name, g.main.icon, g.main.color ?: 0xFF5A6B65, isSelectedGroup, m) {
                if (g.subcategories.size == 1) onSelect(g.subcategories.first()) else onOpenGroup(g)
            }
        }
    }
}

@Composable
private fun <T> TileGrid(items: List<T>, columns: Int = 4, tile: @Composable (T, Modifier) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { tile(it, Modifier.weight(1f)) }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun CategoryTile(name: String, icon: String, color: Long, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = Color(color)
    Column(
        modifier
            .clip(MaterialTheme.shapes.medium)
            .background(if (selected) c.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface)
            .border(BorderStroke(if (selected) 2.dp else 0.dp, if (selected) c else Color.Transparent), MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CategoryBadge(icon, color, size = 36)
        Spacer(Modifier.height(4.dp))
        Text(
            name,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

