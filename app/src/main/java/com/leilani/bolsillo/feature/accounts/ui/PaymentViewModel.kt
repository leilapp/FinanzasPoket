package com.leilani.bolsillo.feature.accounts.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.leilani.bolsillo.core.money.AmountInput
import com.leilani.bolsillo.core.time.AppClock
import com.leilani.bolsillo.feature.accounts.domain.LoanCalculator
import com.leilani.bolsillo.feature.accounts.domain.LoanOverview
import com.leilani.bolsillo.feature.accounts.domain.LoanPaymentType
import com.leilani.bolsillo.feature.accounts.domain.LoanRepository
import com.leilani.bolsillo.feature.movements.domain.PaymentMethod
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

sealed interface PaymentPreview {
    data class Regular(
        val interestCents: Long,
        val capitalCents: Long,
        val balanceBeforeCents: Long,
        val balanceAfterCents: Long,
        val interestDueCents: Long,
        val interestCarryAfterCents: Long,
    ) : PaymentPreview

    data class Capital(val preview: LoanCalculator.CapitalPaymentPreview) : PaymentPreview

    data class Invalid(val reason: String) : PaymentPreview
}

data class PaymentUiState(
    val overview: LoanOverview? = null,
    val type: LoanPaymentType = LoanPaymentType.NORMAL,
    val amount: AmountInput = AmountInput(),
    val date: LocalDate,
    val method: PaymentMethod = PaymentMethod.CASH,
    val note: String = "",
    val agreedCents: Long = 0,
    val payoffCents: Long = 0,
    val preview: PaymentPreview? = null,
    val finished: Boolean = false,
) {
    val canSave: Boolean get() = amount.cents > 0 && (preview is PaymentPreview.Regular || preview is PaymentPreview.Capital)
}

@HiltViewModel
class PaymentViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: LoanRepository,
    private val clock: AppClock,
) : ViewModel() {

    private val loanId: Long = savedStateHandle.get<Long>(ARG_ID) ?: 0L
    private val _state = MutableStateFlow(PaymentUiState(date = clock.today()))
    val state: StateFlow<PaymentUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val o = repository.overview(loanId, clock.today()) ?: return@launch
            // Si la siguiente cuota es en el futuro, el pago normal por defecto se registra en su fecha.
            val next = o.nextDueDate
            _state.update { it.copy(overview = o) }
            recompute(fillAgreed = true)
            if (next != null && next.isAfter(clock.today())) {
                // Pagar hoy algo que vence después es "adelantar".
                setType(LoanPaymentType.ADVANCE)
            }
        }
    }

    fun setType(t: LoanPaymentType) {
        _state.update { it.copy(type = t, amount = AmountInput()) }
        recompute(fillAgreed = t != LoanPaymentType.CAPITAL)
    }

    fun press(c: Char) { _state.update { it.copy(amount = it.amount.press(c)) }; recompute() }
    fun backspace() { _state.update { it.copy(amount = it.amount.backspace()) }; recompute() }
    fun setDate(d: LocalDate) { _state.update { it.copy(date = d) }; recompute(fillAgreed = true) }
    fun setMethod(m: PaymentMethod) = _state.update { it.copy(method = m) }
    fun setNote(n: String) = _state.update { it.copy(note = n.take(140)) }
    fun useAgreed() { _state.update { it.copy(amount = AmountInput.fromCents(it.agreedCents)) }; recompute() }
    fun usePayoff() {
        _state.update {
            val cents = if (it.type == LoanPaymentType.CAPITAL) it.overview?.state?.balanceCents ?: 0 else it.payoffCents
            it.copy(amount = AmountInput.fromCents(cents))
        }
        recompute()
    }

    private fun recompute(fillAgreed: Boolean = false) {
        _state.update { s ->
            val o = s.overview ?: return@update s
            val terms = o.loan.terms
            val agreed = LoanCalculator.suggestedInstallmentCents(terms, o.state, s.date)
            val payoff = LoanCalculator.payoffCents(terms, o.state, s.date)
            val amount = if (fillAgreed && s.type != LoanPaymentType.CAPITAL) AmountInput.fromCents(agreed) else s.amount
            val preview = runCatching {
                when (s.type) {
                    LoanPaymentType.CAPITAL -> if (amount.cents <= 0) null else
                        PaymentPreview.Capital(LoanCalculator.previewCapitalPayment(terms, o.state, s.date, amount.cents))
                    else -> if (amount.cents <= 0) null else {
                        val b = LoanCalculator.breakdown(terms, o.state, s.type, s.date, amount.cents)
                        PaymentPreview.Regular(
                            interestCents = b.interestCents, capitalCents = b.capitalCents,
                            balanceBeforeCents = o.state.balanceCents, balanceAfterCents = b.balanceAfterCents,
                            interestDueCents = LoanCalculator.interestDueCents(terms, o.state, s.date),
                            interestCarryAfterCents = b.interestCarryAfterCents,
                        )
                    }
                }
            }.getOrElse { PaymentPreview.Invalid(it.message.orEmpty()) }
            s.copy(agreedCents = agreed, payoffCents = payoff, amount = amount, preview = preview)
        }
    }

    fun save() {
        val s = _state.value
        if (!s.canSave) return
        viewModelScope.launch {
            repository.registerPayment(loanId, s.type, s.date, s.amount.cents, s.method, s.note.ifBlank { null })
            _state.update { it.copy(finished = true) }
        }
    }

    companion object {
        const val ARG_ID = "id"
    }
}
