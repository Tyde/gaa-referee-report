<#-- @ftlvariable name="report" type="eu.gaelicgames.referee.data.api.MonthlyReportRegionDEO" -->
<html>
<head>
    <style>
        body { font-family: Arial, sans-serif; font-size: 14px; color: #333; }
        h1 { font-size: 20px; color: #1a3c6e; }
        h2 { font-size: 16px; color: #1a3c6e; margin-top: 24px; }
        table { border-collapse: collapse; width: 100%; margin-top: 8px; }
        th { background-color: #1a3c6e; color: #fff; text-align: left; padding: 8px; font-size: 13px; }
        td { padding: 6px 8px; border-bottom: 1px solid #ddd; font-size: 13px; }
        tr:nth-child(even) { background-color: #f5f5f5; }
        .summary-table td { font-weight: bold; }
        .no-data { color: #888; font-style: italic; margin-top: 16px; }
    </style>
</head>
<body>
    <h1>GGE Referee Report &mdash; ${report.regionName} &mdash; ${report.fromDate} to ${report.toDate}</h1>

    <#if report.refereeSummaryRows?size == 0>
        <p class="no-data">No submitted reports for this region between ${report.fromDate} and ${report.toDate}.</p>
    <#else>
        <h2>Summary per Referee</h2>
        <table class="summary-table">
            <thead>
                <tr>
                    <th>Referee</th>
                    <th>Club</th>
                    <th>Tournaments</th>
                    <th>Games</th>
                    <th>Minutes</th>
                </tr>
            </thead>
            <tbody>
                <#list report.refereeSummaryRows as row>
                    <tr>
                        <td>${row.refereeName}</td>
                        <td>${row.refereeClub!""}</td>
                        <td>${row.numTournaments}</td>
                        <td>${row.numGames}</td>
                        <td>${row.totalMinutes}</td>
                    </tr>
                </#list>
            </tbody>
        </table>

        <h2>Detail per Referee &amp; Tournament</h2>
        <table>
            <thead>
                <tr>
                    <th>Referee</th>
                    <th>Club</th>
                    <th>Tournament</th>
                    <th>Date</th>
                    <th>Games</th>
                    <th>Minutes</th>
                </tr>
            </thead>
            <tbody>
                <#list report.refereeTournamentRows as row>
                    <tr>
                        <td>${row.refereeName}</td>
                        <td>${row.refereeClub!""}</td>
                        <td>${row.tournamentName}</td>
                        <td>${row.tournamentDate}</td>
                        <td>${row.numGames}</td>
                        <td>${row.totalMinutes}</td>
                    </tr>
                </#list>
            </tbody>
        </table>
    </#if>
</body>
</html>
