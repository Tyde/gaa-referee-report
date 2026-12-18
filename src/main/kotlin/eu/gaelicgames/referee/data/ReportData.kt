package eu.gaelicgames.referee.data

import eu.gaelicgames.referee.data.api.PitchPropertyDEO
import eu.gaelicgames.referee.util.lockedTransaction
import org.jetbrains.exposed.dao.LongEntity
import org.jetbrains.exposed.dao.LongEntityClass
import org.jetbrains.exposed.dao.id.EntityID
import org.jetbrains.exposed.dao.id.LongIdTable
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.javatime.date
import org.jetbrains.exposed.sql.javatime.datetime
import java.time.LocalDate


object Teams : LongIdTable() {
    val name = varchar("name", 100)
    val isAmalgamation = bool("is_amalgamation")
    val deletedAt = datetime("deleted_at").nullable()
    val mergedInto = optReference("merged_into", Teams)
}

class Team(id:EntityID<Long>) : LongEntity(id) {
    companion object : LongEntityClass<Team>(Teams)
    var name by Teams.name
    var isAmalgamation by Teams.isAmalgamation
    var deletedAt by Teams.deletedAt
    var mergedInto by Team optionalReferencedOn Teams.mergedInto
}

object Amalgamations : LongIdTable() {
    val amalgamation = reference("amalgamation",Teams)
    val addedTeam = reference("added_team",Teams)
}

class Amalgamation(id: EntityID<Long>) : LongEntity(id) {
    companion object : LongEntityClass<Amalgamation>(Amalgamations)
    var amalgamation by Team referencedOn Amalgamations.amalgamation
    var addedTeam by Team referencedOn Amalgamations.addedTeam
}

object TeamAliases : LongIdTable() {
    val team = reference("team", Teams)
    val alias = varchar("alias", 100)

    /**
     * Search and uniqueness key, produced by normalizeTeamName().
     * Unique across ALL teams: a spelling must resolve to exactly one team,
     * otherwise search is ambiguous.
     */
    val normalized = varchar("normalized", 100).uniqueIndex()
    val createdAt = datetime("created_at")
    val createdBy = optReference("created_by", Users)
}

class TeamAlias(id: EntityID<Long>) : LongEntity(id) {
    companion object : LongEntityClass<TeamAlias>(TeamAliases)
    var team by Team referencedOn TeamAliases.team
    var alias by TeamAliases.alias
    var normalized by TeamAliases.normalized
    var createdAt by TeamAliases.createdAt
    var createdBy by User optionalReferencedOn TeamAliases.createdBy
}

enum class TeamChangeType(val displayName: String) {
    CREATED("Team created"),
    RENAMED("Name changed"),
    CONVERTED_TO_AMALGAMATION("Converted to amalgamation"),
    CONVERTED_TO_TEAM("Converted to regular team"),
    MEMBER_ADDED("Team added to amalgamation"),
    MEMBER_REMOVED("Team removed from amalgamation"),
    MERGED_INTO("Team merged into another team"),
    ALIAS_ADDED("Alternative spelling added"),
    ALIAS_REMOVED("Alternative spelling removed")
}

object TeamHistoryEvents : LongIdTable() {
    val team = reference("team_id", Teams)
    val changeType = enumerationByName<TeamChangeType>("change_type", 40)
    val changeDate = date("change_date")
    val oldValue = text("old_value").nullable()
    val newValue = text("new_value").nullable()
    val recordedAt = datetime("recorded_at")
    val recordedBy = optReference("recorded_by", Users)
}

class TeamHistoryEvent(id: EntityID<Long>) : LongEntity(id) {
    companion object : LongEntityClass<TeamHistoryEvent>(TeamHistoryEvents)
    var team by Team referencedOn TeamHistoryEvents.team
    var changeType by TeamHistoryEvents.changeType
    var changeDate by TeamHistoryEvents.changeDate
    var oldValue by TeamHistoryEvents.oldValue
    var newValue by TeamHistoryEvents.newValue
    var recordedAt by TeamHistoryEvents.recordedAt
    var recordedBy by User optionalReferencedOn TeamHistoryEvents.recordedBy
}

object Regions : LongIdTable() {
    val name = varchar("name", 100)
}

class Region(id:EntityID<Long>) : LongEntity(id) {
    companion object : LongEntityClass<Region>(Regions)
    var name by Regions.name
}

object Tournaments : LongIdTable() {
    val name: Column<String> = varchar("name",80)
    val location: Column<String> = varchar("location",90)
    val date: Column<LocalDate> = date("date")
    val region = reference("region", Regions).default(EntityID(1, Regions))
    val isLeague: Column<Boolean> = bool("is_league").default(false)
    val endDate: Column<LocalDate?> = date("end_date").nullable()
}

class Tournament(id: EntityID<Long>) : LongEntity(id) {
    companion object : LongEntityClass<Tournament>(Tournaments)
    var name by Tournaments.name
    var location by Tournaments.location
    var date by Tournaments.date
    var region by Region referencedOn  Tournaments.region
    var isLeague by Tournaments.isLeague
    var endDate by Tournaments.endDate
}

object GameCodes : LongIdTable() {
    val name = varchar("name",60)
}

class GameCode(id:EntityID<Long>):LongEntity(id) {
    companion object : LongEntityClass<GameCode>(GameCodes)
    var name by GameCodes.name
}

object TournamentReports : LongIdTable() {
    val tournament = reference("tournament", Tournaments)
    val referee = reference("referee", Users)
    val code = reference("code",GameCodes)
    val additionalInformation = text("additional_information").default("")
    val isSubmitted = bool("is_submitted").default(false)
    val submitDate = datetime("submit_date").nullable()
}

class TournamentReport(id:EntityID<Long>):LongEntity(id) {
    companion object : LongEntityClass<TournamentReport>(TournamentReports)
    var tournament by Tournament referencedOn TournamentReports.tournament
    var referee by User referencedOn TournamentReports.referee
    var code by GameCode referencedOn TournamentReports.code
    var additionalInformation by TournamentReports.additionalInformation
    var isSubmitted by TournamentReports.isSubmitted
    var submitDate by TournamentReports.submitDate

    val selectedTeams by Team via TournamentReportTeamPreSelections
    val gameReports by GameReport referrersOn GameReports.report
    val pitches by Pitch referrersOn Pitches.report

    suspend fun deleteComplete() {
        val report = this
        lockedTransaction {
            TournamentReportTeamPreSelections.deleteWhere {
                TournamentReportTeamPreSelections.report eq report.id
            }
            Pitches.deleteWhere {
                Pitches.report eq report.id
            }
            GameReport.find { GameReports.report eq report.id }.forEach {
                it.deleteComplete()
            }
            TournamentReportShareLink.find { TournamentReportShareLinks.report eq report.id }.forEach {
                it.delete()
            }
            report.delete()
        }
    }
}

object TournamentReportShareLinks : LongIdTable() {
    val report = reference("report", TournamentReports)
    val uuid = uuid("uuid")
}

class TournamentReportShareLink(id:EntityID<Long>):LongEntity(id) {
    companion object : LongEntityClass<TournamentReportShareLink>(TournamentReportShareLinks)
    var report by TournamentReport referencedOn TournamentReportShareLinks.report
    var uuid by TournamentReportShareLinks.uuid
}

object MonthlyReportRecipients : LongIdTable() {
    val email = varchar("email", 200)
    // Null region = receives reports for ALL regions (global recipient)
    val region = optReference("region", Regions)
}

class MonthlyReportRecipient(id: EntityID<Long>) : LongEntity(id) {
    companion object : LongEntityClass<MonthlyReportRecipient>(MonthlyReportRecipients)
    var email by MonthlyReportRecipients.email
    var region by Region optionalReferencedOn MonthlyReportRecipients.region
}

object TournamentReportTeamPreSelections : LongIdTable() {
    val report = reference("report", TournamentReports)
    val team = reference("team", Teams)



}

class TournamentReportTeamPreSelection(id:EntityID<Long>):LongEntity(id) {
    companion object : LongEntityClass<TournamentReportTeamPreSelection>(TournamentReportTeamPreSelections)
    var report by TournamentReport referencedOn TournamentReportTeamPreSelections.report
    var team by Team referencedOn TournamentReportTeamPreSelections.team
}

object TournamentTeamPreSelections : LongIdTable() {
    val team = reference("team", Teams)
    val tournament = reference("tournament", Tournaments)
}

class TournamentTeamPreSelection(id:EntityID<Long>):LongEntity(id) {
    companion object : LongEntityClass<TournamentTeamPreSelection>(TournamentTeamPreSelections)
    var team by Team referencedOn TournamentTeamPreSelections.team
    var tournament by Tournament referencedOn TournamentTeamPreSelections.tournament
}

object GameTypes : LongIdTable() {
    val name = varchar("name",60)
}

class GameType(id:EntityID<Long>):LongEntity(id) {
    companion object : LongEntityClass<GameType>(GameTypes)
    var name by GameTypes.name
}

object ExtraTimeOptions : LongIdTable() {
    val name = varchar("name", 60)
}

class ExtraTimeOption(id:EntityID<Long>):LongEntity(id) {
    companion object : LongEntityClass<ExtraTimeOption>(ExtraTimeOptions)
    var name by ExtraTimeOptions.name
}

object GameLengthOptions : LongIdTable() {
    val name = varchar("name", 80)
    val minutes = integer("minutes")
}

class GameLengthOption(id: EntityID<Long>) : LongEntity(id) {
    companion object : LongEntityClass<GameLengthOption>(GameLengthOptions)
    var name by GameLengthOptions.name
    var minutes by GameLengthOptions.minutes
}



object GameReports : LongIdTable() {
    val report = reference("report_id", TournamentReports)
    val teamA = reference("team_a", Teams)
    val teamB = reference("team_b", Teams)
    val startTime = datetime("start_time").nullable()
    val gameType = reference("game_type", GameTypes).nullable()
    val teamAGoals = integer("team_a_goals")
    val teamAPoints = integer("team_a_points")
    val teamBGoals = integer("team_b_goals")
    val teamBPoints = integer("team_b_points")
    val extraTime = reference("extra_time",ExtraTimeOptions).nullable()
    val gameLength = optReference("game_length", GameLengthOptions)
    val umpirePresentOnTime = bool("umpire_present_on_time").default(true)
    val umpireNotes = text("umpire_notes").nullable()
    val generalNotes = text("general_notes").nullable().default("")
}

class GameReport(id:EntityID<Long>):LongEntity(id) {
    companion object : LongEntityClass<GameReport>(GameReports)
    var report by TournamentReport referencedOn GameReports.report
    var teamA by Team referencedOn GameReports.teamA
    var teamB by Team referencedOn GameReports.teamB
    var startTime by GameReports.startTime
    var gameType by GameType optionalReferencedOn GameReports.gameType
    var teamAGoals by GameReports.teamAGoals
    var teamAPoints by GameReports.teamAPoints
    var teamBGoals by GameReports.teamBGoals
    var teamBPoints by GameReports.teamBPoints
    var extraTime by ExtraTimeOption optionalReferencedOn GameReports.extraTime
    var gameLength by GameLengthOption optionalReferencedOn GameReports.gameLength
    var umpirePresentOnTime by GameReports.umpirePresentOnTime
    var umpireNotes by GameReports.umpireNotes
    val injuries by Injury referrersOn Injuries.game
    val disciplinaryActions by DisciplinaryAction referrersOn DisciplinaryActions.game
    val substitutions by Substitution referrersOn Substitutions.game
    var generalNotes by GameReports.generalNotes


    suspend fun teamADisciplinaryActions():SizedIterable<DisciplinaryAction> {
        return lockedTransaction {
            DisciplinaryAction.find {
                (DisciplinaryActions.game eq this@GameReport.id) and
                        (DisciplinaryActions.team eq teamA.id)
            }
        }
    }
    suspend fun teamBDisciplinaryActions():SizedIterable<DisciplinaryAction> {
        return lockedTransaction {
            DisciplinaryAction.find {
                (DisciplinaryActions.game eq this@GameReport.id) and
                        (DisciplinaryActions.team eq teamB.id)
            }
        }
    }


    suspend fun teamAInjuries():SizedIterable<Injury> {
        return lockedTransaction {
            Injury.find {
                (Injuries.game eq this@GameReport.id) and
                        (Injuries.team eq teamA.id)
            }
        }
    }
    suspend fun teamBInjuries():SizedIterable<Injury> {
        return lockedTransaction {
            Injury.find {
                (Injuries.game eq this@GameReport.id) and
                        (Injuries.team eq teamB.id)
            }
        }
    }

    suspend fun teamASubstitutions():SizedIterable<Substitution> {
        return lockedTransaction {
            Substitution.find {
                (Substitutions.game eq this@GameReport.id) and
                        (Substitutions.team eq teamA.id)
            }
        }
    }
    suspend fun teamBSubstitutions():SizedIterable<Substitution> {
        return lockedTransaction {
            Substitution.find {
                (Substitutions.game eq this@GameReport.id) and
                        (Substitutions.team eq teamB.id)
            }
        }
    }

    suspend fun deleteComplete() {
        val game = this
        lockedTransaction {
            Injuries.deleteWhere {
                Injuries.game eq game.id
            }
            DisciplinaryActions.deleteWhere {
                DisciplinaryActions.game eq game.id
            }
            Substitutions.deleteWhere {
                Substitutions.game eq game.id
            }
            game.delete()
        }
    }

}

object Rules : LongIdTable() {
    val code = reference("code", GameCodes)
    val isCaution = bool("is_yellow")
    val isBlack = bool("is_black")
    val isRed = bool("is_red")
    val description = text("description")
    val isDisabled = bool("is_disabled").default(false)
    val descriptionFr = text("description_fr").nullable()
    val descriptionDe = text("description_de").nullable()
    val descriptionEs = text("description_es").nullable()
    val ruleNumber = varchar("rule_number", 20).nullable()
    val ruleNumberSortKey = varchar("rule_number_sort_key", 40).nullable()
    val superseeds = optReference("superseeds", Rules)
    val isLatest = bool("is_latest").default(true)
    val createdAt = datetime("created_at").nullable()
    val createdBy = optReference("created_by", Users)
    val lineageRootId = long("lineage_root_id").nullable()
}

class Rule(id:EntityID<Long>):LongEntity(id) {
    companion object : LongEntityClass<Rule>(Rules)
    var code by GameCode referencedOn Rules.code
    var isCaution by Rules.isCaution
    var isBlack by Rules.isBlack
    var isRed by Rules.isRed
    var description by Rules.description
    var isDisabled by Rules.isDisabled
    var descriptionFr by Rules.descriptionFr
    var descriptionDe by Rules.descriptionDe
    var descriptionEs by Rules.descriptionEs
    var ruleNumber by Rules.ruleNumber
    var ruleNumberSortKey by Rules.ruleNumberSortKey
    var superseeds by Rule optionalReferencedOn Rules.superseeds
    var isLatest by Rules.isLatest
    var createdAt by Rules.createdAt
    var createdBy by User optionalReferencedOn Rules.createdBy
    var lineageRootId by Rules.lineageRootId

    suspend fun isDeletable(): Boolean {
        return lockedTransaction {
            DisciplinaryAction.find { DisciplinaryActions.rule eq this@Rule.id }.empty()
        }
    }
}

object DisciplinaryActions : LongIdTable() {
    val game = reference("game",GameReports)
    val team = reference("team",Teams)
    val firstName = varchar("first_name",80)
    val lastName = varchar("last_name", 80)
    val number = integer("number")
    val rule = reference("rule",Rules)
    val details = text("details")
    val redCardIssued = bool("red_card_issued").default(false) //Could be because of yellow-red, or black-red
}

class DisciplinaryAction(id:EntityID<Long>):LongEntity(id) {
    companion object : LongEntityClass<DisciplinaryAction>(DisciplinaryActions)
    var game by GameReport referencedOn DisciplinaryActions.game
    var team by Team referencedOn DisciplinaryActions.team
    var firstName by DisciplinaryActions.firstName
    var lastName by DisciplinaryActions.lastName
    var number by DisciplinaryActions.number
    var rule by Rule referencedOn DisciplinaryActions.rule
    var details by DisciplinaryActions.details
    var redCardIssued by DisciplinaryActions.redCardIssued
}

object Injuries : LongIdTable() {
    val game = reference("game", GameReports)
    val team = reference("team", Teams)
    val firstName = varchar("first_name",80)
    val lastName = varchar("last_name", 80)
    val details = text("details")
}

class Injury(id:EntityID<Long>):LongEntity(id) {
    companion object : LongEntityClass<Injury>(Injuries)
    var game by GameReport referencedOn Injuries.game
    var team by Team referencedOn Injuries.team
    var firstName by Injuries.firstName
    var lastName by Injuries.lastName
    var details by Injuries.details
}

object Substitutions : LongIdTable() {
    val game = reference("game", GameReports)
    val team = reference("team", Teams)
    val playerOnFirstName = varchar("player_on_first_name", 80)
    val playerOnLastName = varchar("player_on_last_name", 80)
    val playerOnNumber = integer("player_on_number")
    val playerOffFirstName = varchar("player_off_first_name", 80)
    val playerOffLastName = varchar("player_off_last_name", 80)
    val playerOffNumber = integer("player_off_number")
    val minute = integer("minute")
}

class Substitution(id:EntityID<Long>):LongEntity(id) {
    companion object : LongEntityClass<Substitution>(Substitutions)
    var game by GameReport referencedOn Substitutions.game
    var team by Team referencedOn Substitutions.team
    var playerOnFirstName by Substitutions.playerOnFirstName
    var playerOnLastName by Substitutions.playerOnLastName
    var playerOnNumber by Substitutions.playerOnNumber
    var playerOffFirstName by Substitutions.playerOffFirstName
    var playerOffLastName by Substitutions.playerOffLastName
    var playerOffNumber by Substitutions.playerOffNumber
    var minute by Substitutions.minute
}

interface PitchPropertyEntity {
    var name:String
    var disabled: Boolean
    fun toPitchPropertyDEO():PitchPropertyDEO
}

object PitchSurfaceOptions : LongIdTable() {
    val name = varchar("name",80)
    val disabled = bool("disabled").default(false)
}

class PitchSurfaceOption(id:EntityID<Long>):LongEntity(id), PitchPropertyEntity {
    companion object : LongEntityClass<PitchSurfaceOption>(PitchSurfaceOptions)
    override var name by PitchSurfaceOptions.name
    override var disabled by PitchSurfaceOptions.disabled

    override fun toPitchPropertyDEO():PitchPropertyDEO {
        return PitchPropertyDEO(id.value, name, disabled)
    }
}

object PitchLengthOptions : LongIdTable() {
    val name = varchar("name",80)
    val disabled = bool("disabled").default(false)
}

class PitchLengthOption(id:EntityID<Long>):LongEntity(id), PitchPropertyEntity {
    companion object : LongEntityClass<PitchLengthOption>(PitchLengthOptions)
    override var name by PitchLengthOptions.name
    override var disabled by PitchLengthOptions.disabled

    override fun toPitchPropertyDEO():PitchPropertyDEO {
        return PitchPropertyDEO(id.value, name, disabled)
    }
}

object PitchWidthOptions : LongIdTable() {
    val name = varchar("name",80)
    val disabled = bool("disabled").default(false)
}

class PitchWidthOption(id:EntityID<Long>):LongEntity(id), PitchPropertyEntity {
    companion object : LongEntityClass<PitchWidthOption>(PitchWidthOptions)
    override var name by PitchWidthOptions.name
    override var disabled by PitchWidthOptions.disabled

    override fun toPitchPropertyDEO():PitchPropertyDEO {
        return PitchPropertyDEO(id.value, name, disabled)
    }
}

object PitchMarkingsOptions : LongIdTable() {
    val name = varchar("name",80)
    val disabled = bool("disabled").default(false)
}

class PitchMarkingsOption(id:EntityID<Long>):LongEntity(id), PitchPropertyEntity {
    companion object : LongEntityClass<PitchMarkingsOption>(PitchMarkingsOptions)
    override var name by PitchMarkingsOptions.name
    override var disabled by PitchMarkingsOptions.disabled

    override fun toPitchPropertyDEO():PitchPropertyDEO {
        return PitchPropertyDEO(id.value, name, disabled)
    }
}

object PitchGoalpostsOptions : LongIdTable() {
    val name = varchar("name",80)
    val disabled = bool("disabled").default(false)
}

class PitchGoalpostsOption(id:EntityID<Long>):LongEntity(id), PitchPropertyEntity {
    companion object : LongEntityClass<PitchGoalpostsOption>(PitchGoalpostsOptions)
    override var name by PitchGoalpostsOptions.name
    override var disabled by PitchGoalpostsOptions.disabled

    override fun toPitchPropertyDEO():PitchPropertyDEO {
        return PitchPropertyDEO(id.value, name , disabled)
    }
}

object PitchGoalDimensionOptions : LongIdTable() {
    val name = varchar("name",80)
    val disabled = bool("disabled").default(false)
}

class PitchGoalDimensionOption(id:EntityID<Long>):LongEntity(id), PitchPropertyEntity {
    companion object : LongEntityClass<PitchGoalDimensionOption>(PitchGoalDimensionOptions)
    override var name by PitchGoalDimensionOptions.name
    override var disabled by PitchGoalDimensionOptions.disabled

    override fun toPitchPropertyDEO():PitchPropertyDEO {
        return PitchPropertyDEO(id.value, name, disabled)
    }
}

object Pitches : LongIdTable() {
    val report = reference("report",TournamentReports)
    val name = varchar("name",80)
    val surface = optReference("surface", PitchSurfaceOptions)
    val length = optReference("length", PitchLengthOptions)
    val width = optReference("width",PitchWidthOptions)
    val smallSquareMarkings = optReference("small_square_markings",PitchMarkingsOptions)
    val penaltySquareMarkings = optReference("penalty_square_markings",PitchMarkingsOptions)
    val thirteenMeterMarkings = optReference("thirteen_meter_markings",PitchMarkingsOptions)
    val twentyMeterMarkings = optReference("twenty_meter_markings",PitchMarkingsOptions)
    val longMeterMarkings = optReference("long_meter_markings",PitchMarkingsOptions)
    val goalPosts = optReference("goal_posts",PitchGoalpostsOptions)
    val goalDimensions = optReference("goal_dimensions", PitchGoalDimensionOptions)
    val additionalInformation = text("additional_information")

    fun isPitchPropertyReferenced(pitchProperty:PitchPropertyEntity):Boolean {
        return when(pitchProperty) {
            is PitchSurfaceOption -> {
                Pitches.selectAll().where { surface eq pitchProperty.id }.count() > 0
            }
            is PitchLengthOption -> {
                Pitches.selectAll().where { length eq pitchProperty.id }.count() > 0
            }
            is PitchWidthOption -> {
                Pitches.selectAll().where { width eq pitchProperty.id }.count() > 0
            }
            is PitchMarkingsOption -> {
                Pitches.selectAll().where { smallSquareMarkings eq pitchProperty.id }.count() > 0 ||
                Pitches.selectAll().where { penaltySquareMarkings eq pitchProperty.id }.count() > 0 ||
                Pitches.selectAll().where { thirteenMeterMarkings eq pitchProperty.id }.count() > 0 ||
                Pitches.selectAll().where { twentyMeterMarkings eq pitchProperty.id }.count() > 0 ||
                Pitches.selectAll().where { longMeterMarkings eq pitchProperty.id }.count() > 0
            }
            is PitchGoalpostsOption -> {
                Pitches.selectAll().where { goalPosts eq pitchProperty.id }.count() > 0
            }
            is PitchGoalDimensionOption -> {
                Pitches.selectAll().where { goalDimensions eq pitchProperty.id }.count() > 0
            }
            else -> {
                false
            }
        }
    }
}

class Pitch(id:EntityID<Long>):LongEntity(id) {
    companion object : LongEntityClass<Pitch>(Pitches)
    var report by TournamentReport referencedOn Pitches.report
    var name by Pitches.name
    var surface by PitchSurfaceOption optionalReferencedOn  Pitches.surface
    var length by PitchLengthOption optionalReferencedOn Pitches.length
    var width by PitchWidthOption optionalReferencedOn Pitches.width
    var smallSquareMarkings by PitchMarkingsOption optionalReferencedOn Pitches.smallSquareMarkings
    var penaltySquareMarkings by PitchMarkingsOption optionalReferencedOn Pitches.penaltySquareMarkings
    var thirteenMeterMarkings by  PitchMarkingsOption optionalReferencedOn Pitches.thirteenMeterMarkings
    var twentyMeterMarkings by PitchMarkingsOption optionalReferencedOn  Pitches.twentyMeterMarkings
    var longMeterMarkings by PitchMarkingsOption optionalReferencedOn Pitches.longMeterMarkings
    var goalPosts by PitchGoalpostsOption optionalReferencedOn  Pitches.goalPosts
    var goalDimensions by PitchGoalDimensionOption optionalReferencedOn Pitches.goalDimensions
    var additionalInformation by Pitches.additionalInformation
}
