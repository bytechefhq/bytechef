import createDraftSkillName from '@/pages/automation/ai/skills/utils/createDraftSkillName';
import useOpenCopilot from '@/shared/components/copilot/hooks/useOpenCopilot';
import useCopilotPanelStore from '@/shared/components/copilot/stores/useCopilotPanelStore';
import {MODE, Source, useCopilotStore} from '@/shared/components/copilot/stores/useCopilotStore';
import {useCreateAiSkillFromInstructionsMutation} from '@/shared/middleware/graphql';
import {AI_SKILLS_SETTINGS_PATH} from '@/shared/navigation/settingsPaths';
import {useQueryClient} from '@tanstack/react-query';
import {useCallback} from 'react';
import {useNavigate} from 'react-router-dom';
import {toast} from 'sonner';

const MAX_DESCRIPTION_LENGTH = 1024;

interface UseAiSkillCreateWithAiOptionsI {
    onCreated?: () => void;
}

export default function useAiSkillCreateWithAi({onCreated}: UseAiSkillCreateWithAiOptionsI = {}) {
    const navigate = useNavigate();

    const openCopilot = useOpenCopilot();

    const queryClient = useQueryClient();

    const createDraftSkillMutation = useCreateAiSkillFromInstructionsMutation({
        onError: (error: Error) => {
            toast.error('Failed to create skill', {
                description: error.message,
            });
        },
    });

    const createWithAi = useCallback(
        (brief: string) => {
            createDraftSkillMutation.mutate(
                {
                    description: brief.slice(0, MAX_DESCRIPTION_LENGTH),
                    instructions: brief,
                    name: createDraftSkillName(brief, Date.now().toString(36)),
                },
                {
                    onSuccess: (data) => {
                        const skillId = data.createAiSkillFromInstructions.id;

                        void queryClient.invalidateQueries({queryKey: ['aiSkills']});

                        onCreated?.();

                        if (useCopilotPanelStore.getState().copilotPanelOpen) {
                            useCopilotStore.getState().setKeepConversationOnNavigation(true);
                        }

                        void Promise.resolve(navigate(`${AI_SKILLS_SETTINGS_PATH}/${skillId}`)).then(() => {
                            openCopilot({
                                mode: MODE.BUILD,
                                parameters: {intent: 'create_skill', skillId},
                                source: Source.SKILLS,
                            });

                            useCopilotStore.getState().setPendingPrompt(brief);
                        });
                    },
                }
            );
        },
        [createDraftSkillMutation, navigate, onCreated, openCopilot, queryClient]
    );

    return {createWithAi, isCreating: createDraftSkillMutation.isPending};
}
