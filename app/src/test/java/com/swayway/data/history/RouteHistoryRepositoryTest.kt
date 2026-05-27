package com.swayway.data.history

import com.swayway.domain.History
import com.swayway.domain.RouteSample
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class RouteHistoryRepositoryTest {
    @Test
    fun historyFlowMapsEntitiesAndSuppressesDuplicateDomainEmissions() =
        runTest {
            val sample = sample(timestamp = 1_000L, durationSeconds = 1_500)
            val updated = sample(timestamp = 2_000L, durationSeconds = 1_800)
            val dao = FakeRouteSampleDao()
            val repository = RouteHistoryRepository(dao)
            val emissions = mutableListOf<History>()
            val collector =
                launch(UnconfinedTestDispatcher(testScheduler)) {
                    repository.historyFlow.take(2).toList(emissions)
                }

            dao.emitRaw(listOf(RouteSampleEntity.fromDomain(sample).copy(id = 1)))
            dao.emitRaw(listOf(RouteSampleEntity.fromDomain(sample).copy(id = 1)))
            dao.emitRaw(listOf(RouteSampleEntity.fromDomain(updated).copy(id = 3)))
            collector.join()

            assertEquals(
                listOf(
                    History(listOf(sample.copy(id = 1))),
                    History(listOf(updated.copy(id = 3))),
                ),
                emissions,
            )
        }

    @Test
    fun addExportAndClearUseDaoSampleOrdering() =
        runTest {
            val older = sample(timestamp = 1_000L, durationSeconds = 1_500)
            val newer = sample(timestamp = 2_000L, durationSeconds = 1_800)
            val dao = FakeRouteSampleDao()
            val repository = RouteHistoryRepository(dao)

            repository.addSample(older)
            repository.addSample(newer)

            assertEquals(
                History(listOf(newer.copy(id = 2), older.copy(id = 1))),
                History.fromJsonl(repository.exportJsonl()),
            )

            repository.clear()
            assertEquals("", repository.exportJsonl())
        }

    @Test
    fun deleteSamplesRemovesOnlySelectedRows() =
        runTest {
            val older = sample(timestamp = 1_000L, durationSeconds = 1_500)
            val newer = sample(timestamp = 2_000L, durationSeconds = 1_800)
            val dao = FakeRouteSampleDao()
            val repository = RouteHistoryRepository(dao)

            repository.addSample(older)
            repository.addSample(newer)

            repository.deleteSamples(setOf(1L, 0L))

            assertEquals(
                History(listOf(newer.copy(id = 2))),
                History.fromJsonl(repository.exportJsonl()),
            )
        }

    private class FakeRouteSampleDao : RouteSampleDao {
        private val observed = MutableSharedFlow<List<RouteSampleEntity>>(replay = 1)
        private val samples = mutableListOf<RouteSampleEntity>()
        private var nextId = 1L

        override fun observeSamples(): Flow<List<RouteSampleEntity>> = observed

        override suspend fun listSamples(): List<RouteSampleEntity> = orderedSamples()

        override suspend fun insert(sample: RouteSampleEntity) {
            val id = sample.id.takeIf { it != 0L } ?: nextId++
            samples += sample.copy(id = id)
            observed.emit(orderedSamples())
        }

        override suspend fun clear() {
            samples.clear()
            observed.emit(emptyList())
        }

        override suspend fun deleteByIds(ids: List<Long>) {
            samples.removeAll { it.id in ids }
            observed.emit(orderedSamples())
        }

        suspend fun emitRaw(samples: List<RouteSampleEntity>) {
            observed.emit(samples)
        }

        private fun orderedSamples(): List<RouteSampleEntity> =
            samples.sortedWith(compareByDescending<RouteSampleEntity> { it.timestamp }.thenByDescending { it.id })
    }

    private fun sample(
        timestamp: Long,
        durationSeconds: Int,
    ): RouteSample =
        RouteSample(
            timestamp = timestamp,
            durationSeconds = durationSeconds,
            originName = "Home",
            destinationName = "Work",
        )
}
