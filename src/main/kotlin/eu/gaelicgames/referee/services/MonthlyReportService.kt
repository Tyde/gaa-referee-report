package eu.gaelicgames.referee.services

import eu.gaelicgames.referee.data.api.generateMonthlyReport
import eu.gaelicgames.referee.data.api.getActiveRegionIdsForPeriod
import eu.gaelicgames.referee.data.api.getMonthlyReportRecipientEmailsForRegion
import eu.gaelicgames.referee.util.GGERefereeConfig
import eu.gaelicgames.referee.util.MailjetClientHandler
import kotlinx.coroutines.CoroutineScope
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import kotlin.time.Duration.Companion.hours
import kotlin.time.toKotlinDuration

/**
 * Sends a monthly referee activity report per region.
 *
 * Runs daily at a configurable hour; only sends on the configured day of the month (default: 1st).
 * Reports on the previous calendar month.
 *
 * Recipients are managed in the Admin UI (Monthly Report Recipients page).
 * Recipients can be global (all regions) or region-specific.
 */
class MonthlyReportService(
    scope: CoroutineScope,
    val dayOfMonth: Int = GGERefereeConfig.monthlyReportDayOfMonth,
    val hour: Int = GGERefereeConfig.monthlyReportHour,
) : BaseRegularService(scope) {

    override suspend fun runCycle() {
        val now = LocalDateTime.now()

        // Only send on the configured day of the month
        if (now.dayOfMonth != dayOfMonth) {
            return
        }

        val previousMonth = YearMonth.from(now).minusMonths(1)
        val fromDate = previousMonth.atDay(1)
        val toDate = previousMonth.atEndOfMonth()
        println("MonthlyReportService: generating reports for $fromDate to $toDate")

        val activeRegionIds = getActiveRegionIdsForPeriod(fromDate, toDate)
        if (activeRegionIds.isEmpty()) {
            println("MonthlyReportService: no active regions for $fromDate to $toDate, nothing to send.")
            return
        }

        for (regionId in activeRegionIds) {
            val report = generateMonthlyReport(regionId, fromDate, toDate) ?: continue

            val recipients = getMonthlyReportRecipientEmailsForRegion(regionId)
            if (recipients.isEmpty()) {
                println("MonthlyReportService: no recipients for region ${report.regionName}, skipping.")
                continue
            }

            val receiverPairs = recipients.map { mail ->
                MailjetClientHandler.MailReceiverNamePair(mail, mail)
            }

            kotlin.runCatching {
                MailjetClientHandler.sendMonthlyReport(report, receiverPairs)
                println("MonthlyReportService: sent report for ${report.regionName} to $recipients")
            }.onFailure {
                println("MonthlyReportService: failed to send report for ${report.regionName}")
                it.printStackTrace()
            }
        }
    }

    suspend fun start() {
        // Run every day at the configured hour; runCycle() checks if today is the target day
        val now = LocalDateTime.now()
        val targetTime = LocalTime.of(hour, 0)

        val firstDelay = if (LocalTime.now().isAfter(targetTime)) {
            java.time.Duration.between(
                now,
                targetTime.atDate(LocalDate.now().plusDays(1))
            ).toKotlinDuration()
        } else {
            java.time.Duration.between(LocalTime.now(), targetTime).toKotlinDuration()
        }

        this.start((24).hours, firstDelay)
    }
}
