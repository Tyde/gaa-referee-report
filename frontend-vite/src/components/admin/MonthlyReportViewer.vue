<script lang="ts" setup>

import {usePublicStore} from "@/utils/public_store";
import {getMonthlyReport, sendMonthlyReport} from "@/utils/api/admin_api";
import {onMounted, ref} from "vue";
import {useToast} from "primevue/usetoast";
import type {MonthlyReportRegionDEO} from "@/types/monthly_report_types";
import {DateTime} from "luxon";

const props = withDefaults(defineProps<{
  showSendButton?: boolean
}>(), {
  showSendButton: false
})

const publicStore = usePublicStore();
const toast = useToast();

const report = ref<MonthlyReportRegionDEO | null>(null);
const isLoading = ref(false);
const isSending = ref(false);

const selectedRegionId = ref<number | null>(null);
const selectedMonth = ref<Date | null>(null);

onMounted(() => {
  publicStore.loadAuxiliaryInformationFromSerer()
  // Default to previous month
  const prevMonth = DateTime.now().minus({months: 1});
  selectedMonth.value = prevMonth.toJSDate();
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
  if (!selectedRegionId.value || !selectedMonth.value) {
    return
  }
  const yearMonth = DateTime.fromJSDate(selectedMonth.value).toFormat("yyyy-MM")
  isLoading.value = true
  report.value = null
  getMonthlyReport(selectedRegionId.value, yearMonth)
      .then(it => report.value = it)
      .catch(err => showError(err?.message ?? String(err)))
      .finally(() => isLoading.value = false)
}

function sendReport() {
  if (!selectedRegionId.value || !selectedMonth.value) {
    return
  }
  const yearMonth = DateTime.fromJSDate(selectedMonth.value).toFormat("yyyy-MM")
  isSending.value = true
  sendMonthlyReport({regionId: selectedRegionId.value, yearMonth: yearMonth})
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

</script>

<template>
  <div class="flex flex-col items-center w-full">
    <Toast />
    <h3>Monthly Report Viewer</h3>
    <div class="w-full lg:w-3/4 xl:w-2/3">
      <div class="card p-4 mb-4">
        <div class="flex flex-row gap-3 items-end flex-wrap">
          <div class="flex flex-col">
            <label for="report-region">Region</label>
            <Select
                id="report-region"
                v-model="selectedRegionId"
                :options="publicStore.regions"
                optionLabel="name"
                optionValue="id"
                placeholder="Select region"
                class="w-48"
            />
          </div>
          <div class="flex flex-col">
            <label for="report-month">Month</label>
            <DatePicker
                id="report-month"
                v-model="selectedMonth"
                view="month"
                dateFormat="yy-mm"
                :showIcon="true"
            />
          </div>
          <Button
              label="Load Report"
              icon="pi pi-search"
              class="p-button-primary"
              :loading="isLoading"
              :disabled="!selectedRegionId || !selectedMonth"
              @click="loadReport"
          />
          <Button
              v-if="props.showSendButton"
              label="Send Email Now"
              icon="pi pi-send"
              class="p-button-success"
              :loading="isSending"
              :disabled="!selectedRegionId || !selectedMonth || !report"
              @click="sendReport"
          />
        </div>
      </div>

      <div v-if="isLoading" class="flex flex-row justify-center m-4">
        <i class="pi pi-spin pi-spinner text-2xl"></i>
      </div>

      <div v-if="report">
        <h4 class="text-lg font-bold mt-4 mb-2">
          {{ report.regionName }} — {{ report.reportMonth }}
        </h4>

        <div v-if="report.refereeSummaryRows.length === 0" class="text-gray-500 italic p-4">
          No submitted reports for this region in {{ report.reportMonth }}.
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
