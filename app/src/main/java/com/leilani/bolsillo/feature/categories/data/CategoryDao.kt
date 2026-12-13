package com.leilani.bolsillo.feature.categories.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.leilani.bolsillo.feature.movements.domain.MovementType
import kotlinx.coroutines.flow.Flow

data class CategoryUsage(val categoryId: Long, val uses: Int)

@Dao
interface CategoryDao {

    /** Todas las categorías, para el respaldo en la nube. */
    @Query("SELECT * FROM categories ORDER BY id")
    suspend fun getAll(): List<CategoryEntity>

    @Query("SELECT * FROM categories ORDER BY sort_order, id")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE type = :type ORDER BY sort_order, id")
    fun observeByType(type: MovementType): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun getById(id: Long): CategoryEntity?

    @Query("SELECT * FROM categories WHERE parent_id = :parentId ORDER BY sort_order, id")
    suspend fun getChildren(parentId: Long): List<CategoryEntity>

    @Query("SELECT COALESCE(MAX(sort_order), -1) + 1 FROM categories WHERE type = :type AND parent_id IS :parentId")
    suspend fun nextSortOrder(type: MovementType, parentId: Long?): Int

    @Insert
    suspend fun insert(category: CategoryEntity): Long

    @Insert
    suspend fun insertAll(categories: List<CategoryEntity>): List<Long>

    @Update
    suspend fun update(category: CategoryEntity)

    @Query("UPDATE categories SET sort_order = :sortOrder WHERE id = :id")
    suspend fun updateSortOrder(id: Long, sortOrder: Int)

    @Transaction
    suspend fun reorder(idsInOrder: List<Long>) {
        idsInOrder.forEachIndexed { index, id -> updateSortOrder(id, index) }
    }

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun deleteById(id: Long)

    /** Usos por subcategoría desde [sinceEpochDay], para ordenar "más usadas primero". */
    @Query(
        """
        SELECT category_id AS categoryId, COUNT(*) AS uses FROM movements
        WHERE date >= :sinceEpochDay AND type = :type
        GROUP BY category_id ORDER BY uses DESC
        """,
    )
    suspend fun usageSince(type: MovementType, sinceEpochDay: Long): List<CategoryUsage>

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun count(): Int
}
