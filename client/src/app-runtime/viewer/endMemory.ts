export const REMEMBERED_ENDS = ['running', 'unresponsive'] as const;

export type RememberedEndType = (typeof REMEMBERED_ENDS)[number];

export interface EndMemoryI {
    forget: () => void;
    read: () => RememberedEndType | undefined;
    remember: (end: RememberedEndType) => void;
}

export function createEndMemory(instanceId: string, userId: number | string): EndMemoryI {
    const name = `bytechef.appViewer.${JSON.stringify([instanceId, String(userId)])}`;

    return {
        forget: () => withStorage((storage) => storage.removeItem(name)),
        read: () => {
            const value = withStorage((storage) => storage.getItem(name));

            return REMEMBERED_ENDS.find((end) => end === value);
        },
        remember: (end) => withStorage((storage) => storage.setItem(name, end)),
    };
}

function withStorage<T>(access: (storage: Storage) => T) {
    try {
        return access(window.sessionStorage);
    } catch {
        return undefined;
    }
}
