package eu.gaelicgames.referee.plugins.routing

import eu.gaelicgames.referee.data.ApiError
import eu.gaelicgames.referee.data.ApiErrorOptions
import eu.gaelicgames.referee.data.UserPrincipal
import eu.gaelicgames.referee.data.api.DeletePasskeyDEO
import eu.gaelicgames.referee.data.api.PasskeyLoginFinishDEO
import eu.gaelicgames.referee.data.api.PasskeyLoginResponseDEO
import eu.gaelicgames.referee.data.api.PasskeyRegistrationFinishDEO
import eu.gaelicgames.referee.data.api.RenamePasskeyDEO
import eu.gaelicgames.referee.data.api.deleteAsAdmin
import eu.gaelicgames.referee.data.api.deleteForUser
import eu.gaelicgames.referee.data.api.listPasskeysForUser
import eu.gaelicgames.referee.data.api.renameForUser
import eu.gaelicgames.referee.plugins.convertExceptionToApiError
import eu.gaelicgames.referee.plugins.receiveAndHandleDEO
import eu.gaelicgames.referee.plugins.respondResult
import eu.gaelicgames.referee.resources.Api
import eu.gaelicgames.referee.util.PasskeyService
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.resources.*
import io.ktor.server.resources.post
import io.ktor.server.response.*
import io.ktor.server.routing.*

fun Route.passkeyAuthRouting(passkeyService: PasskeyService = PasskeyService.defaultInstance) {

    post<Api.Passkey.Login.Start> {
        respondResult(passkeyService.startLogin())
    }

    post<Api.Passkey.Login.Finish> {
        receiveAndHandleDEO<PasskeyLoginFinishDEO> { deo ->
            passkeyService.finishLogin(deo).fold(
                onSuccess = { user ->
                    call.createAndSetUserSession(user)
                    PasskeyLoginResponseDEO(success = true, redirectUrl = "/")
                },
                onFailure = { error ->
                    ApiError(ApiErrorOptions.NOT_AUTHORIZED, error.message ?: "Passkey login failed")
                }
            )
        }
    }
}

fun Route.passkeyManagementRouting(passkeyService: PasskeyService = PasskeyService.defaultInstance) {

    post<Api.Passkey.Register.Start> {
        val user = call.principal<UserPrincipal>()?.user
        if (user == null) {
            call.respond(ApiError(ApiErrorOptions.NOT_AUTHORIZED, "You are not authorized to call this api"))
            return@post
        }
        respondResult(passkeyService.startRegistration(user.id.value))
    }

    post<Api.Passkey.Register.Finish> {
        val user = call.principal<UserPrincipal>()?.user
        if (user == null) {
            call.respond(ApiError(ApiErrorOptions.NOT_AUTHORIZED, "You are not authorized to call this api"))
            return@post
        }
        receiveAndHandleDEO<PasskeyRegistrationFinishDEO> { deo ->
            passkeyService.finishRegistration(user.id.value, deo).getOrElse { error ->
                convertExceptionToApiError(error)
            }
        }
    }

    get<Api.Passkey.My> {
        val user = call.principal<UserPrincipal>()?.user
        if (user == null) {
            call.respond(ApiError(ApiErrorOptions.NOT_AUTHORIZED, "You are not authorized to call this api"))
            return@get
        }
        call.respond(listPasskeysForUser(user.id.value))
    }

    post<Api.Passkey.Rename> {
        val user = call.principal<UserPrincipal>()?.user
        if (user == null) {
            call.respond(ApiError(ApiErrorOptions.NOT_AUTHORIZED, "You are not authorized to call this api"))
            return@post
        }
        receiveAndHandleDEO<RenamePasskeyDEO> { deo ->
            deo.renameForUser(user.id.value).getOrElse { error ->
                convertExceptionToApiError(error)
            }
        }
    }

    post<Api.Passkey.Delete> {
        val user = call.principal<UserPrincipal>()?.user
        if (user == null) {
            call.respond(ApiError(ApiErrorOptions.NOT_AUTHORIZED, "You are not authorized to call this api"))
            return@post
        }
        receiveAndHandleDEO<DeletePasskeyDEO> { deo ->
            deo.deleteForUser(user.id.value).getOrElse { error ->
                convertExceptionToApiError(error, ApiErrorOptions.DELETE_FAILED)
            }
        }
    }
}

fun Route.adminPasskeyManagementRouting() {

    get<Api.Passkey.ForUser> { req ->
        call.respond(listPasskeysForUser(req.userId))
    }

    post<Api.Passkey.Admin.Delete> {
        receiveAndHandleDEO<DeletePasskeyDEO> { deo ->
            deo.deleteAsAdmin().getOrElse { error ->
                convertExceptionToApiError(error, ApiErrorOptions.DELETE_FAILED)
            }
        }
    }
}
