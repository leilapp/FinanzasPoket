package com.leilani.bolsillo.feature.movements.data

import com.leilani.bolsillo.core.time.AppClock
import com.leilani.bolsillo.core.time.Period
import com.leilani.bolsillo.feature.movements.domain.Movement
import com.leilani.bolsillo.feature.movements.domain.MovementDetail
import com.leilani.bolsillo.feature.movements.domain.MovementRepository
import com.leilani.bolsillo.feature.movements.domain.ProfileFilter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MovementRepositoryImpl @Inject constructor(
    private val dao: MovementDao,
    private val clock: AppClock,
) : MovementRepository {

    override fun observeInPeriod(period: Period, filter: ProfileFilter): Flow<List<MovementDetail>> =
        dao.observeInRange(period.start.toEpochDay(), period.end.toEpochDay(), filter.profile)
            .map { rows -> rows.map { it.toDomain() } }

    override fun observeNetAllTime(filter: ProfileFilter): Flow<Long> = dao.observeNetAllTime(filter.profile)

    override suspend fun get(id: Long): Movement? = dao.getById(id)?.toDomain()

    override suspend fun save(movement: Movement): Long {
        val now = clock.millis()
        return if (movement.id == 0L) {
            dao.insert(movement.copy(createdAt = now, updatedAt = now).toEntity())
        } else {
            dao.update(movement.copy(updatedAt = now).toEntity())
            movement.id
        }
    }

    override suspend fun delete(id: Long): Movement? {
        val existing = dao.getById(id) ?: return null
        dao.deleteById(id)
        return existing.toDomain()
    }

    override suspend fun restore(movement: Movement) {
        dao.insert(movement.toEntity())
    }
}
