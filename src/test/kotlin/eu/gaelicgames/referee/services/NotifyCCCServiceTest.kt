package eu.gaelicgames.referee.services

import eu.gaelicgames.referee.data.Region
import eu.gaelicgames.referee.data.TournamentReport
import eu.gaelicgames.referee.data.User
import eu.gaelicgames.referee.data.UserRole
import eu.gaelicgames.referee.data.api.TestHelper
import kotlinx.coroutines.runBlocking
import org.jetbrains.exposed.sql.transactions.transaction
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.LocalDate

class NotifyCCCServiceTest {
    private val day = LocalDate.of(2026, 5, 16)

    @BeforeEach
    fun setUp() = TestHelper.setupDatabase()

    @AfterEach
    fun tearDown() = TestHelper.tearDownDatabase()

    @Test
    fun `each active CCC member receives one digest containing only matching red cards`() = runBlocking {
        val (first, second, empty) = transaction { Region.all().take(3) }
        transaction {
            member("all", null)
            member("first", first)
            member("dual", second, UserRole.REFEREE_AND_CCC)
            member("empty", empty)
            member("pending", first, UserRole.CCC_WAITING_FOR_ACTIVATION)
        }
        val firstCard = submitRedCard(first)
        val secondCard = submitRedCard(second)

        val deliveries = mutableListOf<Pair<String, List<Long>>>()
        NotifyCCCService(this).sendNotifications(day) { cards, recipients ->
            for (recipient in recipients) {
                deliveries += recipient.mail to cards.map { it.id }.sorted()
            }
        }

        assertEquals(
            listOf(
                "all@example.org" to listOf(firstCard, secondCard),
                "dual@example.org" to listOf(secondCard),
                "first@example.org" to listOf(firstCard)
            ),
            deliveries.sortedBy { it.first }
        )
    }

    private fun member(name: String, region: Region?, userRole: UserRole = UserRole.CCC) {
        User.new {
            firstName = name
            lastName = "Member"
            mail = "$name@example.org"
            password = byteArrayOf()
            role = userRole
            cccRegionId = region?.id
        }
    }

    private suspend fun submitRedCard(region: Region): Long {
        val data = TestHelper.setUpReport()
        val action = TestHelper.initializeGameReportAndDisciplinaryAction(data).third
        transaction {
            val report = TournamentReport[data.tournamentReportID]
            report.tournament.region = region
            report.isSubmitted = true
            report.submitDate = day.atTime(12, 0)
        }
        return action.id.value
    }
}
