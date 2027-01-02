import {create} from 'zustand';
import {devtools} from 'zustand/middleware';

export interface AiHubAppSelectionI {
    instanceId: string;
    label: string;
    line: number;
}

interface AiHubAppSelectionStateI {
    reset: () => void;
    selections: Record<string, AiHubAppSelectionI>;
    setSelection: (appId: string, selection: AiHubAppSelectionI | undefined) => void;
}

export const aiHubAppSelectionStore = create<AiHubAppSelectionStateI>()(
    devtools((set) => ({
        reset: () => set({selections: {}}),
        selections: {},
        setSelection: (appId, selection) =>
            set((state) => {
                const selections = {...state.selections};

                if (selection) {
                    selections[appId] = selection;
                } else {
                    delete selections[appId];
                }

                return {selections};
            }),
    }))
);

export const useAiHubAppSelectionStore = aiHubAppSelectionStore;
