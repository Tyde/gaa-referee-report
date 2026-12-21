<script setup lang="ts">

import {computed, onMounted, ref} from "vue";
import {loadAllTournaments} from "@/utils/api/tournament_api";
import {loadAllReports} from "@/utils/api/report_api";
import { FilterMatchMode,FilterOperator } from '@primevue/core/api';
import {useRouter} from "vue-router";
import type {DatabaseTournament} from "@/types/tournament_types";
import {RegionDEO} from "@/types/tournament_types";
import type {CompactTournamentReportDEO} from "@/types/report_types";
import ShareReport from "@/components/dashboard/ShareReport.vue";
import {useDashboardStore} from "@/utils/dashboard_store";
import {usePublicStore} from "@/utils/public_store";
import {DateTime} from "luxon";
import RangedDateTimePicker from "@/components/util/RangedDateTimePicker.vue";


const publicStore = usePublicStore()
const dashboardStore = useDashboardStore()
const router = useRouter()
const isLoading = ref(true)

const first = ref(0)
const rows = ref(10)

const reports = ref<Array<CompactTournamentReportDEO>>([])
const ownTournamentIds = computed(() => new Set(reports.value
    .filter(report => report.refereeId === dashboardStore.me.id)
    .map(report => report.tournament)))

const tournaments = ref<DatabaseTournament[]>([])
const tournamentsSortedByDate = computed(() => {
  return tournaments.value.toSorted((a, b) => {
    const relevantADate = (a.isLeague ? a.endDate : a.date) ?? DateTime.now()
    const relevantBDate = (b.isLeague ? b.endDate : b.date) ?? DateTime.now()
    return relevantADate.diff(relevantBDate).milliseconds < 0 ? 1 : -1
  })
})

const tournamentsFiltered = computed(() => {
  return tournamentsSortedByDate.value.filter(tournament => {
    if (dashboardStore.cccRegionId != null) {
      return tournament.region === dashboardStore.cccRegionId || ownTournamentIds.value.has(tournament.id)
    }
    return !selectedRegion.value || tournament.region === selectedRegion.value.id
  }).filter(tournament => {
    const tDate = tournament.date
    const isLaterThanStart = tDate.diff(dateTimeRange.value[0]).milliseconds > 0
    const isEarlierThanEnd = tDate.diff(dateTimeRange.value[1]).milliseconds < 0
    return isLaterThanStart && isEarlierThanEnd
  })
})

const tournamentsPaginated = computed(() => {
  return tournamentsFiltered.value.slice(first.value, first.value + rows.value)
})

const filters = ref({
  global: {value: null, matchMode: FilterMatchMode.CONTAINS},
  refereeName: {
    operator: FilterOperator.AND,
    constraints: [{value: null, matchMode: FilterMatchMode.CONTAINS}]
  },
  codeName: {
    operator: FilterOperator.OR,
    constraints: [{value: null, matchMode: FilterMatchMode.EQUALS}]
  },
  isSubmitted: {
    operator: FilterOperator.OR,
    constraints: [{value: true, matchMode: FilterMatchMode.EQUALS}]
  },
})

function reportsByTournament(tournament: DatabaseTournament) {
  const filteed = reports.value.filter(report => report.tournament == tournament.id)
  return filteed.map(report => {
    const code = publicStore.findCodeById(report.code)
    return {...report, codeName: (code?.name ?? '')}
  })

}

const reportToShare = ref<CompactTournamentReportDEO | undefined>(undefined)
const selectedRegion = ref<RegionDEO | undefined>(undefined)

onMounted(() => {
  loadAllTournaments()
      .then(it => tournaments.value = it)
      .catch(e => publicStore.newError(e))
  loadAllReports()
      .then(it => {
        console.log("reports loaded")
        reports.value = it
        isLoading.value = false
      })
      .catch(e => publicStore.newError(e))
})
const dateRange = ref<Date[]>([DateTime.now().minus({days: 180}).toJSDate(), new Date()])
const dateTimeRange = computed(() => {
  return dateRange.value.map(it => DateTime.fromJSDate(it))
})

function shareSingleReport(report: CompactTournamentReportDEO) {
  console.log(report)
  reportToShare.value = report
}


</script>

<template>
  <ShareReport
      :report="reportToShare"
      @on-error="(err) => publicStore.newError(err)"
      @on-success="() => reportToShare = undefined"
  ></ShareReport>
  <div v-if="isLoading" class="z-[10000] flex flex-row justify-center">
    <div class="text-center text-2xl">
      <!-- spinning icon -->
      <i class="pi pi-spin pi-spinner"></i><br>
      <span>Loading</span>
    </div>
  </div>
  <div
      v-else>
    <RangedDateTimePicker v-model:date-range="dateRange" class="m-2"/>
    <p v-if="dashboardStore.cccRegionId != null" class="text-center m-2">
      Showing reports for
      <strong>{{ publicStore.regions.find(region => region.id === dashboardStore.cccRegionId)?.name }}</strong>
      and your own reports in other regions.
    </p>
    <div v-else class="flex flex-row justify-center content-center m-2">
      <div>
        <SelectButton
            v-model="selectedRegion"
            :options="publicStore.regions"
            optionLabel="name"
        />
      </div>
      <div v-if="selectedRegion">
        <Button @click="selectedRegion = undefined">X</Button>
      </div>
    </div>
    <div
        v-for="tournament in tournamentsPaginated"
        :key="tournament.id"
        class="mb-8 bg-white dark:bg-surface-700 rounded-lg p-4"
    >
      <div class="flex flex-row">
        <div class="grow">
          <h3 v-if="tournament.isLeague === false">{{ tournament.date.toISODate() }} - {{ tournament.name }}</h3>
          <h3 v-else>{{ tournament.date.toISODate() }} to {{ tournament.endDate?.toISODate() }} - {{ tournament.name }}</h3>
          <h4>{{ tournament.location }}</h4>
        </div>
        <div>
          <Button
              v-if="dashboardStore.cccRegionId == null || tournament.region === dashboardStore.cccRegionId"
              label="Full report"
              icon="pi pi-folder-open"
              class="m-2"
              @click="router.push({path: `/tournament-reports/complete/${tournament.id}`})"
              />
        </div>
      </div>
      <DataTable
          :value="reportsByTournament(tournament)"
          filterDisplay="menu"
          v-model:filters="filters"
          class="report-list-table"
      >
        <Column v-if="tournament.isLeague" header="Last Game on">
          <template #body="{data}:{data:CompactTournamentReportDEO}">
            {{data.lastGameDate?.toISODate()}}
          </template>
        </Column>
        <Column field="refereeName" header="Referee" :sortable="true">
          <template #filter="{filterModel,filterCallback}">
            <InputText type="text" v-model="filterModel.value" @keydown.enter="filterCallback()" class="p-column-filter"
                       :placeholder="`Search by name - ${filterModel.matchMode}`"/>
          </template>
        </Column>
        <Column field="codeName" header="Code" :sortable="true"
                :filterMatchModeOptions="[{label: 'is', value:FilterMatchMode.EQUALS}]">
          <template #filter="{filterModel,filterCallback}">
            <!--<InputText type="text" v-model="filterModel.value" @keydown.enter="filterCallback()" class="p-column-filter" :placeholder="`Search by name - ${filterModel.matchMode}`"/>-->
            <SelectButton
                v-model="filterModel.value"
                :options="publicStore.codes"
                optionLabel="name"
                optionValue="name"
                @change="filterCallback()"/>
          </template>
        </Column>
        <Column field="numGameReports" header="# Games" :sortable="true"/>
        <Column field="numTeams" header="# Teams" :sortable="true"/>
        <Column field="isSubmitted"
                header="Submitted"
                :sortable="true"
        >
          <template #filter="{filterModel,filterCallback}">
            Submitted:
            <Checkbox
                input-id="isSubmitBox"
                v-model="filterModel.value"
                @input="filterCallback()"
                :binary="true"
            />
          </template>
        </Column>
        <Column>
          <template #body="{data}">
            <Button
                label="Open"
                icon="pi pi-folder-open"
                class="p-button-raised p-button-text"
                @click="router.push({path: `/tournament-reports/${data.id}`})"
            />
            <!-- share button: -->
            <Button
                v-if="!dashboardStore.isCCC"
                label="Share"
                icon="pi pi-share-alt"
                class="p-button-raised p-button-text"
                @click="() => shareSingleReport(data)"
            />
          </template>

        </Column>
      </DataTable>


    </div>
    <Paginator
        v-model:first="first"
        v-model:rows="rows"
        :total-records="tournamentsFiltered.length"
        :rowsPerPageOptions="[10, 20, 50, 100]"
    />
  </div>

</template>


<style scoped>
.report-list-table {
  --p-datatable-header-cell-background: var(--p-surface-100);
  --p-datatable-row-background: var(--p-surface-50);
}

@media (prefers-color-scheme: dark) {
  .report-list-table {
    --p-datatable-header-cell-background: var(--p-surface-700);
    --p-datatable-row-background: var(--p-surface-600);
  }
}



</style>


<style>

</style>
