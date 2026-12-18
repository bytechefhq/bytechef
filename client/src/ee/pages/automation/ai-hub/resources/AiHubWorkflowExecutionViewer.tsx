import AiHubViewerMessage from '@/ee/pages/automation/ai-hub/AiHubViewerMessage';
import {AiHubResourceViewerProps} from '@/ee/pages/automation/ai-hub/resources/AiHubResourceViewerProps';
import WorkflowExecutionDetail from '@/pages/automation/workflow-executions/components/workflow-execution-sheet/WorkflowExecutionDetail';
import {ResponseError} from '@/shared/middleware/automation/workflow/execution';
import {useGetProjectWorkflowExecutionQuery} from '@/shared/queries/automation/workflowExecutions.queries';

const WORKFLOW_EXECUTION_NOT_FOUND_STATUSES = [400, 404];

const AiHubWorkflowExecutionViewer = ({resourceId}: AiHubResourceViewerProps) => {
    const workflowExecutionId = Number(resourceId);

    const {error, failureReason} = useGetProjectWorkflowExecutionQuery({id: workflowExecutionId, lazy: true});

    const loadError = failureReason ?? error;

    const isWorkflowExecutionMissing =
        loadError instanceof ResponseError && WORKFLOW_EXECUTION_NOT_FOUND_STATUSES.includes(loadError.response.status);

    if (isWorkflowExecutionMissing) {
        return <AiHubViewerMessage message="This workflow execution no longer exists. It may have been deleted." />;
    }

    return (
        <div className="flex size-full flex-col">
            <WorkflowExecutionDetail workflowExecutionId={workflowExecutionId} workflowExecutionKind="JOB" />
        </div>
    );
};

export default AiHubWorkflowExecutionViewer;
