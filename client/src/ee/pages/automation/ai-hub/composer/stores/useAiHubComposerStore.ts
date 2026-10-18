import {create} from 'zustand';
import {devtools} from 'zustand/middleware';

interface AiHubComposerStateI {
    resourcePickerOpen: boolean;
    setResourcePickerOpen: (open: boolean) => void;
}

export const aiHubComposerStore = create<AiHubComposerStateI>()(
    devtools((set) => ({
        resourcePickerOpen: false,
        setResourcePickerOpen: (open) => set({resourcePickerOpen: open}),
    }))
);

export const useAiHubComposerStore = aiHubComposerStore;
