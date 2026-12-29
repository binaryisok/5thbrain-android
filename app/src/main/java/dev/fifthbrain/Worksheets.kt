package dev.fifthbrain

import androidx.room.*
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

const val CREATE_WORKSHEETS =
    """CREATE TABLE worksheets (
owner TEXT NOT NULL, requestKey TEXT NOT NULL, topic TEXT NOT NULL,
quantity INTEGER NOT NULL, jobId TEXT, status TEXT, updated INTEGER NOT NULL,
PRIMARY KEY(owner, requestKey))"""

@Entity(tableName = "worksheets", primaryKeys = ["owner", "requestKey"])
data class Worksheet(
    val owner: String,
    val requestKey: String,
    val topic: String,
    val quantity: Int,
    val jobId: String? = null,
    val status: String? = null,
    val updated: Long = 0,
) {
    fun needsSync(now: Long) =
        status !in listOf("succeeded", "failed") &&
            (jobId == null || now < updated || now - updated >= 30000)
}

@Dao
interface Worksheets {
    @Query("SELECT * FROM snapshots WHERE owner=:owner AND resource=:resource")
    suspend fun snapshot(owner: String, resource: String): Snapshot?

    @Upsert suspend fun store(snapshot: Snapshot)

    @Query(
        "DELETE FROM snapshots WHERE owner=:owner AND (resource LIKE 'Cards/%' OR resource LIKE 'Due/%' OR resource LIKE 'Decks/%')"
    )
    suspend fun invalidateCards(owner: String)

    @Query("SELECT * FROM evaluations WHERE owner=:owner ORDER BY created DESC")
    fun grades(owner: String): Flow<List<Evaluation>>

    @Upsert suspend fun saveGrade(row: Evaluation)

    @Query("SELECT * FROM worksheets WHERE owner=:owner ORDER BY updated DESC")
    fun observe(owner: String): Flow<List<Worksheet>>

    @Upsert suspend fun save(row: Worksheet)

    @Query("SELECT * FROM worksheets WHERE owner=:owner AND requestKey=:requestKey")
    suspend fun find(owner: String, requestKey: String): Worksheet?
}

class Session(private val api: Backend, login: LoginResponse) {
    private var access = login.access_token
    private var refresh = login.refresh_token
    private val lock = Mutex()

    suspend fun rotate(previous: String) = lock.withLock { if (access == previous) refreshTokens() }

    private suspend fun refreshTokens() {
        val next = api.refresh(RefreshRequest(refresh))
        access = next.access_token
        refresh = next.refresh_token
    }

    suspend fun <T> call(block: suspend Backend.(String) -> T): T =
        lock.withLock {
            try {
                api.block(access)
            } catch (e: ApiFailure) {
                if (e.status != 401) throw e
                refreshTokens()
                api.block(access)
            }
        }
}

class StudyAccount(
    val session: Session,
    val owner: String,
    val cache: Worksheets,
    val email: String = "",
) {
    private val mutex = Mutex()

    suspend fun submit(topic: String, count: Int) {
        val row =
            Worksheet(
                owner,
                UUID.randomUUID().toString(),
                topic,
                count,
                updated = System.currentTimeMillis(),
            )
        cache.save(row)
        sync(row.requestKey)
    }

    suspend fun sync(key: String, force: Boolean = true) =
        mutex.withLock {
            val row = cache.find(owner, key) ?: return@withLock
            if (!force && !row.needsSync(System.currentTimeMillis())) return@withLock
            val fresh =
                if (row.jobId == null) {
                    val result =
                        session.call {
                            createJob(
                                it,
                                key,
                                CreateJobRequest(
                                    CreateJobRequestKind.worksheet,
                                    row.topic,
                                    row.quantity,
                                ),
                            )
                        }
                    row.copy(jobId = result.id, status = result.status.name)
                } else {
                    val result = session.call { getJob(it, row.jobId) }
                    check(result.id == row.jobId)
                    row.copy(status = result.status.name)
                }
            cache.save(fresh.copy(updated = System.currentTimeMillis()))
        }
}
