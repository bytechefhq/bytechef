import {create} from 'zustand';
import {devtools} from 'zustand/middleware';

interface AiHubRunStateI {
    beginLocalOperation: (threadId: string) => void;
    endLocalOperation: (threadId: string) => void;
    localOperationCountByChat: Record<string, number>;
    ownRunIdByChat: Record<string, string>;
    reset: () => void;
    runIdByChat: Record<string, string>;
    runningByChat: Record<string, boolean>;
    setChatRunId: (threadId: string | undefined, runId: string) => void;
    setChatRunning: (threadId: string | undefined, running: boolean) => void;
    setOwnChatRunId: (threadId: string | undefined, runId: string) => void;
}

const changeLocalOperationCount = (
    {localOperationCountByChat}: Pick<AiHubRunStateI, 'localOperationCountByChat'>,
    threadId: string,
    change: number
) => ({
    localOperationCountByChat: {
        ...localOperationCountByChat,
        [threadId]: Math.max(0, (localOperationCountByChat[threadId] ?? 0) + change),
    },
});

export const aiHubRunStateStore = create<AiHubRunStateI>()(
    devtools((set) => ({
        beginLocalOperation: (threadId) => set((state) => changeLocalOperationCount(state, threadId, 1)),
        endLocalOperation: (threadId) => set((state) => changeLocalOperationCount(state, threadId, -1)),
        localOperationCountByChat: {},
        ownRunIdByChat: {},
        reset: () => set({localOperationCountByChat: {}, ownRunIdByChat: {}, runIdByChat: {}, runningByChat: {}}),
        runIdByChat: {},
        runningByChat: {},
        setChatRunId: (threadId, runId) =>
            set((state) => {
                if (threadId == null) {
                    return state;
                }

                return {runIdByChat: {...state.runIdByChat, [threadId]: runId}};
            }),
        setChatRunning: (threadId, running) =>
            set((state) => {
                if (threadId == null) {
                    return state;
                }

                return {runningByChat: {...state.runningByChat, [threadId]: running}};
            }),
        setOwnChatRunId: (threadId, runId) =>
            set((state) => {
                if (threadId == null) {
                    return state;
                }

                return {ownRunIdByChat: {...state.ownRunIdByChat, [threadId]: runId}};
            }),
    }))
);

export const useAiHubRunStateStore = aiHubRunStateStore;

export const isChatRunning = (state: Pick<AiHubRunStateI, 'runningByChat'>, threadId: string | undefined): boolean => {
    if (threadId == null) {
        return false;
    }

    return state.runningByChat[threadId] ?? false;
};

export const hasLocalOperation = (
    state: Pick<AiHubRunStateI, 'localOperationCountByChat'>,
    threadId: string
): boolean => (state.localOperationCountByChat[threadId] ?? 0) > 0;

export const isOwnRunId = (
    state: Pick<AiHubRunStateI, 'ownRunIdByChat'>,
    threadId: string,
    runId: string | undefined
): boolean => runId != null && runId === state.ownRunIdByChat[threadId];

export const isOwnRun = (
    state: Pick<AiHubRunStateI, 'ownRunIdByChat' | 'runIdByChat'>,
    threadId: string | undefined
): boolean => threadId != null && isOwnRunId(state, threadId, state.runIdByChat[threadId]);
