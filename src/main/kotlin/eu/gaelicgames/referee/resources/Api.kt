package eu.gaelicgames.referee.resources

import io.ktor.resources.*
import kotlinx.serialization.Serializable

@Serializable
@Resource("/api")
class Api() {

    @Serializable
    @Resource("login")
    class Login(val parent: Api)

    @Serializable
    @Resource("session")
    class Session(val parent: Api)

    @Serializable
    @Resource("teams_available")
    class TeamsAvailable(val parent: Api = Api())

    @Serializable
    @Resource("new_team")
    class NewTeam(val parent: Api)

    @Serializable
    @Resource("new_amalgamation")
    class NewAmalgamation(val parent: Api)

    @Serializable
    @Resource("team")
    class Team(val parent: Api) {

        @Serializable
        @Resource("update")
        class Update(val parent: Team)


        @Serializable
        @Resource("merge")
        class Merge(val parent: Team)

        @Serializable
        @Resource("history/{id}")
        class History(val parent: Team, val id: Long)

        @Serializable
        @Resource("games/{teamId}")
        class Games(
            val parent: Team,
            val teamId: Long,
            val includeAmalgamatedTeams: Boolean = false
        )

        @Serializable
        @Resource("alias")
        class Alias(val parent: Team) {

            @Serializable
            @Resource("new")
            class New(val parent: Alias)

            @Serializable
            @Resource("update")
            class Update(val parent: Alias)

            @Serializable
            @Resource("delete")
            class Delete(val parent: Alias)
        }
    }

    @Serializable
    @Resource("tournament")
    class Tournaments(val parent: Api) {

        @Serializable
        @Resource("find_by_date/{date}")
        class FindByDate(val parent: Tournaments, val date: String)

        @Serializable
        @Resource("new")
        class New(val parent: Tournaments)

        @Serializable
        @Resource("all")
        class All(val parent: Tournaments)

        @Serializable
        @Resource("all_with_teams")
        class AllWithTeams(val parent: Tournaments)

        @Serializable
        @Resource("update")
        class Update(val parent: Tournaments)

        @Serializable
        @Resource("complete_report_public/{id}")
        class CompleteReportPublic(val parent: Tournaments, val id: Long)

        @Serializable
        @Resource("complete_report/{id}")
        class CompleteReport(val parent: Tournaments, val id: Long)

        @Serializable
        @Resource("delete")
        class Delete(val parent: Tournaments)

        @Serializable
        @Resource("merge")
        class Merge(val parent: Tournaments)

        @Serializable
        @Resource("preselected_teams")
        class PreselectedTeams(val parent: Tournaments) {
            @Serializable
            @Resource("get")
            class Get(val parent: PreselectedTeams)

            @Serializable
            @Resource("add_teams")
            class AddTeams(val parent: PreselectedTeams)

            @Serializable
            @Resource("set_teams")
            class SetTeams(val parent: PreselectedTeams)

            @Serializable
            @Resource("remove_teams")
            class RemoveTeams(val parent: PreselectedTeams)
        }

    }

    @Serializable
    @Resource("region")
    class Regions(val parent: Api) {

        @Serializable
        @Resource("all")
        class All(val parent: Regions)
    }

    @Serializable
    @Resource("codes")
    class Codes(val parent: Api)

    @Serializable
    @Resource("rules")
    class Rules(val parent: Api)

    @Serializable
    @Resource("rule")
    class Rule(val parent:Api) {
        @Serializable
        @Resource("new")
        class New(val parent: Rule)

        @Serializable
        @Resource("update")
        class Update(val parent: Rule)

        @Serializable
        @Resource("disable")
        class Disable(val parent: Rule)

        @Serializable
        @Resource("enable")
        class Enable(val parent: Rule)

        @Serializable
        @Resource("delete")
        class Delete(val parent: Rule)

        @Serializable
        @Resource("check_deletable")
        class CheckDeletable(val parent: Rule)

        @Serializable
        @Resource("translate")
        class Translate(val parent: Rule)

        @Serializable
        @Resource("new_version")
        class NewVersion(val parent: Rule)

        @Serializable
        @Resource("history/{id}")
        class History(val parent: Rule, val id: Long)

        @Serializable
        @Resource("versions/{id}")
        class Version(val parent: Rule, val id: Long)
    }


    @Serializable
    @Resource("game_report_variables")
    class GameReportVariables(val parent: Api)

    @Serializable
    @Resource("pitch_variables")
    class PitchVariables(val parent: Api)

    @Serializable
    @Resource("rules/{code}")
    class RulesForCode(val parent: Api, val code: Int?)

    @Serializable
    @Resource("report")
    class Reports(val parent: Api) {

        @Serializable
        @Resource("new")
        class New(val parent: Reports)

        @Serializable
        @Resource("update")
        class Update(val parent: Reports)

        @Serializable
        @Resource("get/{id}")
        class Get(val parent: Reports, val id: Long)

        @Serializable
        @Resource("all")
        class All(val parent: Reports)

        @Serializable
        @Resource("my")
        class My(val parent: Reports)

        @Serializable
        @Resource("updateAdditionalInformation")
        class UpdateAdditionalInformation(val parent: Reports)

        @Serializable
        @Resource("submit")
        class Submit(val parent: Reports)

        @Serializable
        @Resource("delete")
        class Delete(val parent: Reports)

        @Serializable
        @Resource("share")
        class Share(val parent: Reports)

        @Serializable
        @Resource("get_shared/{uuid}")
        class GetShared(val parent: Reports, val uuid: String)
    }

    @Serializable
    @Resource("gamereport")
    class GameReports(val parent: Api) {

        @Serializable
        @Resource("new")
        class New(val parent: GameReports)

        @Serializable
        @Resource("update")
        class Update(val parent: GameReports)

        @Serializable
        @Resource("delete")
        class Delete(val parent: GameReports)

        @Serializable
        @Resource("disciplinaryAction")
        class DisciplinaryAction(val parent: GameReports) {
            @Serializable
            @Resource("new")
            class New(val parent: DisciplinaryAction)

            @Serializable
            @Resource("update")
            class Update(val parent: DisciplinaryAction)

            @Serializable
            @Resource("delete")
            class Delete(val parent: DisciplinaryAction)
        }

        @Serializable
        @Resource("injury")
        class Injury(val parent: GameReports) {
            @Serializable
            @Resource("new")
            class New(val parent: Injury)

            @Serializable
            @Resource("update")
            class Update(val parent: Injury)

            @Serializable
            @Resource("delete")
            class Delete(val parent: Injury)
        }

        @Serializable
        @Resource("substitution")
        class Substitution(val parent: GameReports) {
            @Serializable
            @Resource("new")
            class New(val parent: Substitution)

            @Serializable
            @Resource("update")
            class Update(val parent: Substitution)

            @Serializable
            @Resource("delete")
            class Delete(val parent: Substitution)
        }


    }

    @Serializable
    @Resource("gametype")
    class GameType(val parent: Api) {
        @Serializable
        @Resource("new")
        class New(val parent: GameType)

        @Serializable
        @Resource("update")
        class Update(val parent: GameType)
    }

    @Serializable
    @Resource("gamelength")
    class GameLength(val parent: Api) {
        @Serializable
        @Resource("new")
        class New(val parent: GameLength)

        @Serializable
        @Resource("update")
        class Update(val parent: GameLength)
    }
    @Serializable
    @Resource("pitch")
    class Pitch(val parent: Api) {
        @Serializable
        @Resource("new")
        class New(val parent: Pitch)

        @Serializable
        @Resource("update")
        class Update(val parent: Pitch)

        @Serializable
        @Resource("delete")
        class Delete(val parent: Pitch)
    }


    @Serializable
    @Resource("pitch_property")
    class PitchProperty(val parent: Api) {
        @Serializable
        @Resource("new")
        class New(val parent: PitchProperty)

        @Serializable
        @Resource("update")
        class Update(val parent: PitchProperty)

        @Serializable
        @Resource("delete")
        class Delete(val parent: PitchProperty)

        @Serializable
        @Resource("enable")
        class Enable(val parent: PitchProperty)
    }

    @Serializable
    @Resource("user")
    class User(val parent: Api) {
        @Serializable
        @Resource("all")
        class All(val parent: User)

        @Serializable
        @Resource("update")
        class Update(val parent: User)

        @Serializable
        @Resource("update_me")
        class UpdateMe(val parent: User)

        @Serializable
        @Resource("update_password")
        class UpdatePassword(val parent: User)

        @Serializable
        @Resource("reset_password")
        class ResetPassword(val parent: User)

        @Serializable
        @Resource("new")
        class New(val parent: User)

        @Serializable
        @Resource("validate_activation_token")
        class ValidateActivationToken(val parent: User)

        @Serializable
        @Resource("activate")
        class Activate(val parent: User)



        @Serializable
        @Resource("set_role")
        class SetRole(val parent: User)


    }

    @Serializable
    @Resource("website_feed")
    class WebsiteFeed(val parent: Api)

    @Serializable
    @Resource("api_token")
    class ApiToken(val parent: Api) {
        @Serializable
        @Resource("new")
        class New(val parent: ApiToken)

        @Serializable
        @Resource("all")
        class All(val parent: ApiToken)

        @Serializable
        @Resource("revoke")
        class Revoke(val parent: ApiToken)
    }

    @Serializable
    @Resource("monthly_report_recipient")
    class MonthlyReportRecipient(val parent: Api) {
        @Serializable
        @Resource("new")
        class New(val parent: MonthlyReportRecipient)

        @Serializable
        @Resource("all")
        class All(val parent: MonthlyReportRecipient)

        @Serializable
        @Resource("delete")
        class Delete(val parent: MonthlyReportRecipient)
    }

    @Serializable
    @Resource("monthly_report")
    class MonthlyReport(val parent: Api) {
        @Serializable
        @Resource("get/{regionId}/{yearMonth}")
        class Get(val parent: MonthlyReport, val regionId: Long, val yearMonth: String)

        @Serializable
        @Resource("send")
        class Send(val parent: MonthlyReport)
    }

    @Serializable
    @Resource("stats")
    class Stats(val parent: Api = Api())

    @Serializable
    @Resource("passkey")
    class Passkey(val parent: Api) {
        @Serializable
        @Resource("register")
        class Register(val parent: Passkey) {
            @Serializable
            @Resource("start")
            class Start(val parent: Register)

            @Serializable
            @Resource("finish")
            class Finish(val parent: Register)
        }

        @Serializable
        @Resource("login")
        class Login(val parent: Passkey) {
            @Serializable
            @Resource("start")
            class Start(val parent: Login)

            @Serializable
            @Resource("finish")
            class Finish(val parent: Login)
        }

        @Serializable
        @Resource("my")
        class My(val parent: Passkey)

        @Serializable
        @Resource("rename")
        class Rename(val parent: Passkey)

        @Serializable
        @Resource("delete")
        class Delete(val parent: Passkey)

        @Serializable
        @Resource("user/{userId}")
        class ForUser(val parent: Passkey, val userId: Long)

        @Serializable
        @Resource("admin")
        class Admin(val parent: Passkey) {
            @Serializable
            @Resource("delete")
            class Delete(val parent: Admin)
        }
    }

}
