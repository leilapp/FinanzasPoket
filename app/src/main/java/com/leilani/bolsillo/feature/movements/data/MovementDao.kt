package com.leilani.bolsillo.feature.movements.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.leilani.bolsillo.feature.movements.domain.MovementSource
import com.leilani.bolsillo.feature.movements.domain.Profile
import kotlinx.coroutines.flow.Flow

private const val DETAIL_SELECT = """
    SELECT m.*, s.name AS sub_name, p.id AS parent_id, p.name AS parent_name,
           p.color AS parent_color, COALESCE(s.color, p.color) AS sub_color, s.icon AS sub_icon
    FROM movements m
    JOIN categories s ON s.id = m.category_id
    JOIN categories p ON p.id = COALESCE(s.parent_id, s.id)
"""

@Dao
interface MovementDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(movement: MovementEntity): Long

    @Update
    suspend fun update(movement: MovementEntity)

    @Query("DELETE FROM movements WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT * FROM movements WHERE id = :id")
    suspend fun getById(id: Long): MovementEntity?

    /**
     * Movimientos en [startEpochDay, endEpochDay]. [profile] null = todos los perfiles.
     * Orden: más recientes primero.
     */
    @Query(
        DETAIL_SELECT + """
        WHERE m.date BETWEEN :startEpochDay AND :endEpochDay
          AND (:profile IS NULL OR m.profile = :profile)
        ORDER BY m.date DESC, m.minute_of_day DESC, m.id DESC
        """,
    )
    fun observeInRange(startEpochDay: Long, endEpochDay: Long, profile: Profile?): Flow<List<MovementDetailRow>>

    @Query("DELETE FROM movements WHERE source = :source AND source_ref_id IN (:refIds)")
    suspend fun deleteBySource(source: MovementSource, refIds: List<Long>)

    /** Ingresos − egresos de todos los tiempos, sin contar pérdidas de préstamos (el dinero ya salió al prestar). */
    @Query(
        """
        SELECT COALESCE(SUM(CASE WHEN type = 'INCOME' THEN amount_cents ELSE -amount_cents END), 0)
        FROM movements
        WHERE source != 'LOAN_WRITE_OFF' AND (:profile IS NULL OR profile = :profile)
        """,
    )
    fun observeNetAllTime(profile: Profile?): Flow<Long>

    @Query("SELECT COUNT(*) FROM movements WHERE category_id IN (:categoryIds)")
    suspend fun countByCategories(categoryIds: List<Long>): Int

    @Query("UPDATE movements SET category_id = :toCategoryId WHERE category_id IN (:fromCategoryIds)")
    suspend fun reassignCategories(fromCategoryIds: List<Long>, toCategoryId: Long): Int
}
