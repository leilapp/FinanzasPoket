package com.leilani.bolsillo.feature.accounts.domain

import com.leilani.bolsillo.feature.accounts.domain.LoanCalculator.LoanState
import com.leilani.bolsillo.feature.accounts.domain.LoanPaymentType.ADVANCE
import com.leilani.bolsillo.feature.accounts.domain.LoanPaymentType.CAPITAL
import com.leilani.bolsillo.feature.accounts.domain.LoanPaymentType.NORMAL
import com.leilani.bolsillo.feature.accounts.domain.LoanPaymentType.WRITE_OFF
import com.leilani.bolsillo.feature.movements.domain.PaymentMethod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class LoanCalculatorTest {

    private val calc = LoanCalculator
    private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day)

    /** $10,000 al 5 % mensual, cuotas mensuales de $2,500 de capital, desde 15 ene 2026. */
    private val monthly = LoanTerms(
        principalCents = 1_000_000,
        monthlyRatePercent = BigDecimal("5"),
        frequency = PaymentFrequency.MONTHLY,
        installmentCapitalCents = 250_000,
        startDate = d(2026, 1, 15),
        firstDueDate = d(2026, 2, 15),
    )

    private fun pay(terms: LoanTerms, s: LoanState, type: LoanPaymentType, date: LocalDate, amount: Long): Pair<LoanCalculator.Breakdown, LoanState> {
        val b = calc.breakdown(terms, s, type, date, amount)
        return b to calc.applyBreakdown(s, type, date, b)
    }

    // ---------- Calendario ----------

    @Test
    fun `fechas de cuotas por periodicidad`() {
        assertEquals(d(2026, 3, 15), calc.dueDate(monthly, 2))
        assertEquals(d(2026, 2, 22), calc.dueDate(monthly.copy(frequency = PaymentFrequency.WEEKLY, firstDueDate = d(2026, 2, 15)), 2))
        assertEquals(d(2026, 3, 2), calc.dueDate(monthly.copy(frequency = PaymentFrequency.BIWEEKLY), 2))
        assertEquals(d(2026, 2, 15), calc.dueDate(monthly.copy(frequency = PaymentFrequency.SINGLE), 5))
        // fin de mes
        val eom = monthly.copy(startDate = d(2026, 12, 31), firstDueDate = d(2027, 1, 31))
        assertEquals(d(2027, 2, 28), calc.dueDate(eom, 2))
    }

    // ---------- Interés del periodo ----------

    @Test
    fun `pago normal en fecha cobra saldo por tasa del periodo y el resto a capital`() {
        val s0 = calc.initialState(monthly)
        assertTrue(calc.isOnSchedule(monthly, s0, d(2026, 2, 15)))
        assertEquals(50_000, calc.interestDueCents(monthly, s0, d(2026, 2, 15)))
        assertEquals(300_000, calc.suggestedInstallmentCents(monthly, s0, d(2026, 2, 15)))
        val (b, s1) = pay(monthly, s0, NORMAL, d(2026, 2, 15), 300_000)
        assertEquals(50_000, b.interestCents)
        assertEquals(250_000, b.capitalCents)
        assertEquals(750_000, b.balanceAfterCents)
        assertEquals(1, b.installmentNumber)
        assertEquals(d(2026, 3, 15), calc.nextDueDate(monthly, s1))
        // La siguiente en fecha: 7,500 × 5 % = 375 aunque febrero tenga 28 días
        assertEquals(37_500, calc.interestDueCents(monthly, s1, d(2026, 3, 15)))
    }

    @Test
    fun `tasa del periodo semanal y quincenal`() {
        val weekly = monthly.copy(frequency = PaymentFrequency.WEEKLY, firstDueDate = d(2026, 1, 22))
        // 5 % × 7 / 30 = 1.1666…% de 10,000 = 116.67
        assertEquals(11_667, calc.interestDueCents(weekly, calc.initialState(weekly), d(2026, 1, 22)))
        val biweekly = monthly.copy(frequency = PaymentFrequency.BIWEEKLY, firstDueDate = d(2026, 1, 30))
        assertEquals(25_000, calc.interestDueCents(biweekly, calc.initialState(biweekly), d(2026, 1, 30)))
    }

    @Test
    fun `tasa cero no genera intereses`() {
        val zero = monthly.copy(monthlyRatePercent = BigDecimal.ZERO)
        val s0 = calc.initialState(zero)
        assertEquals(0, calc.interestDueCents(zero, s0, d(2026, 6, 1)))
        val plan = calc.projectPlan(zero, s0)
        assertEquals(4, plan.size)
        assertTrue(plan.all { it.interestCents == 0L && it.capitalCents == 250_000L })
        assertEquals(0, plan.last().balanceAfterCents)
    }

    // ---------- Prorrateo por días ----------

    @Test
    fun `adelantar pago cobra menos interes por dias`() {
        val (_, s1) = pay(monthly, calc.initialState(monthly), NORMAL, d(2026, 2, 15), 300_000)
        // 15 feb → 5 mar = 18 días: 7,500 × 5 % / 30 × 18 = 225
        assertFalse(calc.isOnSchedule(monthly, s1, d(2026, 3, 5)))
        assertEquals(22_500, calc.interestDueCents(monthly, s1, d(2026, 3, 5)))
        val (b, s2) = pay(monthly, s1, ADVANCE, d(2026, 3, 5), 272_500)
        assertEquals(22_500, b.interestCents)
        assertEquals(250_000, b.capitalCents)
        assertEquals(2, b.installmentNumber)
        assertEquals(d(2026, 4, 15), calc.nextDueDate(monthly, s2))
        // La cuota 3 ya no arrancó en fecha programada → se prorratea: 5,000 × 5 %/30 × 41 días = 341.67
        assertEquals(34_167, calc.interestDueCents(monthly, s2, d(2026, 4, 15)))
    }

    @Test
    fun `pago atrasado cobra mas interes y marca dias de atraso`() {
        val (_, s1) = pay(monthly, calc.initialState(monthly), NORMAL, d(2026, 2, 15), 300_000)
        assertEquals(10, calc.daysOverdue(monthly, s1, d(2026, 3, 25)))
        assertEquals(0, calc.daysOverdue(monthly, s1, d(2026, 3, 15)))
        // 38 días: 7,500 × 5 %/30 × 38 = 475
        assertEquals(47_500, calc.interestDueCents(monthly, s1, d(2026, 3, 25)))
    }

    @Test
    fun `primer periodo irregular se prorratea`() {
        val irregular = monthly.copy(firstDueDate = d(2026, 2, 20)) // 36 días
        val s0 = calc.initialState(irregular)
        assertFalse(calc.isOnSchedule(irregular, s0, d(2026, 2, 20)))
        assertEquals(60_000, calc.interestDueCents(irregular, s0, d(2026, 2, 20)))
    }

    @Test
    fun `pago unico se prorratea por dias`() {
        val single = monthly.copy(frequency = PaymentFrequency.SINGLE, installmentCapitalCents = 0, firstDueDate = d(2026, 3, 15))
        val s0 = calc.initialState(single)
        // 15 ene → 15 mar = 59 días: 10,000 × 5 %/30 × 59 = 983.33
        assertEquals(98_333, calc.interestDueCents(single, s0, d(2026, 3, 15)))
        assertEquals(1_098_333, calc.payoffCents(single, s0, d(2026, 3, 15)))
        val plan = calc.projectPlan(single, s0)
        assertEquals(1, plan.size)
        assertEquals(1_000_000, plan[0].capitalCents)
        val (b, s1) = pay(single, s0, NORMAL, d(2026, 3, 15), 1_098_333)
        assertEquals(0, b.balanceAfterCents)
        assertTrue(s1.isSettled)
        assertNull(calc.nextDueDate(single, s1))
    }

    @Test
    fun `año bisiesto cuenta el 29 de febrero`() {
        val single = monthly.copy(frequency = PaymentFrequency.SINGLE, startDate = d(2028, 2, 1), firstDueDate = d(2028, 3, 1))
        // 29 días en 2028: 10,000 × 5 %/30 × 29 = 483.33
        assertEquals(48_333, calc.interestDueCents(single, calc.initialState(single), d(2028, 3, 1)))
    }

    // ---------- Pagos parciales ----------

    @Test
    fun `pago menor al interes deja interes pendiente`() {
        val (b, s1) = pay(monthly, calc.initialState(monthly), NORMAL, d(2026, 2, 15), 10_000)
        assertEquals(10_000, b.interestCents)
        assertEquals(0, b.capitalCents)
        assertEquals(40_000, b.interestCarryAfterCents)
        assertEquals(1_000_000, s1.balanceCents)
        // Siguiente cuota en fecha: 500 generados + 400 pendientes
        assertEquals(90_000, calc.interestDueCents(monthly, s1, d(2026, 3, 15)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `no se puede pagar mas de lo que se debe`() {
        val s0 = calc.initialState(monthly)
        calc.breakdown(monthly, s0, NORMAL, d(2026, 2, 15), calc.payoffCents(monthly, s0, d(2026, 2, 15)) + 1)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `no se acepta un pago con fecha anterior al ultimo`() {
        val (_, s1) = pay(monthly, calc.initialState(monthly), NORMAL, d(2026, 2, 15), 300_000)
        calc.breakdown(monthly, s1, NORMAL, d(2026, 2, 10), 1_000)
    }

    @Test
    fun `liquidar todo deja saldo e interes en cero`() {
        val (_, s1) = pay(monthly, calc.initialState(monthly), NORMAL, d(2026, 2, 15), 300_000)
        val payoff = calc.payoffCents(monthly, s1, d(2026, 2, 25)) // 7,500 + 7,500×5%/30×10 = 7,625
        assertEquals(762_500, payoff)
        val (_, s2) = pay(monthly, s1, NORMAL, d(2026, 2, 25), payoff)
        assertTrue(s2.isSettled)
        assertEquals(62_500, s2.totalInterestPaidCents)
        assertEquals(1_000_000, s2.totalCapitalPaidCents)
    }

    // ---------- Abono a capital ----------

    @Test
    fun `abono a capital baja el saldo y los intereses futuros`() {
        val (_, s1) = pay(monthly, calc.initialState(monthly), NORMAL, d(2026, 2, 15), 300_000)
        assertEquals(75_000, calc.projectedInterestCents(monthly, s1)) // 375 + 250 + 125
        val preview = calc.previewCapitalPayment(monthly, s1, d(2026, 2, 25), 200_000)
        assertEquals(750_000, preview.capitalBeforeCents)
        assertEquals(550_000, preview.capitalAfterCents)
        assertEquals(75_000, preview.projectedInterestBeforeCents)
        // Cuota 2 en fecha con saldo promedio: (7,500×10 + 5,500×18)/28 × 5 % = 310.71
        assertEquals(31_071, preview.newPlan[0].interestCents)
        // Luego 3,000 × 5 % = 150 y 500 × 5 % = 25
        assertEquals(listOf(31_071L, 15_000L, 2_500L), preview.newPlan.map { it.interestCents })
        assertEquals(48_571, preview.projectedInterestAfterCents)
        assertEquals(26_429, preview.interestSavedCents)
        assertEquals(listOf(250_000L, 250_000L, 50_000L), preview.newPlan.map { it.capitalCents })
    }

    @Test
    fun `abono a capital no cuenta como cuota ni liquida interes`() {
        val s0 = calc.initialState(monthly)
        val (b, s1) = pay(monthly, s0, CAPITAL, d(2026, 1, 25), 500_000)
        assertNull(b.installmentNumber)
        assertEquals(0, s1.installmentsPaid)
        assertEquals(d(2026, 1, 15), s1.lastSettlementDate)
        assertEquals(d(2026, 2, 15), calc.nextDueDate(monthly, s1))
        // (10,000×10 + 5,000×21)/31 × 5 % = 330.65
        assertEquals(33_065, calc.interestDueCents(monthly, s1, d(2026, 2, 15)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `abono mayor al capital no se permite`() {
        calc.breakdown(monthly, calc.initialState(monthly), CAPITAL, d(2026, 1, 20), 1_000_001)
    }

    // ---------- Perdón / pérdida ----------

    @Test
    fun `dar por perdido registra el saldo pendiente`() {
        val (_, s1) = pay(monthly, calc.initialState(monthly), NORMAL, d(2026, 2, 15), 300_000)
        val (b, s2) = pay(monthly, s1, WRITE_OFF, d(2026, 5, 1), 0)
        assertEquals(750_000, b.capitalCents)
        assertEquals(0, s2.balanceCents)
        assertEquals(750_000, s2.writtenOffCents)
        assertTrue(calc.projectPlan(monthly, s2).isEmpty())
    }

    // ---------- Plan y reconstrucción ----------

    @Test
    fun `plan completo del prestamo`() {
        val plan = calc.projectPlan(monthly, calc.initialState(monthly))
        assertEquals(listOf(50_000L, 37_500L, 25_000L, 12_500L), plan.map { it.interestCents })
        assertEquals(listOf(d(2026, 2, 15), d(2026, 3, 15), d(2026, 4, 15), d(2026, 5, 15)), plan.map { it.dueDate })
        assertEquals(listOf(750_000L, 500_000L, 250_000L, 0L), plan.map { it.balanceAfterCents })
        assertEquals(300_000, plan[0].totalCents)
    }

    @Test
    fun `cuota de capital que no divide exacto deja una ultima cuota menor`() {
        val t = monthly.copy(installmentCapitalCents = 300_000, monthlyRatePercent = BigDecimal.ZERO)
        assertEquals(listOf(300_000L, 300_000L, 300_000L, 100_000L), calc.projectPlan(t, calc.initialState(t)).map { it.capitalCents })
    }

    @Test
    fun `el estado se reconstruye igual desde el historial`() {
        var s = calc.initialState(monthly)
        val history = mutableListOf<LoanPayment>()
        listOf(
            Triple(NORMAL, d(2026, 2, 15), 300_000L),
            Triple(CAPITAL, d(2026, 2, 25), 200_000L),
            Triple(ADVANCE, d(2026, 3, 10), 280_000L),
        ).forEachIndexed { i, (type, date, amount) ->
            val b = calc.breakdown(monthly, s, type, date, amount)
            s = calc.applyBreakdown(s, type, date, b)
            history += LoanPayment(
                id = i + 1L, loanId = 1, type = type, date = date, amountCents = amount,
                interestCents = b.interestCents, capitalCents = b.capitalCents, balanceAfterCents = b.balanceAfterCents,
                interestCarryAfterCents = b.interestCarryAfterCents, installmentNumber = b.installmentNumber,
                paymentMethod = PaymentMethod.TRANSFER, createdAt = i.toLong(),
            )
        }
        assertEquals(s, calc.state(monthly, history.shuffled()))
        assertEquals(2, s.installmentsPaid)
    }

    @Test
    fun `redondeo HALF_EVEN a centavos`() {
        // 100 centavos × 2.5 % = 2.5 → 2 ; × 7.5 % = 7.5 → 8
        val a = monthly.copy(principalCents = 100, monthlyRatePercent = BigDecimal("5"), frequency = PaymentFrequency.BIWEEKLY, firstDueDate = d(2026, 1, 30))
        assertEquals(2, calc.interestDueCents(a, calc.initialState(a), d(2026, 1, 30)))
        val b = a.copy(monthlyRatePercent = BigDecimal("15"))
        assertEquals(8, calc.interestDueCents(b, calc.initialState(b), d(2026, 1, 30)))
    }

    @Test
    fun `tasa con decimales`() {
        val t = monthly.copy(monthlyRatePercent = BigDecimal("3.75"))
        assertEquals(37_500, calc.interestDueCents(t, calc.initialState(t), d(2026, 2, 15)))
    }
}
