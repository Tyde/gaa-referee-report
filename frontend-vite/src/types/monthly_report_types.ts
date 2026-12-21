import {z} from "zod";

export const MonthlyReportRecipientDEO = z.object({
    id: z.number(),
    email: z.string(),
    regionId: z.number().nullable().optional(),
    regionName: z.string().nullable().optional(),
})
export type MonthlyReportRecipientDEO = z.infer<typeof MonthlyReportRecipientDEO>

export const NewMonthlyReportRecipientDEO = z.object({
    email: z.string(),
    regionId: z.number().nullable().optional(),
})
export type NewMonthlyReportRecipientDEO = z.infer<typeof NewMonthlyReportRecipientDEO>

export const DeleteMonthlyReportRecipientDEO = z.object({
    id: z.number(),
})
export type DeleteMonthlyReportRecipientDEO = z.infer<typeof DeleteMonthlyReportRecipientDEO>

export const MonthlyReportRefereeTournamentDEO = z.object({
    refereeId: z.number(),
    refereeName: z.string(),
    refereeClub: z.string(),
    tournamentId: z.number(),
    tournamentName: z.string(),
    tournamentDate: z.string(),
    numGames: z.number(),
    totalMinutes: z.number(),
})
export type MonthlyReportRefereeTournamentDEO = z.infer<typeof MonthlyReportRefereeTournamentDEO>

export const MonthlyReportRefereeSummaryDEO = z.object({
    refereeId: z.number(),
    refereeName: z.string(),
    refereeClub: z.string(),
    numTournaments: z.number(),
    numGames: z.number(),
    totalMinutes: z.number(),
})
export type MonthlyReportRefereeSummaryDEO = z.infer<typeof MonthlyReportRefereeSummaryDEO>

export const MonthlyReportRegionDEO = z.object({
    regionId: z.number(),
    regionName: z.string(),
    fromDate: z.string(),
    toDate: z.string(),
    refereeTournamentRows: z.array(MonthlyReportRefereeTournamentDEO),
    refereeSummaryRows: z.array(MonthlyReportRefereeSummaryDEO),
})
export type MonthlyReportRegionDEO = z.infer<typeof MonthlyReportRegionDEO>

export const SendMonthlyReportDEO = z.object({
    regionId: z.number(),
    fromDate: z.string(),
    toDate: z.string(),
})
export type SendMonthlyReportDEO = z.infer<typeof SendMonthlyReportDEO>
