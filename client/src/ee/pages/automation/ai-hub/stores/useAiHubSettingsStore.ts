import {create} from 'zustand';
import {devtools, persist} from 'zustand/middleware';

interface AiHubSettingsStateI {
    artifactsCardCollapsed: boolean;
    artifactsCardHidden: boolean;
    setArtifactsCardCollapsed: (artifactsCardCollapsed: boolean) => void;
    setArtifactsCardHidden: (artifactsCardHidden: boolean) => void;
}

const useAiHubSettingsStore = create<AiHubSettingsStateI>()(
    devtools(
        persist(
            (set) => ({
                artifactsCardCollapsed: false,
                artifactsCardHidden: true,

                setArtifactsCardCollapsed: (artifactsCardCollapsed) => set({artifactsCardCollapsed}),

                setArtifactsCardHidden: (artifactsCardHidden) => set({artifactsCardHidden}),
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
