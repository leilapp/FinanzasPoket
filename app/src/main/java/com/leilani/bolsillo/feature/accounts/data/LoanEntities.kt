package com.leilani.bolsillo.feature.accounts.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.leilani.bolsillo.feature.accounts.domain.Loan
import com.leilani.bolsillo.feature.accounts.domain.LoanDirection
import com.leilani.bolsillo.feature.accounts.domain.LoanPayment
import com.leilani.bolsillo.feature.accounts.domain.LoanPaymentType
import com.leilani.bolsillo.feature.accounts.domain.LoanStatus
import com.leilani.bolsillo.feature.accounts.domain.LoanTerms
import com.leilani.bolsillo.feature.accounts.domain.PaymentFrequency
import com.leilani.bolsillo.feature.movements.domain.PaymentMethod
import com.leilani.bolsillo.feature.movements.domain.Profile
import java.math.BigDecimal
import java.time.LocalDate

@Entity(tableName = "loans", indices = [Index("direction", "status")])
data class LoanEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val direction: LoanDirection,
    @ColumnInfo(name = "person_name") val personName: String,
    val phone: String?,
    @ColumnInfo(name = "principal_cents") val principalCents: Long,
    @ColumnInfo(name = "start_date") val startDate: Long,
    /** Tasa mensual en % como texto decimal exacto (BigDecimal.toPlainString). */
    @ColumnInfo(name = "monthly_rate") val monthlyRate: String,
    val frequency: PaymentFrequency,
    @ColumnInfo(name = "installment_capital_cents") val installmentCapitalCents: Long,
    @ColumnInfo(name = "first_due_date") val firstDueDate: Long,
    val profile: Profile,
    val notes: String?,
    val status: LoanStatus,
    @ColumnInfo(name = "closed_date") val closedDate: Long?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
    tableName = "loan_payments",
    foreignKeys = [
        ForeignKey(entity = LoanEntity::class, parentColumns = ["id"], childColumns = ["loan_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("loan_id")],
)
data class LoanPaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "loan_id") val loanId: Long,
    val type: LoanPaymentType,
    val date: Long,
    @ColumnInfo(name = "amount_cents") val amountCents: Long,
    @ColumnInfo(name = "interest_cents") val interestCents: Long,
    @ColumnInfo(name = "capital_cents") val capitalCents: Long,
    @ColumnInfo(name = "balance_after_cents") val balanceAfterCents: Long,
    @ColumnInfo(name = "interest_carry_after_cents") val interestCarryAfterCents: Long,
    @ColumnInfo(name = "installment_number") val installmentNumber: Int?,
    @ColumnInfo(name = "payment_method") val paymentMethod: PaymentMethod,
    val note: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

fun LoanEntity.toDomain() = Loan(
    id = id,
    direction = direction,
    personName = personName,
    phone = phone,
    terms = LoanTerms(
        principalCents = principalCents,
        monthlyRatePercent = BigDecimal(monthlyRate),
        frequency = frequency,
        installmentCapitalCents = installmentCapitalCents,
        startDate = LocalDate.ofEpochDay(startDate),
        firstDueDate = LocalDate.ofEpochDay(firstDueDate),
    ),
    profile = profile,
    notes = notes,
    status = status,
    closedDate = closedDate?.let(LocalDate::ofEpochDay),
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun Loan.toEntity() = LoanEntity(
    id = id,
    direction = direction,
    personName = personName.trim(),
    phone = phone?.trim()?.ifEmpty { null },
    principalCents = terms.principalCents,
    startDate = terms.startDate.toEpochDay(),
    monthlyRate = terms.monthlyRatePercent.stripTrailingZeros().toPlainString(),
    frequency = terms.frequency,
    installmentCapitalCents = terms.installmentCapitalCents,
    firstDueDate = terms.firstDueDate.toEpochDay(),
    profile = profile,
    notes = notes?.trim()?.ifEmpty { null },
    status = status,
    closedDate = closedDate?.toEpochDay(),
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun LoanPaymentEntity.toDomain() = LoanPayment(
    id, loanId, type, LocalDate.ofEpochDay(date), amountCents, interestCents, capitalCents,
    balanceAfterCents, interestCarryAfterCents, installmentNumber, paymentMethod, note, createdAt,
)

fun LoanPayment.toEntity() = LoanPaymentEntity(
    id, loanId, type, date.toEpochDay(), amountCents, interestCents, capitalCents,
    balanceAfterCents, interestCarryAfterCents, installmentNumber, paymentMethod, note?.trim()?.ifEmpty { null }, createdAt,
)
