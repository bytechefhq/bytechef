export const SIGNED_OUT_TIME_MS = 600_000;

const signedOutAt = new Map<string, number>();

function removeOld(): void {
    const now = Date.now();

    for (const [refreshToken, time] of signedOutAt) {
        if (now - time > SIGNED_OUT_TIME_MS) {
            signedOutAt.delete(refreshToken);
        }
    }
}

export function rememberSignOut(refreshToken: string): void {
    removeOld();

    signedOutAt.set(refreshToken, Date.now());
}

export function isSignedOut(refreshToken: string): boolean {
    removeOld();

    return signedOutAt.has(refreshToken);
}
