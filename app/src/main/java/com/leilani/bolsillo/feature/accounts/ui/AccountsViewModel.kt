package com.leilani.bolsillo.feature.accounts.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.leilani.bolsillo.core.time.AppClock
import com.leilani.bolsillo.feature.accounts.domain.LoanDirection
import com.leilani.bolsillo.feature.accounts.domain.LoanOverview
import com.leilani.bolsillo.feature.accounts.domain.LoanRepository
import com.leilani.bolsillo.feature.accounts.domain.LoanStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class AccountsSummary(
    /** Capital pendiente de las cuentas activas. */
    val pendingCents: Long = 0,
    /** Monto original de todas las cuentas (activas y cerradas). */
    val originalCents: Long = 0,
    val recoveredCents: Long = 0,
    val interestCents: Long = 0,
) {
    val recoveredFraction: Float get() = if (originalCents == 0L) 0f else recoveredCents.toFloat() / originalCents
}

data class AccountsUiState(
    val direction: LoanDirection = LoanDirection.LENT,
    val active: List<LoanOverview> = emptyList(),
    val closed: List<LoanOverview> = emptyList(),
    val summary: AccountsSummary = AccountsSummary(),
    val loading: Boolean = true,
)

@HiltViewModel
class AccountsViewModel @Inject constructor(repository: LoanRepository, clock: AppClock) : ViewModel() {

    private val direction = MutableStateFlow(LoanDirection.LENT)

    val state: StateFlow<AccountsUiState> = combine(direction, repository.observeOverviews(clock.today())) { dir, all ->
        val mine = all.filter { it.loan.direction == dir }
        val active = mine.filter { it.loan.status == LoanStatus.ACTIVE }
            .sortedWith(compareByDescending<LoanOverview> { it.daysOverdue }.thenBy { it.nextDueDate })
        AccountsUiState(
            direction = dir,
            active = active,
            closed = mine.filter { it.loan.status != LoanStatus.ACTIVE },
            summary = AccountsSummary(
                pendingCents = active.sumOf { it.state.balanceCents },
                originalCents = mine.sumOf { it.loan.terms.principalCents },
                recoveredCents = mine.sumOf { it.state.totalCapitalPaidCents },
                interestCents = mine.sumOf { it.state.totalInterestPaidCents },
            ),
            loading = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AccountsUiState())

    fun setDirection(d: LoanDirection) {
        direction.value = d
    }
}
