import {
    useAiSkillSourcesQuery,
    useCheckAiSkillUpdateMutation,
    useDeleteAiSkillSourceMutation,
} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {useEffect, useRef} from 'react';
import {toast} from 'sonner';

const CHECK_INTERVAL = 60 * 60 * 1000;

export default function useAiSkillSource(skillId: string) {
    const checkedSkillIdRef = useRef<string | undefined>(undefined);

    const queryClient = useQueryClient();

    const {data: sourcesData} = useAiSkillSourcesQuery();

    const source = sourcesData?.aiSkillSources.find((aiSkillSource) => aiSkillSource.aiSkillId === skillId);

    const invalidateSources = () => queryClient.invalidateQueries({queryKey: ['aiSkillSources']});

    const {
        error: checkError,
        isPending: isCheckPending,
        mutate: checkUpdate,
    } = useCheckAiSkillUpdateMutation({onSuccess: invalidateSources});

    const {isPending: isUnlinkPending, mutate: deleteSource} = useDeleteAiSkillSourceMutation({
        onError: (error: Error) => toast.error('Failed to unlink the skill', {description: error.message}),
        onSuccess: invalidateSources,
    });

    const checkedDate = source?.checkedDate;

    useEffect(() => {
        if (checkedDate == null || checkedSkillIdRef.current === skillId) {
            return;
        }

        checkedSkillIdRef.current = skillId;

        if (Date.now() - Number(checkedDate) > CHECK_INTERVAL) {
            checkUpdate({id: skillId});
        }
    }, [checkUpdate, checkedDate, skillId]);

    return {
        checkError,
        handleCheck: () => checkUpdate({id: skillId}),
        handleUnlink: () => deleteSource({id: skillId}),
        isCheckPending,
        isUnlinkPending,
        source,
    };
}
