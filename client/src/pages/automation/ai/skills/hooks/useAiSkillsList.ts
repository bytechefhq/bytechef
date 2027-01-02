import {useAiSkillsStore} from '@/pages/automation/ai/skills/stores/useAiSkillsStore';
import downloadAiSkill from '@/pages/automation/ai/skills/utils/downloadAiSkill';
import {
    AiSkill,
    useAiSkillSourcesQuery,
    useDeleteAiSkillMutation,
    useUpdateAiSkillMutation,
} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {useCallback, useMemo} from 'react';
import {useSearchParams} from 'react-router-dom';
import {toast} from 'sonner';

export default function useAiSkillsList(skills: AiSkill[]) {
    const searchQuery = useAiSkillsStore((state) => state.searchQuery);

    const [searchParams] = useSearchParams();
    const tagId = searchParams.get('tagId');

    const queryClient = useQueryClient();

    const filteredSkills = useMemo(
        () =>
            skills
                .filter((skill) => skill.name.toLowerCase().includes(searchQuery.toLowerCase()))
                .filter((skill) => !tagId || (skill.tags ?? []).some((tag) => String(tag.id) === tagId)),
        [searchQuery, skills, tagId]
    );

    const {data: sourcesData} = useAiSkillSourcesQuery();

    const updateAvailableSkillIds = useMemo(
        () =>
            new Set(
                (sourcesData?.aiSkillSources ?? [])
                    .filter((source) => source.updateAvailable)
                    .map((source) => source.aiSkillId)
            ),
        [sourcesData]
    );

    const deleteAiSkillMutation = useDeleteAiSkillMutation({
        onError: (error: Error) => {
            toast.error('Failed to delete skill', {
                description: error.message,
            });
        },
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ['aiSkills']});
        },
    });

    const updateAiSkillMutation = useUpdateAiSkillMutation({
        onError: (error: Error) => {
            toast.error('Failed to update skill', {
                description: error.message,
            });
        },
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ['aiSkills']});
        },
    });

    const deleteSkill = useCallback(
        async (id: string) => {
            await deleteAiSkillMutation.mutateAsync({id});
        },
        [deleteAiSkillMutation]
    );

    const handleDownloadSkill = useCallback(async (id: string, skillName: string) => {
        try {
            await downloadAiSkill(id, skillName);
        } catch (error) {
            toast.error('Failed to download skill', {
                description: error instanceof Error ? error.message : 'An unexpected error occurred',
            });
        }
    }, []);

    const updateSkill = useCallback(
        (id: string, name: string, description: string | null) => {
            updateAiSkillMutation.mutate({description: description || undefined, id, name});
        },
        [updateAiSkillMutation]
    );

    return {
        deleteSkill,
        filteredSkills,
        handleDownloadSkill,
        updateAvailableSkillIds,
        updateSkill,
    };
}
