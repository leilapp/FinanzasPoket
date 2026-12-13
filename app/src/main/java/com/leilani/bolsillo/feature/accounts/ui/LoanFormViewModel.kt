package com.leilani.bolsillo.feature.accounts.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.leilani.bolsillo.core.money.Money
import com.leilani.bolsillo.core.time.AppClock
import com.leilani.bolsillo.feature.accounts.domain.Loan
import com.leilani.bolsillo.feature.accounts.domain.LoanDirection
import com.leilani.bolsillo.feature.accounts.domain.LoanRepository
import com.leilani.bolsillo.feature.accounts.domain.LoanTerms
import com.leilani.bolsillo.feature.accounts.domain.PaymentFrequency
import com.leilani.bolsillo.feature.movements.domain.Profile
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate
import javax.inject.Inject

data class LoanFormState(
    val id: Long = 0,
    val direction: LoanDirection = LoanDirection.LENT,
    val name: String = "",
    val phone: String = "",
    val amount: String = "",
    val startDate: LocalDate,
    val rate: String = "0",
    val frequency: PaymentFrequency = PaymentFrequency.MONTHLY,
    val installment: String = "",
    val firstDueDate: LocalDate,
    /** true cuando la persona cambió la primera fecha a mano (ya no se recalcula sola). */
    val firstDueEdited: Boolean = false,
    val profile: Profile = Profile.PERSONAL,
    val notes: String = "",
    val termsLocked: Boolean = false,
    val finished: Boolean = false,
    val error: String? = null,
) {
    val amountCents: Long? get() = parseCents(amount)
    val installmentCents: Long? get() = if (installment.isBlank()) 0 else parseCents(installment)
    val rateValue: BigDecimal? get() = rate.replace(',', '.').toBigDecimalOrNull()?.takeIf { it.signum() >= 0 }
    val isValid: Boolean
        get() = name.isNotBlank() && (amountCents ?: 0) > 0 && rateValue != null && installmentCents != null &&
            !firstDueDate.isBefore(startDate)

    companion object {
        fun parseCents(text: String): Long? = text.replace(",", "").trim().toBigDecimalOrNull()
            ?.takeIf { it.signum() >= 0 }?.let { runCatching { Money.toCents(it) }.getOrNull() }

        fun defaultFirstDue(start: LocalDate, f: PaymentFrequency): LocalDate = when (f) {
            PaymentFrequency.WEEKLY -> start.plusWeeks(1)
            PaymentFrequency.BIWEEKLY -> start.plusDays(15)
            PaymentFrequency.MONTHLY, PaymentFrequency.SINGLE -> start.plusMonths(1)
        }
    }
}

@HiltViewModel
class LoanFormViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: LoanRepository,
    clock: AppClock,
) : ViewModel() {

    private val loanId: Long = savedStateHandle.get<Long>(ARG_ID) ?: 0L
    private val initialDirection = savedStateHandle.get<String>(ARG_DIRECTION)
        ?.let { runCatching { LoanDirection.valueOf(it) }.getOrNull() } ?: LoanDirection.LENT

    private val today = clock.today()
    private val _state = MutableStateFlow(
        LoanFormState(direction = initialDirection, startDate = today, firstDueDate = LoanFormState.defaultFirstDue(today, PaymentFrequency.MONTHLY)),
    )
    val state: StateFlow<LoanFormState> = _state.asStateFlow()

    init {
        if (loanId != 0L) {
            viewModelScope.launch {
                val o = repository.overview(loanId, today) ?: return@launch
                val l = o.loan
                _state.value = LoanFormState(
                    id = l.id, direction = l.direction, name = l.personName, phone = l.phone.orEmpty(),
                    amount = Money.toPesos(l.terms.principalCents).toPlainString(), startDate = l.terms.startDate,
                    rate = l.terms.monthlyRatePercent.stripTrailingZeros().toPlainString(), frequency = l.terms.frequency,
                    installment = if (l.terms.installmentCapitalCents == 0L) "" else Money.toPesos(l.terms.installmentCapitalCents).toPlainString(),
                    firstDueDate = l.terms.firstDueDate, firstDueEdited = true, profile = l.profile, notes = l.notes.orEmpty(),
                    termsLocked = o.payments.isNotEmpty(),
                )
            }
        }
    }

    fun update(transform: (LoanFormState) -> LoanFormState) = _state.update { old ->
        val new = transform(old)
        if (!new.firstDueEdited && (new.startDate != old.startDate || new.frequency != old.frequency)) {
            new.copy(firstDueDate = LoanFormState.defaultFirstDue(new.startDate, new.frequency))
        } else new
    }

    fun save() {
        val s = _state.value
        if (!s.isValid) return
        val terms = LoanTerms(
            principalCents = s.amountCents!!,
            monthlyRatePercent = s.rateValue!!,
            frequency = s.frequency,
            installmentCapitalCents = if (s.frequency == PaymentFrequency.SINGLE) 0 else s.installmentCents!!,
            startDate = s.startDate,
            firstDueDate = s.firstDueDate,
        )
        val loan = Loan(
            id = s.id, direction = s.direction, personName = s.name, phone = s.phone.ifBlank { null },
            terms = terms, profile = s.profile, notes = s.notes.ifBlank { null },
        )
        viewModelScope.launch {
            if (s.id == 0L) repository.create(loan) else repository.update(loan)
            _state.update { it.copy(finished = true) }
        }
    }

    companion object {
        const val ARG_ID = "id"
        const val ARG_DIRECTION = "direccion"
    }
}
