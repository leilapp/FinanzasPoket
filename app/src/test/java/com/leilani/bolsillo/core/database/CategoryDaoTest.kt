package com.leilani.bolsillo.core.database

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.leilani.bolsillo.feature.categories.data.CategoryRepositoryImpl
import com.leilani.bolsillo.feature.categories.data.toDomain
import com.leilani.bolsillo.feature.categories.domain.SystemCategoryKeys
import com.leilani.bolsillo.feature.movements.domain.MovementType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class CategoryDaoTest : DatabaseTestBase() {

    private val dao get() = db.categoryDao()

    @Test
    fun `el seed carga todas las categorias iniciales`() = runTest {
        val all = dao.observeAll().first()
        val income = all.filter { it.type == MovementType.INCOME }
        val expense = all.filter { it.type == MovementType.EXPENSE }
        assertEquals(4, income.count { it.parentId == null })
        assertEquals(17, income.count { it.parentId != null })
        assertEquals(8, expense.count { it.parentId == null })
        assertEquals(38, expense.count { it.parentId != null })
        val system = all.filter { it.systemKey != null }.map { it.systemKey }.toSet()
        assertEquals(setOf(SystemCategoryKeys.LOAN_INTEREST_INCOME, SystemCategoryKeys.LOAN_INTEREST_EXPENSE, SystemCategoryKeys.LOAN_WRITE_OFF), system)
        // Las subcategorías heredan el color de la principal.
        assertTrue(all.filter { it.parentId != null }.all { it.color == null })
    }

    @Test
    fun `los grupos respetan el orden del seed`() = runTest {
        val groups = CategoryRepositoryImpl.buildGroups(dao.observeByType(MovementType.EXPENSE).first().map { it.toDomain() })
        assertEquals("Vivienda y servicios", groups.first().main.name)
        assertEquals("Negocio", groups.last().main.name)
        assertEquals(listOf("Supermercado/despensa", "Comida rápida/restaurantes", "Cafés/snacks"), groups[1].subcategories.map { it.name })
    }

    @Test
    fun `reordenar cambia sort_order`() = runTest {
        val mains = dao.observeByType(MovementType.INCOME).first().filter { it.parentId == null }
        val reversed = mains.map { it.id }.reversed()
        dao.reorder(reversed)
        val after = dao.observeByType(MovementType.INCOME).first().filter { it.parentId == null }
        assertEquals(reversed, after.map { it.id })
    }

    @Test
    fun `nextSortOrder va al final de su nivel`() = runTest {
        assertEquals(8, dao.nextSortOrder(MovementType.EXPENSE, null))
        val food = mainId("Alimentación")
        assertEquals(3, dao.nextSortOrder(MovementType.EXPENSE, food))
    }

    @Test
    fun `uso reciente ordena las mas usadas primero`() = runTest {
        val gas = subcategoryId("Gasolina")
        val cafe = subcategoryId("Cafés/snacks")
        val today = LocalDate.of(2026, 12, 11)
        repeat(3) { db.movementDao().insert(movement(cafe, 5_000, today)) }
        db.movementDao().insert(movement(gas, 80_000, today))
        // Muy viejo: no cuenta.
        repeat(5) { db.movementDao().insert(movement(gas, 1_000, today.minusDays(200))) }
        val usage = dao.usageSince(MovementType.EXPENSE, today.minusDays(90).toEpochDay())
        assertEquals(listOf(cafe, gas), usage.map { it.categoryId })
        assertEquals(3, usage.first().uses)
    }
}
