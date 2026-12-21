<script lang="ts" setup>

import {usePublicStore} from "@/utils/public_store";
import {useDashboardStore} from "@/utils/dashboard_store";
import {getMonthlyReport, sendMonthlyReport} from "@/utils/api/admin_api";
import {computed, onMounted, ref, watch} from "vue";
import {useToast} from "primevue/usetoast";
import type {MonthlyReportRegionDEO} from "@/types/monthly_report_types";
import {DateTime} from "luxon";

const props = withDefaults(defineProps<{
  showSendButton?: boolean
}>(), {
  showSendButton: false
})

const publicStore = usePublicStore();
const dashboardStore = useDashboardStore();
const toast = useToast();

const report = ref<MonthlyReportRegionDEO | null>(null);
const isLoading = ref(false);
const isSending = ref(false);

const selectedRegionId = ref<number | null>(null);
watch(() => dashboardStore.cccRegionId, regionId => {
  selectedRegionId.value = regionId
}, {immediate: true})

// Time range presets
const timePresets = [
  {label: "Last month", value: "last_month"},
  {label: "Last 3 months", value: "last_3_months"},
  {label: "Last 6 months", value: "last_6_months"},
  {label: "Last 12 months", value: "last_12_months"},
  {label: "This year", value: "this_year"},
  {label: "Last year", value: "last_year"},
  {label: "Last 365 days", value: "last_365_days"},
  {label: "Custom range", value: "custom"},
]
const selectedPreset = ref("last_month")
const customFromDate = ref<Date | null>(null)
const customToDate = ref<Date | null>(null)

const isCustomRange = computed(() => selectedPreset.value === "custom")

// Computed from/to dates based on preset or custom selection
const fromDate = computed<string | null>(() => {
  const now = DateTime.now()
  switch (selectedPreset.value) {
    case "last_month": {
      const prev = now.minus({months: 1})
      return prev.startOf("month").toISODate()
    }
    case "last_3_months":
      return now.minus({months: 3}).startOf("month").toISODate()
    case "last_6_months":
      return now.minus({months: 6}).startOf("month").toISODate()
    case "last_12_months":
      return now.minus({months: 12}).startOf("month").toISODate()
    case "this_year":
      return now.startOf("year").toISODate()
    case "last_year":
      return now.minus({years: 1}).startOf("year").toISODate()
    case "last_365_days":
      return now.minus({days: 365}).toISODate()
    case "custom":
      return customFromDate.value ? DateTime.fromJSDate(customFromDate.value).toISODate() : null
    default:
      return null
  }
})

const toDate = computed<string | null>(() => {
  const now = DateTime.now()
  switch (selectedPreset.value) {
    case "last_month": {
      const prev = now.minus({months: 1})
      return prev.endOf("month").toISODate()
    }
    case "last_3_months":
    case "last_6_months":
    case "last_12_months":
      return now.minus({months: 1}).endOf("month").toISODate()
    case "this_year":
      return now.toISODate()
    case "last_year":
      return now.minus({years: 1}).endOf("year").toISODate()
    case "last_365_days":
      return now.toISODate()
    case "custom":
      return customToDate.value ? DateTime.fromJSDate(customToDate.value).toISODate() : null
    default:
      return null
  }
})

const canLoad = computed(() => {
  return selectedRegionId.value !== null && fromDate.value !== null && toDate.value !== null
})

const periodLabel = computed(() => {
  if (!fromDate.value || !toDate.value) return ""
  if (fromDate.value === toDate.value) return fromDate.value
  return `${fromDate.value} to ${toDate.value}`
})

onMounted(() => {
  publicStore.loadAuxiliaryInformationFromSerer()
})

function showError(message: string) {
  toast.add({
    severity: 'error',
    summary: 'Error',
    detail: message,
    life: 5000
  })
}

function loadReport() {
  if (!canLoad.value || !selectedRegionId.value || !fromDate.value || !toDate.value) {
    return
  }
  isLoading.value = true
  report.value = null
  getMonthlyReport(selectedRegionId.value, fromDate.value, toDate.value)
      .then(it => report.value = it)
      .catch(err => showError(err?.message ?? String(err)))
      .finally(() => isLoading.value = false)
}

function sendReport() {
  if (!canLoad.value || !selectedRegionId.value || !fromDate.value || !toDate.value) {
    return
  }
  isSending.value = true
  sendMonthlyReport({
    regionId: selectedRegionId.value,
    fromDate: fromDate.value,
    toDate: toDate.value
  })
      .then(result => {
        toast.add({
          severity: result.success ? 'success' : 'error',
          summary: result.success ? 'Success' : 'Error',
          detail: result.message,
          life: 3000
        })
      })
      .catch(err => showError(err?.message ?? String(err)))
      .finally(() => isSending.value = false)
}

// Clear report when selection changes
watch([selectedRegionId, selectedPreset, customFromDate, customToDate], () => {
  report.value = null
})

</script>

<template>
  <div class="flex flex-col items-center w-full">
    <Toast />
    <h3>Referee Report Viewer</h3>
    <div class="w-full lg:w-3/4 xl:w-2/3">
      <div class="card p-4 mb-4">
        <div class="flex flex-row gap-3 items-end flex-wrap">
          <div class="flex flex-col">
            <label for="report-region">Region</label>
            <Select
                id="report-region"
                v-model="selectedRegionId"
                :disabled="dashboardStore.cccRegionId != null"
                :options="publicStore.regions"
                optionLabel="name"
                optionValue="id"
                placeholder="Select region"
                class="w-48"
            />
          </div>
          <div class="flex flex-col">
            <label for="report-preset">Time range</label>
            <Select
                id="report-preset"
                v-model="selectedPreset"
                :options="timePresets"
                optionLabel="label"
                optionValue="value"
                class="w-48"
            />
          </div>
          <div v-if="isCustomRange" class="flex flex-col">
            <label for="report-from">From</label>
            <DatePicker
                id="report-from"
                v-model="customFromDate"
                dateFormat="yy-mm-dd"
                :showIcon="true"
            />
          </div>
          <div v-if="isCustomRange" class="flex flex-col">
            <label for="report-to">To</label>
            <DatePicker
                id="report-to"
                v-model="customToDate"
                dateFormat="yy-mm-dd"
                :showIcon="true"
            />
          </div>
          <Button
              label="Load Report"
              icon="pi pi-search"
              class="p-button-primary"
              :loading="isLoading"
              :disabled="!canLoad"
              @click="loadReport"
          />
          <Button
              v-if="props.showSendButton"
              label="Send Email Now"
              icon="pi pi-send"
              class="p-button-success"
              :loading="isSending"
              :disabled="!canLoad || !report"
              @click="sendReport"
          />
        </div>
        <div v-if="periodLabel" class="text-sm text-gray-500 mt-2">
          Period: {{ periodLabel }}
        </div>
      </div>

      <div v-if="isLoading" class="flex flex-row justify-center m-4">
        <i class="pi pi-spin pi-spinner text-2xl"></i>
      </div>

      <div v-if="report">
        <h4 class="text-lg font-bold mt-4 mb-2">
          {{ report.regionName }} — {{ report.fromDate }} to {{ report.toDate }}
        </h4>

        <div v-if="report.refereeSummaryRows.length === 0" class="text-gray-500 italic p-4">
          No submitted reports for this region between {{ report.fromDate }} and {{ report.toDate }}.
        </div>

        <div v-else>
          <h5 class="font-bold mt-4 mb-2">Summary per Referee</h5>
          <DataTable :value="report.refereeSummaryRows" class="w-full" size="small">
            <Column field="refereeName" header="Referee" sortable/>
            <Column field="refereeClub" header="Club" sortable/>
            <Column field="numTournaments" header="Tournaments" sortable/>
            <Column field="numGames" header="Games" sortable/>
            <Column field="totalMinutes" header="Minutes" sortable/>
          </DataTable>

          <h5 class="font-bold mt-6 mb-2">Detail per Referee & Tournament</h5>
          <DataTable :value="report.refereeTournamentRows" class="w-full" size="small">
            <Column field="refereeName" header="Referee" sortable/>
            <Column field="refereeClub" header="Club" sortable/>
            <Column field="tournamentName" header="Tournament" sortable/>
            <Column field="tournamentDate" header="Date" sortable/>
            <Column field="numGames" header="Games" sortable/>
            <Column field="totalMinutes" header="Minutes" sortable/>
          </DataTable>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
h3 {
  @apply m-2;
  @apply text-xl font-bold;
  @apply text-center;
}
</style>
