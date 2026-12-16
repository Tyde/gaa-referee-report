import {describe, expect, it} from "vitest";
import {extractPublicKeyOptions, formatWebAuthnError} from "@/utils/api/passkey_api";

describe("extractPublicKeyOptions", () => {
    it("unwraps a Yubico { publicKey: ... } options JSON string", () => {
        const raw = JSON.stringify({
            publicKey: {
                challenge: "abc123",
                rp: {id: "localhost", name: "GGE"},
            },
        });
        const extracted = extractPublicKeyOptions(raw);
        expect(extracted).toEqual({
            challenge: "abc123",
            rp: {id: "localhost", name: "GGE"},
        });
    });

    it("returns the object directly when already unwrapped", () => {
        const raw = JSON.stringify({
            challenge: "xyz789",
            rpId: "localhost",
        });
        const extracted = extractPublicKeyOptions(raw);
        expect(extracted).toEqual({
            challenge: "xyz789",
            rpId: "localhost",
        });
    });
});

describe("formatWebAuthnError", () => {
    it("formats standard WebAuthn DOMException names", () => {
        const notAllowed = new Error("user cancelled");
        notAllowed.name = "NotAllowedError";
        expect(formatWebAuthnError(notAllowed)).toBe("Passkey prompt was cancelled or timed out.");

        const invalidState = new Error("duplicate");
        invalidState.name = "InvalidStateError";
        expect(formatWebAuthnError(invalidState)).toBe("This passkey is already registered on your account.");

        const securityErr = new Error("bad origin");
        securityErr.name = "SecurityError";
        expect(formatWebAuthnError(securityErr)).toBe("Passkeys require a secure HTTPS connection (or localhost).");
    });

    it("returns string errors directly and falls back for unknown values", () => {
        expect(formatWebAuthnError("Backend rejected passkey")).toBe("Backend rejected passkey");
        expect(formatWebAuthnError(null)).toBe("Passkey operation failed.");
    });
});
