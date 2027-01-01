import invalidateSkillQueries from '@/pages/automation/ai/skills/utils/invalidateSkillQueries';
import {
    useAiSkillUsagesQuery,
    useAiSkillVersionsQuery,
    useDeleteAiSkillVersionMutation,
    useRestoreAiSkillVersionMutation,
} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {useMemo, useState} from 'react';
import {toast} from 'sonner';

export interface AiSkillVersionComparisonI {
    baseVersion: number;
    path?: string;
    version: number;
}

interface UseAiSkillVersionHistoryProps {
    onRestored?: () => void;
    skillId: string;
}

export default function useAiSkillVersionHistory({onRestored, skillId}: UseAiSkillVersionHistoryProps) {
    const [comparison, setComparison] = useState<AiSkillVersionComparisonI | undefined>();
    const [deleteCandidateVersion, setDeleteCandidateVersion] = useState<number | undefined>();
    const [restoreCandidateVersion, setRestoreCandidateVersion] = useState<number | undefined>();

    const queryClient = useQueryClient();

    const {
        data: versionsData,
        isError: isVersionsError,
        isLoading: isVersionsLoading,
    } = useAiSkillVersionsQuery({id: skillId});

    const {
        data: usagesData,
        isError: isUsagesError,
        isLoading: isUsagesLoading,
    } = useAiSkillUsagesQuery({id: skillId}, {refetchOnWindowFocus: false});

    const versions = useMemo(() => versionsData?.aiSkillVersions ?? [], [versionsData]);

    const latestVersion = versions.find((version) => version.latest)?.version;

    const restoreAiSkillVersionMutation = useRestoreAiSkillVersionMutation({
        onError: (error: Error) => {
            setRestoreCandidateVersion(undefined);

            invalidateSkillQueries(queryClient);

            toast.error('Failed to restore the version', {description: error.message});
        },
        onSuccess: ({restoreAiSkillVersion}, variables) => {
            const {aiSkill, nameKept, version} = restoreAiSkillVersion;

            setRestoreCandidateVersion(undefined);

            onRestored?.();

            invalidateSkillQueries(queryClient);

            if (version === latestVersion) {
                toast.info(
                    `Nothing to restore. The latest version already has the content of version ${variables!.version}.`
                );
            } else if (nameKept) {
                toast.success(
                    `Restored version ${variables!.version}. The name was kept because another skill already uses "${
                        versions.find((skillVersion) => skillVersion.version === variables!.version)?.name ??
                        aiSkill.name
                    }".`
                );
            } else {
                toast.success(`Restored version ${variables!.version}.`);
            }
        },
    });

    const deleteAiSkillVersionMutation = useDeleteAiSkillVersionMutation({
        onError: (error: Error) => {
            setDeleteCandidateVersion(undefined);

            invalidateSkillQueries(queryClient);

            toast.error('Failed to delete the version', {description: error.message});
        },
        onSuccess: (_data, variables) => {
            setDeleteCandidateVersion(undefined);

            invalidateSkillQueries(queryClient);

            toast.success(`Deleted version ${variables!.version}.`);
        },
    });

    const getPreviousVersion = (version: number) => {
        const index = versions.findIndex((skillVersion) => skillVersion.version === version);

        return versions[index + 1]?.version;
    };

    const handleCompareClick = (version: number) => {
        const baseVersion = version === latestVersion ? getPreviousVersion(version) : version;

        if (baseVersion !== undefined && latestVersion !== undefined) {
            setComparison({baseVersion, version: latestVersion});
        }
    };

    const handleDeleteConfirm = () => {
        if (deleteCandidateVersion !== undefined) {
            deleteAiSkillVersionMutation.mutate({id: skillId, version: deleteCandidateVersion});
        }
    };

    const handleRestoreConfirm = () => {
        if (restoreCandidateVersion !== undefined) {
            restoreAiSkillVersionMutation.mutate({id: skillId, version: restoreCandidateVersion});
        }
    };

    return {
        comparison,
        deleteCandidateVersion,
        getPreviousVersion,
        handleCompareClick,
        handleDeleteConfirm,
        handleRestoreConfirm,
        isDeletePending: deleteAiSkillVersionMutation.isPending,
        isRestorePending: restoreAiSkillVersionMutation.isPending,
        isUsagesError,
        isUsagesLoading,
        isVersionsError,
        isVersionsLoading,
        restoreCandidateVersion,
        setComparison,
        setDeleteCandidateVersion,
        setRestoreCandidateVersion,
        usages: usagesData?.aiSkillUsages,
        versions,
    };
}
