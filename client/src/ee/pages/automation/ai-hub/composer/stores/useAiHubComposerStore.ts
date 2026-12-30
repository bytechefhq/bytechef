import {create} from 'zustand';
import {devtools} from 'zustand/middleware';

export interface AiHubSelectedSkillI {
    id: string;
    name: string;
}

interface AiHubComposerStateI {
    addSelectedSkill: (skill: AiHubSelectedSkillI) => void;
    attachmentUploading: boolean;
    removeSelectedSkill: (id: string) => void;
    resourcePickerOpen: boolean;
    selectedSkills: AiHubSelectedSkillI[];
    setAttachmentUploading: (uploading: boolean) => void;
    setResourcePickerOpen: (open: boolean) => void;
    setSelectedSkills: (skills: AiHubSelectedSkillI[]) => void;
    setSkillQuery: (skillQuery: string | null) => void;
    skillQuery: string | null;
}

export const getSkillOnlyTurnText = (skillCount: number): string =>
    skillCount === 1 ? 'Use the selected skill.' : 'Use the selected skills.';

export const aiHubComposerStore = create<AiHubComposerStateI>()(
    devtools((set) => ({
        addSelectedSkill: (skill) =>
            set((state) =>
                state.selectedSkills.some((selectedSkill) => selectedSkill.id === skill.id)
                    ? state
                    : {selectedSkills: [...state.selectedSkills, skill]}
            ),
        attachmentUploading: false,
        removeSelectedSkill: (id) =>
            set((state) => ({selectedSkills: state.selectedSkills.filter((skill) => skill.id !== id)})),
        resourcePickerOpen: false,
        selectedSkills: [],
        setAttachmentUploading: (uploading) => set({attachmentUploading: uploading}),
        setResourcePickerOpen: (open) => set({resourcePickerOpen: open}),
        setSelectedSkills: (skills) => set({selectedSkills: skills}),
        setSkillQuery: (skillQuery) => set({skillQuery}),
        skillQuery: null,
    }))
);

export const useAiHubComposerStore = aiHubComposerStore;
