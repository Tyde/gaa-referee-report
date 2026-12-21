package eu.gaelicgames.referee.plugins.routing

import eu.gaelicgames.referee.data.ApiError
import eu.gaelicgames.referee.data.ApiErrorOptions
import eu.gaelicgames.referee.data.Rule
import eu.gaelicgames.referee.data.User
import eu.gaelicgames.referee.data.UserPrincipal
import eu.gaelicgames.referee.data.api.*
import eu.gaelicgames.referee.plugins.receiveAndHandleDEO
import eu.gaelicgames.referee.resources.Api
import eu.gaelicgames.referee.util.lockedTransaction
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.resources.*
import io.ktor.server.resources.get
import io.ktor.server.resources.post
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.util.pipeline.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement

fun Route.adminApiRouting() {




    post<Api.PitchProperty.New> {
        receiveAndHandleDEO<NewPitchVariableDEO> { newDEO ->
            newDEO.createInDatabase().getOrElse {
                ApiError(ApiErrorOptions.INSERTION_FAILED, it.message ?: "Unknown error")
            }
        }
    }

    post<Api.PitchProperty.Update> {
        receiveAndHandleDEO<PitchVariableUpdateDEO> { deo->
            deo.updateInDatabase().getOrElse {
                ApiError(ApiErrorOptions.INSERTION_FAILED, it.message ?: "Unknown error")
            }
        }
    }

    post<Api.PitchProperty.Delete> {
        receiveAndHandleDEO<PitchVariableUpdateDEO> {
            it.delete().getOrElse {
                ApiError(ApiErrorOptions.INSERTION_FAILED, it.message ?: "Unknown error")
            }
        }
    }

    post<Api.PitchProperty.Enable>{
        receiveAndHandleDEO<PitchVariableUpdateDEO> {
            it.enable().getOrElse {
                ApiError(ApiErrorOptions.INSERTION_FAILED, it.message ?: "Unknown error")
            }
        }
    }

    post<Api.Rule.New> {
        receiveAndHandleDEO<NewRuleDEO> { newRuleDEO ->
            newRuleDEO.createInDatabase().map { RuleDEO.fromRule(it) }.getOrElse {
                ApiError(ApiErrorOptions.INSERTION_FAILED, it.message ?: "Unknown error")
            }
        }
    }

    post<Api.Rule.Update> {
        receiveAndHandleDEO<RuleDEO> { ruleDEO ->
            ruleDEO.updateInDatabase().map { RuleDEO.fromRule(it) }.getOrElse {
                ApiError(ApiErrorOptions.INSERTION_FAILED, it.message ?: "Unknown error")
            }
        }
    }

    post<Api.Rule.Disable> {
        toggleRuleState()
    }

    post<Api.Rule.Enable> {
        toggleRuleState()
    }

    post<Api.Rule.Delete> {
        receiveAndHandleDEO<ModifyRulesDEOState> { modifyRulesDEOState ->
            modifyRulesDEOState.delete().map { modifyRulesDEOState }.getOrElse {
                ApiError(ApiErrorOptions.INSERTION_FAILED, it.message ?: "Unknown error")
            }
        }
    }

    post<Api.Rule.CheckDeletable> {
        receiveAndHandleDEO<ModifyRulesDEOState> { modifyRulesDEOState ->
            modifyRulesDEOState.isDeletable().getOrElse {
                ApiError(ApiErrorOptions.INSERTION_FAILED, it.message ?: "Unknown error")
            }
        }
    }

    post<Api.Rule.Translate> {
        receiveAndHandleDEO<RuleTranslationRequestDEO> { translationRequestDEO ->
            translationRequestDEO.translate().getOrElse {
                ApiError(ApiErrorOptions.INSERTION_FAILED, it.message ?: "Unknown error")
            }
        }
    }

    post<Api.Rule.NewVersion> {
        receiveAndHandleDEO<NewRuleVersionDEO> { newRuleVersionDEO ->
            newRuleVersionDEO.createNewVersion().map { RuleDEO.fromRule(it) }.getOrElse {
                ApiError(ApiErrorOptions.INSERTION_FAILED, it.message ?: "Unknown error")
            }
        }
    }

    get<Api.Rule.History> { history ->
        val h = RuleDEO.getHistoryForRule(history.id)
        call.respond(h.getOrElse {
            ApiError(ApiErrorOptions.NOT_FOUND, it.message ?: "Rule history not found")
        })
    }

    get<Api.Rule.Version> { version ->
        lockedTransaction {
            Rule.findById(version.id)?.let { call.respond(RuleDEO.fromRule(it)) }
                ?: call.respond(ApiError(ApiErrorOptions.NOT_FOUND, "Rule version not found"))
        }
    }

    get<Api.User.All> {
        val users = lockedTransaction {
            User.all().map { RefereeWithRoleDEO.fromUser(it) }
        }
        call.respond(users)
    }

    post<Api.User.Update> {
        receiveAndHandleDEO<JsonObject> { body ->
            // Older clients omit the region. Only an explicit null should remove a restriction.
            val refereeDEO = Json.decodeFromJsonElement<RefereeWithRoleDEO>(body)
            refereeDEO.updateInDatabase(updateCccRegion = "cccRegionId" in body).map { RefereeDEO.fromReferee(it) }.getOrElse {
                ApiError(ApiErrorOptions.INSERTION_FAILED, it.message ?: "Unknown error")
            }
        }
    }

    post<Api.User.New> {
        receiveAndHandleDEO<NewRefereeDEO> { newRefereeDEO ->
            newRefereeDEO.createInDatabase().map { RefereeDEO.fromReferee(it) }.getOrElse {
                ApiError(ApiErrorOptions.INSERTION_FAILED, it.message ?: "Unknown error")
            }
        }

    }

    post<Api.User.ResetPassword> {
        receiveAndHandleDEO<ResetRefereePasswordDEO> { resetPasswordDEO ->
            resetPasswordDEO.executePasswordReset().getOrElse {
                ApiError(ApiErrorOptions.INSERTION_FAILED, it.message ?: "Unknown error")
            }
        }
    }

    post<Api.User.SetRole> {
        receiveAndHandleDEO<SetRefereeRole> { deo ->
            deo.updateInDatabase().map { RefereeWithRoleDEO.fromUser(it) }.getOrElse {
                ApiError(ApiErrorOptions.INSERTION_FAILED, it.message ?: "Unknown error")
            }
        }
    }

    post<Api.Team.Update> {
        receiveAndHandleDEO<UpdateTeamDEO> { teamDEO ->
            val recordedBy = call.principal<UserPrincipal>()?.user
            teamDEO.updateInDatabase(recordedBy).map {
                lockedTransaction { TeamDEO.fromTeam(it) }
            }.getOrElse {
                ApiError(ApiErrorOptions.INSERTION_FAILED, it.message ?: "Unknown error")
            }
        }
    }

    post<Api.Team.Merge> {
        receiveAndHandleDEO<MergeTeamsDEO> { mergeTeamsDEO ->
            val recordedBy = call.principal<UserPrincipal>()?.user
            mergeTeamsDEO.updateInDatabase(recordedBy).map {
                lockedTransaction { TeamDEO.fromTeam(it) }
            }.getOrElse {
                ApiError(ApiErrorOptions.INSERTION_FAILED, it.message ?: "Unknown error")
            }
        }
    }

    get<Api.Team.History> { history ->
        val events = TeamDEO.historyForTeam(history.id)
        call.respond(events)
    }

    get<Api.Team.Games> { games ->
        TeamGamesDEO.forTeam(games.teamId, games.includeAmalgamatedTeams).fold(
            onSuccess = { call.respond(it) },
            onFailure = {
                call.respond(ApiError(ApiErrorOptions.NOT_FOUND, it.message ?: "Team not found"))
            }
        )
    }

    post<Api.Team.Alias.New> {
        receiveAndHandleDEO<NewTeamAliasDEO> { deo ->
            val recordedBy = call.principal<UserPrincipal>()?.user
            deo.createInDatabase(recordedBy).getOrElse {
                ApiError(ApiErrorOptions.INSERTION_FAILED, it.message ?: "Unknown error")
            }
        }
    }

    post<Api.Team.Alias.Update> {
        receiveAndHandleDEO<UpdateTeamAliasDEO> { deo ->
            val recordedBy = call.principal<UserPrincipal>()?.user
            deo.updateInDatabase(recordedBy).getOrElse {
                ApiError(ApiErrorOptions.INSERTION_FAILED, it.message ?: "Unknown error")
            }
        }
    }

    post<Api.Team.Alias.Delete> {
        receiveAndHandleDEO<DeleteTeamAliasDEO> { deo ->
            val recordedBy = call.principal<UserPrincipal>()?.user
            deo.deleteFromDatabase(recordedBy).getOrElse {
                ApiError(ApiErrorOptions.DELETE_FAILED, it.message ?: "Unknown error")
            }
        }
    }

    post<Api.Tournaments.Update> {
        receiveAndHandleDEO<TournamentDEO> { tournamentDEO ->
            tournamentDEO.updateInDatabase().map {
                TournamentDEO.fromTournament(it)
            }.getOrElse {
                ApiError(ApiErrorOptions.INSERTION_FAILED, it.message ?: "Unknown error")
            }
        }
    }

    post<Api.Tournaments.Merge> {
        receiveAndHandleDEO<MergeTournamentDEO> { mergeTournamentDEO ->
            mergeTournamentDEO.updateInDatabase().map {
                TournamentDEO.fromTournament(it)
            }.getOrElse {
                ApiError(ApiErrorOptions.INSERTION_FAILED, it.message ?: "Unknown error")
            }
        }
    }

    post<Api.GameType.Update> {
        receiveAndHandleDEO<GameTypeDEO> { gameTypeDEO ->
            gameTypeDEO.updateInDatabase().map {
                GameTypeDEO.fromGameType(it)
            }.getOrElse {
                ApiError(ApiErrorOptions.INSERTION_FAILED, it.message ?: "Unknown error")
            }
        }
    }

    post<Api.GameLength.New> {
        receiveAndHandleDEO<GameLengthOptionDEO> { deo ->
            deo.createInDatabase().map { GameLengthOptionDEO.fromGameLengthOption(it) }.getOrElse {
                ApiError(ApiErrorOptions.INSERTION_FAILED, it.message ?: "Unknown error")
            }
        }
    }

    post<Api.GameLength.Update> {
        receiveAndHandleDEO<GameLengthOptionDEO> { deo ->
            deo.updateInDatabase().map { GameLengthOptionDEO.fromGameLengthOption(it) }.getOrElse {
                ApiError(ApiErrorOptions.INSERTION_FAILED, it.message ?: "Unknown error")
            }
        }
    }


    post<Api.Tournaments.Delete> {
        receiveAndHandleDEO<DeleteCompleteTournamentDEO> { deleteDEO ->
            deleteDEO.delete().map { deleteDEO }.getOrElse {
                ApiError(ApiErrorOptions.DELETE_FAILED, it.message ?: "Unknown error")
            }
        }
    }

    get<Api.MonthlyReportRecipient.All> {
        val recipients = getAllMonthlyReportRecipients()
        call.respond(recipients)
    }

    post<Api.MonthlyReportRecipient.New> {
        receiveAndHandleDEO<NewMonthlyReportRecipientDEO> { newDEO ->
            newDEO.createInDatabase().getOrElse {
                ApiError(ApiErrorOptions.INSERTION_FAILED, it.message ?: "Unknown error")
            }
        }
    }

    post<Api.MonthlyReportRecipient.Delete> {
        receiveAndHandleDEO<DeleteMonthlyReportRecipientDEO> { deleteDEO ->
            deleteDEO.deleteFromDatabase().getOrElse {
                ApiError(ApiErrorOptions.DELETE_FAILED, it.message ?: "Unknown error")
            }
        }
    }


    /*
        get<Api.User.Activate> { activate ->
            val uuid = UUID.fromString(activate.uuid)
            val user = transaction {
                ActivationToken
                    .find { ActivationTokens.token eq uuid }
                    .firstOrNull()
                    ?.let {foundToken ->
                        User.find { Users.id eq foundToken.user.id }.firstOrNull()
                    }
            }


    }*/
}

private suspend fun PipelineContext<Unit, ApplicationCall>.toggleRuleState() {
    receiveAndHandleDEO<ModifyRulesDEOState> { deo ->
        deo.toggleDisabledState().map { RuleDEO.fromRule(it) }.getOrElse {
            ApiError(ApiErrorOptions.INSERTION_FAILED, it.message ?: "Unknown error")
        }
    }
}
