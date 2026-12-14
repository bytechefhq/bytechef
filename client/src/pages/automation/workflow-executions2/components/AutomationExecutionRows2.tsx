import WorkflowExecutionSourceCell from '@/pages/automation/workflow-executions/components/WorkflowExecutionSourceCell';
import WorkflowExecutionsDropdownMenu from '@/pages/automation/workflow-executions/components/WorkflowExecutionsDropdownMenu';
import {
    MAX_SUBFLOW_DEPTH,
    getProjectVersion,
    getSubflowChildJobs,
    wrapChildJob,
} from '@/pages/automation/workflow-executions/utils/workflowExecutionsTable';
import ExecutionRow2 from '@/shared/components/workflow-executions2/ExecutionRow2';
import formatExecutionDuration from '@/shared/components/workflow-executions2/formatExecutionDuration';
import {WorkflowExecution} from '@/shared/middleware/automation/workflow/execution';

interface AutomationExecutionRows2Props {
    depth?: number;
    executions: WorkflowExecution[];
    expandedJobIds: Set<string>;
    onSelect: (execution: WorkflowExecution) => void;
    onToggleExpand: (jobId: string) => void;
    seenJobIds?: Set<string>;
    showSource: boolean;
}

const AutomationExecutionRows2 = ({
    depth = 0,
    executions,
    expandedJobIds,
    onSelect,
    onToggleExpand,
    seenJobIds = new Set(),
    showSource,
}: AutomationExecutionRows2Props) => (
    <>
        {executions.map((execution, index) => {
            const jobId = execution.job?.id;

            const nextSeenJobIds = jobId != null ? new Set(seenJobIds).add(jobId) : seenJobIds;

            const childJobs = execution.job
                ? getSubflowChildJobs({job: execution.job, seenJobIds: nextSeenJobIds})
                : [];

            const expandable = jobId != null && depth < MAX_SUBFLOW_DEPTH && childJobs.length > 0;

            const timedExecution = execution.job ?? execution.triggerExecution;

            const projectVersion = getProjectVersion(execution);

            return (
                <ExecutionRow2
                    context={execution.project?.name}
                    detail={
                        showSource ? (
                            <WorkflowExecutionSourceCell execution={execution} />
                        ) : (
                            execution.sourceName || execution.projectDeployment?.name
                        )
                    }
                    duration={formatExecutionDuration(timedExecution)}
                    expanded={jobId != null && expandedJobIds.has(jobId)}
                    key={jobId ?? `trigger_${execution.triggerExecution?.id ?? index}`}
                    menu={<WorkflowExecutionsDropdownMenu execution={execution} />}
                    name={execution.job?.label || execution.workflow?.label}
                    onSelect={() => onSelect(execution)}
                    onToggleExpand={expandable ? () => onToggleExpand(jobId) : undefined}
                    startDate={timedExecution?.startDate}
                    status={timedExecution?.status || ''}
                    version={projectVersion != null ? `V${projectVersion}` : undefined}
                >
                    {expandable && (
                        <AutomationExecutionRows2
                            depth={depth + 1}
                            executions={childJobs.map((childJob) => wrapChildJob(childJob, execution))}
                            expandedJobIds={expandedJobIds}
                            onSelect={onSelect}
                            onToggleExpand={onToggleExpand}
                            seenJobIds={nextSeenJobIds}
                            showSource={showSource}
                        />
                    )}
                </ExecutionRow2>
            );
        })}
    </>
);

export default AutomationExecutionRows2;
