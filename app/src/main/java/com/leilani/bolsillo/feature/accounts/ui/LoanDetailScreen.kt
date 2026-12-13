package com.leilani.bolsillo.feature.accounts.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.leilani.bolsillo.R
import com.leilani.bolsillo.core.designsystem.AmountStyle
import com.leilani.bolsillo.core.designsystem.BolsilloTheme
import com.leilani.bolsillo.core.money.Money
import com.leilani.bolsillo.core.time.DateTexts
import com.leilani.bolsillo.core.ui.BolsilloCard
import com.leilani.bolsillo.core.ui.SectionTitle
import com.leilani.bolsillo.core.ui.label
import com.leilani.bolsillo.feature.accounts.domain.LoanCalculator
import com.leilani.bolsillo.feature.accounts.domain.LoanDirection
import com.leilani.bolsillo.feature.accounts.domain.LoanPayment
import com.leilani.bolsillo.feature.accounts.domain.LoanPaymentType
import com.leilani.bolsillo.feature.accounts.domain.LoanStatus
import kotlin.math.roundToInt

private enum class Confirm { WRITE_OFF, DELETE_LAST, DELETE_LOAN }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoanDetailScreen(
    onBack: () -> Unit,
    onRegisterPayment: (Long) -> Unit,
    onEdit: (Long) -> Unit,
    viewModel: LoanDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val deleted by viewModel.deleted.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<Confirm?>(null) }
    var showPlan by remember { mutableStateOf(false) }
    LaunchedEffect(deleted) { if (deleted) onBack() }

    val o = state.overview
    val colors = BolsilloTheme.colors

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(o?.loan?.personName.orEmpty()) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back)) } },
                actions = {
                    if (o != null) {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, stringResource(R.string.more_options)) }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.loan_edit)) }, onClick = { menu = false; onEdit(o.loan.id) })
                            if (o.loan.direction == LoanDirection.LENT && o.loan.status == LoanStatus.ACTIVE) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.loan_write_off)) }, onClick = { menu = false; confirm = Confirm.WRITE_OFF })
                            }
                            if (o.payments.isNotEmpty()) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.loan_delete_last_payment)) }, onClick = { menu = false; confirm = Confirm.DELETE_LAST })
                            }
                            DropdownMenuItem(text = { Text(stringResource(R.string.loan_delete)) }, onClick = { menu = false; confirm = Confirm.DELETE_LOAN })
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        if (o == null) return@Scaffold
        val lent = o.loan.direction == LoanDirection.LENT
        val active = o.loan.status == LoanStatus.ACTIVE
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                BolsilloCard(color = colors.darkCard) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.loan_pending_capital), style = MaterialTheme.typography.labelLarge, color = colors.onDarkCardSecondary, modifier = Modifier.weight(1f))
                        Tag(statusTag(o), if (o.daysOverdue > 0) colors.expenseSoft else colors.incomeSoft, if (o.daysOverdue > 0) colors.expenseText else colors.incomeText)
                    }
                    Text(Money.format(o.state.balanceCents), style = AmountStyle, color = colors.onDarkCard)
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { o.paidFraction.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(MaterialTheme.shapes.small),
                        color = Color(0xFF6EDBB2), trackColor = Color.White.copy(alpha = 0.15f), strokeCap = StrokeCap.Round, drawStopIndicator = {},
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth()) {
                        DarkStat(stringResource(R.string.loan_paid_pct), "${(o.paidFraction * 100).roundToInt()} %", Modifier.weight(1f))
                        DarkStat(stringResource(if (lent) R.string.loan_lent_amount else R.string.loan_borrowed_amount), Money.format(o.loan.terms.principalCents), Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth()) {
                        DarkStat(stringResource(R.string.loan_rate_short), formatRate(o.loan.terms.monthlyRatePercent) + " " + stringResource(R.string.loan_monthly_suffix), Modifier.weight(1f))
                        DarkStat(stringResource(if (lent) R.string.loan_interest_collected else R.string.loan_interest_paid), Money.format(o.state.totalInterestPaidCents), Modifier.weight(1f))
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PaymentInfoCard(
                        title = stringResource(R.string.loan_last_payment),
                        payment = o.lastPayment,
                        modifier = Modifier.weight(1f),
                    )
                    NextPaymentCard(o.nextInstallment, o.daysOverdue, Modifier.weight(1f))
                }
            }
            if (active) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = { onRegisterPayment(o.loan.id) }, shape = MaterialTheme.shapes.large, modifier = Modifier.weight(1f).height(52.dp)) {
                            Icon(Icons.Outlined.Payments, null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.loan_register_payment))
                        }
                        if (lent) {
                            OutlinedButton(onClick = { openWhatsAppReminder(context, o) }, shape = MaterialTheme.shapes.large, modifier = Modifier.weight(1f).height(52.dp)) {
                                Icon(Icons.AutoMirrored.Outlined.Chat, null)
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.loan_remind))
                            }
                        }
                    }
                }
            }
            if (state.plan.isNotEmpty()) {
                item {
                    TextButton(onClick = { showPlan = !showPlan }) {
                        Text(stringResource(if (showPlan) R.string.loan_hide_plan else R.string.loan_show_plan, state.plan.size))
                    }
                }
                if (showPlan) items(state.plan, key = { "plan${it.number}" }) { PlanRow(it) }
            }
            item { SectionTitle(stringResource(R.string.loan_history), Modifier.padding(top = 4.dp)) }
            if (o.payments.isEmpty()) {
                item { Text(stringResource(R.string.loan_no_payments), style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary) }
            }
            items(o.payments.reversed(), key = { it.id }) { HistoryRow(it) }
            o.loan.notes?.let { notes ->
                item {
                    BolsilloCard {
                        Text(stringResource(R.string.loan_notes), style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                        Text(notes, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }

    confirm?.let { c ->
        val (title, body) = when (c) {
            Confirm.WRITE_OFF -> R.string.loan_write_off to R.string.loan_write_off_confirm
            Confirm.DELETE_LAST -> R.string.loan_delete_last_payment to R.string.loan_delete_last_confirm
            Confirm.DELETE_LOAN -> R.string.loan_delete to R.string.loan_delete_confirm
        }
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(stringResource(title)) },
            text = { Text(stringResource(body, Money.format(o?.state?.balanceCents ?: 0))) },
            confirmButton = {
                TextButton(onClick = {
                    when (c) {
                        Confirm.WRITE_OFF -> viewModel.writeOff()
                        Confirm.DELETE_LAST -> viewModel.deleteLastPayment()
                        Confirm.DELETE_LOAN -> viewModel.deleteLoan()
                    }
                    confirm = null
                }) { Text(stringResource(R.string.ok), color = BolsilloTheme.colors.expense) }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun DarkStat(label: String, value: String, modifier: Modifier) {
    val colors = BolsilloTheme.colors
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = colors.onDarkCardSecondary)
        Text(value, style = MaterialTheme.typography.titleMedium, color = colors.onDarkCard)
    }
}

@Composable
private fun PaymentInfoCard(title: String, payment: LoanPayment?, modifier: Modifier) {
    val colors = BolsilloTheme.colors
    Column(modifier) {
        BolsilloCard {
            Text(title, style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
            if (payment == null) {
                Text(stringResource(R.string.loan_no_payments), style = MaterialTheme.typography.bodyMedium)
            } else {
                Text(Money.format(payment.amountCents), style = MaterialTheme.typography.titleLarge)
                Text(DateTexts.dayMonthYear(payment.date), style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                Text(stringResource(R.string.loan_breakdown, Money.format(payment.capitalCents), Money.format(payment.interestCents)), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun NextPaymentCard(next: LoanCalculator.PlannedInstallment?, overdueDays: Long, modifier: Modifier) {
    val colors = BolsilloTheme.colors
    val overdue = overdueDays > 0
    Column(modifier) {
        BolsilloCard(color = if (overdue) colors.expenseSoft else colors.infoSoft) {
            Text(stringResource(R.string.loan_next_payment), style = MaterialTheme.typography.labelMedium, color = if (overdue) colors.expenseText else colors.info)
            if (next == null) {
                Text("—", style = MaterialTheme.typography.titleLarge)
            } else {
                Text(Money.format(next.totalCents), style = MaterialTheme.typography.titleLarge, color = if (overdue) colors.expenseText else MaterialTheme.colorScheme.onSurface)
                Text(DateTexts.dayMonthYear(next.dueDate), style = MaterialTheme.typography.bodySmall, color = if (overdue) colors.expenseText else colors.textSecondary)
                Text(stringResource(R.string.loan_breakdown, Money.format(next.capitalCents), Money.format(next.interestCents)), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun PlanRow(p: LoanCalculator.PlannedInstallment) {
    val colors = BolsilloTheme.colors
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("${p.number}.", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary, modifier = Modifier.width(28.dp))
        Column(Modifier.weight(1f)) {
            Text(DateTexts.dayMonthYear(p.dueDate), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.loan_breakdown, Money.format(p.capitalCents), Money.format(p.interestCents)), style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(Money.format(p.totalCents), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(R.string.loan_balance_after, Money.format(p.balanceAfterCents)), style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun HistoryRow(p: LoanPayment) {
    val colors = BolsilloTheme.colors
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(p.type.label), style = MaterialTheme.typography.bodyLarge)
            Text(
                "${DateTexts.dayMonthYear(p.date)} · ${stringResource(p.paymentMethod.label)}",
                style = MaterialTheme.typography.bodySmall, color = colors.textSecondary,
            )
            if (p.type != LoanPaymentType.WRITE_OFF) {
                Text(stringResource(R.string.loan_breakdown, Money.format(p.capitalCents), Money.format(p.interestCents)), style = MaterialTheme.typography.bodySmall)
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                Money.format(if (p.type == LoanPaymentType.WRITE_OFF) p.capitalCents else p.amountCents),
                style = MaterialTheme.typography.titleMedium,
                color = if (p.type == LoanPaymentType.WRITE_OFF) colors.expenseText else MaterialTheme.colorScheme.onSurface,
            )
            Text(stringResource(R.string.loan_balance_after, Money.format(p.balanceAfterCents)), style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}
