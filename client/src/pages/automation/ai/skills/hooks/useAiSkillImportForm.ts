import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {
    AiSkillImportPreviewQueryVariables,
    useAiSkillImportPreviewQuery,
    useImportAiSkillsMutation,
} from '@/shared/middleware/graphql';
import {useGetWorkspaceConnectionsQuery} from '@/shared/queries/automation/connections.queries';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useQueryClient} from '@tanstack/react-query';
import {useState} from 'react';
import {toast} from 'sonner';

import invalidateSkillQueries from '../utils/invalidateSkillQueries';

const GITHUB_COMPONENT_NAME = 'github';

export const NO_CONNECTION = 'none';

interface UseAiSkillImportFormProps {
    onSuccess: (createdSkillId: string | null) => void;
}

export default function useAiSkillImportForm({onSuccess}: UseAiSkillImportFormProps) {
    const [branch, setBranch] = useState('');
    const [connectionId, setConnectionId] = useState(NO_CONNECTION);
    const [linked, setLinked] = useState(true);
    const [path, setPath] = useState('');
    const [previewVariables, setPreviewVariables] = useState<AiSkillImportPreviewQueryVariables | undefined>();
    const [repository, setRepository] = useState('');
    const [selectedPaths, setSelectedPaths] = useState<string[]>([]);

    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const queryClient = useQueryClient();

    const {data: connections = []} = useGetWorkspaceConnectionsQuery(
        {componentName: GITHUB_COMPONENT_NAME, environmentId: currentEnvironmentId, id: currentWorkspaceId!},
        currentWorkspaceId != null
    );

    const {
        data: previewData,
        error: previewError,
        isFetching: isPreviewLoading,
        refetch: refetchPreview,
    } = useAiSkillImportPreviewQuery(previewVariables ?? {repository: ''}, {
        enabled: !!previewVariables,
        gcTime: 0,
        refetchOnWindowFocus: false,
        retry: false,
        staleTime: Infinity,
    });

    const importAiSkillsMutation = useImportAiSkillsMutation({
        onError: (error: Error) => toast.error('Failed to import skills', {description: error.message}),
        onSuccess: ({importAiSkills}) => {
            invalidateSkillQueries(queryClient);

            toast.success(importAiSkills.length === 1 ? 'Skill imported' : `${importAiSkills.length} skills imported`);

            onSuccess(importAiSkills.length === 1 ? importAiSkills[0].id : null);
        },
    });

    const preview = !isPreviewLoading && !previewError ? previewData?.aiSkillImportPreview : undefined;

    const handleBack = () => {
        setPreviewVariables(undefined);
        setSelectedPaths([]);
    };

    const handleFind = () => {
        const nextVariables = {
            branch: branch.trim() || undefined,
            connectionId: connectionId === NO_CONNECTION ? undefined : connectionId,
            path: path.trim() || undefined,
            repository: repository.trim(),
        };

        setSelectedPaths([]);

        if (JSON.stringify(nextVariables) === JSON.stringify(previewVariables)) {
            void refetchPreview();
        } else {
            setPreviewVariables(nextVariables);
        }
    };

    const handleImport = () => {
        if (!preview) {
            return;
        }

        importAiSkillsMutation.mutate({
            input: {
                branch: preview.branch,
                commitSha: preview.commitSha,
                connectionId: connectionId === NO_CONNECTION ? undefined : connectionId,
                linked,
                paths: selectedPaths,
                repositoryName: preview.repositoryName,
                repositoryOwner: preview.repositoryOwner,
            },
        });
    };

    const handlePathToggle = (candidatePath: string) =>
        setSelectedPaths((previousPaths) =>
            previousPaths.includes(candidatePath)
                ? previousPaths.filter((previousPath) => previousPath !== candidatePath)
                : [...previousPaths, candidatePath]
        );

    return {
        branch,
        connectionId,
        connections,
        handleBack,
        handleFind,
        handleImport,
        handlePathToggle,
        isImportPending: importAiSkillsMutation.isPending,
        isPreviewLoading,
        linked,
        path,
        preview,
        previewError,
        repository,
        selectedPaths,
        setBranch,
        setConnectionId,
        setLinked,
        setPath,
        setRepository,
    };
}
