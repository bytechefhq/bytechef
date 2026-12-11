import deriveAiSkillName from '@/pages/automation/ai/skills/utils/deriveAiSkillName';
import {useCreateAiSkillFromInstructionsMutation} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {useCallback, useState} from 'react';

interface UseAiSkillCreateWithAiFormOptionsI {
    onSuccess?: (createdSkillId: string, prompt: string) => void;
}

export default function useAiSkillCreateWithAiForm({onSuccess}: UseAiSkillCreateWithAiFormOptionsI = {}) {
    const [prompt, setPrompt] = useState('');

    const queryClient = useQueryClient();

    const createSkillMutation = useCreateAiSkillFromInstructionsMutation({
        onSuccess: (data, variables) => {
            void queryClient.invalidateQueries({queryKey: ['aiSkills']});

            setPrompt('');

            onSuccess?.(data.createAiSkillFromInstructions.id, variables.instructions);
        },
    });

    const trimmedPrompt = prompt.trim();

    const handleCreate = useCallback(() => {
        if (!trimmedPrompt) {
            return;
        }

        createSkillMutation.mutate({
            instructions: trimmedPrompt,
            name: deriveAiSkillName(trimmedPrompt),
        });
    }, [createSkillMutation, trimmedPrompt]);

    return {
        canCreate: trimmedPrompt.length > 0 && !createSkillMutation.isPending,
        handleCreate,
        isPending: createSkillMutation.isPending,
        prompt,
        setPrompt,
    };
}
