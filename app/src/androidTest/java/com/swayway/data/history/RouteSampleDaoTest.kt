package com.swayway.data.history

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.swayway.domain.RouteSample
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource
import kotlin.test.assertEquals

/**
 * Pins RouteSampleDao behavior — insertion, ordering, observation, and
 * clearing — against an in-memory Room instance. The DAO is the foundation
 * of the entire history feature; without coverage here, schema changes,
 * @Query mismatches, or Flow lifecycle bugs would only surface as silent
 * UI regressions through RouteHistoryRepository.
 */
class RouteSampleDaoTest {
    private lateinit var db: SwayWayDatabase
    private lateinit var dao: RouteSampleDao

    @BeforeEach
    fun setup() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db =
            Room
                .inMemoryDatabaseBuilder(context, SwayWayDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        dao = db.routeSampleDao()
    }

    @AfterEach
    fun teardown() {
        db.close()
    }

    companion object {
        @JvmStatic
        @Suppress("unused")
        fun multiSampleCases(): List<List<RouteSample>> =
            listOf(
                // Single sample — basic insert/read sanity.
                listOf(sample(t = 1_000L, durationSeconds = 1_500)),
                // Two samples in chronological order — DAO must return newest-first.
                listOf(
                    sample(t = 1_000L, durationSeconds = 1_500),
                    sample(t = 2_000L, durationSeconds = 1_800),
                ),
                // Inserted in reverse — same expected output ordering.
                listOf(
                    sample(t = 2_000L, durationSeconds = 1_800),
                    sample(t = 1_000L, durationSeconds = 1_500),
                ),
                // Three samples crossing midnight — pure timestamp ordering.
                listOf(
                    sample(t = 1_700_000_000_000L, durationSeconds = 1_500),
                    sample(t = 1_700_086_400_000L, durationSeconds = 2_100),
                    sample(t = 1_699_913_600_000L, durationSeconds = 1_200),
                ),
            )

        private fun sample(
            t: Long,
            durationSeconds: Int,
        ): RouteSample =
            RouteSample(
                timestamp = t,
                durationSeconds = durationSeconds,
                staticDurationSeconds = null,
                distanceMeters = null,
                originName = "Home",
                destinationName = "Work",
            )
    }

    @ParameterizedTest(name = "[{index}] {0} samples")
    @MethodSource("multiSampleCases")
    fun listSamplesReturnsNewestFirstRegardlessOfInsertOrder(input: List<RouteSample>) =
        runTest {
            input.forEach { dao.insert(RouteSampleEntity.fromDomain(it)) }

            val expected = input.sortedByDescending { it.timestamp }
            val actual = dao.listSamples().map { it.toDomain() }
            assertEquals(expected, actual)
        }

    @ParameterizedTest(name = "[{index}] {0} samples")
    @MethodSource("multiSampleCases")
    fun observeSamplesEmitsCurrentContentsInNewestFirstOrder(input: List<RouteSample>) =
        runTest {
            input.forEach { dao.insert(RouteSampleEntity.fromDomain(it)) }

            val expected = input.sortedByDescending { it.timestamp }
            val actual = dao.observeSamples().first().map { it.toDomain() }
            assertEquals(expected, actual)
        }

    @Test
    fun clearRemovesAllSamples() =
        runTest {
            dao.insert(RouteSampleEntity.fromDomain(sample(t = 1_000L, durationSeconds = 1_500)))
            dao.insert(RouteSampleEntity.fromDomain(sample(t = 2_000L, durationSeconds = 1_800)))

            dao.clear()
            assertEquals(emptyList(), dao.listSamples().map { it.toDomain() })
        }

    @Test
    fun samplesWithIdenticalTimestampsBreakTieByInsertId() =
        runTest {
            // ORDER BY timestamp DESC, id DESC — second inserted row at the same
            // timestamp must come first, so the user always sees the latest
            // sample first when the worker fires twice in the same millisecond.
            val first = sample(t = 1_000L, durationSeconds = 1_500)
            val second = sample(t = 1_000L, durationSeconds = 1_800)
            dao.insert(RouteSampleEntity.fromDomain(first))
            dao.insert(RouteSampleEntity.fromDomain(second))

            val ordered = dao.listSamples().map { it.toDomain() }
            assertEquals(listOf(second, first), ordered)
        }
}
