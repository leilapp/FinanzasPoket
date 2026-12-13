package com.leilani.bolsillo.feature.accounts.data

import androidx.room.withTransaction
import com.leilani.bolsillo.core.database.BolsilloDatabase
import com.leilani.bolsillo.core.time.AppClock
import com.leilani.bolsillo.feature.accounts.domain.Loan
import com.leilani.bolsillo.feature.accounts.domain.LoanCalculator
import com.leilani.bolsillo.feature.accounts.domain.LoanDirection
import com.leilani.bolsillo.feature.accounts.domain.LoanOverview
import com.leilani.bolsillo.feature.accounts.domain.LoanPayment
import com.leilani.bolsillo.feature.accounts.domain.LoanPaymentType
import com.leilani.bolsillo.feature.accounts.domain.LoanRepository
import com.leilani.bolsillo.feature.accounts.domain.LoanStatus
import com.leilani.bolsillo.feature.categories.domain.SystemCategoryKeys
import com.leilani.bolsillo.feature.movements.data.MovementEntity
import com.leilani.bolsillo.feature.movements.domain.MovementSource
import com.leilani.bolsillo.feature.movements.domain.MovementType
import com.leilani.bolsillo.feature.movements.domain.PaymentMethod
import com.leilani.bolsillo.feature.movements.domain.ProfileFilter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LoanRepositoryImpl @Inject constructor(
    private val db: BolsilloDatabase,
    private val clock: AppClock,
) : LoanRepository {

    private val dao = db.loanDao()
    private val movementDao = db.movementDao()
    private val categoryDao = db.categoryDao()

    override fun observeOverviews(today: LocalDate): Flow<List<LoanOverview>> =
        combine(dao.observeLoans(), dao.observeAllPayments()) { loans, payments ->
            val byLoan = payments.groupBy { it.loanId }
            loans.map { buildOverview(it.toDomain(), byLoan[it.id].orEmpty().map { p -> p.toDomain() }, today) }
        }

    override fun observeOverview(id: Long, today: LocalDate): Flow<LoanOverview?> =
        combine(dao.observeLoan(id), dao.observePayments(id)) { loan, payments ->
            loan?.let { buildOverview(it.toDomain(), payments.map { p -> p.toDomain() }, today) }
        }

    override suspend fun get(id: Long): Loan? = dao.getLoan(id)?.toDomain()

    override suspend fun overview(id: Long, today: LocalDate): LoanOverview? = observeOverview(id, today).first()

    override suspend fun create(loan: Loan): Long {
        val now = clock.millis()
        return dao.insertLoan(loan.copy(id = 0, status = LoanStatus.ACTIVE, createdAt = now, updatedAt = now).toEntity())
    }

    override suspend fun update(loan: Loan) {
        db.withTransaction {
            val existing = requireNotNull(dao.getLoan(loan.id)) { "No existe la cuenta" }.toDomain()
            val hasPayments = dao.getPayments(loan.id).isNotEmpty()
            val terms = if (hasPayments) existing.terms else loan.terms
            val direction = if (hasPayments) existing.direction else loan.direction
            dao.updateLoan(
                existing.copy(
                    personName = loan.personName, phone = loan.phone, notes = loan.notes, profile = loan.profile,
                    terms = terms, direction = direction, updatedAt = clock.millis(),
                ).toEntity(),
            )
        }
    }

    override suspend fun registerPayment(
        loanId: Long,
        type: LoanPaymentType,
        date: LocalDate,
        amountCents: Long,
        method: PaymentMethod,
        note: String?,
    ): LoanPayment = db.withTransaction {
        val loan = requireNotNull(dao.getLoan(loanId)) { "No existe la cuenta" }.toDomain()
        require(loan.status == LoanStatus.ACTIVE) { "La cuenta ya está cerrada" }
        if (type == LoanPaymentType.WRITE_OFF) require(loan.direction == LoanDirection.LENT) { "Solo se puede dar por perdido lo que te deben" }
        val payments = dao.getPayments(loanId).map { it.toDomain() }
        val state = LoanCalculator.state(loan.terms, payments)
        val b = LoanCalculator.breakdown(loan.terms, state, type, date, amountCents)
        val now = clock.millis()
        val payment = LoanPayment(
            loanId = loanId, type = type, date = date, amountCents = b.interestCents + b.capitalCents,
            interestCents = b.interestCents, capitalCents = b.capitalCents, balanceAfterCents = b.balanceAfterCents,
            interestCarryAfterCents = b.interestCarryAfterCents, installmentNumber = b.installmentNumber,
            paymentMethod = method, note = note, createdAt = now,
        )
        val paymentId = dao.insertPayment(payment.toEntity())
        val time = clock.now().toLocalTime()
        val minute = time.hour * 60 + time.minute

        // Intereses: ingreso si me deben, egreso si yo debo. El capital nunca es ingreso ni egreso.
        if (b.interestCents > 0) {
            val key = if (loan.direction == LoanDirection.LENT) SystemCategoryKeys.LOAN_INTEREST_INCOME else SystemCategoryKeys.LOAN_INTEREST_EXPENSE
            movementDao.insert(
                MovementEntity(
                    type = if (loan.direction == LoanDirection.LENT) MovementType.INCOME else MovementType.EXPENSE,
                    amountCents = b.interestCents, categoryId = systemCategoryId(key), paymentMethod = method,
                    profile = loan.profile, date = date.toEpochDay(), minuteOfDay = minute, note = loan.personName,
                    source = MovementSource.LOAN_INTEREST, sourceRefId = paymentId, createdAt = now, updatedAt = now,
                ),
            )
        }
        if (type == LoanPaymentType.WRITE_OFF && b.capitalCents > 0) {
            movementDao.insert(
                MovementEntity(
                    type = MovementType.EXPENSE, amountCents = b.capitalCents,
                    categoryId = systemCategoryId(SystemCategoryKeys.LOAN_WRITE_OFF), paymentMethod = method,
                    profile = loan.profile, date = date.toEpochDay(), minuteOfDay = minute, note = loan.personName,
                    source = MovementSource.LOAN_WRITE_OFF, sourceRefId = paymentId, createdAt = now, updatedAt = now,
                ),
            )
        }
        when {
            type == LoanPaymentType.WRITE_OFF -> dao.setStatus(loanId, LoanStatus.WRITTEN_OFF, date.toEpochDay(), now)
            b.balanceAfterCents == 0L && b.interestCarryAfterCents == 0L -> dao.setStatus(loanId, LoanStatus.PAID, date.toEpochDay(), now)
        }
        payment.copy(id = paymentId)
    }

    override suspend fun deleteLastPayment(loanId: Long) {
        db.withTransaction {
            val last = dao.getPayments(loanId).lastOrNull() ?: return@withTransaction
            movementDao.deleteBySource(MovementSource.LOAN_INTEREST, listOf(last.id))
            movementDao.deleteBySource(MovementSource.LOAN_WRITE_OFF, listOf(last.id))
            dao.deletePayment(last.id)
            dao.setStatus(loanId, LoanStatus.ACTIVE, null, clock.millis())
        }
    }

    override suspend fun delete(loanId: Long) {
        db.withTransaction {
            val ids = dao.getPayments(loanId).map { it.id }
            if (ids.isNotEmpty()) {
                movementDao.deleteBySource(MovementSource.LOAN_INTEREST, ids)
                movementDao.deleteBySource(MovementSource.LOAN_WRITE_OFF, ids)
            }
            dao.deleteLoan(loanId) // los pagos se borran en cascada
        }
    }

    override fun observeCashEffect(filter: ProfileFilter): Flow<Long> = dao.observeCashEffect(filter.profile)

    private suspend fun systemCategoryId(key: String): Long =
        requireNotNull(categoryDao.getBySystemKey(key)) { "Falta la categoría automática $key" }.id

    companion object {
        fun buildOverview(loan: Loan, payments: List<LoanPayment>, today: LocalDate): LoanOverview {
            val state = LoanCalculator.state(loan.terms, payments)
            val active = loan.status == LoanStatus.ACTIVE
            return LoanOverview(
                loan = loan,
                payments = payments,
                state = state,
                nextDueDate = if (active) LoanCalculator.nextDueDate(loan.terms, state) else null,
                nextInstallment = if (active) LoanCalculator.projectPlan(loan.terms, state).firstOrNull() else null,
                daysOverdue = if (active) LoanCalculator.daysOverdue(loan.terms, state, today) else 0,
            )
        }
    }
}
