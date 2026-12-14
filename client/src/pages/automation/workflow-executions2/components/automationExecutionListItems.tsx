import WorkflowExecutionSourceCell from '@/pages/automation/workflow-executions/components/WorkflowExecutionSourceCell';
import WorkflowExecutionsDropdownMenu from '@/pages/automation/workflow-executions/components/WorkflowExecutionsDropdownMenu';
import {
    MAX_SUBFLOW_DEPTH,
    getProjectVersion,
    getSubflowChildJobs,
    wrapChildJob,
} from '@/pages/automation/workflow-executions/utils/workflowExecutionsTable';
import {type ExecutionListItemI} from '@/shared/components/workflow-executions2/executionListColumns';
import formatExecutionDuration from '@/shared/components/workflow-executions2/formatExecutionDuration';
import {WorkflowExecution} from '@/shared/middleware/automation/workflow/execution';

interface GetAutomationExecutionListItemsProps {
    depth?: number;
    executions: WorkflowExecution[];
    onSelect: (execution: WorkflowExecution) => void;
    seenJobIds?: Set<string>;
    showSource: boolean;
}

export const getAutomationExecutionListItems = ({
    depth = 0,
    executions,
    onSelect,
    seenJobIds = new Set(),
    showSource,
}: GetAutomationExecutionListItemsProps): ExecutionListItemI[] =>
    executions.map((execution, index) => {
        const jobId = execution.job?.id;

        const nextSeenJobIds = jobId != null ? new Set(seenJobIds).add(jobId) : seenJobIds;

        const childJobs =
            execution.job && depth < MAX_SUBFLOW_DEPTH
                ? getSubflowChildJobs({job: execution.job, seenJobIds: nextSeenJobIds})
                : [];

        const timedExecution = execution.job ?? execution.triggerExecution;

        const projectVersion = getProjectVersion(execution);

        return {
            context: execution.project?.name,
            detail: showSource ? (
                <WorkflowExecutionSourceCell execution={execution} />
            ) : (
                execution.sourceName || execution.projectDeployment?.name
            ),
            duration: formatExecutionDuration(timedExecution),
            id: jobId ?? `trigger_${execution.triggerExecution?.id ?? index}`,
            menu: <WorkflowExecutionsDropdownMenu execution={execution} />,
            name: execution.job?.label || execution.workflow?.label,
            onSelect: () => onSelect(execution),
            startDate: timedExecution?.startDate,
            status: timedExecution?.status || '',
            subRows:
                childJobs.length > 0
                    ? getAutomationExecutionListItems({
                          depth: depth + 1,
                          executions: childJobs.map((childJob) => wrapChildJob(childJob, execution)),
                          onSelect,
                          seenJobIds: nextSeenJobIds,
                          showSource,
                      })
                    : undefined,
            version: projectVersion != null ? `V${projectVersion}` : undefined,
        };
    });
