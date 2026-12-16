import {z} from "zod";
import {makePostRequest, parseAndHandleDEO} from "@/utils/api/api_utils";
import {
    DeletePasskeyDEO,
    PasskeyChallengeResponseDEO,
    PasskeyDEO,
    PasskeyLoginResponseDEO
} from "@/types/passkey_types";

export function extractPublicKeyOptions<T = Record<string, unknown>>(optionsJson: string): T {
    const parsed = JSON.parse(optionsJson);
    return (parsed && typeof parsed === "object" && "publicKey" in parsed)
        ? parsed.publicKey
        : parsed;
}

export function formatWebAuthnError(err: unknown): string {
    if (typeof err === "string") {
        return err;
    }
    if (err instanceof Error) {
        switch (err.name) {
            case "NotAllowedError":
                return "Passkey prompt was cancelled or timed out.";
            case "InvalidStateError":
                return "This passkey is already registered on your account.";
            case "AbortError":
                return "Passkey operation was aborted.";
            case "SecurityError":
                return "Passkeys require a secure HTTPS connection (or localhost).";
            case "NotSupportedError":
                return "Passkeys are not supported by this browser or device.";
            default:
                return err.message || "Passkey operation failed.";
        }
    }
    return "Passkey operation failed.";
}

export async function startPasskeyLogin(mail?: string): Promise<PasskeyChallengeResponseDEO> {
    return makePostRequest("/api/passkey/login/start", mail ? {mail} : {})
        .then(data => parseAndHandleDEO(data, PasskeyChallengeResponseDEO));
}

export async function finishPasskeyLogin(challengeId: string, credential: unknown): Promise<PasskeyLoginResponseDEO> {
    return makePostRequest("/api/passkey/login/finish", {
        challengeId,
        credentialJson: JSON.stringify(credential)
    }).then(data => parseAndHandleDEO(data, PasskeyLoginResponseDEO));
}

export async function startPasskeyRegistration(): Promise<PasskeyChallengeResponseDEO> {
    return makePostRequest("/api/passkey/register/start", {})
        .then(data => parseAndHandleDEO(data, PasskeyChallengeResponseDEO));
}

export async function finishPasskeyRegistration(
    challengeId: string,
    name: string,
    credential: unknown
): Promise<PasskeyDEO> {
    return makePostRequest("/api/passkey/register/finish", {
        challengeId,
        name,
        credentialJson: JSON.stringify(credential)
    }).then(data => parseAndHandleDEO(data, PasskeyDEO));
}

export async function listMyPasskeys(): Promise<PasskeyDEO[]> {
    return fetch("/api/passkey/my")
        .then(resp => resp.json())
        .then(data => parseAndHandleDEO(data, z.array(PasskeyDEO)));
}

export async function renameMyPasskey(id: number, name: string): Promise<PasskeyDEO> {
    return makePostRequest("/api/passkey/rename", {id, name})
        .then(data => parseAndHandleDEO(data, PasskeyDEO));
}

export async function deleteMyPasskey(id: number): Promise<DeletePasskeyDEO> {
    return makePostRequest("/api/passkey/delete", {id})
        .then(data => parseAndHandleDEO(data, DeletePasskeyDEO));
}

export async function listUserPasskeys(userId: number): Promise<PasskeyDEO[]> {
    return fetch(`/api/passkey/user/${userId}`)
        .then(resp => resp.json())
        .then(data => parseAndHandleDEO(data, z.array(PasskeyDEO)));
}

export async function adminDeletePasskey(id: number): Promise<DeletePasskeyDEO> {
    return makePostRequest("/api/passkey/admin/delete", {id})
        .then(data => parseAndHandleDEO(data, DeletePasskeyDEO));
}
