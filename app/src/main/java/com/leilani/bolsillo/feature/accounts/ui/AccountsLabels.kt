package com.leilani.bolsillo.feature.accounts.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.leilani.bolsillo.R
import com.leilani.bolsillo.core.money.Money
import com.leilani.bolsillo.core.time.DateTexts
import com.leilani.bolsillo.feature.accounts.domain.LoanDirection
import com.leilani.bolsillo.feature.accounts.domain.LoanOverview
import com.leilani.bolsillo.feature.accounts.domain.LoanPaymentType
import com.leilani.bolsillo.feature.accounts.domain.LoanStatus
import com.leilani.bolsillo.feature.accounts.domain.PaymentFrequency
import java.math.BigDecimal

@get:StringRes
val PaymentFrequency.label: Int
    get() = when (this) {
        PaymentFrequency.WEEKLY -> R.string.freq_weekly
        PaymentFrequency.BIWEEKLY -> R.string.freq_biweekly
        PaymentFrequency.MONTHLY -> R.string.freq_monthly
        PaymentFrequency.SINGLE -> R.string.freq_single
    }

@get:StringRes
val LoanPaymentType.label: Int
    get() = when (this) {
        LoanPaymentType.NORMAL -> R.string.pay_type_normal
        LoanPaymentType.ADVANCE -> R.string.pay_type_advance
        LoanPaymentType.CAPITAL -> R.string.pay_type_capital
        LoanPaymentType.WRITE_OFF -> R.string.pay_type_write_off
    }

@get:StringRes
val LoanDirection.label: Int
    get() = when (this) {
        LoanDirection.LENT -> R.string.accounts_tab_lent
        LoanDirection.BORROWED -> R.string.accounts_tab_borrowed
    }

fun formatRate(rate: BigDecimal): String = rate.stripTrailingZeros().toPlainString() + " %"

/** Etiqueta de estado: Al corriente / Atrasado X días / Pago único / Liquidada / Perdida. */
@Composable
fun statusTag(o: LoanOverview): String = when {
    o.loan.status == LoanStatus.PAID -> stringResource(R.string.loan_tag_paid)
    o.loan.status == LoanStatus.WRITTEN_OFF -> stringResource(R.string.loan_tag_written_off)
    o.daysOverdue > 0 -> pluralStringResource(R.plurals.loan_tag_overdue, o.daysOverdue.toInt(), o.daysOverdue.toInt())
    o.loan.terms.frequency == PaymentFrequency.SINGLE -> stringResource(R.string.loan_tag_single)
    else -> stringResource(R.string.loan_tag_current)
}

/** Abre WhatsApp con un recordatorio prellenado. Si no hay teléfono, abre el selector para compartir. */
fun openWhatsAppReminder(context: Context, o: LoanOverview) {
    val next = o.nextInstallment
    val text = buildString {
        append(context.getString(R.string.whatsapp_greeting, o.loan.personName.substringBefore(' ')))
        append(' ')
        append(context.getString(R.string.whatsapp_balance, Money.format(o.state.balanceCents)))
        if (next != null) {
            append(' ')
            append(context.getString(R.string.whatsapp_next, DateTexts.dayMonthYear(next.dueDate), Money.format(next.totalCents)))
        }
        append(' ')
        append(context.getString(R.string.whatsapp_thanks))
    }
    val digits = o.loan.phone?.filter { it.isDigit() }.orEmpty()
    val intent = if (digits.length >= 10) {
        val number = if (digits.length == 10) "52$digits" else digits
        Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$number?text=" + Uri.encode(text)))
    } else {
        Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null)
    }
    runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
