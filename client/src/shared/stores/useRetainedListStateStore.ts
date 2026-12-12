import {create} from 'zustand';
import {devtools} from 'zustand/middleware';

export type RetainedListKeyType =
    | 'automationProjects'
    | 'embeddedAutomationActiveTabs'
    | 'embeddedAutomationOpenProjectIds'
    | 'embeddedAutomationProjects'
    | 'embeddedIntegrations';

interface RetainedListStateStateI {
    clearRetainedListState: (listKey: RetainedListKeyType) => void;
    retainedListStates: Partial<Record<RetainedListKeyType, unknown>>;
    setRetainedListState: (listKey: RetainedListKeyType, listState: unknown) => void;
}

const useRetainedListStateStore = create<RetainedListStateStateI>()(
    devtools((set) => ({
        clearRetainedListState: (listKey) =>
            set((state) => {
                if (!(listKey in state.retainedListStates)) {
                    return state;
                }

                const retainedListStates = {...state.retainedListStates};

                delete retainedListStates[listKey];

                return {retainedListStates};
            }),
        retainedListStates: {},
        setRetainedListState: (listKey, listState) =>
            set((state) => ({
                retainedListStates: {...state.retainedListStates, [listKey]: listState},
            })),
    }))
);

export default useRetainedListStateStore;
