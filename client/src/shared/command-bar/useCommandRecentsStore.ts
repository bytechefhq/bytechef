import {
    type ActionCommandI,
    COMMAND_INTENT_KEYS,
    type CommandActionType,
    type RecentCommandI,
    type ReplayableCommandActionType,
} from '@/shared/command-bar/types';
import {create} from 'zustand';
import {devtools, persist} from 'zustand/middleware';

export const RECENT_COMMANDS_LIMIT = 5;

const COMMAND_INTENT_KEY_VALUES: string[] = Object.values(COMMAND_INTENT_KEYS);

interface CommandRecentsStateI {
    addRecent: (userId: string, command: ActionCommandI) => void;
    recentsByUserId: Record<string, RecentCommandI[]>;
    reset: () => void;
}

function isReplayableAction(action: CommandActionType): action is ReplayableCommandActionType {
    return action.type === 'intent' || action.type === 'navigate';
}

function isStoredAction(action: unknown): action is ReplayableCommandActionType {
    if (typeof action !== 'object' || action === null) {
        return false;
    }

    const candidate = action as Record<string, unknown>;

    if (candidate.type === 'navigate') {
        return typeof candidate.to === 'string';
    }

    return candidate.type === 'intent' && COMMAND_INTENT_KEY_VALUES.includes(candidate.key as string);
}

function isStoredRecent(recent: unknown): recent is RecentCommandI {
    if (typeof recent !== 'object' || recent === null) {
        return false;
    }

    const candidate = recent as Record<string, unknown>;

    return (
        typeof candidate.id === 'string' &&
        typeof candidate.title === 'string' &&
        Array.isArray(candidate.actions) &&
        candidate.actions.length > 0 &&
        candidate.actions.every(isStoredAction)
    );
}

export function sanitizeRecentsByUserId(recentsByUserId: unknown): Record<string, RecentCommandI[]> {
    if (typeof recentsByUserId !== 'object' || recentsByUserId === null) {
        return {};
    }

    return Object.fromEntries(
        Object.entries(recentsByUserId)
            .filter(([, recents]) => Array.isArray(recents))
            .map(([userId, recents]) => [
                userId,
                (recents as unknown[]).filter(isStoredRecent).slice(0, RECENT_COMMANDS_LIMIT),
            ])
    );
}

export const useCommandRecentsStore = create<CommandRecentsStateI>()(
    devtools(
        persist(
            (set) => ({
                addRecent: (userId: string, command: ActionCommandI) => {
                    const actions = command.actions;

                    if (actions.length === 0 || !actions.every(isReplayableAction)) {
                        return;
                    }

                    const recent: RecentCommandI = {
                        actions: actions.filter(isReplayableAction),
                        id: command.id,
                        title: command.title,
                    };

                    set((state) => {
                        const existing = state.recentsByUserId[userId] ?? [];

                        return {
                            recentsByUserId: {
                                ...state.recentsByUserId,
                                [userId]: [recent, ...existing.filter((stored) => stored.id !== recent.id)].slice(
                                    0,
                                    RECENT_COMMANDS_LIMIT
                                ),
                            },
                        };
                    });
                },
                recentsByUserId: {},
                reset: () => set(() => ({recentsByUserId: {}})),
            }),
            {
                merge: (persistedState, currentState) => ({
                    ...currentState,
                    recentsByUserId: sanitizeRecentsByUserId(
                        (persistedState as {recentsByUserId?: unknown} | undefined)?.recentsByUserId
                    ),
                }),
                migrate: (persistedState) => persistedState,
                name: 'bytechef.commandBar.recents',
                partialize: (state) => ({recentsByUserId: state.recentsByUserId}),
                version: 1,
            }
        )
    )
);
