package com.leilani.bolsillo.feature.accounts.domain

import com.leilani.bolsillo.feature.movements.domain.PaymentMethod
import com.leilani.bolsillo.feature.movements.domain.Profile
import java.math.BigDecimal
import java.time.LocalDate

/** LENT = "Me deben" (yo presté). BORROWED = "Yo debo". */
enum class LoanDirection { LENT, BORROWED }

enum class PaymentFrequency { WEEKLY, BIWEEKLY, MONTHLY, SINGLE }

enum class LoanStatus { ACTIVE, PAID, WRITTEN_OFF }

/**
 * NORMAL: cubre primero el interés y el resto va a capital (cuenta como cuota).
 * ADVANCE: adelanta la siguiente cuota; el interés se prorratea por días (cuenta como cuota).
 * CAPITAL: abono a capital (suerte principal); todo va a capital y no cuenta como cuota.
 * WRITE_OFF: se da por perdido o se perdona el saldo.
 */
enum class LoanPaymentType { NORMAL, ADVANCE, CAPITAL, WRITE_OFF }

data class LoanTerms(
    val principalCents: Long,
    /** Tasa MENSUAL en porcentaje, p. ej. 5 = 5 % mensual. Puede ser 0. */
    val monthlyRatePercent: BigDecimal,
    val frequency: PaymentFrequency,
    /** Capital acordado por cuota. 0 = todo en una sola cuota. */
    val installmentCapitalCents: Long,
    val startDate: LocalDate,
    /** Fecha de la primera cuota (o del pago único). */
    val firstDueDate: LocalDate,
) {
    init {
        require(principalCents > 0) { "El monto prestado debe ser mayor a cero" }
        require(monthlyRatePercent.signum() >= 0) { "La tasa no puede ser negativa" }
        require(installmentCapitalCents >= 0)
        require(!firstDueDate.isBefore(startDate)) { "La primera fecha de pago no puede ser antes del préstamo" }
    }
}

data class Loan(
    val id: Long = 0,
    val direction: LoanDirection,
    val personName: String,
    val phone: String?,
    val terms: LoanTerms,
    val profile: Profile,
    val notes: String?,
    val status: LoanStatus = LoanStatus.ACTIVE,
    val closedDate: LocalDate? = null,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
)

data class LoanPayment(
    val id: Long = 0,
    val loanId: Long,
    val type: LoanPaymentType,
    val date: LocalDate,
    val amountCents: Long,
    val interestCents: Long,
    val capitalCents: Long,
    val balanceAfterCents: Long,
    val interestCarryAfterCents: Long,
    val installmentNumber: Int?,
    val paymentMethod: PaymentMethod,
    val note: String? = null,
    val createdAt: Long = 0,
)
