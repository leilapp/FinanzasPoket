package com.leilani.bolsillo.feature.categories.domain

import com.leilani.bolsillo.feature.movements.domain.MovementType

data class Category(
    val id: Long = 0,
    val parentId: Long?,
    val type: MovementType,
    val name: String,
    /** ARGB. En subcategorías puede ser null y se hereda el de la principal. */
    val color: Long?,
    val icon: String,
    val sortOrder: Int,
    /** No nulo para categorías automáticas que no se pueden borrar ni elegir a mano. */
    val systemKey: String? = null,
) {
    val isMain: Boolean get() = parentId == null
    val isSystem: Boolean get() = systemKey != null
}

data class CategoryGroup(
    val main: Category,
    val subcategories: List<Category>,
)

object SystemCategoryKeys {
    const val LOAN_INTEREST_INCOME = "loan_interest_income"
    const val LOAN_INTEREST_EXPENSE = "loan_interest_expense"
    const val LOAN_WRITE_OFF = "loan_write_off"
}
