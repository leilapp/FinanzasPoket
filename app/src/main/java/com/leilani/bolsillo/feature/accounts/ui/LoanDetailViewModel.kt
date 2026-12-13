package com.leilani.bolsillo.feature.accounts.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.leilani.bolsillo.core.time.AppClock
import com.leilani.bolsillo.feature.accounts.domain.LoanCalculator
import com.leilani.bolsillo.feature.accounts.domain.LoanOverview
import com.leilani.bolsillo.feature.accounts.domain.LoanPaymentType
import com.leilani.bolsillo.feature.accounts.domain.LoanRepository
import com.leilani.bolsillo.feature.movements.domain.PaymentMethod
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LoanDetailState(
    val overview: LoanOverview? = null,
    val plan: List<LoanCalculator.PlannedInstallment> = emptyList(),
    val loading: Boolean = true,
)

@HiltViewModel
class LoanDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: LoanRepository,
    private val clock: AppClock,
) : ViewModel() {

    val loanId: Long = savedStateHandle.get<Long>(ARG_ID) ?: 0L

    val state: StateFlow<LoanDetailState> = repository.observeOverview(loanId, clock.today())
        .map { o -> LoanDetailState(o, o?.let { LoanCalculator.projectPlan(it.loan.terms, it.state) }.orEmpty(), loading = false) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LoanDetailState())

    private val _deleted = MutableStateFlow(false)
    val deleted: StateFlow<Boolean> = _deleted.asStateFlow()

    fun writeOff() {
        viewModelScope.launch {
            repository.registerPayment(loanId, LoanPaymentType.WRITE_OFF, clock.today(), 0, PaymentMethod.CASH, null)
        }
    }

    fun deleteLastPayment() {
        viewModelScope.launch { repository.deleteLastPayment(loanId) }
    }

    fun deleteLoan() {
        viewModelScope.launch {
            repository.delete(loanId)
            _deleted.value = true
        }
    }

    companion object {
        const val ARG_ID = "id"
    }
}
