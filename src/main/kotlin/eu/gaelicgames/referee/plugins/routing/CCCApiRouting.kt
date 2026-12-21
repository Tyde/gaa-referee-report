package eu.gaelicgames.referee.plugins.routing


import eu.gaelicgames.referee.data.ApiError
import eu.gaelicgames.referee.data.ApiErrorOptions
import eu.gaelicgames.referee.data.UserPrincipal
import eu.gaelicgames.referee.data.api.*
import eu.gaelicgames.referee.plugins.receiveAndHandleDEO
import eu.gaelicgames.referee.resources.Api
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.resources.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.server.resources.post


fun Route.CCCApiRouting() {

    get<Api.Tournaments.CompleteReport> { completeReport ->
        val user = call.principal<UserPrincipal>()!!.user
        val report = try {
            CompleteTournamentReportDEO.fromTournamentId(completeReport.id)
        } catch (_: IllegalArgumentException) {
            call.respond(HttpStatusCode.NotFound)
            return@get
        }
        if (!user.canViewCccRegion(report.tournament.region)) {
            call.respond(ApiError(ApiErrorOptions.NOT_AUTHORIZED, "You cannot view reports for this region"))
            return@get
        }
        call.respond(report)
    }

    get<Api.Reports.All> {
        val user = call.principal<UserPrincipal>()!!.user
        if (!user.role.hasCCCorHigher()) {
            call.respond(ApiError(ApiErrorOptions.NOT_AUTHORIZED, "Only CCC members and admins can list all reports"))
            return@get
        }
        call.respond(CompactTournamentReportDEO.all(user))
    }

    post<Api.Tournaments.PreselectedTeams.AddTeams> {
        receiveAndHandleDEO<TournamentTeamPreselectionDEO> {  deo ->
            deo.add().getOrElse {
                ApiError(ApiErrorOptions.INSERTION_FAILED, it.message ?: "Could not load preselected teams")
            }
        }
    }

    post<Api.Tournaments.PreselectedTeams.SetTeams> {
        receiveAndHandleDEO<TournamentTeamPreselectionDEO> { deo ->
            deo.set(true).getOrElse {
                ApiError(ApiErrorOptions.INSERTION_FAILED, it.message ?: "Could not update preselected teams")
            }
        }
    }

    post<Api.Tournaments.PreselectedTeams.RemoveTeams> {
        receiveAndHandleDEO<TournamentTeamPreselectionDEO> { deo ->
            deo.deleteTeams().getOrElse {
                ApiError(ApiErrorOptions.INSERTION_FAILED, it.message ?: "Could not delete preselected teams")
            }
        }
    }



}
