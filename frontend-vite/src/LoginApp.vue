<script lang="ts" setup>
import {onMounted, ref} from "vue";
import Button from "primevue/button";
import Card from "primevue/card";
import Divider from "primevue/divider";
import InputText from "primevue/inputtext";
import Message from "primevue/message";
import Password from "primevue/password";
import {
  browserSupportsWebAuthn,
  browserSupportsWebAuthnAutofill,
  startAuthentication,
  type PublicKeyCredentialRequestOptionsJSON
} from "@simplewebauthn/browser";
import {
  extractPublicKeyOptions,
  finishPasskeyLogin,
  formatWebAuthnError,
  startPasskeyLogin
} from "@/utils/api/passkey_api";

const mail = ref("");
const password = ref("");
const isInvalidCredentials = ref(
    new URLSearchParams(window.location.search).has("invalidCredentials")
);
const supportsWebAuthn = ref(browserSupportsWebAuthn());
const passkeyLoading = ref(false);
const passkeyError = ref<string | null>(null);

async function completePasskeyAssertion(challengeId: string, credential: unknown) {
  const result = await finishPasskeyLogin(challengeId, credential);
  if (result.success) {
    window.location.href = result.redirectUrl || "/";
  } else {
    passkeyError.value = "Passkey verification failed.";
  }
}

async function loginWithPasskey() {
  passkeyError.value = null;
  passkeyLoading.value = true;
  try {
    const challenge = await startPasskeyLogin();
    const optionsJSON = extractPublicKeyOptions<PublicKeyCredentialRequestOptionsJSON>(challenge.optionsJson);
    const assertion = await startAuthentication({optionsJSON});
    await completePasskeyAssertion(challenge.challengeId, assertion);
  } catch (err) {
    if (err instanceof Error && err.name === "AbortError") {
      return;
    }
    passkeyError.value = formatWebAuthnError(err);
  } finally {
    passkeyLoading.value = false;
  }
}

async function initConditionalUi() {
  if (!supportsWebAuthn.value) {
    return;
  }
  try {
    const autofillSupported = await browserSupportsWebAuthnAutofill();
    if (!autofillSupported) {
      return;
    }
    const challenge = await startPasskeyLogin();
    const optionsJSON = extractPublicKeyOptions<PublicKeyCredentialRequestOptionsJSON>(challenge.optionsJson);
    const assertion = await startAuthentication({
      optionsJSON,
      useBrowserAutofill: true
    });
    passkeyLoading.value = true;
    await completePasskeyAssertion(challenge.challengeId, assertion);
  } catch (err) {
    // Conditional UI throws AbortError if superseded by an explicit click or navigation,
    // and NotAllowedError if dismissed without selecting a passkey.
    if (err instanceof Error && (err.name === "AbortError" || err.name === "NotAllowedError")) {
      return;
    }
    // Keep silent if background conditional UI fails before user interaction
    console.debug("Conditional passkey login unavailable:", err);
  } finally {
    passkeyLoading.value = false;
  }
}

onMounted(() => {
  initConditionalUi();
});
</script>

<template>
  <div class="min-h-screen flex items-center justify-center p-4 bg-surface-50 dark:bg-surface-950">
    <Card class="w-full max-w-md shadow-lg">
      <template #title>
        <div class="flex flex-col items-center gap-3 text-center">
          <img src="./assets/logo.png" alt="GGE Logo" class="w-16 h-16" />
          <span class="text-xl font-bold text-surface-900 dark:text-surface-50">
            GGE Referee Report Portal
          </span>
        </div>
      </template>

      <template #subtitle>
        <p class="text-center text-sm text-surface-600 dark:text-surface-400">
          Please login with your referee credentials
        </p>
      </template>

      <template #content>
        <div class="flex flex-col gap-4 mt-2">
          <Message v-if="isInvalidCredentials" severity="error" :closable="false">
            Invalid credentials. Wrong mail or password. Please try again.
          </Message>

          <Message v-if="passkeyError" severity="error" @close="passkeyError = null">
            {{ passkeyError }}
          </Message>

          <form action="/login" method="post" class="flex flex-col gap-4">
            <div class="flex flex-col gap-1">
              <label for="mail" class="text-sm font-medium text-surface-700 dark:text-surface-200">
                Your mail
              </label>
              <InputText
                  id="mail"
                  name="mail"
                  type="email"
                  v-model="mail"
                  autocomplete="username webauthn"
                  placeholder="name@example.com"
                  required
                  class="w-full"
              />
            </div>

            <div class="flex flex-col gap-1">
              <label for="password" class="text-sm font-medium text-surface-700 dark:text-surface-200">
                Password
              </label>
              <Password
                  input-id="password"
                  v-model="password"
                  :feedback="false"
                  toggle-mask
                  :input-props="{ name: 'password', autocomplete: 'current-password', required: true }"
                  class="w-full"
                  input-class="w-full"
              />
            </div>

            <Button
                type="submit"
                label="Login"
                icon="pi pi-sign-in"
                class="w-full"
            />
          </form>

          <template v-if="supportsWebAuthn">
            <Divider align="center">
              <span class="text-xs uppercase text-surface-500 dark:text-surface-400">or</span>
            </Divider>

            <Button
                type="button"
                label="Sign in with Passkey"
                icon="pi pi-key"
                severity="secondary"
                outlined
                class="w-full"
                :loading="passkeyLoading"
                @click="loginWithPasskey"
            />
          </template>

          <p class="text-center text-xs text-surface-500 dark:text-surface-400 mt-2">
            To reset your password, please contact the GGE IT Officer
          </p>
        </div>
      </template>
    </Card>
  </div>
</template>
