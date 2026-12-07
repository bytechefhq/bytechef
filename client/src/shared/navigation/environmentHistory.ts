import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {createStore, useStore} from 'zustand';

const HISTORY_ENTRY_ENVIRONMENT_ID_KEY = 'environmentId';

interface EnvironmentTransitionStateI {
    environmentTransitionPending: boolean;
}

export const environmentTransitionStore = createStore<EnvironmentTransitionStateI>()(() => ({
    environmentTransitionPending: false,
}));

export const beginEnvironmentTransition = () =>
    environmentTransitionStore.setState({environmentTransitionPending: true});

export const endEnvironmentTransition = () =>
    environmentTransitionStore.setState({environmentTransitionPending: false});

export const isEnvironmentTransitionPending = () => environmentTransitionStore.getState().environmentTransitionPending;

export const useEnvironmentTransitionPending = () =>
    useStore(environmentTransitionStore, (state) => state.environmentTransitionPending);

const isHistoryStateObject = (historyState: unknown): historyState is Record<string, unknown> =>
    historyState != null && typeof historyState === 'object' && !Array.isArray(historyState);

export const getHistoryEntryEnvironmentId = (historyState: unknown): number | undefined => {
    if (!isHistoryStateObject(historyState)) {
        return undefined;
    }

    const environmentId = historyState[HISTORY_ENTRY_ENVIRONMENT_ID_KEY];

    return typeof environmentId === 'number' ? environmentId : undefined;
};

export const recordHistoryEntryEnvironment = (environmentId: number) => {
    const historyState: unknown = window.history.state;

    if (getHistoryEntryEnvironmentId(historyState) === environmentId) {
        return;
    }

    window.history.replaceState(
        {
            ...(isHistoryStateObject(historyState) ? historyState : {}),
            [HISTORY_ENTRY_ENVIRONMENT_ID_KEY]: environmentId,
        },
        ''
    );
};

const restoreHistoryEntryEnvironment = (event: PopStateEvent) => {
    const historyEntryEnvironmentId = getHistoryEntryEnvironmentId(event.state);
    const {currentEnvironmentId, setCurrentEnvironmentId} = environmentStore.getState();

    if (historyEntryEnvironmentId === undefined || historyEntryEnvironmentId === currentEnvironmentId) {
        return;
    }

    beginEnvironmentTransition();

    setCurrentEnvironmentId(historyEntryEnvironmentId);
};

export const registerEnvironmentHistoryRestore = () => {
    window.addEventListener('popstate', restoreHistoryEntryEnvironment);

    return () => window.removeEventListener('popstate', restoreHistoryEntryEnvironment);
};
