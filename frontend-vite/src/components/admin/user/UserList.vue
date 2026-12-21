<script lang="ts" setup>

import {useAdminStore} from "@/utils/admin_store";
import {getAllUsers, resetRefereePasswordOnServer, updateUserOnServer} from "@/utils/api/admin_api";
import {computed, onMounted, ref} from "vue";
import type {DataTableRowEditSaveEvent} from "primevue/datatable";
import CccRegionSelect from "@/components/admin/user/CccRegionSelect.vue";
import NewUserDialog from "@/components/admin/user/NewUserDialog.vue";
import UserPasskeysDialog from "@/components/admin/user/UserPasskeysDialog.vue";
import type {RefereeWithRoleDEO} from "@/types/referee_types";
import {RefereeRole, SetRefereeRoleDEO} from "@/types/referee_types";
import {updateUserRole} from "@/utils/api/referee_api";
import {useToast} from "primevue/usetoast";

const store = useAdminStore();
const users = ref<RefereeWithRoleDEO[]>([]);

const restrictRoles = computed(() => {
  if(props.refereeMode) {
    return ["REFEREE", "INACTIVE", "ADMIN", "WAITING_FOR_ACTIVATION", "REFEREE_AND_CCC"]
  } else {
    return ["CCC","CCC_WAITING_FOR_ACTIVATION", "REFEREE_AND_CCC"]
  }
})

const filteredUsers = computed(() => {
  return users.value.filter(it => restrictRoles.value.includes(it.role))
})



const props = defineProps<{
  refereeMode: boolean,
}>()

const editingUsers = ref<RefereeWithRoleDEO[]>([]);
const showNewUserDialog = ref(false);
const refereeToPromote = ref<RefereeWithRoleDEO | null>(null);
const promotionRegionId = ref<number | null>(null);
const passkeyDialogVisible = ref(false);
const passkeyDialogUser = ref<RefereeWithRoleDEO | null>(null);

function openPasskeysDialog(user: RefereeWithRoleDEO) {
  passkeyDialogUser.value = user;
  passkeyDialogVisible.value = true;
}
onMounted(() => {
  updateUserList()
})

function updateUserList() {
  getAllUsers()
      .then(it => users.value = it)
      .catch(err => store.newError(err))
}

function regionLabel(id?: number | null) {
  if (id == null) return "All regions"
  return store.publicStore.regions.find(region => region.id === id)?.name ?? `Region ${id}`
}

function editUser({data, newData}: DataTableRowEditSaveEvent<RefereeWithRoleDEO>) {
  updateUserOnServer({
    ...newData,
    cccRegionId: data.cccRegionId === newData.cccRegionId ? undefined : newData.cccRegionId
  })
      .then(updateUserList)
      .catch(err => store.newError(err))
}

function setRefereeRole(user: RefereeWithRoleDEO, role: RefereeRole, cccRegionId?: number | null) {
  updateUserRole(SetRefereeRoleDEO.parse({
    id: user.id,
    role,
    cccRegionId
  }))
      .then(() => updateUserList())
      .catch(err => store.newError(err))
}

function deactivateUser(user: RefereeWithRoleDEO) {
  setRefereeRole(user, RefereeRole.enum.INACTIVE)
}

function activateDeactivatedUser(user: RefereeWithRoleDEO) {
  setRefereeRole(user, RefereeRole.enum.REFEREE)
}

function makeAdmin(user: RefereeWithRoleDEO) {
  setRefereeRole(user, RefereeRole.enum.ADMIN)
}

function makeRefereeAndCCC(user: RefereeWithRoleDEO) {
  if (user.role === RefereeRole.enum.CCC) {
    setRefereeRole(user, RefereeRole.enum.REFEREE_AND_CCC)
  } else {
    promotionRegionId.value = null
    refereeToPromote.value = user
  }
}

function confirmPromotion() {
  if (!refereeToPromote.value) return
  setRefereeRole(refereeToPromote.value, RefereeRole.enum.REFEREE_AND_CCC, promotionRegionId.value)
  refereeToPromote.value = null
}

function makeCCC(user: RefereeWithRoleDEO) {
  setRefereeRole(user, RefereeRole.enum.CCC)
}

function resetPassword(user: RefereeWithRoleDEO) {
  resetRefereePasswordOnServer(user)
      .then((resp) => {
        if (resp.success) {
          newSuccessMessage("Password reset successful. Mail has been sent.")
        } else {
          store.newError(resp.message ?? "Unknown error")
        }
      })
      .catch(err => store.newError(err))
}

const toast = useToast()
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
  <!-- Button for new user -->
  <div class="flex flex-col items-center w-full">
    <Toast />
    <Button
        :label="refereeMode ? 'Register new Referee' : 'Register new CCC member'"
        icon="pi pi-plus"
        class="p-button-success p-2 mr-2"
        @click="showNewUserDialog = true"
    />
    <p v-if="!refereeMode" class="mt-3 text-sm">
      The CCC region limits red-card emails and access to other referees’ reports.
      Choose “All regions” to remove the restriction.
    </p>

    <DataTable
        :value="filteredUsers"
        data-key="id"
        edit-mode="row"
        v-model:editing-rows="editingUsers"
        @row-edit-save="editUser"
        class="w-full mt-2"
    >
      <Column field="firstName" header="First Name" sortable>
        <template #editor="slotProps">
          <InputText v-model="slotProps.data[slotProps.field]"/>
        </template>
      </Column>
      <Column field="lastName" header="Last Name" sortable>
        <template #editor="slotProps">
          <InputText v-model="slotProps.data[slotProps.field]"/>
        </template>
      </Column>
      <Column field="mail" header="Email" sortable>
        <template #editor="slotProps">
          <InputText v-model="slotProps.data[slotProps.field]"/>
        </template>
      </Column>
      <Column field="club" header="Club" sortable>
        <template #editor="slotProps">
          <InputText v-model="slotProps.data[slotProps.field]"/>
        </template>
      </Column>
      <Column v-if="!refereeMode" field="cccRegionId" header="CCC region" sortable>
        <template #body="{data}">
          {{ regionLabel(data.cccRegionId) }}
        </template>
        <template #editor="{data}">
          <CccRegionSelect v-model="data.cccRegionId"/>
        </template>
      </Column>
      <Column>
        <template #body="{data}:{data: RefereeWithRoleDEO}">
          <div v-if="data.role === RefereeRole.enum.WAITING_FOR_ACTIVATION"> Did not set password yet. </div>
          <div v-else-if="data.role === RefereeRole.enum.REFEREE">Referee</div>
          <div v-else-if="data.role === RefereeRole.enum.INACTIVE">Inactive</div>
          <div v-else-if="data.role === RefereeRole.enum.ADMIN">Admin</div>
          <div v-else-if="data.role === RefereeRole.enum.CCC">CCC</div>
          <div v-else-if="data.role === RefereeRole.enum.CCC_WAITING_FOR_ACTIVATION">CCC awaiting activation</div>
          <div v-else-if="data.role === RefereeRole.enum.REFEREE_AND_CCC">Referee and CCC</div>
          <Button
              v-if="data.role === RefereeRole.enum.REFEREE"
              icon="pi pi-user-minus"
              label="Deactivate"
              class="mr-2 p-button-rounded p-button-danger text-sm"
              @click="() => deactivateUser(data)"></Button>
          <Button
              v-if="data.role === RefereeRole.enum.INACTIVE"
              icon="pi pi-user-plus"
              label="Activate User"
              class="mr-2 p-button-rounded p-button-success text-sm"
              @click="() => activateDeactivatedUser(data)"></Button>
          <Button
              v-if="data.role === RefereeRole.enum.REFEREE"
              icon="pi pi-lock-open"
              label="Make Admin"
              class="mr-2 p-button-rounded p-button-warning text-sm"
              @click="() => makeAdmin(data)"></Button>

          <Button
              v-if="data.role === RefereeRole.enum.REFEREE || data.role == RefereeRole.enum.CCC"
              icon="pi pi-user-plus"
              label="Make Both Referee and CCC"
              class="mr-2 p-button-rounded p-button-help text-sm"
              @click="() => makeRefereeAndCCC(data)"></Button>
          <Button
              v-if="data.role === RefereeRole.enum.REFEREE_AND_CCC"
              icon="pi pi-user-minus"
              label="Make just Referee"
              class="mr-2 p-button-rounded p-button-help text-sm"
              @click="() => activateDeactivatedUser(data)"></Button>
          <Button
              v-if="data.role === RefereeRole.enum.REFEREE_AND_CCC"
              icon="pi pi-user-minus"
              label="Make just CCC"
              class="mr-2 p-button-rounded p-button-help text-sm"
              @click="() => makeCCC(data)"></Button>
          <Button
              v-if="data.role !== RefereeRole.enum.WAITING_FOR_ACTIVATION && data.role !== RefereeRole.enum.CCC_WAITING_FOR_ACTIVATION"
              icon="pi pi-key"
              label="Passkeys"
              class="mr-2 p-button-rounded p-button-secondary text-sm"
              @click="() => openPasskeysDialog(data)"></Button>
          <Button
              v-if="data.role !== RefereeRole.enum.WAITING_FOR_ACTIVATION"
              label="Reset Password"
              class="mr-2 p-button-rounded p-button-secondary text-sm"
              @click="() => resetPassword(data)"></Button>


          <Button
              v-if="data.role == RefereeRole.enum.WAITING_FOR_ACTIVATION"
              label="Resend Activation Mail"
              class="mr-2 p-button-rounded p-button-secondary text-sm"
              @click="() => resetPassword(data)"></Button>
        </template>
      </Column>
      <Column :rowEditor="true" headerStyle="width:7rem" bodyStyle="text-align:center"></Column>
    </DataTable>

    <NewUserDialog
        v-model:visible="showNewUserDialog"
        @newRefereeAdded="() => updateUserList()"
        :referee-mode="refereeMode"
    />

    <Dialog
        :visible="refereeToPromote !== null"
        header="Add CCC role"
        modal
        @update:visible="refereeToPromote = null"
    >
      <p class="mb-3 max-w-sm">
        Choose which region’s red-card emails and reports
        {{ refereeToPromote?.firstName }} {{ refereeToPromote?.lastName }} can access.
      </p>
      <CccRegionSelect v-model="promotionRegionId"/>
      <template #footer>
        <Button label="Cancel" severity="secondary" @click="refereeToPromote = null"/>
        <Button label="Add CCC role" @click="confirmPromotion"/>
      </template>
    </Dialog>

    <UserPasskeysDialog
        v-model:visible="passkeyDialogVisible"
        :user="passkeyDialogUser"
    />
  </div>
</template>


<style scoped>

</style>
