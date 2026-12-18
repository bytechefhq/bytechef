import {create} from 'zustand';
import {devtools} from 'zustand/middleware';

export interface SourceDraftI {
    baseSource?: string;
    content: string;
}

interface SourceDraftStateI {
    clearDraft: (draftKey: string) => void;
    drafts: Record<string, SourceDraftI>;
    reset: () => void;
    setDraft: (draftKey: string, draft: SourceDraftI) => void;
}

export const getAssetFileDraftKey = (assetFileId: string) => `assetFile:${assetFileId}`;

export const getCodeWorkflowDraftKey = (projectId: string) => `codeWorkflow:${projectId}`;

export const getCustomComponentDraftKey = (customComponentId: string) => `customComponent:${customComponentId}`;

export const useSourceDraftStore = create<SourceDraftStateI>()(
    devtools(
        (set) => ({
            clearDraft: (draftKey) =>
                set((state) => {
                    if (!(draftKey in state.drafts)) {
                        return state;
                    }

                    const drafts = {...state.drafts};

                    delete drafts[draftKey];

                    return {drafts};
                }),
            drafts: {},
            reset: () => set({drafts: {}}),
            setDraft: (draftKey, draft) => set((state) => ({drafts: {...state.drafts, [draftKey]: draft}})),
        }),
        {name: 'bytechef.source-drafts'}
    )
);
