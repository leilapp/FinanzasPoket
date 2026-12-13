package com.leilani.bolsillo.feature.accounts.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.leilani.bolsillo.feature.accounts.domain.LoanStatus
import com.leilani.bolsillo.feature.movements.domain.Profile
import kotlinx.coroutines.flow.Flow

@Dao
interface LoanDao {
    @Query("SELECT * FROM loans ORDER BY status = 'ACTIVE' DESC, person_name COLLATE NOCASE, id")
    fun observeLoans(): Flow<List<LoanEntity>>

    @Query("SELECT * FROM loans WHERE id = :id")
    fun observeLoan(id: Long): Flow<LoanEntity?>

    @Query("SELECT * FROM loans WHERE id = :id")
    suspend fun getLoan(id: Long): LoanEntity?

    @Query("SELECT * FROM loans WHERE status = 'ACTIVE'")
    suspend fun getActiveLoans(): List<LoanEntity>

    @Insert
    suspend fun insertLoan(loan: LoanEntity): Long

    @Update
    suspend fun updateLoan(loan: LoanEntity)

    @Query("UPDATE loans SET status = :status, closed_date = :closedDate, updated_at = :now WHERE id = :id")
    suspend fun setStatus(id: Long, status: LoanStatus, closedDate: Long?, now: Long)

    @Query("DELETE FROM loans WHERE id = :id")
    suspend fun deleteLoan(id: Long)

    @Query("SELECT * FROM loan_payments ORDER BY date, created_at, id")
    fun observeAllPayments(): Flow<List<LoanPaymentEntity>>

    @Query("SELECT * FROM loan_payments WHERE loan_id = :loanId ORDER BY date, created_at, id")
    fun observePayments(loanId: Long): Flow<List<LoanPaymentEntity>>

    @Query("SELECT * FROM loan_payments WHERE loan_id = :loanId ORDER BY date, created_at, id")
    suspend fun getPayments(loanId: Long): List<LoanPaymentEntity>

    @Insert
    suspend fun insertPayment(payment: LoanPaymentEntity): Long

    @Query("DELETE FROM loan_payments WHERE id = :id")
    suspend fun deletePayment(id: Long)

    /**
     * Efecto en el dinero disponible de todos los préstamos:
     * prestar resta, cobrar capital suma; pedir prestado suma, pagar capital resta.
     * Las pérdidas (WRITE_OFF) no mueven dinero.
     */
    @Query(
        """
        SELECT COALESCE((SELECT SUM(CASE WHEN direction = 'LENT' THEN -principal_cents ELSE principal_cents END)
                         FROM loans WHERE (:profile IS NULL OR profile = :profile)), 0)
             + COALESCE((SELECT SUM(CASE WHEN l.direction = 'LENT' THEN p.capital_cents ELSE -p.capital_cents END)
                         FROM loan_payments p JOIN loans l ON l.id = p.loan_id
                         WHERE p.type != 'WRITE_OFF' AND (:profile IS NULL OR l.profile = :profile)), 0)
        """,
    )
    fun observeCashEffect(profile: Profile?): Flow<Long>
}
