import {z} from "zod";

export const PasskeyChallengeResponseDEO = z.object({
    challengeId: z.string(),
    optionsJson: z.string(),
});
export type PasskeyChallengeResponseDEO = z.infer<typeof PasskeyChallengeResponseDEO>;

export const PasskeyLoginResponseDEO = z.object({
    success: z.boolean(),
    redirectUrl: z.string().default("/"),
});
export type PasskeyLoginResponseDEO = z.infer<typeof PasskeyLoginResponseDEO>;

export const PasskeyDEO = z.object({
    id: z.number(),
    name: z.string(),
    createdAt: z.string(),
    lastUsedAt: z.string().nullable(),
    backupEligible: z.boolean(),
    backupState: z.boolean(),
    transports: z.array(z.string()).default([]),
});
export type PasskeyDEO = z.infer<typeof PasskeyDEO>;

export const DeletePasskeyDEO = z.object({
    id: z.number(),
});
export type DeletePasskeyDEO = z.infer<typeof DeletePasskeyDEO>;
