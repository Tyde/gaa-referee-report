
import {GameLengthOption, GameType} from "@/types";
import {makePostRequest, parseAndHandleDEO} from "@/utils/api/api_utils";
import {z} from "zod";
import {Referee, RefereeWithRoleDEO, UpdateRefereePasswordResponse} from "@/types/referee_types";
import type {NewUser} from "@/types/referee_types";
import {NewRuleDEO, NewRuleVersionDEO, Rule, RuleHistoryDEO, RuleTranslation} from "@/types/rules_types";
import {DatabaseTournament, databaseTournamentToTournamentDAO} from "@/types/tournament_types";
import {ApiTokenCreatedDEO, ApiTokenDEO, NewApiTokenDEO} from "@/types/api_token_types";
import {
    DeleteMonthlyReportRecipientDEO,
    MonthlyReportRecipientDEO,
    MonthlyReportRegionDEO,
    NewMonthlyReportRecipientDEO,
    SendMonthlyReportDEO
} from "@/types/monthly_report_types";




export async function updateRuleOnServer(rule: Rule) {
    return makePostRequest("/api/rule/update",rule)
        .then(data => parseAndHandleDEO(data,Rule))
}

export async function checkIfRuleDeletable(rule: Rule):Promise<boolean> {
    return makePostRequest("/api/rule/check_deletable", {id: rule.id})
        .then(data => parseAndHandleDEO(data, z.object({id: z.number(),isDeletable: z.boolean()})))
        .then(data => data.isDeletable)
}

export async function deleteRuleOnServer(rule: Rule) {
    return makePostRequest("/api/rule/delete", {id: rule.id})
        .then(data => parseAndHandleDEO(data, z.object({id: z.number()})))
}

export async function toggleRuleStateOnServer(rule: Rule) {
    return makePostRequest("/api/rule/disable", {id: rule.id})
        .then(data => parseAndHandleDEO(data, Rule))
}

export async function addRuleOnServer(rule: NewRuleDEO) {
    return makePostRequest("/api/rule/new", rule)
        .then(data => parseAndHandleDEO(data, Rule))
}

export async function createNewRuleVersionOnServer(version: NewRuleVersionDEO) {
    return makePostRequest("/api/rule/new_version", version)
        .then(data => parseAndHandleDEO(data, Rule))
}

export async function getRuleHistory(ruleId: number):Promise<RuleHistoryDEO> {
    return fetch(`/api/rule/history/${ruleId}`)
        .then(response => response.json())
        .then(data => parseAndHandleDEO(data, RuleHistoryDEO))
}

export async function getAllUsers():Promise<Array<RefereeWithRoleDEO>> {
    return fetch("/api/user/all")
        .then(response => response.json())
        .then(data => parseAndHandleDEO(data, z.array(RefereeWithRoleDEO)))
}

export async function updateUserOnServer(user: RefereeWithRoleDEO) {
    return makePostRequest("/api/user/update", user)
        .then(data => parseAndHandleDEO(data, Referee))
}

export async function addUserOnServer(user: NewUser) {
    return makePostRequest("/api/user/new", user)
        .then(data => parseAndHandleDEO(data, Referee))
}

export async function resetRefereePasswordOnServer(user: Referee) {
    return makePostRequest("/api/user/reset_password", {id: user.id})
        .then(data => parseAndHandleDEO(data, UpdateRefereePasswordResponse))
}

export async function updateGameTypeOnServer(gameType: GameType) {
    return makePostRequest("/api/gametype/update", gameType)
        .then(data => parseAndHandleDEO(data, GameType))
}

export async function updateTournamentOnServer(tournament: DatabaseTournament) {
    const data = databaseTournamentToTournamentDAO(tournament)
    return makePostRequest("/api/tournament/update", data)
        .then(data => parseAndHandleDEO(data, DatabaseTournament))
}

export async function deleteTournamentOnServer(tournament: DatabaseTournament) {
    const data = {id: tournament.id}
    return makePostRequest("api/tournament/delete", data)
        .then(data => parseAndHandleDEO(data, z.object({id: z.number()})))
}


export async function mergeTournamentOnServer(fromTournament: DatabaseTournament, toTournament: DatabaseTournament) {
    const data = {
        mergeFromId: fromTournament.id,
        mergeToId: toTournament.id
    }
    return makePostRequest("/api/tournament/merge", data)
        .then(data => parseAndHandleDEO(data, DatabaseTournament))
}


export async function translateRule(englishDescription: string) {
    return makePostRequest("/api/rule/translate", {description: englishDescription})
        .then(data => parseAndHandleDEO(data, RuleTranslation))
}

export async function updateGameLengthOnServer(gl: GameLengthOption) {
    return makePostRequest("/api/gamelength/update", gl)
        .then(data => parseAndHandleDEO(data, GameLengthOption))
}

export async function createGameLengthOnServer(gl: GameLengthOption) {
    return makePostRequest("/api/gamelength/new", gl)
        .then(data => parseAndHandleDEO(data, GameLengthOption))
}

export async function createApiToken(token: NewApiTokenDEO) {
    return makePostRequest("/api/api_token/new", token)
        .then(data => parseAndHandleDEO(data, ApiTokenCreatedDEO))
}

export async function listApiTokens(): Promise<Array<ApiTokenDEO>> {
    return fetch("/api/api_token/all")
        .then(response => response.json())
        .then(data => parseAndHandleDEO(data, z.array(ApiTokenDEO)))
}

export async function revokeApiToken(id: number) {
    return makePostRequest("/api/api_token/revoke", {id: id})
        .then(data => parseAndHandleDEO(data, ApiTokenDEO))
}

export async function listMonthlyReportRecipients(): Promise<Array<MonthlyReportRecipientDEO>> {
    return fetch("/api/monthly_report_recipient/all")
        .then(response => response.json())
        .then(data => parseAndHandleDEO(data, z.array(MonthlyReportRecipientDEO)))
}

export async function createMonthlyReportRecipient(recipient: NewMonthlyReportRecipientDEO) {
    return makePostRequest("/api/monthly_report_recipient/new", recipient)
        .then(data => parseAndHandleDEO(data, MonthlyReportRecipientDEO))
}

export async function deleteMonthlyReportRecipient(id: number) {
    return makePostRequest("/api/monthly_report_recipient/delete", {id: id})
        .then(data => parseAndHandleDEO(data, DeleteMonthlyReportRecipientDEO))
}

export async function getMonthlyReport(regionId: number, fromDate: string, toDate: string): Promise<MonthlyReportRegionDEO> {
    return fetch(`/api/monthly_report/get/${regionId}?from=${fromDate}&to=${toDate}`)
        .then(response => response.json())
        .then(data => parseAndHandleDEO(data, MonthlyReportRegionDEO))
}

export async function sendMonthlyReport(request: SendMonthlyReportDEO): Promise<{success: boolean, message: string}> {
    return makePostRequest("/api/monthly_report/send", request)
        .then(data => parseAndHandleDEO(data, z.object({success: z.boolean(), message: z.string()})))
}
