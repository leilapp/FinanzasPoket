package com.leilani.bolsillo.feature.accounts.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.leilani.bolsillo.R
import com.leilani.bolsillo.core.designsystem.AmountStyle
import com.leilani.bolsillo.core.designsystem.BolsilloTheme
import com.leilani.bolsillo.core.money.Money
import com.leilani.bolsillo.core.time.DateTexts
import com.leilani.bolsillo.core.ui.BolsilloCard
import com.leilani.bolsillo.core.ui.EmptyMessage
import com.leilani.bolsillo.core.ui.SectionTitle
import com.leilani.bolsillo.feature.accounts.domain.LoanDirection
import com.leilani.bolsillo.feature.accounts.domain.LoanOverview
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountsScreen(
    contentPadding: PaddingValues,
    onOpenLoan: (Long) -> Unit,
    onNewLoan: (LoanDirection) -> Unit,
    viewModel: AccountsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    // Pedimos permiso de notificaciones (Android 13+) al crear una cuenta, para los recordatorios.
    val notificationPermission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { }
    fun newLoan() {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        onNewLoan(state.direction)
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp,
                top = contentPadding.calculateTopPadding() + 8.dp,
                bottom = contentPadding.calculateBottomPadding() + 88.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Text(stringResource(R.string.accounts_title), style = MaterialTheme.typography.headlineMedium) }
            item {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    LoanDirection.entries.forEachIndexed { i, d ->
                        SegmentedButton(
                            selected = state.direction == d,
                            onClick = { viewModel.setDirection(d) },
                            shape = SegmentedButtonDefaults.itemShape(i, 2),
                            icon = {},
                            label = { Text(stringResource(d.label)) },
                        )
                    }
                }
            }
            item { SummaryCard(state.direction, state.summary) }
            if (state.active.isEmpty() && !state.loading) {
                item {
                    EmptyMessage(
                        stringResource(if (state.direction == LoanDirection.LENT) R.string.accounts_empty_lent else R.string.accounts_empty_borrowed),
                    )
                }
            }
            items(state.active, key = { it.loan.id }) { LoanCard(it) { onOpenLoan(it.loan.id) } }
            if (state.closed.isNotEmpty()) {
                item { SectionTitle(stringResource(R.string.accounts_closed), Modifier.padding(top = 8.dp)) }
                items(state.closed, key = { it.loan.id }) { LoanCard(it) { onOpenLoan(it.loan.id) } }
            }
        }
        ExtendedFloatingActionButton(
            onClick = ::newLoan,
            icon = { Icon(Icons.Outlined.Add, null) },
            text = { Text(stringResource(R.string.accounts_new)) },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = contentPadding.calculateBottomPadding() + 16.dp),
        )
    }
}

@Composable
private fun SummaryCard(direction: LoanDirection, s: AccountsSummary) {
    val colors = BolsilloTheme.colors
    val lent = direction == LoanDirection.LENT
    BolsilloCard(color = colors.darkCard) {
        Text(
            stringResource(if (lent) R.string.accounts_summary_lent else R.string.accounts_summary_borrowed),
            style = MaterialTheme.typography.labelLarge, color = colors.onDarkCardSecondary,
        )
        Text(Money.format(s.pendingCents), style = AmountStyle, color = colors.onDarkCard)
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { s.recoveredFraction },
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(MaterialTheme.shapes.small),
            color = Color(0xFF6EDBB2),
            trackColor = Color.White.copy(alpha = 0.15f),
            strokeCap = StrokeCap.Round,
            drawStopIndicator = {},
        )
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(if (lent) R.string.accounts_recovered else R.string.accounts_paid),
                    style = MaterialTheme.typography.labelMedium, color = colors.onDarkCardSecondary,
                )
                Text("${(s.recoveredFraction * 100).roundToInt()} %", style = MaterialTheme.typography.titleMedium, color = colors.onDarkCard)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(if (lent) R.string.accounts_interest_earned else R.string.accounts_interest_paid),
                    style = MaterialTheme.typography.labelMedium, color = colors.onDarkCardSecondary,
                )
                Text(Money.format(s.interestCents), style = MaterialTheme.typography.titleMedium, color = if (lent) Color(0xFF6EDBB2) else Color(0xFFF7A777))
            }
        }
    }
}

@Composable
fun LoanCard(o: LoanOverview, onClick: () -> Unit) {
    val colors = BolsilloTheme.colors
    val overdue = o.daysOverdue > 0
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).clickable(onClick = onClick)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(o.loan.personName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Tag(statusTag(o), if (overdue) colors.expenseSoft else colors.incomeSoft, if (overdue) colors.expenseText else colors.incomeText)
                if (o.loan.terms.monthlyRatePercent.signum() > 0) {
                    Spacer(Modifier.width(6.dp))
                    Tag(formatRate(o.loan.terms.monthlyRatePercent), colors.infoSoft, colors.info)
                }
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Text(Money.format(o.state.balanceCents), style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.loan_of_original, Money.format(o.loan.terms.principalCents)),
                    style = MaterialTheme.typography.bodySmall, color = colors.textSecondary,
                    modifier = Modifier.padding(bottom = 3.dp),
                )
            }
            LinearProgressIndicator(
                progress = { o.paidFraction.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(MaterialTheme.shapes.small),
                color = colors.income,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                strokeCap = StrokeCap.Round,
                drawStopIndicator = {},
            )
            Row(Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.loan_last_payment), style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
                    Text(
                        o.lastPayment?.let { "${DateTexts.dayMonth(it.date)} · ${Money.format(it.amountCents)}" } ?: stringResource(R.string.loan_no_payments),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                o.nextInstallment?.let { next ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                        Text(stringResource(R.string.loan_next_payment), style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
                        Text(
                            "${DateTexts.dayMonth(next.dueDate)} · ${Money.format(next.totalCents)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (overdue) colors.expenseText else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun Tag(text: String, bg: Color, fg: Color) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = fg,
        modifier = Modifier.clip(MaterialTheme.shapes.small).background(bg).padding(horizontal = 8.dp, vertical = 3.dp),
    )
}
