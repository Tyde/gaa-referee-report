<script lang="ts" setup>

import {useAdminStore} from "@/utils/admin_store";
import {
  createMonthlyReportRecipient,
  deleteMonthlyReportRecipient,
  listMonthlyReportRecipients
} from "@/utils/api/admin_api";
import {onMounted, ref} from "vue";
import {useConfirm} from "primevue/useconfirm";
import {useToast} from "primevue/usetoast";
import type {MonthlyReportRecipientDEO} from "@/types/monthly_report_types";

const store = useAdminStore();
const confirm = useConfirm();
const toast = useToast();

const recipients = ref<MonthlyReportRecipientDEO[]>([]);
const isLoading = ref(false);

const newEmail = ref("");
const newRegionId = ref<number | null>(null);
const creating = ref(false);

onMounted(() => {
  loadRecipients()
})

function loadRecipients() {
  isLoading.value = true
  listMonthlyReportRecipients()
      .then(it => recipients.value = it)
      .catch(err => store.newError(err))
      .finally(() => isLoading.value = false)
}

function createRecipient() {
  if (!newEmail.value) {
    return
  }
  creating.value = true
  createMonthlyReportRecipient({
    email: newEmail.value,
    regionId: newRegionId.value
  })
      .then(() => {
        newEmail.value = ""
        newRegionId.value = null
        loadRecipients()
        newSuccessMessage("Recipient added.")
      })
      .catch(err => store.newError(err))
      .finally(() => creating.value = false)
}

function confirmDelete(recipient: MonthlyReportRecipientDEO) {
  confirm.require({
    group: "monthlyReportRecipientManager",
    message: `Remove ${recipient.email} from the monthly report recipients?`,
    header: "Delete Confirmation",
    icon: 'pi pi-info-circle',
    acceptClass: 'p-button-danger',
    accept: () => {
      deleteMonthlyReportRecipient(recipient.id)
          .then(() => {
            loadRecipients()
            newSuccessMessage("Recipient removed.")
          })
          .catch(err => store.newError(err))
    },
    reject: () => {
      // Rejected
    }
  })
}

function regionLabel(recipient: MonthlyReportRecipientDEO): string {
  return recipient.regionName ?? "All regions"
}

function newSuccessMessage(message: string) {
  toast.add({
    severity: 'success',
    summary: 'Success',
    detail: message,
    life: 3000
  });
}

</script>

<template>
  <div class="flex flex-col items-center w-full">
    <Toast />
    <h3>Monthly Report Recipients</h3>
    <div class="w-full lg:w-3/4 xl:w-1/2">
      <div class="card p-4 mb-4">
        <h5>Add recipient</h5>
        <p class="text-sm text-gray-500 mb-3">
          Recipients with "All regions" receive the report for every region.
          Region-specific recipients only receive the report for that region.
        </p>
        <div class="flex flex-col gap-3">
          <div class="flex flex-col">
            <label for="recipient-email">Email</label>
            <InputText id="recipient-email" v-model="newEmail" placeholder="name@example.com"/>
          </div>
          <div class="flex flex-col">
            <label for="recipient-region">Region (optional)</label>
            <Select
                id="recipient-region"
                v-model="newRegionId"
                :options="store.publicStore.regions"
                optionLabel="name"
                optionValue="id"
                placeholder="All regions"
                :showClear="true"
            />
          </div>
          <div class="flex justify-end">
            <Button
                label="Add Recipient"
                icon="pi pi-plus"
                class="p-button-success"
                :loading="creating"
                :disabled="!newEmail"
                @click="createRecipient"
            />
          </div>
        </div>
      </div>

      <div v-if="isLoading" class="flex flex-row justify-center m-4">
        <i class="pi pi-spin pi-spinner text-2xl"></i>
      </div>
      <DataTable v-else :value="recipients" class="w-full mt-2">
        <Column field="email" header="Email" sortable/>
        <Column header="Region" sortable>
          <template #body="{data}:{data: MonthlyReportRecipientDEO}">
            <span
                :class="{
                  'text-green-700 dark:text-green-400 font-bold': !data.regionId,
                  '': !!data.regionId
                }"
            >{{ regionLabel(data) }}</span>
          </template>
        </Column>
        <Column header="Actions" :style="{width: '8rem'}">
          <template #body="{data}:{data: MonthlyReportRecipientDEO}">
            <Button
                icon="pi pi-trash"
                label="Remove"
                class="p-button-rounded p-button-danger text-sm"
                @click="confirmDelete(data)"
            />
          </template>
        </Column>
      </DataTable>
    </div>
    <ConfirmDialog group="monthlyReportRecipientManager"></ConfirmDialog>
  </div>
</template>

<style scoped>
h3 {
  @apply m-2;
  @apply text-xl font-bold;
  @apply text-center;
}
</style>
