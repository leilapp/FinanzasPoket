package com.leilani.bolsillo.feature.home.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.leilani.bolsillo.R
import com.leilani.bolsillo.core.designsystem.AmountStyle
import com.leilani.bolsillo.core.designsystem.BolsilloTheme
import com.leilani.bolsillo.core.money.Money
import com.leilani.bolsillo.core.ui.BolsilloCard
import com.leilani.bolsillo.core.ui.DonutWithLegend
import com.leilani.bolsillo.core.ui.EmptyMessage
import com.leilani.bolsillo.core.ui.MovementRow
import com.leilani.bolsillo.core.ui.PeriodHeader
import com.leilani.bolsillo.core.ui.ProfileSelector
import com.leilani.bolsillo.core.ui.SectionTitle
import com.leilani.bolsillo.core.ui.swipeToChangePeriod
import com.leilani.bolsillo.core.time.PeriodType
import com.leilani.bolsillo.feature.reports.ui.expenseSlices
import java.math.BigDecimal

@Composable
fun HomeScreen(
    contentPadding: PaddingValues,
    onMovementClick: (Long) -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val ps = viewModel.periodState
    val othersLabel = stringResource(R.string.home_others)
    val slices = remember(state.movements, state.period, othersLabel) {
        expenseSlices(state.movements, state.period, othersLabel)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().swipeToChangePeriod(ps::previous, ps::next),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            PeriodHeader(
                period = state.period,
                today = state.today,
                onPrevious = ps::previous,
                onNext = ps::next,
                onTypeChange = ps::setType,
                onCustomRange = ps::setCustom,
            )
        }
        item { ProfileSelector(state.profileFilter, viewModel::setProfileFilter) }
        item {
            BalanceCard(
                available = state.availableCents,
                balance = state.totals.balanceCents,
                income = state.totals.incomeCents,
                expense = state.totals.expenseCents,
                incomeChange = state.incomeChange,
                expenseChange = state.expenseChange,
            )
        }
        item {
            BolsilloCard {
                SectionTitle(stringResource(R.string.home_expenses_by_category))
                if (slices.isEmpty()) {
                    EmptyMessage(stringResource(R.string.home_no_expenses))
                } else {
                    DonutWithLegend(slices, state.totals.expenseCents)
                }
            }
        }
        item { SectionTitle(stringResource(R.string.home_recent), Modifier.padding(top = 4.dp)) }
        if (state.movements.isEmpty() && !state.loading) {
            item { EmptyMessage(stringResource(R.string.home_empty)) }
        }
        items(state.movements.take(MAX_RECENT), key = { it.movement.id }) { detail ->
            MovementRow(
                detail = detail,
                onClick = { onMovementClick(detail.movement.id) },
                showTime = state.period.type == PeriodType.DAY,
                showDate = state.period.type != PeriodType.DAY,
            )
        }
    }
}

private const val MAX_RECENT = 50

@Composable
private fun BalanceCard(
    available: Long,
    balance: Long,
    income: Long,
    expense: Long,
    incomeChange: BigDecimal?,
    expenseChange: BigDecimal?,
) {
    val colors = BolsilloTheme.colors
    BolsilloCard(color = colors.darkCard) {
        Text(stringResource(R.string.home_balance), style = MaterialTheme.typography.labelLarge, color = colors.onDarkCardSecondary)
        Text(Money.format(balance), style = AmountStyle, color = colors.onDarkCard)
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(stringResource(R.string.home_available), style = MaterialTheme.typography.labelLarge, color = colors.onDarkCardSecondary)
            Spacer(Modifier.width(8.dp))
            Text(Money.format(available), style = MaterialTheme.typography.titleMedium, color = colors.onDarkCard)
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TotalTile(stringResource(R.string.home_income), income, incomeChange, Color(0xFF6EDBB2), Modifier.weight(1f), higherIsGood = true)
            TotalTile(stringResource(R.string.home_expense), expense, expenseChange, Color(0xFFF7A777), Modifier.weight(1f), higherIsGood = false)
        }
    }
}

@Composable
private fun TotalTile(label: String, cents: Long, change: BigDecimal?, accent: Color, modifier: Modifier, higherIsGood: Boolean) {
    val colors = BolsilloTheme.colors
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = colors.onDarkCardSecondary)
        Text(Money.format(cents), style = MaterialTheme.typography.titleLarge, color = accent)
        val changeText = change?.let {
            val sign = if (it.signum() > 0) "+" else ""
            stringResource(R.string.home_vs_previous, "$sign${it.toPlainString()}%")
        } ?: stringResource(R.string.home_no_previous)
        val good = change != null && ((change.signum() > 0) == higherIsGood) && change.signum() != 0
        Text(
            changeText,
            style = MaterialTheme.typography.labelSmall,
            color = when {
                change == null || change.signum() == 0 -> colors.onDarkCardSecondary
                good -> Color(0xFF6EDBB2)
                else -> Color(0xFFF7A777)
            },
        )
    }
}
