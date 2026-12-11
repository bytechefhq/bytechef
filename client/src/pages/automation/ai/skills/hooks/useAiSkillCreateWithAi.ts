import {useAiSkillsStore} from '@/pages/automation/ai/skills/stores/useAiSkillsStore';
import useCopilotPanelStore from '@/shared/components/copilot/stores/useCopilotPanelStore';
import {useCopilotStore} from '@/shared/components/copilot/stores/useCopilotStore';
import {useCreateAiSkillWithAiMutation} from '@/shared/middleware/graphql';
import {AI_SKILLS_SETTINGS_PATH} from '@/shared/navigation/settingsPaths';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {useQueryClient} from '@tanstack/react-query';
import {useCallback} from 'react';
import {useNavigate} from 'react-router-dom';
import {toast} from 'sonner';

interface UseAiSkillCreateWithAiOptionsI {
    onCreated?: () => void;
}

export default function useAiSkillCreateWithAi({onCreated}: UseAiSkillCreateWithAiOptionsI = {}) {
    const navigate = useNavigate();

    const queryClient = useQueryClient();

    const createAiSkillWithAiMutation = useCreateAiSkillWithAiMutation({
        onError: (error: Error) => {
            toast.error('Failed to create skill', {
                description: error.message,
            });
        },
    });

    const createWithAi = useCallback(
        (brief: string) => {
            createAiSkillWithAiMutation.mutate(
                {brief, environmentId: String(environmentStore.getState().currentEnvironmentId)},
                {
                    onSuccess: (data) => {
                        const skillId = data.createAiSkillWithAi.id;

                        void queryClient.invalidateQueries({queryKey: ['aiSkills']});

                        onCreated?.();

                        if (useCopilotPanelStore.getState().copilotPanelOpen) {
                            useCopilotStore.getState().setKeepConversationOnNavigation(true);
                        }

                        useAiSkillsStore.getState().setCopilotPendingSkillId(skillId);

                        void navigate(`${AI_SKILLS_SETTINGS_PATH}/${skillId}`);
                    },
                }
            );
        },
        [createAiSkillWithAiMutation, navigate, onCreated, queryClient]
    );

    return {createWithAi, isCreating: createAiSkillWithAiMutation.isPending};
}
