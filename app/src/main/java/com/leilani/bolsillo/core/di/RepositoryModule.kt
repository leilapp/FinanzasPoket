package com.leilani.bolsillo.core.di

import com.leilani.bolsillo.feature.accounts.data.LoanRepositoryImpl
import com.leilani.bolsillo.feature.accounts.domain.LoanRepository
import com.leilani.bolsillo.feature.categories.data.CategoryRepositoryImpl
import com.leilani.bolsillo.feature.categories.domain.CategoryRepository
import com.leilani.bolsillo.feature.movements.data.MovementRepositoryImpl
import com.leilani.bolsillo.feature.movements.domain.MovementRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds
    abstract fun bindMovementRepository(impl: MovementRepositoryImpl): MovementRepository

    @Binds
    abstract fun bindLoanRepository(impl: LoanRepositoryImpl): LoanRepository

    @Binds
    abstract fun bindCategoryRepository(impl: CategoryRepositoryImpl): CategoryRepository
}
