package com.leilani.bolsillo.feature.accounts.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.leilani.bolsillo.R
import com.leilani.bolsillo.core.designsystem.BolsilloTheme
import com.leilani.bolsillo.core.time.DateTexts
import com.leilani.bolsillo.core.ui.label
import com.leilani.bolsillo.core.ui.toLocalDate
import com.leilani.bolsillo.core.ui.toUtcMillis
import com.leilani.bolsillo.feature.accounts.domain.LoanDirection
import com.leilani.bolsillo.feature.accounts.domain.PaymentFrequency
import com.leilani.bolsillo.feature.movements.domain.Profile
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoanFormScreen(onClose: () -> Unit, viewModel: LoanFormViewModel = hiltViewModel()) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    var pickStart by remember { mutableStateOf(false) }
    var pickFirstDue by remember { mutableStateOf(false) }
    LaunchedEffect(s.finished) { if (s.finished) onClose() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(stringResource(if (s.id == 0L) R.string.loan_new else R.string.loan_edit)) },
                navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, stringResource(R.string.back)) } },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().imePadding()) {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    LoanDirection.entries.forEachIndexed { i, d ->
                        SegmentedButton(
                            selected = s.direction == d,
                            enabled = !s.termsLocked,
                            onClick = { viewModel.update { it.copy(direction = d) } },
                            shape = SegmentedButtonDefaults.itemShape(i, 2),
                            icon = {},
                            label = { Text(stringResource(d.label)) },
                        )
                    }
                }
                Field(s.name, { v -> viewModel.update { it.copy(name = v.take(60)) } }, R.string.loan_person)
                Field(s.phone, { v -> viewModel.update { it.copy(phone = v.take(20)) } }, R.string.loan_phone, KeyboardType.Phone)
                if (s.termsLocked) {
                    Text(stringResource(R.string.loan_terms_locked), style = MaterialTheme.typography.bodySmall, color = BolsilloTheme.colors.textSecondary)
                }
                Field(s.amount, { v -> viewModel.update { it.copy(amount = v) } }, R.string.loan_amount, KeyboardType.Decimal, enabled = !s.termsLocked, prefix = "$")
                DateChip(R.string.loan_date, s.startDate, enabled = !s.termsLocked) { pickStart = true }
                Field(s.rate, { v -> viewModel.update { it.copy(rate = v) } }, R.string.loan_rate, KeyboardType.Decimal, enabled = !s.termsLocked, suffix = "%")
                Text(stringResource(R.string.loan_frequency), style = MaterialTheme.typography.labelMedium, color = BolsilloTheme.colors.textSecondary)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PaymentFrequency.entries.forEach { f ->
                        FilterChip(
                            selected = s.frequency == f, enabled = !s.termsLocked,
                            onClick = { viewModel.update { it.copy(frequency = f) } },
                            label = { Text(stringResource(f.label)) },
                        )
                    }
                }
                if (s.frequency != PaymentFrequency.SINGLE) {
                    Field(s.installment, { v -> viewModel.update { it.copy(installment = v) } }, R.string.loan_installment, KeyboardType.Decimal, enabled = !s.termsLocked, prefix = "$")
                }
                DateChip(
                    if (s.frequency == PaymentFrequency.SINGLE) R.string.loan_single_due else R.string.loan_first_due,
                    s.firstDueDate, enabled = !s.termsLocked,
                ) { pickFirstDue = true }
                Text(stringResource(R.string.editor_profile), style = MaterialTheme.typography.labelMedium, color = BolsilloTheme.colors.textSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Profile.entries.forEach { p ->
                        FilterChip(selected = s.profile == p, onClick = { viewModel.update { it.copy(profile = p) } }, label = { Text(stringResource(p.label)) })
                    }
                }
                Field(s.notes, { v -> viewModel.update { it.copy(notes = v.take(200)) } }, R.string.loan_notes, singleLine = false)
            }
            Button(
                onClick = viewModel::save,
                enabled = s.isValid,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding().height(56.dp),
            ) { Text(stringResource(R.string.save), style = MaterialTheme.typography.titleMedium) }
        }
    }

    if (pickStart) DateDialog(s.startDate, { pickStart = false }) { d -> viewModel.update { it.copy(startDate = d) } }
    if (pickFirstDue) DateDialog(s.firstDueDate, { pickFirstDue = false }) { d -> viewModel.update { it.copy(firstDueDate = d, firstDueEdited = true) } }
}

@Composable
private fun Field(
    value: String,
    onChange: (String) -> Unit,
    label: Int,
    keyboard: KeyboardType = KeyboardType.Text,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    prefix: String? = null,
    suffix: String? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        enabled = enabled,
        singleLine = singleLine,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        prefix = prefix?.let { { Text(it) } },
        suffix = suffix?.let { { Text(it) } },
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
fun DateChip(label: Int, date: LocalDate, enabled: Boolean = true, onClick: () -> Unit) {
    Column {
        Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = BolsilloTheme.colors.textSecondary)
        FilterChip(
            selected = true, enabled = enabled, onClick = onClick,
            leadingIcon = { Icon(Icons.Outlined.CalendarToday, null) },
            label = { Text(DateTexts.dayMonthYear(date)) },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateDialog(initial: LocalDate, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    val st = rememberDatePickerState(initialSelectedDateMillis = initial.toUtcMillis())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                st.selectedDateMillis?.let { onPick(it.toLocalDate()) }
                onDismiss()
            }) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    ) { DatePicker(state = st) }
}
