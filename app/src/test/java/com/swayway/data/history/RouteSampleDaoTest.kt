package com.swayway.data.history

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.swayway.RobolectricTest
import com.swayway.domain.RouteSample
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import kotlin.test.assertEquals

/**
 * Pins RouteSampleDao behavior — insertion, ordering, observation, and
 * clearing — against an in-memory Room instance. The DAO is the foundation
 * of the entire history feature; without coverage here, schema changes,
 * @Query mismatches, or Flow lifecycle bugs would only surface as silent
 * UI regressions through RouteHistoryRepository.
 *
 * The parameterized cases encode a list of RouteSamples as a CSV row of
 * (timestamp, durationSeconds) pairs separated by ';'. Empty fields denote
 * "no sample"; the test parses the row into a List<RouteSample> at runtime.
 */
@RobolectricTest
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

    @ParameterizedTest(name = "[{index}] listSamples({0})")
    @ValueSource(
        strings = [
            // "ts:dur;ts:dur;..." in insert order.
            // Single sample.
            "1000:1500",
            // Two samples in chronological order.
            "1000:1500;2000:1800",
            // Two samples inserted reverse-chronological.
            "2000:1800;1000:1500",
            // Three samples crossing midnight.
            "1700000000000:1500;1700086400000:2100;1699913600000:1200",
        ],
    )
    fun listSamplesReturnsNewestFirstRegardlessOfInsertOrder(encoded: String) =
        runTest {
            val input = encoded.parseSamples()
            input.forEach { dao.insert(RouteSampleEntity.fromDomain(it)) }

            val expected = input.sortedByDescending { it.timestamp }
            assertEquals(expected, dao.listSamples().map { it.toDomain().withoutId() })
        }

    @ParameterizedTest(name = "[{index}] observeSamples({0})")
    @ValueSource(
        strings = [
            "1000:1500",
            "1000:1500;2000:1800",
            "2000:1800;1000:1500",
            "1700000000000:1500;1700086400000:2100;1699913600000:1200",
        ],
    )
    fun observeSamplesEmitsCurrentContentsInNewestFirstOrder(encoded: String) =
        runTest {
            val input = encoded.parseSamples()
            input.forEach { dao.insert(RouteSampleEntity.fromDomain(it)) }

            val expected = input.sortedByDescending { it.timestamp }
            assertEquals(expected, dao.observeSamples().first().map { it.toDomain().withoutId() })
        }

    @Test
    fun clearRemovesAllSamples() =
        runTest {
            "1000:1500;2000:1800".parseSamples().forEach {
                dao.insert(RouteSampleEntity.fromDomain(it))
            }

            dao.clear()
            assertEquals(emptyList(), dao.listSamples().map { it.toDomain() })
        }

    @Test
    fun deleteByIdsRemovesOnlySelectedSamples() =
        runTest {
            val older = sample(timestamp = 1_000L, durationSeconds = 1_500)
            val middle = sample(timestamp = 2_000L, durationSeconds = 1_800)
            val newer = sample(timestamp = 3_000L, durationSeconds = 2_100)
            listOf(older, middle, newer).forEach { dao.insert(RouteSampleEntity.fromDomain(it)) }
            val middleId =
                dao
                    .listSamples()
                    .map { it.toDomain() }
                    .single { it.durationSeconds == middle.durationSeconds }
                    .id

            dao.deleteByIds(listOf(middleId))

            assertEquals(
                listOf(newer, older),
                dao.listSamples().map { it.toDomain().withoutId() },
            )
        }

    @Test
    fun samplesWithIdenticalTimestampsBreakTieByInsertId() =
        runTest {
            // ORDER BY timestamp DESC, id DESC — second inserted row at the same
            // timestamp must come first, so the user always sees the latest
            // sample first when the worker fires twice in the same millisecond.
            val first = sample(timestamp = 1_000L, durationSeconds = 1_500)
            val second = sample(timestamp = 1_000L, durationSeconds = 1_800)
            dao.insert(RouteSampleEntity.fromDomain(first))
            dao.insert(RouteSampleEntity.fromDomain(second))

            assertEquals(listOf(second, first), dao.listSamples().map { it.toDomain().withoutId() })
        }

    private fun String.parseSamples(): List<RouteSample> =
        split(';').map { pair ->
            val (t, d) = pair.split(':')
            sample(timestamp = t.toLong(), durationSeconds = d.toInt())
        }

    private fun sample(
        timestamp: Long,
        durationSeconds: Int,
    ): RouteSample =
        RouteSample(
            timestamp = timestamp,
            durationSeconds = durationSeconds,
            staticDurationSeconds = null,
            distanceMeters = null,
            originName = "Home",
            destinationName = "Work",
        )

    private fun RouteSample.withoutId(): RouteSample = copy(id = 0)
}
