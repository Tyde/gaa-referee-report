<script lang="ts" setup>
import {ref, watch} from "vue";
import {useConfirm} from "primevue/useconfirm";
import {useToast} from "primevue/usetoast";
import type {RefereeWithRoleDEO} from "@/types/referee_types";
import type {PasskeyDEO} from "@/types/passkey_types";
import {adminDeletePasskey, listUserPasskeys} from "@/utils/api/passkey_api";
import {useAdminStore} from "@/utils/admin_store";

const props = defineProps<{
  visible: boolean;
  user: RefereeWithRoleDEO | null;
}>();

const emit = defineEmits<{
  (e: "update:visible", value: boolean): void;
}>();

const store = useAdminStore();
const confirm = useConfirm();
const toast = useToast();

const passkeys = ref<PasskeyDEO[]>([]);
const isLoading = ref(false);

function loadPasskeys() {
  if (!props.user) {
    passkeys.value = [];
    return;
  }
  isLoading.value = true;
  listUserPasskeys(props.user.id)
      .then(data => {
        passkeys.value = data;
      })
      .catch(err => store.newError(String(err)))
      .finally(() => {
        isLoading.value = false;
      });
}

watch(
    () => [props.visible, props.user?.id] as const,
    ([visible]) => {
      if (visible && props.user) {
        loadPasskeys();
      }
    }
);

function confirmDelete(passkey: PasskeyDEO) {
  confirm.require({
    group: "adminPasskeyManager",
    message: `Are you sure you want to delete passkey "${passkey.name}" for ${props.user?.firstName} ${props.user?.lastName}?`,
    header: "Delete User Passkey",
    icon: "pi pi-exclamation-triangle",
    acceptClass: "p-button-danger",
    accept: () => {
      adminDeletePasskey(passkey.id)
          .then(() => {
            toast.add({
              severity: "success",
              summary: "Passkey deleted",
              detail: `Passkey "${passkey.name}" removed.`,
              life: 3000
            });
            loadPasskeys();
          })
          .catch(err => store.newError(String(err)));
    }
  });
}

function formatDate(date: string | null): string {
  if (!date) {
    return "-";
  }
  return date.replace("T", " ").substring(0, 16);
}
</script>

<template>
  <ConfirmDialog group="adminPasskeyManager" />
  <Dialog
      :visible="visible"
      @update:visible="val => emit('update:visible', val)"
      modal
      :header="user ? `Passkeys — ${user.firstName} ${user.lastName}` : 'Passkeys'"
      :style="{ width: '48rem', maxWidth: '95vw' }"
  >
    <div v-if="isLoading" class="flex justify-center py-6">
      <i class="pi pi-spin pi-spinner text-2xl"></i>
    </div>

    <DataTable v-else :value="passkeys" class="w-full">
      <template #empty>
        <div class="text-center text-surface-500 py-4">
          This user has no registered passkeys.
        </div>
      </template>

      <Column field="name" header="Name" sortable />

      <Column header="Type">
        <template #body="{ data }: { data: PasskeyDEO }">
          <Tag
              :value="data.backupState ? 'Synced' : 'Device-bound'"
              :severity="data.backupState ? 'success' : 'secondary'"
          />
        </template>
      </Column>

      <Column field="createdAt" header="Created" sortable>
        <template #body="{ data }: { data: PasskeyDEO }">
          {{ formatDate(data.createdAt) }}
        </template>
      </Column>

      <Column field="lastUsedAt" header="Last Used" sortable>
        <template #body="{ data }: { data: PasskeyDEO }">
          {{ formatDate(data.lastUsedAt) }}
        </template>
      </Column>

      <Column header="Actions" :style="{ width: '6rem' }">
        <template #body="{ data }: { data: PasskeyDEO }">
          <Button
              icon="pi pi-trash"
              severity="danger"
              text
              rounded
              aria-label="Delete passkey"
              @click="confirmDelete(data)"
          />
        </template>
      </Column>
    </DataTable>

    <template #footer>
      <Button label="Close" severity="secondary" @click="emit('update:visible', false)" />
    </template>
  </Dialog>
</template>
