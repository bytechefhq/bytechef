import getAiSkillFileChanges from '@/pages/automation/ai/skills/utils/getAiSkillFileChanges';
import {useAiSkillVersionFilesQuery} from '@/shared/middleware/graphql';
import {useMemo} from 'react';

interface UseAiSkillFileChangesProps {
    baseVersion?: number;
    skillId: string;
    version: number;
}

export default function useAiSkillFileChanges({baseVersion, skillId, version}: UseAiSkillFileChangesProps) {
    const {
        data: baseFilesData,
        isError: isBaseFilesError,
        isLoading: isBaseFilesLoading,
    } = useAiSkillVersionFilesQuery({id: skillId, version: baseVersion ?? 0}, {enabled: baseVersion !== undefined});

    const {
        data: filesData,
        isError: isFilesError,
        isLoading: isFilesLoading,
    } = useAiSkillVersionFilesQuery({id: skillId, version});

    const changes = useMemo(() => {
        if (!filesData || (baseVersion !== undefined && !baseFilesData)) {
            return [];
        }

        return getAiSkillFileChanges(baseFilesData?.aiSkillVersionFiles ?? [], filesData.aiSkillVersionFiles);
    }, [baseFilesData, baseVersion, filesData]);

    return {
        changes,
        isError: isBaseFilesError || isFilesError,
        isLoading: isBaseFilesLoading || isFilesLoading,
    };
}
