package eu.gaelicgames.referee.plugins

import eu.gaelicgames.referee.data.*
import eu.gaelicgames.referee.data.api.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.testing.*
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.sql.transactions.transaction
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import java.time.LocalDate

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CccReportAccessTest {
    private lateinit var local: Tournament
    private lateinit var away: Tournament
    private lateinit var dual: User
    private lateinit var referee: User
    private var localReport = 0L
    private var awayReport = 0L
    private var ownDraft = 0L
    private val date = LocalDate.of(2026, 4, 12)

    @BeforeAll
    fun setUp() {
        TestHelper.setupDatabase()
        transaction {
            val (first, second) = Region.all().take(2)
            local = tournament(first)
            away = tournament(second)
            dual = user("dual", UserRole.REFEREE_AND_CCC, first)
            referee = user("referee", UserRole.REFEREE)
            localReport = report(local, referee)
            awayReport = report(away, referee)
            ownDraft = report(away, dual, submitted = false)
        }
    }

    @AfterAll
    fun tearDown() = TestHelper.tearDownDatabase()

    private fun tournament(region: Region) = Tournament.new {
        name = region.name
        location = region.name
        this.date = this@CccReportAccessTest.date
        this.region = region
    }

    private fun user(name: String, role: UserRole, region: Region? = null) =
        User.newWithPassword(name, "Test", "$name@example.test", "test-password", role).apply {
            cccRegionId = region?.id
        }

    private fun report(tournament: Tournament, author: User, submitted: Boolean = true) = TournamentReport.new {
        this.tournament = tournament
        referee = author
        code = GameCode.all().first()
        isSubmitted = submitted
    }.id.value

    private suspend fun ApplicationTestBuilder.get(cookie: String, path: String) =
        client.get("/api/$path") { header(HttpHeaders.Cookie, cookie) }.bodyAsText()

    private suspend fun ApplicationTestBuilder.share(cookie: String, id: Long) =
        client.post("/api/report/share") {
            header(HttpHeaders.Cookie, cookie)
            contentType(ContentType.Application.Json)
            setBody("""{"id":$id}""")
        }.bodyAsText()

    private suspend fun ApplicationTestBuilder.reportIds(cookie: String, path: String = "report/all") =
        Json.decodeFromString<List<CompactTournamentReportDEO>>(get(cookie, path)).map { it.id }.toSet()

    private fun assertDenied(body: String) {
        assertEquals(ApiErrorOptions.NOT_AUTHORIZED, Json.decodeFromString<ApiError>(body).error)
    }

    @Test
    fun `regional CCC can only read reports by other referees within the assigned region`() = testApplication {
        installTestApp()
        val member = transaction { user("regional", UserRole.CCC, local.region) }
        val cookie = loginAs(member)
        assertEquals(setOf(localReport), reportIds(cookie))
        assertEquals(localReport, Json.decodeFromString<CompleteReportDEO>(get(cookie, "report/get/$localReport")).id)
        assertDenied(get(cookie, "report/get/$awayReport"))

        val combined = get(cookie, "tournament/complete_report/${local.id.value}")
        assertEquals(local.id.value, Json.decodeFromString<CompleteTournamentReportDEO>(combined).tournament.id)
        assertDenied(get(cookie, "tournament/complete_report/${away.id.value}"))

        val (here, there) = transaction { local.region.id.value to away.region.id.value }
        val monthly = get(cookie, "monthly_report/get/$here?from=$date&to=$date")
        assertEquals(here, Json.decodeFromString<MonthlyReportRegionDEO>(monthly).regionId)
        assertDenied(get(cookie, "monthly_report/get/$there?from=$date&to=$date"))
    }

    @Test
    fun `dual members keep their own reports but cannot open or share others outside the region`() = testApplication {
        installTestApp()
        val cookie = loginAs(dual)
        assertEquals(setOf(localReport, ownDraft), reportIds(cookie))
        assertEquals(setOf(ownDraft), reportIds(cookie, "report/my"))
        assertEquals(ownDraft, Json.decodeFromString<CompleteReportDEO>(get(cookie, "report/get/$ownDraft")).id)
        assertDenied(get(cookie, "report/get/$awayReport"))
        assertDenied(get(cookie, "tournament/complete_report/${away.id.value}"))
        assertDenied(share(cookie, awayReport))
        for (id in listOf(ownDraft, localReport)) {
            assertEquals(id, Json.decodeFromString<TournamentReportShareLinkDEO>(share(cookie, id)).id)
        }
    }

    @Test
    fun `unassigned CCC and admins retain all regions while only admins can open drafts by others`() = testApplication {
        installTestApp()
        val global = loginAs(transaction { user("global", UserRole.CCC) })
        val admin = loginAs(transaction { user("admin", UserRole.ADMIN) })
        for (cookie in listOf(global, admin)) {
            assertEquals(setOf(localReport, awayReport, ownDraft), reportIds(cookie))
            assertEquals(awayReport, Json.decodeFromString<CompleteReportDEO>(get(cookie, "report/get/$awayReport")).id)
            val combined = get(cookie, "tournament/complete_report/${away.id.value}")
            assertEquals(away.id.value, Json.decodeFromString<CompleteTournamentReportDEO>(combined).tournament.id)
        }
        assertDenied(get(global, "report/get/$ownDraft"))
        assertEquals(ownDraft, Json.decodeFromString<CompleteReportDEO>(get(admin, "report/get/$ownDraft")).id)

        val ordinary = loginAs(referee)
        assertDenied(get(ordinary, "report/all"))
        assertDenied(get(ordinary, "tournament/complete_report/${away.id.value}"))
        assertEquals(setOf(localReport, awayReport), reportIds(ordinary, "report/my"))
    }
}
