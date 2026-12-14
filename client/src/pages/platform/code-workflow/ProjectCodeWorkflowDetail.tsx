import CodeWorkflowSourceEditor from '@/pages/platform/code-workflow/CodeWorkflowSourceEditor';
import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import {useCodeWorkflowSourceQuery, useUpdateCodeWorkflowSourceMutation} from '@/shared/middleware/graphql';
import {ProjectKeys} from '@/shared/queries/automation/projects.queries';
import {getCodeWorkflowDraftKey} from '@/shared/stores/useSourceDraftStore';
import {useQueryClient} from '@tanstack/react-query';
import {useEffect} from 'react';

interface ProjectCodeWorkflowDetailProps {
    headerless?: boolean;
    invalidateWorkflowQueries?: () => void;
    keepUnsavedDraft?: boolean;
    language: string;
    onCopilotClick?: () => void;
    onTestConfigurationClick?: () => void;
    projectId: string;
    testConfigurationDisabled?: boolean;
    workflowId?: string;
}

const ProjectCodeWorkflowDetail = ({
    headerless,
    invalidateWorkflowQueries,
    keepUnsavedDraft,
    language,
    onCopilotClick,
    onTestConfigurationClick,
    projectId,
    testConfigurationDisabled,
    workflowId,
}: ProjectCodeWorkflowDetailProps) => {
    const queryClient = useQueryClient();

    const {
        data: sourceData,
        error: sourceError,
        isLoading: sourceLoading,
    } = useCodeWorkflowSourceQuery({projectId}, {enabled: !!projectId});

    const updateCodeWorkflowSourceMutation = useUpdateCodeWorkflowSourceMutation({
        onSuccess: () => {
            queryClient.invalidateQueries({queryKey: ['codeWorkflowSource', {projectId}]});
            queryClient.invalidateQueries({queryKey: ProjectKeys.projects});

            invalidateWorkflowQueries?.();
        },
    });

    useEffect(() => {
        return useCopilotPostTurnRegistry.getState().register(Source.CODE_WORKFLOW, () => {
            void queryClient.invalidateQueries({queryKey: ['codeWorkflowSource', {projectId}]});
        });
    }, [projectId, queryClient]);

    return (
        <CodeWorkflowSourceEditor
            draftKey={keepUnsavedDraft ? getCodeWorkflowDraftKey(projectId) : undefined}
            error={sourceError}
            headerless={headerless}
            isLoading={sourceLoading}
            isSaving={updateCodeWorkflowSourceMutation.isPending}
            language={language}
            onCopilotClick={onCopilotClick}
            onSave={(content) => updateCodeWorkflowSourceMutation.mutateAsync({content, projectId})}
            onTestConfigurationClick={onTestConfigurationClick}
            source={sourceData?.codeWorkflowSource ?? undefined}
            testConfigurationDisabled={testConfigurationDisabled}
            workflowId={workflowId}
        />
    );
};

export default ProjectCodeWorkflowDetail;
