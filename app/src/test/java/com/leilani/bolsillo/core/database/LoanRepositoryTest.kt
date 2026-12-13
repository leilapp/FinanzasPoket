package com.leilani.bolsillo.core.database

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.leilani.bolsillo.feature.accounts.data.LoanRepositoryImpl
import com.leilani.bolsillo.feature.accounts.domain.Loan
import com.leilani.bolsillo.feature.accounts.domain.LoanDirection
import com.leilani.bolsillo.feature.accounts.domain.LoanPaymentType
import com.leilani.bolsillo.feature.accounts.domain.LoanStatus
import com.leilani.bolsillo.feature.accounts.domain.LoanTerms
import com.leilani.bolsillo.feature.accounts.domain.PaymentFrequency
import com.leilani.bolsillo.feature.movements.domain.MovementSource
import com.leilani.bolsillo.feature.movements.domain.MovementType
import com.leilani.bolsillo.feature.movements.domain.PaymentMethod
import com.leilani.bolsillo.feature.movements.domain.Profile
import com.leilani.bolsillo.feature.movements.domain.ProfileFilter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.math.BigDecimal
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class LoanRepositoryTest : DatabaseTestBase() {

    private lateinit var repo: LoanRepositoryImpl
    private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day)

    private fun loan(direction: LoanDirection) = Loan(
        direction = direction, personName = "Ana López", phone = "5512345678",
        terms = LoanTerms(1_000_000, BigDecimal("5"), PaymentFrequency.MONTHLY, 250_000, d(2026, 1, 15), d(2026, 2, 15)),
        profile = Profile.PERSONAL, notes = null,
    )

    @Before
    fun setUpRepo() {
        repo = LoanRepositoryImpl(db, clock)
    }

    private suspend fun allMovements() = db.movementDao().observeInRange(0, 100_000, null).first()

    @Test
    fun `prestar baja el dinero disponible sin ser egreso y el interes cobrado es ingreso`() = runTest {
        val id = repo.create(loan(LoanDirection.LENT))
        assertEquals(-1_000_000L, repo.observeCashEffect(ProfileFilter.ALL).first())
        assertTrue(allMovements().isEmpty()) // prestar no es egreso

        val p = repo.registerPayment(id, LoanPaymentType.NORMAL, d(2026, 2, 15), 300_000, PaymentMethod.TRANSFER, null)
        assertEquals(50_000, p.interestCents)
        assertEquals(250_000, p.capitalCents)

        val movements = allMovements()
        assertEquals(1, movements.size)
        val m = movements.single()
        assertEquals(MovementType.INCOME, m.movement.type)
        assertEquals(50_000L, m.movement.amountCents)
        assertEquals(MovementSource.LOAN_INTEREST, m.movement.source)
        assertEquals("Intereses de préstamos", m.subName)
        assertEquals("Rendimientos financieros", m.parentName)

        // Disponible: -10,000 + 2,500 de capital + 500 de interés (ingreso)
        val net = db.movementDao().observeNetAllTime(null).first()
        assertEquals(-700_000L, net + repo.observeCashEffect(ProfileFilter.ALL).first())
    }

    @Test
    fun `en yo debo el interes es egreso y el capital no`() = runTest {
        val id = repo.create(loan(LoanDirection.BORROWED))
        assertEquals(1_000_000L, repo.observeCashEffect(ProfileFilter.ALL).first())
        repo.registerPayment(id, LoanPaymentType.NORMAL, d(2026, 2, 15), 300_000, PaymentMethod.CASH, null)
        val m = allMovements().single()
        assertEquals(MovementType.EXPENSE, m.movement.type)
        assertEquals(50_000L, m.movement.amountCents)
        assertEquals("Deudas e impuestos", m.parentName)
        assertEquals(750_000L, repo.observeCashEffect(ProfileFilter.ALL).first())
    }

    @Test
    fun `dar por perdido registra egreso pero no vuelve a bajar el disponible`() = runTest {
        val id = repo.create(loan(LoanDirection.LENT))
        repo.registerPayment(id, LoanPaymentType.NORMAL, d(2026, 2, 15), 300_000, PaymentMethod.CASH, null)
        repo.registerPayment(id, LoanPaymentType.WRITE_OFF, d(2026, 6, 1), 0, PaymentMethod.CASH, null)
        assertEquals(LoanStatus.WRITTEN_OFF, repo.get(id)!!.status)
        val writeOff = allMovements().single { it.movement.source == MovementSource.LOAN_WRITE_OFF }
        assertEquals(MovementType.EXPENSE, writeOff.movement.type)
        assertEquals(750_000L, writeOff.movement.amountCents)
        assertEquals("Préstamo no recuperado", writeOff.subName)
        val available = db.movementDao().observeNetAllTime(null).first() + repo.observeCashEffect(ProfileFilter.ALL).first()
        assertEquals(-700_000L, available)
    }

    @Test
    fun `liquidar cierra la cuenta y borrar el ultimo pago la reabre`() = runTest {
        val id = repo.create(loan(LoanDirection.LENT))
        val payoff = com.leilani.bolsillo.feature.accounts.domain.LoanCalculator.payoffCents(
            loan(LoanDirection.LENT).terms,
            com.leilani.bolsillo.feature.accounts.domain.LoanCalculator.initialState(loan(LoanDirection.LENT).terms),
            d(2026, 2, 15),
        )
        repo.registerPayment(id, LoanPaymentType.NORMAL, d(2026, 2, 15), payoff, PaymentMethod.CASH, null)
        assertEquals(LoanStatus.PAID, repo.get(id)!!.status)
        repo.deleteLastPayment(id)
        assertEquals(LoanStatus.ACTIVE, repo.get(id)!!.status)
        assertTrue(allMovements().isEmpty())
        assertEquals(1_000_000L, repo.overview(id, d(2026, 2, 15))!!.state.balanceCents)
    }

    @Test
    fun `eliminar cuenta borra pagos e intereses`() = runTest {
        val id = repo.create(loan(LoanDirection.LENT))
        repo.registerPayment(id, LoanPaymentType.NORMAL, d(2026, 2, 15), 300_000, PaymentMethod.CASH, null)
        repo.delete(id)
        assertTrue(allMovements().isEmpty())
        assertEquals(0L, repo.observeCashEffect(ProfileFilter.ALL).first())
    }

    @Test
    fun `filtro de perfil en el disponible`() = runTest {
        repo.create(loan(LoanDirection.LENT).copy(profile = Profile.BUSINESS))
        assertEquals(0L, repo.observeCashEffect(ProfileFilter.PERSONAL).first())
        assertEquals(-1_000_000L, repo.observeCashEffect(ProfileFilter.BUSINESS).first())
    }

    @Test
    fun `no se pueden cambiar las condiciones despues del primer pago`() = runTest {
        val id = repo.create(loan(LoanDirection.LENT))
        repo.registerPayment(id, LoanPaymentType.CAPITAL, d(2026, 1, 20), 100_000, PaymentMethod.CASH, null)
        val l = repo.get(id)!!
        repo.update(l.copy(personName = "Ana L.", terms = l.terms.copy(principalCents = 5)))
        val after = repo.get(id)!!
        assertEquals("Ana L.", after.personName)
        assertEquals(1_000_000L, after.terms.principalCents)
    }
}
