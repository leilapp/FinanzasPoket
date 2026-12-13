package com.leilani.bolsillo.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.leilani.bolsillo.feature.accounts.data.LoanDao
import com.leilani.bolsillo.feature.accounts.data.LoanEntity
import com.leilani.bolsillo.feature.accounts.data.LoanPaymentEntity
import com.leilani.bolsillo.feature.categories.data.CategoryDao
import com.leilani.bolsillo.feature.categories.data.CategoryEntity
import com.leilani.bolsillo.feature.movements.data.MovementDao
import com.leilani.bolsillo.feature.movements.data.MovementEntity

@Database(
    entities = [CategoryEntity::class, MovementEntity::class, LoanEntity::class, LoanPaymentEntity::class],
    version = 2,
    exportSchema = true,
)
abstract class BolsilloDatabase : RoomDatabase() {
    abstract fun categoryDao(): CategoryDao
    abstract fun movementDao(): MovementDao
    abstract fun loanDao(): LoanDao

    companion object {
        const val NAME = "bolsillo.db"

        /** Migraciones explícitas. Nunca se usa fallbackToDestructiveMigration. */
        val MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2)
    }
}

/** v1 → v2: Cuentas (préstamos y pagos) y la categoría "Préstamo no recuperado". */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `loans` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `direction` TEXT NOT NULL, " +
                "`person_name` TEXT NOT NULL, `phone` TEXT, `principal_cents` INTEGER NOT NULL, `start_date` INTEGER NOT NULL, " +
                "`monthly_rate` TEXT NOT NULL, `frequency` TEXT NOT NULL, `installment_capital_cents` INTEGER NOT NULL, " +
                "`first_due_date` INTEGER NOT NULL, `profile` TEXT NOT NULL, `notes` TEXT, `status` TEXT NOT NULL, " +
                "`closed_date` INTEGER, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_loans_direction_status` ON `loans` (`direction`, `status`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `loan_payments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `loan_id` INTEGER NOT NULL, " +
                "`type` TEXT NOT NULL, `date` INTEGER NOT NULL, `amount_cents` INTEGER NOT NULL, `interest_cents` INTEGER NOT NULL, " +
                "`capital_cents` INTEGER NOT NULL, `balance_after_cents` INTEGER NOT NULL, `interest_carry_after_cents` INTEGER NOT NULL, " +
                "`installment_number` INTEGER, `payment_method` TEXT NOT NULL, `note` TEXT, `created_at` INTEGER NOT NULL, " +
                "FOREIGN KEY(`loan_id`) REFERENCES `loans`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_loan_payments_loan_id` ON `loan_payments` (`loan_id`)")
        // Subcategoría automática bajo la principal que contiene "Intereses de préstamos" (egresos).
        db.execSQL(
            """
            INSERT INTO categories (parent_id, type, name, color, icon, sort_order, system_key, created_at)
            SELECT c.parent_id, 'EXPENSE', ?, NULL, 'handshake',
                   (SELECT COALESCE(MAX(sort_order), -1) + 1 FROM categories WHERE parent_id = c.parent_id),
                   'loan_write_off', 0
            FROM categories c
            WHERE c.system_key = 'loan_interest_expense'
              AND NOT EXISTS (SELECT 1 FROM categories WHERE system_key = 'loan_write_off')
            """.trimIndent(),
            arrayOf<Any?>(CategorySeed.WRITE_OFF_NAME),
        )
    }
}
