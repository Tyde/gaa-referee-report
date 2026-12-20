package eu.gaelicgames.referee.data.api

import eu.gaelicgames.referee.data.*
import eu.gaelicgames.referee.util.lockedTransaction
import org.jetbrains.exposed.sql.*
import java.time.LocalDate

/**
 * Generates the referee activity report for a given region and date range.
 *
 * Detail rows: one per referee per tournament (referee, club, tournament, date, games, minutes).
 * Summary rows: one per referee (referee, club, #tournaments, #games, total minutes).
 *
 * Minutes are summed from GameLengthOption.minutes of each game report.
 * Only submitted reports are included.
 */
suspend fun generateMonthlyReport(regionId: Long, fromDate: LocalDate, toDate: LocalDate): MonthlyReportRegionDEO? {
    return lockedTransaction {
        val region = Region.findById(regionId) ?: return@lockedTransaction null

        // Join: TournamentReports -> Tournaments (filter by region + date range + submitted)
        //       -> Users (referee) -> GameReports -> GameLengthOptions (minutes)
        // GameLengthOptions is a LEFT join because gameLength is nullable on GameReports.
        // Games without a game length still count as games, just with 0 minutes.
        val query = TournamentReports
            .innerJoin(Tournaments, { TournamentReports.tournament }, { Tournaments.id })
            .innerJoin(Users, { TournamentReports.referee }, { Users.id })
            .innerJoin(GameReports, { TournamentReports.id }, { GameReports.report })
            .leftJoin(GameLengthOptions, { GameReports.gameLength }, { GameLengthOptions.id })
            .select(
                Users.id,
                Users.firstName,
                Users.lastName,
                Users.club,
                Tournaments.id,
                Tournaments.name,
                Tournaments.date,
                GameReports.id,
                GameLengthOptions.minutes
            )
            .where {
                (Tournaments.region eq regionId) and
                (TournamentReports.isSubmitted eq true) and
                (Tournaments.date greaterEq fromDate) and
                (Tournaments.date lessEq toDate)
            }

        // Group by (refereeId, tournamentId) for detail rows
        data class RefTournamentKey(val refereeId: Long, val tournamentId: Long)
        data class RefTournamentAcc(
            val refereeName: String,
            val refereeClub: String,
            val tournamentName: String,
            val tournamentDate: LocalDate,
            var numGames: Int = 0,
            var totalMinutes: Int = 0
        )

        val detailMap = mutableMapOf<RefTournamentKey, RefTournamentAcc>()

        // Group by refereeId for summary rows
        data class RefSummaryAcc(
            val refereeName: String,
            val refereeClub: String,
            val tournamentIds: MutableSet<Long> = mutableSetOf(),
            var numGames: Int = 0,
            var totalMinutes: Int = 0
        )

        val summaryMap = mutableMapOf<Long, RefSummaryAcc>()

        for (row in query) {
            val refereeId = row[Users.id].value
            val refereeName = "${row[Users.firstName]} ${row[Users.lastName]}"
            val refereeClub = row[Users.club]
            val tournamentId = row[Tournaments.id].value
            val tournamentName = row[Tournaments.name]
            val tournamentDate = row[Tournaments.date]
            // gameLength is nullable — games without one count as 0 minutes
            val minutes = row.getOrNull(GameLengthOptions.minutes) ?: 0

            val key = RefTournamentKey(refereeId, tournamentId)
            val acc = detailMap.getOrPut(key) {
                RefTournamentAcc(refereeName, refereeClub, tournamentName, tournamentDate)
            }
            acc.numGames += 1
            acc.totalMinutes += minutes

            val summary = summaryMap.getOrPut(refereeId) {
                RefSummaryAcc(refereeName, refereeClub)
            }
            summary.tournamentIds.add(tournamentId)
            summary.numGames += 1
            summary.totalMinutes += minutes
        }

        val detailRows = detailMap.map { (key, acc) ->
            MonthlyReportRefereeTournamentDEO(
                refereeId = key.refereeId,
                refereeName = acc.refereeName,
                refereeClub = acc.refereeClub,
                tournamentId = key.tournamentId,
                tournamentName = acc.tournamentName,
                tournamentDate = acc.tournamentDate,
                numGames = acc.numGames,
                totalMinutes = acc.totalMinutes
            )
        }.sortedWith(compareBy({ it.refereeName }, { it.tournamentDate }))

        val summaryRows = summaryMap.map { (refereeId, acc) ->
            MonthlyReportRefereeSummaryDEO(
                refereeId = refereeId,
                refereeName = acc.refereeName,
                refereeClub = acc.refereeClub,
                numTournaments = acc.tournamentIds.size,
                numGames = acc.numGames,
                totalMinutes = acc.totalMinutes
            )
        }.sortedBy { it.refereeName }

        MonthlyReportRegionDEO(
            regionId = region.id.value,
            regionName = region.name,
            fromDate = fromDate,
            toDate = toDate,
            refereeTournamentRows = detailRows,
            refereeSummaryRows = summaryRows
        )
    }
}

/**
 * Returns all region IDs that have at least one submitted report in the given date range.
 */
suspend fun getActiveRegionIdsForPeriod(fromDate: LocalDate, toDate: LocalDate): List<Long> {
    return lockedTransaction {
        Tournaments
            .innerJoin(TournamentReports, { Tournaments.id }, { TournamentReports.tournament })
            .select(Tournaments.region)
            .where {
                (TournamentReports.isSubmitted eq true) and
                (Tournaments.date greaterEq fromDate) and
                (Tournaments.date lessEq toDate)
            }
            .withDistinct()
            .map { it[Tournaments.region].value }
    }
}

// ============================================================================
// Monthly Report Recipient CRUD
// ============================================================================

fun MonthlyReportRecipientDEO.Companion.fromEntity(entity: MonthlyReportRecipient): MonthlyReportRecipientDEO {
    return MonthlyReportRecipientDEO(
        id = entity.id.value,
        email = entity.email,
        regionId = entity.region?.id?.value,
        regionName = entity.region?.name
    )
}

suspend fun getAllMonthlyReportRecipients(): List<MonthlyReportRecipientDEO> {
    return lockedTransaction {
        MonthlyReportRecipient.all().map { MonthlyReportRecipientDEO.fromEntity(it) }
    }
}

/**
 * Returns the email addresses that should receive the report for a given region.
 * Includes both region-specific recipients and global (null region) recipients.
 */
suspend fun getMonthlyReportRecipientEmailsForRegion(regionId: Long): List<String> {
    return lockedTransaction {
        MonthlyReportRecipient.find {
            (MonthlyReportRecipients.region eq regionId) or
            (MonthlyReportRecipients.region.isNull())
        }.map { it.email }.distinct()
    }
}

suspend fun NewMonthlyReportRecipientDEO.createInDatabase(): Result<MonthlyReportRecipientDEO> {
    val thisRecipient = this
    return lockedTransaction {
        // Check for duplicate
        val existing = MonthlyReportRecipient.find {
            (MonthlyReportRecipients.email eq thisRecipient.email) and
            (MonthlyReportRecipients.region eq thisRecipient.regionId)
        }.firstOrNull()

        if (existing != null) {
            return@lockedTransaction Result.failure(
                IllegalArgumentException("Recipient ${thisRecipient.email} already exists for this region")
            )
        }

        val region = thisRecipient.regionId?.let { Region.findById(it) }
        if (thisRecipient.regionId != null && region == null) {
            return@lockedTransaction Result.failure(
                IllegalArgumentException("Region with id ${thisRecipient.regionId} not found")
            )
        }

        val entity = MonthlyReportRecipient.new {
            email = thisRecipient.email
            this.region = region
        }
        Result.success(MonthlyReportRecipientDEO.fromEntity(entity))
    }
}

suspend fun DeleteMonthlyReportRecipientDEO.deleteFromDatabase(): Result<DeleteMonthlyReportRecipientDEO> {
    val thisDelete = this
    return lockedTransaction {
        val entity = MonthlyReportRecipient.findById(thisDelete.id)
        if (entity == null) {
            Result.failure(IllegalArgumentException("Recipient with id ${thisDelete.id} not found"))
        } else {
            entity.delete()
            Result.success(thisDelete)
        }
    }
}
