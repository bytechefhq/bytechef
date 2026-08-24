import {type CommandIntentKeyType} from '@/shared/command-bar/types';
import {create} from 'zustand';
import {devtools} from 'zustand/middleware';

export const UNCLAIMED_INTENT_LIFETIME_MS = 15000;

export interface CommandIntentI {
    key: CommandIntentKeyType;
    pathname?: string;
    payload?: unknown;
}

interface CommandIntentStateI {
    claim: (key: CommandIntentKeyType) => CommandIntentI | undefined;
    discardUnlessAt: (pathname: string) => void;
    intent: CommandIntentI | undefined;
    publish: (key: CommandIntentKeyType, payload?: unknown, pathname?: string) => void;
    reset: () => void;
}

let unclaimedIntentTimeoutId: ReturnType<typeof setTimeout> | undefined;

function cancelUnclaimedIntentTimeout() {
    if (unclaimedIntentTimeoutId !== undefined) {
        clearTimeout(unclaimedIntentTimeoutId);

        unclaimedIntentTimeoutId = undefined;
    }
}

export const useCommandIntentStore = create<CommandIntentStateI>()(
    devtools((set, get) => ({
        claim: (key: CommandIntentKeyType) => {
            const {intent} = get();

            if (intent?.key !== key) {
                return undefined;
            }

            cancelUnclaimedIntentTimeout();

            set(() => ({intent: undefined}));

            return intent;
        },
        discardUnlessAt: (pathname: string) => {
            const {intent} = get();

            if (!intent?.pathname || pathname === intent.pathname || pathname.startsWith(`${intent.pathname}/`)) {
                return;
            }

            cancelUnclaimedIntentTimeout();

            set(() => ({intent: undefined}));
        },
        intent: undefined,
        publish: (key: CommandIntentKeyType, payload?: unknown, pathname?: string) => {
            cancelUnclaimedIntentTimeout();

            set(() => ({intent: {key, pathname, payload}}));

            unclaimedIntentTimeoutId = setTimeout(() => {
                if (get().intent?.key === key) {
                    console.warn(`Command intent "${key}" expired without being claimed.`);

                    set(() => ({intent: undefined}));
                }
            }, UNCLAIMED_INTENT_LIFETIME_MS);
        },
        reset: () => {
            cancelUnclaimedIntentTimeout();

            set(() => ({intent: undefined}));
        },
    }))
);
