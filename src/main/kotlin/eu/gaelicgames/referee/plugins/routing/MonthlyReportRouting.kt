package eu.gaelicgames.referee.plugins.routing

import eu.gaelicgames.referee.data.ApiError
import eu.gaelicgames.referee.data.ApiErrorOptions
import eu.gaelicgames.referee.data.UserPrincipal
import eu.gaelicgames.referee.data.UserRole
import eu.gaelicgames.referee.data.api.*
import eu.gaelicgames.referee.plugins.receiveAndHandleDEO
import eu.gaelicgames.referee.resources.Api
import eu.gaelicgames.referee.util.MailjetClientHandler
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.resources.*
import io.ktor.server.resources.post
import io.ktor.server.response.*
import io.ktor.server.routing.*
import java.time.YearMonth

/**
 * Monthly report viewing and manual sending.
 *
 * GET  /api/monthly_report/get/{regionId}/{yearMonth}  — view report data (Admin, CCC, Referee+CCC)
 * POST /api/monthly_report/send                         — manually send report email (Admin only)
 */
fun Route.monthlyReportRouting() {

    get<Api.MonthlyReport.Get> { request ->
        val user = call.principal<UserPrincipal>()?.user
        if (user == null || !user.role.hasCCCorHigher()) {
            call.respond(ApiError(ApiErrorOptions.NOT_AUTHORIZED, "You are not authorized to view monthly reports"))
            return@get
        }

        val yearMonth = runCatching { YearMonth.parse(request.yearMonth) }.getOrNull()
        if (yearMonth == null) {
            call.respond(ApiError(ApiErrorOptions.ILLEGAL_ARGUMENT, "Invalid yearMonth format, expected yyyy-MM"))
            return@get
        }

        val report = generateMonthlyReport(request.regionId, yearMonth)
        if (report == null) {
            call.respond(ApiError(ApiErrorOptions.NOT_FOUND, "Region not found"))
        } else {
            call.respond(report)
        }
    }

    post<Api.MonthlyReport.Send> {
        val user = call.principal<UserPrincipal>()?.user
        if (user == null || user.role != UserRole.ADMIN) {
            call.respond(ApiError(ApiErrorOptions.NOT_AUTHORIZED, "Only admins can manually send monthly reports"))
            return@post
        }

        receiveAndHandleDEO<SendMonthlyReportDEO> { sendDEO ->
            val yearMonth = runCatching { YearMonth.parse(sendDEO.yearMonth) }.getOrNull()
                ?: return@receiveAndHandleDEO ApiError(ApiErrorOptions.ILLEGAL_ARGUMENT, "Invalid yearMonth format, expected yyyy-MM")

            val report = generateMonthlyReport(sendDEO.regionId, yearMonth)
                ?: return@receiveAndHandleDEO ApiError(ApiErrorOptions.NOT_FOUND, "Region not found")

            val recipients = getMonthlyReportRecipientEmailsForRegion(sendDEO.regionId)
            if (recipients.isEmpty()) {
                return@receiveAndHandleDEO ApiError(ApiErrorOptions.INSERTION_FAILED, "No recipients configured for this region")
            }

            val receiverPairs = recipients.map { mail ->
                MailjetClientHandler.MailReceiverNamePair(mail, mail)
            }

            kotlin.runCatching {
                MailjetClientHandler.sendMonthlyReport(report, receiverPairs)
            }.fold(
                onSuccess = {
                    mapOf("success" to true, "message" to "Report sent to ${recipients.size} recipient(s)")
                },
                onFailure = {
                    ApiError(ApiErrorOptions.INSERTION_FAILED, "Failed to send: ${it.message}")
                }
            )
        }
    }
}
