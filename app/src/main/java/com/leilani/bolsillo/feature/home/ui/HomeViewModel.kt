package com.leilani.bolsillo.feature.home.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.leilani.bolsillo.core.datastore.UserPreferences
import com.leilani.bolsillo.core.time.AppClock
import com.leilani.bolsillo.core.time.Period
import com.leilani.bolsillo.core.time.PeriodType
import com.leilani.bolsillo.feature.accounts.domain.LoanRepository
import com.leilani.bolsillo.feature.movements.domain.MovementDetail
import com.leilani.bolsillo.feature.movements.domain.MovementRepository
import com.leilani.bolsillo.feature.movements.domain.ProfileFilter
import com.leilani.bolsillo.feature.reports.domain.PeriodTotalsCalculator
import com.leilani.bolsillo.feature.reports.domain.Totals
import com.leilani.bolsillo.feature.reports.ui.toLines
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate
import javax.inject.Inject

data class HomeUiState(
    val period: Period,
    val today: LocalDate,
    val profileFilter: ProfileFilter = ProfileFilter.ALL,
    val totals: Totals = Totals.ZERO,
    val incomeChange: BigDecimal? = null,
    val expenseChange: BigDecimal? = null,
    val movements: List<MovementDetail> = emptyList(),
    /** Lo que realmente tengo: ingresos − egresos de siempre, menos lo prestado y más lo cobrado. */
    val availableCents: Long = 0,
    val loading: Boolean = true,
)

/** Estado de periodo compartido por Inicio y Reportes. */
class PeriodState(clock: AppClock, initialType: PeriodType) {
    val today: LocalDate = clock.today()
    val period = MutableStateFlow(Period.of(initialType, today))

    fun previous() = period.update { it.previous() }
    fun next() = period.update { it.next() }
    fun setType(type: PeriodType) = period.update { current ->
        // Si el periodo actual contiene hoy, nos anclamos en hoy; si no, en su inicio.
        val anchor = if (today in current) today else current.start
        Period.of(type, anchor)
    }
    fun setCustom(start: LocalDate, end: LocalDate) {
        period.value = Period.custom(minOf(start, end), maxOf(start, end))
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: MovementRepository,
    private val loans: LoanRepository,
    private val prefs: UserPreferences,
    clock: AppClock,
) : ViewModel() {

    val periodState = PeriodState(clock, PeriodType.MONTH)

    private val filter = prefs.prefs.map { it.profileFilter }.distinctUntilChanged()

    val uiState: StateFlow<HomeUiState> =
        combine(periodState.period, filter) { p, f -> p to f }
            .flatMapLatest { (period, f) ->
                combine(
                    repository.observeInPeriod(period, f),
                    repository.observeInPeriod(period.previous(), f),
                    repository.observeNetAllTime(f),
                    loans.observeCashEffect(f),
                ) { current, previous, net, loanCash ->
                    val totals = PeriodTotalsCalculator.totals(current.toLines(), period)
                    val prevTotals = PeriodTotalsCalculator.totals(previous.toLines(), period.previous())
                    HomeUiState(
                        period = period,
                        today = periodState.today,
                        profileFilter = f,
                        totals = totals,
                        incomeChange = PeriodTotalsCalculator.changePercent(totals.incomeCents, prevTotals.incomeCents),
                        expenseChange = PeriodTotalsCalculator.changePercent(totals.expenseCents, prevTotals.expenseCents),
                        movements = current,
                        availableCents = net + loanCash,
                        loading = false,
                    )
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState(periodState.period.value, periodState.today))

    fun setProfileFilter(f: ProfileFilter) {
        viewModelScope.launch { prefs.setProfileFilter(f) }
    }
}
