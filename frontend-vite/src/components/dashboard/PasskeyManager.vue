<script lang="ts" setup>
import {onMounted, ref} from "vue";
import {
  browserSupportsWebAuthn,
  startRegistration,
  type PublicKeyCredentialCreationOptionsJSON
} from "@simplewebauthn/browser";
import {useConfirm} from "primevue/useconfirm";
import {useToast} from "primevue/usetoast";
import type {PasskeyDEO} from "@/types/passkey_types";
import {
  deleteMyPasskey,
  extractPublicKeyOptions,
  finishPasskeyRegistration,
  formatWebAuthnError,
  listMyPasskeys,
  renameMyPasskey,
  startPasskeyRegistration
} from "@/utils/api/passkey_api";
import {usePublicStore} from "@/utils/public_store";

const confirm = useConfirm();
const toast = useToast();
const publicStore = usePublicStore();

const supportsWebAuthn = ref(browserSupportsWebAuthn());
const passkeys = ref<PasskeyDEO[]>([]);
const isLoading = ref(false);
const isRegistering = ref(false);
const newPasskeyName = ref("");

const renameDialogVisible = ref(false);
const renameTarget = ref<PasskeyDEO | null>(null);
const renameInput = ref("");
const isRenaming = ref(false);

onMounted(() => {
  loadPasskeys();
});

function loadPasskeys() {
  isLoading.value = true;
  listMyPasskeys()
      .then(data => {
        passkeys.value = data;
      })
      .catch(err => publicStore.newError(String(err)))
      .finally(() => {
        isLoading.value = false;
      });
}

async function registerPasskey() {
  if (!supportsWebAuthn.value) {
    return;
  }
  isRegistering.value = true;
  try {
    const challenge = await startPasskeyRegistration();
    const optionsJSON = extractPublicKeyOptions<PublicKeyCredentialCreationOptionsJSON>(challenge.optionsJson);
    const attestation = await startRegistration({optionsJSON});
    const label = newPasskeyName.value.trim() || "Passkey";
    await finishPasskeyRegistration(challenge.challengeId, label, attestation);
    newPasskeyName.value = "";
    toast.add({
      severity: "success",
      summary: "Passkey added",
      detail: `Passkey "${label}" registered.`,
      life: 3000
    });
    loadPasskeys();
  } catch (err) {
    publicStore.newError(formatWebAuthnError(err));
  } finally {
    isRegistering.value = false;
  }
}

function openRenameDialog(passkey: PasskeyDEO) {
  renameTarget.value = passkey;
  renameInput.value = passkey.name;
  renameDialogVisible.value = true;
}

async function saveRename() {
  const target = renameTarget.value;
  const trimmed = renameInput.value.trim();
  if (!target || !trimmed) {
    return;
  }
  isRenaming.value = true;
  try {
    await renameMyPasskey(target.id, trimmed);
    renameDialogVisible.value = false;
    toast.add({
      severity: "success",
      summary: "Passkey renamed",
      detail: `Renamed passkey to "${trimmed}".`,
      life: 3000
    });
    loadPasskeys();
  } catch (err) {
    publicStore.newError(String(err));
  } finally {
    isRenaming.value = false;
  }
}

function confirmDelete(passkey: PasskeyDEO) {
  confirm.require({
    group: "passkeyManager",
    message: `Are you sure you want to remove passkey "${passkey.name}"? You will no longer be able to sign in with it.`,
    header: "Delete Passkey",
    icon: "pi pi-exclamation-triangle",
    acceptClass: "p-button-danger",
    accept: () => {
      deleteMyPasskey(passkey.id)
          .then(() => {
            toast.add({
              severity: "success",
              summary: "Passkey removed",
              detail: `Passkey "${passkey.name}" deleted.`,
              life: 3000
            });
            loadPasskeys();
          })
          .catch(err => publicStore.newError(String(err)));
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
  <div class="w-full">
    <Toast />
    <ConfirmDialog group="passkeyManager" />

    <h3 class="text-xl font-bold text-surface-900 dark:text-surface-50 mb-2">
      Passkeys
    </h3>
    <p class="text-sm text-surface-600 dark:text-surface-400 mb-4">
      Passkeys let you sign in securely without typing your password using Touch ID, Face ID, Windows Hello, or a hardware security key.
    </p>

    <Message v-if="!supportsWebAuthn" severity="info" :closable="false" class="mb-4">
      Passkeys are not supported in this browser or context (HTTPS or localhost is required).
    </Message>

    <div class="flex flex-col sm:flex-row gap-2 mb-4">
      <InputText
          v-model="newPasskeyName"
          placeholder="Passkey name (e.g. MacBook Touch ID)"
          class="flex-1"
          :disabled="!supportsWebAuthn || isRegistering"
          @keyup.enter="registerPasskey"
      />
      <Button
          label="Add Passkey"
          icon="pi pi-key"
          :loading="isRegistering"
          :disabled="!supportsWebAuthn"
          @click="registerPasskey"
      />
    </div>

    <div v-if="isLoading" class="flex justify-center py-6">
      <i class="pi pi-spin pi-spinner text-2xl"></i>
    </div>

    <DataTable v-else :value="passkeys" class="w-full">
      <template #empty>
        <div class="text-center text-surface-500 py-4">
          No passkeys registered yet.
        </div>
      </template>

      <Column field="name" header="Name" sortable>
        <template #body="{ data }: { data: PasskeyDEO }">
          <div class="flex items-center gap-2">
            <span>{{ data.name }}</span>
            <Button
                icon="pi pi-pencil"
                text
                rounded
                size="small"
                aria-label="Rename passkey"
                @click="openRenameDialog(data)"
            />
          </div>
        </template>
      </Column>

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

    <Dialog
        v-model:visible="renameDialogVisible"
        modal
        header="Rename Passkey"
        :style="{ width: '24rem' }"
    >
      <div class="flex flex-col gap-3">
        <label for="rename-passkey-input" class="text-sm font-medium">Name</label>
        <InputText
            id="rename-passkey-input"
            v-model="renameInput"
            maxlength="100"
            class="w-full"
            @keyup.enter="saveRename"
        />
      </div>
      <template #footer>
        <Button label="Cancel" severity="secondary" text @click="renameDialogVisible = false" />
        <Button
            label="Save"
            :loading="isRenaming"
            :disabled="!renameInput.trim()"
            @click="saveRename"
        />
      </template>
    </Dialog>
  </div>
</template>
