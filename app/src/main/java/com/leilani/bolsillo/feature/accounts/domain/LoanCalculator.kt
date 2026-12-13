package com.leilani.bolsillo.feature.accounts.domain

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Lógica de intereses de préstamos. Kotlin puro, sin Android.
 *
 * Reglas:
 * - Interés sobre saldo insoluto (lo que todavía se debe).
 * - Si se paga justo en la fecha de la cuota y el periodo anterior se cerró en su fecha
 *   programada, el interés es saldo × tasa del periodo:
 *   mensual = tasa; quincenal = tasa / 2; semanal = tasa × 7 / 30.
 * - En cualquier otro caso (pagos adelantados, atrasados, pago único, periodos con abonos
 *   a capital fuera de fecha), el interés se prorratea por días:
 *   saldo × tasa mensual / 30 × días transcurridos desde la última liquidación de interés.
 * - Si el saldo cambió dentro del periodo por un abono a capital, cada tramo se cobra
 *   con su propio saldo.
 * - Un pago normal cubre primero el interés (más el interés pendiente de pagos que no
 *   alcanzaron) y el resto va a capital.
 * - Todo se calcula con BigDecimal y se redondea a centavos con HALF_EVEN al final.
 */
object LoanCalculator {

    private val MC = MathContext(34, RoundingMode.HALF_EVEN)
    private val HUNDRED = BigDecimal(100)
    private val THIRTY = BigDecimal(30)
    const val MAX_PLAN_INSTALLMENTS = 600

    /** Tramo de saldo constante desde [from]. */
    data class Segment(val from: LocalDate, val balanceCents: Long)

    data class LoanState(
        val balanceCents: Long,
        /** Interés generado que quedó sin pagar en pagos anteriores. */
        val interestCarryCents: Long,
        val installmentsPaid: Int,
        /** Fecha desde la que corre el interés no liquidado. */
        val lastSettlementDate: LocalDate,
        /** Tramos de saldo desde [lastSettlementDate]. */
        val segments: List<Segment>,
        val totalInterestPaidCents: Long,
        val totalCapitalPaidCents: Long,
        val writtenOffCents: Long,
    ) {
        val isSettled: Boolean get() = balanceCents == 0L && interestCarryCents == 0L
    }

    data class Breakdown(
        val interestCents: Long,
        val capitalCents: Long,
        val balanceAfterCents: Long,
        val interestCarryAfterCents: Long,
        val installmentNumber: Int?,
    )

    data class PlannedInstallment(
        val number: Int,
        val dueDate: LocalDate,
        val interestCents: Long,
        val capitalCents: Long,
        val balanceAfterCents: Long,
    ) {
        val totalCents: Long get() = interestCents + capitalCents
    }

    data class CapitalPaymentPreview(
        val capitalBeforeCents: Long,
        val capitalAfterCents: Long,
        val projectedInterestBeforeCents: Long,
        val projectedInterestAfterCents: Long,
        val newPlan: List<PlannedInstallment>,
    ) {
        val interestSavedCents: Long get() = projectedInterestBeforeCents - projectedInterestAfterCents
    }

    // ---- Calendario ----

    /** Fecha de la cuota [number] (empieza en 1). */
    fun dueDate(terms: LoanTerms, number: Int): LocalDate {
        require(number >= 1)
        val k = (number - 1).toLong()
        return when (terms.frequency) {
            PaymentFrequency.WEEKLY -> terms.firstDueDate.plusWeeks(k)
            PaymentFrequency.BIWEEKLY -> terms.firstDueDate.plusDays(15 * k)
            PaymentFrequency.MONTHLY -> terms.firstDueDate.plusMonths(k)
            PaymentFrequency.SINGLE -> terms.firstDueDate
        }
    }

    /** Fecha de inicio "natural" de un periodo que termina en [due]. */
    private fun periodStartFor(frequency: PaymentFrequency, due: LocalDate): LocalDate = when (frequency) {
        PaymentFrequency.WEEKLY -> due.minusWeeks(1)
        PaymentFrequency.BIWEEKLY -> due.minusDays(15)
        PaymentFrequency.MONTHLY -> due.minusMonths(1)
        PaymentFrequency.SINGLE -> due // nunca coincide salvo préstamos de 0 días
    }

    fun nextDueDate(terms: LoanTerms, state: LoanState): LocalDate? =
        if (state.balanceCents == 0L) null
        else if (terms.frequency == PaymentFrequency.SINGLE) terms.firstDueDate
        else dueDate(terms, state.installmentsPaid + 1)

    /** Días de atraso respecto a la siguiente cuota (0 si va al corriente). */
    fun daysOverdue(terms: LoanTerms, state: LoanState, today: LocalDate): Long {
        val next = nextDueDate(terms, state) ?: return 0
        return ChronoUnit.DAYS.between(next, today).coerceAtLeast(0)
    }

    // ---- Tasas ----

    fun monthlyRate(terms: LoanTerms): BigDecimal = terms.monthlyRatePercent.divide(HUNDRED, MC)

    fun periodRate(terms: LoanTerms): BigDecimal {
        val r = monthlyRate(terms)
        return when (terms.frequency) {
            PaymentFrequency.MONTHLY -> r
            PaymentFrequency.BIWEEKLY -> r.divide(BigDecimal(2), MC)
            PaymentFrequency.WEEKLY -> r.multiply(BigDecimal(7), MC).divide(THIRTY, MC)
            PaymentFrequency.SINGLE -> r // no se usa: el pago único siempre se prorratea por días
        }
    }

    // ---- Estado ----

    fun initialState(terms: LoanTerms) = LoanState(
        balanceCents = terms.principalCents,
        interestCarryCents = 0,
        installmentsPaid = 0,
        lastSettlementDate = terms.startDate,
        segments = listOf(Segment(terms.startDate, terms.principalCents)),
        totalInterestPaidCents = 0,
        totalCapitalPaidCents = 0,
        writtenOffCents = 0,
    )

    /** Reconstruye el estado aplicando el historial en orden. */
    fun state(terms: LoanTerms, payments: List<LoanPayment>): LoanState =
        payments.sortedWith(compareBy({ it.date }, { it.createdAt }, { it.id }))
            .fold(initialState(terms)) { s, p -> applyRecorded(s, p) }

    private fun applyRecorded(s: LoanState, p: LoanPayment): LoanState = when (p.type) {
        LoanPaymentType.CAPITAL -> s.copy(
            balanceCents = p.balanceAfterCents,
            segments = s.segments + Segment(p.date, p.balanceAfterCents),
            totalCapitalPaidCents = s.totalCapitalPaidCents + p.capitalCents,
        )
        LoanPaymentType.NORMAL, LoanPaymentType.ADVANCE -> s.copy(
            balanceCents = p.balanceAfterCents,
            interestCarryCents = p.interestCarryAfterCents,
            installmentsPaid = p.installmentNumber ?: (s.installmentsPaid + 1),
            lastSettlementDate = p.date,
            segments = listOf(Segment(p.date, p.balanceAfterCents)),
            totalInterestPaidCents = s.totalInterestPaidCents + p.interestCents,
            totalCapitalPaidCents = s.totalCapitalPaidCents + p.capitalCents,
        )
        LoanPaymentType.WRITE_OFF -> s.copy(
            balanceCents = 0,
            interestCarryCents = 0,
            lastSettlementDate = p.date,
            segments = listOf(Segment(p.date, 0)),
            writtenOffCents = s.writtenOffCents + p.capitalCents,
        )
    }

    // ---- Interés ----

    /**
     * Interés generado y no pagado al día [date] (sin incluir el interés pendiente anterior).
     */
    fun accruedInterestCents(terms: LoanTerms, state: LoanState, date: LocalDate): Long =
        toCents(accruedInterest(terms, state, date))

    /** Interés total a cubrir si se paga en [date]: generado + pendiente. */
    fun interestDueCents(terms: LoanTerms, state: LoanState, date: LocalDate): Long =
        accruedInterestCents(terms, state, date) + state.interestCarryCents

    private fun accruedInterest(terms: LoanTerms, state: LoanState, date: LocalDate): BigDecimal {
        if (terms.monthlyRatePercent.signum() == 0 || !date.isAfter(state.lastSettlementDate)) return BigDecimal.ZERO
        // balance × días, por tramos
        var balanceDays = BigDecimal.ZERO
        val segs = state.segments.filter { it.from.isBefore(date) }
        segs.forEachIndexed { i, seg ->
            val end = segs.getOrNull(i + 1)?.from ?: date
            val days = ChronoUnit.DAYS.between(seg.from, end)
            if (days > 0) balanceDays = balanceDays.add(BigDecimal.valueOf(seg.balanceCents).multiply(BigDecimal.valueOf(days)))
        }
        val totalDays = ChronoUnit.DAYS.between(state.lastSettlementDate, date)
        return if (isOnSchedule(terms, state, date) && totalDays > 0) {
            // saldo promedio del periodo × tasa del periodo
            balanceDays.divide(BigDecimal.valueOf(totalDays), MC).multiply(periodRate(terms), MC)
        } else {
            balanceDays.multiply(monthlyRate(terms), MC).divide(THIRTY, MC)
        }
    }

    /** ¿Se paga justo en la fecha de la cuota y el periodo arrancó en su fecha programada? */
    fun isOnSchedule(terms: LoanTerms, state: LoanState, date: LocalDate): Boolean {
        if (terms.frequency == PaymentFrequency.SINGLE) return false
        val next = nextDueDate(terms, state) ?: return false
        if (date != next) return false
        return if (state.installmentsPaid == 0) {
            // Primer periodo: solo si dura exactamente un periodo desde la fecha del préstamo.
            state.lastSettlementDate == terms.startDate && periodStartFor(terms.frequency, next) == terms.startDate
        } else {
            state.lastSettlementDate == dueDate(terms, state.installmentsPaid)
        }
    }

    private fun toCents(value: BigDecimal): Long = value.setScale(0, RoundingMode.HALF_EVEN).longValueExact()

    // ---- Pagos ----

    /** Monto máximo que se puede pagar en [date] (liquidar todo). */
    fun payoffCents(terms: LoanTerms, state: LoanState, date: LocalDate): Long =
        state.balanceCents + interestDueCents(terms, state, date)

    /** Monto sugerido para la siguiente cuota pagada en [date]. */
    fun suggestedInstallmentCents(terms: LoanTerms, state: LoanState, date: LocalDate): Long {
        val capital = installmentCapital(terms, state.balanceCents)
        return capital + interestDueCents(terms, state, date)
    }

    private fun installmentCapital(terms: LoanTerms, balance: Long): Long =
        if (terms.frequency == PaymentFrequency.SINGLE || terms.installmentCapitalCents <= 0) balance
        else minOf(terms.installmentCapitalCents, balance)

    /**
     * Desglose de un pago. No modifica nada: usar [applyBreakdown] para obtener el estado nuevo.
     * @throws IllegalArgumentException si el monto excede lo que se debe.
     */
    fun breakdown(terms: LoanTerms, state: LoanState, type: LoanPaymentType, date: LocalDate, amountCents: Long): Breakdown {
        require(!date.isBefore(state.lastSettlementDate)) { "La fecha del pago no puede ser anterior al último pago" }
        state.segments.lastOrNull()?.let { require(!date.isBefore(it.from)) { "La fecha del pago no puede ser anterior al último abono" } }
        return when (type) {
            LoanPaymentType.CAPITAL -> {
                require(amountCents in 1..state.balanceCents) { "El abono debe ser mayor a 0 y no exceder el capital pendiente" }
                Breakdown(0, amountCents, state.balanceCents - amountCents, state.interestCarryCents, null)
            }
            LoanPaymentType.NORMAL, LoanPaymentType.ADVANCE -> {
                val interestDue = interestDueCents(terms, state, date)
                require(amountCents > 0) { "El pago debe ser mayor a 0" }
                require(amountCents <= state.balanceCents + interestDue) { "El pago excede lo que se debe" }
                val interest = minOf(amountCents, interestDue)
                val capital = amountCents - interest
                Breakdown(
                    interestCents = interest,
                    capitalCents = capital,
                    balanceAfterCents = state.balanceCents - capital,
                    interestCarryAfterCents = interestDue - interest,
                    installmentNumber = state.installmentsPaid + 1,
                )
            }
            LoanPaymentType.WRITE_OFF -> Breakdown(0, state.balanceCents, 0, 0, null)
        }
    }

    fun applyBreakdown(state: LoanState, type: LoanPaymentType, date: LocalDate, b: Breakdown): LoanState =
        applyRecorded(
            state,
            LoanPayment(
                loanId = 0, type = type, date = date, amountCents = b.interestCents + b.capitalCents,
                interestCents = b.interestCents, capitalCents = b.capitalCents, balanceAfterCents = b.balanceAfterCents,
                interestCarryAfterCents = b.interestCarryAfterCents, installmentNumber = b.installmentNumber,
                paymentMethod = com.leilani.bolsillo.feature.movements.domain.PaymentMethod.CASH,
            ),
        )

    // ---- Plan ----

    /**
     * Plan de pagos restante suponiendo que cada cuota se paga en su fecha con el monto acordado.
     */
    fun projectPlan(terms: LoanTerms, state: LoanState): List<PlannedInstallment> {
        val plan = mutableListOf<PlannedInstallment>()
        var s = state
        while (s.balanceCents > 0 && plan.size < MAX_PLAN_INSTALLMENTS) {
            val due = nextDueDate(terms, s) ?: break
            val effectiveDate = if (due.isBefore(s.lastSettlementDate)) s.lastSettlementDate else due
            val interest = interestDueCents(terms, s, effectiveDate)
            val capital = installmentCapital(terms, s.balanceCents)
            val b = Breakdown(interest, capital, s.balanceCents - capital, 0, s.installmentsPaid + 1)
            plan += PlannedInstallment(s.installmentsPaid + 1, due, interest, capital, b.balanceAfterCents)
            s = applyBreakdown(s, LoanPaymentType.NORMAL, effectiveDate, b)
        }
        return plan
    }

    fun projectedInterestCents(terms: LoanTerms, state: LoanState): Long =
        projectPlan(terms, state).sumOf { it.interestCents }

    /** Vista previa de un abono a capital: antes → después y cuánto interés se ahorra. */
    fun previewCapitalPayment(terms: LoanTerms, state: LoanState, date: LocalDate, amountCents: Long): CapitalPaymentPreview {
        val b = breakdown(terms, state, LoanPaymentType.CAPITAL, date, amountCents)
        val after = applyBreakdown(state, LoanPaymentType.CAPITAL, date, b)
        // Para comparar igual, el "antes" también supone que el saldo se queda igual a partir de esa fecha.
        val before = state.copy(segments = state.segments + Segment(date, state.balanceCents))
        return CapitalPaymentPreview(
            capitalBeforeCents = state.balanceCents,
            capitalAfterCents = after.balanceCents,
            projectedInterestBeforeCents = projectedInterestCents(terms, before),
            projectedInterestAfterCents = projectedInterestCents(terms, after),
            newPlan = projectPlan(terms, after),
        )
    }
}
