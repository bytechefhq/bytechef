import useRetainedListStateStore, {RetainedListKeyType} from '@/shared/stores/useRetainedListStateStore';
import {useEffect, useState} from 'react';

const RETAINED_LIST_PATHNAME_PATTERNS: Record<RetainedListKeyType, RegExp> = {
    automationProjects: /^\/automation\/projects(2|\/\d+\/(agents|data-syncs|project-workflows)\/.+)?\/?$/,
    embeddedAutomationActiveTabs: /^\/embedded\/automations(\/.+)?\/?$/,
    embeddedAutomationOpenProjectIds: /^\/embedded\/automations(\/.+)?\/?$/,
    embeddedAutomationProjects: /^\/embedded\/automations(2|\/.+)?\/?$/,
    embeddedIntegrations: /^\/embedded\/integrations(2|\/\d+\/integration-workflows\/.+)?\/?$/,
};

/**
 * Keeps a list's open rows while the user stays on the list page or one of the pages it opens, such as the workflow
 * editor, so going back (link or browser back button) shows the rows as they were left.
 */
export const useRetainedListState = <T>(
    listKey: RetainedListKeyType,
    getInitialState: (retainedState: T | undefined) => T
) => {
    const [listState, setListState] = useState<T>(() =>
        getInitialState(useRetainedListStateStore.getState().retainedListStates[listKey] as T | undefined)
    );

    const setRetainedListState = useRetainedListStateStore((state) => state.setRetainedListState);

    useEffect(() => {
        setRetainedListState(listKey, listState);
    }, [listKey, listState, setRetainedListState]);

    return [listState, setListState] as const;
};

/**
 * Forgets a list's open rows once the user leaves the list page and the pages it opens.
 */
export const useClearRetainedListStatesOnLeave = (pathname: string) => {
    const clearRetainedListState = useRetainedListStateStore((state) => state.clearRetainedListState);

    useEffect(() => {
        (Object.keys(RETAINED_LIST_PATHNAME_PATTERNS) as RetainedListKeyType[])
            .filter((listKey) => !RETAINED_LIST_PATHNAME_PATTERNS[listKey].test(pathname))
            .forEach((listKey) => clearRetainedListState(listKey));
    }, [clearRetainedListState, pathname]);
};
