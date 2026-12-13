package com.leilani.bolsillo.feature.accounts.domain

import com.leilani.bolsillo.feature.movements.domain.PaymentMethod
import com.leilani.bolsillo.feature.movements.domain.ProfileFilter
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/** Préstamo con su estado calculado, listo para mostrar. */
data class LoanOverview(
    val loan: Loan,
    val payments: List<LoanPayment>,
    val state: LoanCalculator.LoanState,
    val nextDueDate: LocalDate?,
    /** Siguiente cuota si se paga en su fecha (capital + interés). */
    val nextInstallment: LoanCalculator.PlannedInstallment?,
    val daysOverdue: Long,
) {
    val lastPayment: LoanPayment? get() = payments.lastOrNull { it.type != LoanPaymentType.WRITE_OFF }
    val paidFraction: Float
        get() = (loan.terms.principalCents - state.balanceCents).toFloat() / loan.terms.principalCents
}

interface LoanRepository {
    fun observeOverviews(today: LocalDate): Flow<List<LoanOverview>>
    fun observeOverview(id: Long, today: LocalDate): Flow<LoanOverview?>
    suspend fun get(id: Long): Loan?
    suspend fun overview(id: Long, today: LocalDate): LoanOverview?
    suspend fun create(loan: Loan): Long
    /** Solo se pueden cambiar las condiciones si todavía no hay pagos. */
    suspend fun update(loan: Loan)
    suspend fun registerPayment(
        loanId: Long,
        type: LoanPaymentType,
        date: LocalDate,
        amountCents: Long,
        method: PaymentMethod,
        note: String?,
    ): LoanPayment
    suspend fun deleteLastPayment(loanId: Long)
    suspend fun delete(loanId: Long)
    /** Efecto acumulado de los préstamos en el dinero disponible. */
    fun observeCashEffect(filter: ProfileFilter): Flow<Long>
}
