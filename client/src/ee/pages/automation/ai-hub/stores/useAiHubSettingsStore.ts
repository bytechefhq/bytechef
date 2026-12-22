import {create} from 'zustand';
import {devtools, persist} from 'zustand/middleware';

interface AiHubSettingsStateI {
    artifactsCardCollapsed: boolean;
    artifactsCardHidden: boolean;
    firstPage: boolean;
    firstPageMessageDismissed: boolean;
    setArtifactsCardCollapsed: (artifactsCardCollapsed: boolean) => void;
    setArtifactsCardHidden: (artifactsCardHidden: boolean) => void;
    setFirstPage: (firstPage: boolean) => void;
    setFirstPageMessageDismissed: (firstPageMessageDismissed: boolean) => void;
}

const useAiHubSettingsStore = create<AiHubSettingsStateI>()(
    devtools(
        persist(
            (set) => ({
                artifactsCardCollapsed: false,
                artifactsCardHidden: true,
                firstPage: false,
                firstPageMessageDismissed: false,

                setArtifactsCardCollapsed: (artifactsCardCollapsed) => set({artifactsCardCollapsed}),

                setArtifactsCardHidden: (artifactsCardHidden) => set({artifactsCardHidden}),

                setFirstPage: (firstPage) => set({firstPage}),

                setFirstPageMessageDismissed: (firstPageMessageDismissed) => set({firstPageMessageDismissed}),
            }),
            {
                migrate: (persistedState, version) => {
                    const state = persistedState as AiHubSettingsStateI;

                    if (version < 1) {
                        return {...state, artifactsCardHidden: true};
                    }

                    return state;
                },
                name: 'bytechef.ai-hub-settings',
                version: 1,
            }
        )
    )
);

export default useAiHubSettingsStore;
