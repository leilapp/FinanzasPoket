package com.leilani.bolsillo.feature.accounts.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.leilani.bolsillo.R
import com.leilani.bolsillo.core.designsystem.AmountStyle
import com.leilani.bolsillo.core.designsystem.BolsilloTheme
import com.leilani.bolsillo.core.money.Money
import com.leilani.bolsillo.core.time.DateTexts
import com.leilani.bolsillo.core.ui.BolsilloCard
import com.leilani.bolsillo.core.ui.Keypad
import com.leilani.bolsillo.core.ui.label
import com.leilani.bolsillo.feature.accounts.domain.LoanPaymentType
import com.leilani.bolsillo.feature.movements.domain.PaymentMethod

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaymentScreen(onClose: () -> Unit, viewModel: PaymentViewModel = hiltViewModel()) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    var pickDate by remember { mutableStateOf(false) }
    LaunchedEffect(s.finished) { if (s.finished) onClose() }
    val colors = BolsilloTheme.colors

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(stringResource(R.string.loan_register_payment)) },
                navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, stringResource(R.string.back)) } },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                s.overview?.let { Text(it.loan.personName, style = MaterialTheme.typography.titleMedium) }
                val types = listOf(LoanPaymentType.NORMAL, LoanPaymentType.CAPITAL, LoanPaymentType.ADVANCE)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    types.forEachIndexed { i, t ->
                        SegmentedButton(
                            selected = s.type == t, onClick = { viewModel.setType(t) },
                            shape = SegmentedButtonDefaults.itemShape(i, types.size), icon = {},
                            label = { Text(stringResource(t.shortLabel), maxLines = 1) },
                        )
                    }
                }
                Text(s.amount.display, style = AmountStyle, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (s.type != LoanPaymentType.CAPITAL) {
                        AssistChip(onClick = viewModel::useAgreed, label = { Text(stringResource(R.string.pay_agreed, Money.format(s.agreedCents))) })
                    }
                    AssistChip(
                        onClick = viewModel::usePayoff,
                        label = {
                            Text(
                                stringResource(
                                    R.string.pay_payoff,
                                    Money.format(if (s.type == LoanPaymentType.CAPITAL) s.overview?.state?.balanceCents ?: 0 else s.payoffCents),
                                ),
                            )
                        },
                    )
                }
                PreviewCard(s.preview)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DateChip(R.string.editor_date, s.date) { pickDate = true }
                }
                Text(stringResource(R.string.editor_payment), style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PaymentMethod.entries.forEach { m ->
                        FilterChip(selected = s.method == m, onClick = { viewModel.setMethod(m) }, label = { Text(stringResource(m.label)) })
                    }
                }
            }
            Keypad(onKey = viewModel::press, onBackspace = viewModel::backspace, modifier = Modifier.padding(horizontal = 16.dp))
            Button(
                onClick = viewModel::save, enabled = s.canSave, shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding().height(56.dp),
            ) { Text(stringResource(R.string.save), style = MaterialTheme.typography.titleMedium) }
        }
    }
    if (pickDate) DateDialog(s.date, { pickDate = false }, viewModel::setDate)
}

private val LoanPaymentType.shortLabel: Int
    get() = when (this) {
        LoanPaymentType.NORMAL -> R.string.pay_type_normal
        LoanPaymentType.CAPITAL -> R.string.pay_type_capital_short
        LoanPaymentType.ADVANCE -> R.string.pay_type_advance
        LoanPaymentType.WRITE_OFF -> R.string.pay_type_write_off
    }

@Composable
private fun PreviewCard(p: PaymentPreview?) {
    val colors = BolsilloTheme.colors
    when (p) {
        null -> Unit
        is PaymentPreview.Invalid -> BolsilloCard(color = colors.expenseSoft) {
            Text(stringResource(R.string.pay_invalid), style = MaterialTheme.typography.bodyMedium, color = colors.expenseText)
        }
        is PaymentPreview.Regular -> BolsilloCard(color = colors.infoSoft) {
            Line(stringResource(R.string.pay_interest_due), Money.format(p.interestDueCents))
            Line(stringResource(R.string.pay_to_interest), Money.format(p.interestCents))
            Line(stringResource(R.string.pay_to_capital), Money.format(p.capitalCents))
            HorizontalDivider(Modifier.padding(vertical = 6.dp), color = colors.info.copy(alpha = 0.2f))
            Line(stringResource(R.string.pay_balance), "${Money.format(p.balanceBeforeCents)} → ${Money.format(p.balanceAfterCents)}")
            if (p.interestCarryAfterCents > 0) {
                Text(stringResource(R.string.pay_interest_left, Money.format(p.interestCarryAfterCents)), style = MaterialTheme.typography.bodySmall, color = colors.expenseText)
            }
        }
        is PaymentPreview.Capital -> BolsilloCard(color = colors.incomeSoft) {
            val c = p.preview
            Line(stringResource(R.string.pay_capital), "${Money.format(c.capitalBeforeCents)} → ${Money.format(c.capitalAfterCents)}")
            Line(stringResource(R.string.pay_future_interest), "${Money.format(c.projectedInterestBeforeCents)} → ${Money.format(c.projectedInterestAfterCents)}")
            Line(stringResource(R.string.pay_interest_saved), Money.format(c.interestSavedCents), bold = true)
            if (c.newPlan.isNotEmpty()) {
                HorizontalDivider(Modifier.padding(vertical = 6.dp), color = colors.income.copy(alpha = 0.2f))
                Text(stringResource(R.string.pay_new_plan), style = MaterialTheme.typography.labelLarge, color = colors.incomeText)
                c.newPlan.take(12).forEach { i ->
                    Line("${i.number}. ${DateTexts.dayMonthYear(i.dueDate)}", Money.format(i.totalCents))
                }
                if (c.newPlan.size > 12) Text("…", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun Line(label: String, value: String, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(value, style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium)
    }
}
