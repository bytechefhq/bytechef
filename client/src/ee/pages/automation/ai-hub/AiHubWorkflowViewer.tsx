import AiHubOpenInFullViewLink from '@/ee/pages/automation/ai-hub/AiHubOpenInFullViewLink';
import AiHubViewerLoading from '@/ee/pages/automation/ai-hub/AiHubViewerLoading';
import AiHubViewerMessage from '@/ee/pages/automation/ai-hub/AiHubViewerMessage';
import EmbeddableWorkflowEditor from '@/pages/platform/workflow-editor/EmbeddableWorkflowEditor';
import {ResponseError} from '@/shared/middleware/automation/configuration';
import {useGetProjectWorkflowQuery} from '@/shared/queries/automation/projectWorkflows.queries';

interface AiHubWorkflowViewerProps {
    projectId: string;
    projectWorkflowId: number;
}

const WORKFLOW_NOT_FOUND_STATUSES = [400, 404];

const isWorkflowNotFoundError = (error: Error | null): boolean =>
    error instanceof ResponseError && WORKFLOW_NOT_FOUND_STATUSES.includes(error.response.status);

const AiHubWorkflowViewer = ({projectId, projectWorkflowId}: AiHubWorkflowViewerProps) => {
    const hasWorkflowReference = projectWorkflowId > 0;

    const {data: workflow, error: workflowError} = useGetProjectWorkflowQuery(
        +projectId,
        projectWorkflowId,
        hasWorkflowReference,
        undefined,
        {refetchOnWindowFocus: false, retry: false}
    );

    const isWorkflowMissing =
        workflowError != null && (workflow === undefined || isWorkflowNotFoundError(workflowError));

    return (
        <div className="flex size-full flex-col">
            {!hasWorkflowReference && <AiHubViewerMessage message="Workflow reference unavailable." />}

            {hasWorkflowReference && isWorkflowMissing && (
                <AiHubViewerMessage message="This workflow no longer exists. It may have been deleted." />
            )}

            {hasWorkflowReference && !isWorkflowMissing && workflow === undefined && (
                <AiHubViewerLoading label="Loading workflow..." />
            )}

            {hasWorkflowReference && !isWorkflowMissing && workflow !== undefined && (
                <EmbeddableWorkflowEditor
                    headerTrailingAction={
                        <AiHubOpenInFullViewLink
                            to={`/automation/projects/${projectId}/project-workflows/${projectWorkflowId}`}
                        />
                    }
                    key={`${projectId}-${projectWorkflowId}`}
                    projectId={+projectId}
                    projectWorkflowId={projectWorkflowId}
                />
            )}
        </div>
    );
};

export default AiHubWorkflowViewer;
