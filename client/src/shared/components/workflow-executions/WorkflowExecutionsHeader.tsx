import Badge from '@/components/Badge/Badge';
import {
    formatExecutionDuration,
    useExecutionDuration,
} from '@/shared/components/workflow-executions/hooks/useExecutionDuration';
import {countTaskExecutions} from '@/shared/components/workflow-executions/util/countTaskExecutions';
import {getWorkflowStatusType} from '@/shared/components/workflow-executions/util/workflowExecution-utils';
import {Job, TriggerExecution} from '@/shared/middleware/platform/workflow/execution';
import {CheckIcon, ClockIcon, LoaderCircleIcon} from 'lucide-react';
import {ReactNode} from 'react';

interface WorkflowExecutionsHeaderProps {
    actions?: ReactNode;
    job?: Job;
    taskExecutionCount?: number;
    triggerExecution?: TriggerExecution;
}

const WorkflowExecutionsHeader = ({
    actions,
    job,
    taskExecutionCount,
    triggerExecution,
}: WorkflowExecutionsHeaderProps) => {
    const workflowStatus = getWorkflowStatusType(job, triggerExecution);

    const duration = useExecutionDuration({
        endDate: job?.endDate,
        running: workflowStatus === 'running',
        startDate: job?.startDate,
    });

    const taskExecutionsCount = taskExecutionCount ?? countTaskExecutions(job?.taskExecutions || []);

    return (
        <header className="flex w-full items-center gap-x-3 px-3 py-3">
            <div className="flex items-center gap-x-2">
                <span className="text-base font-bold uppercase">
                    {workflowStatus === 'completed' && (
                        <Badge
                            className="border-transparent"
                            icon={<CheckIcon className="size-5 text-success" />}
                            label="DONE"
                            styleType="success-outline"
                            weight="semibold"
                        />
                    )}

                    {workflowStatus === 'running' && (
                        <Badge
                            className="border-transparent"
                            icon={<LoaderCircleIcon className="size-5 animate-spin" />}
                            label="Running"
                            styleType="primary-outline"
                            weight="semibold"
                        />
                    )}

                    {workflowStatus === 'stopped' && (
                        <Badge
                            className="border-transparent"
                            label="Workflow stopped"
                            styleType="secondary-outline"
                            weight="semibold"
                        />
                    )}

                    {workflowStatus === 'waiting' && (
                        <Badge
                            className="border-transparent"
                            icon={<ClockIcon className="size-5" />}
                            label="Waiting"
                            styleType="secondary-outline"
                            weight="semibold"
                        />
                    )}

                    {workflowStatus === 'paymentRequired' && (
                        <Badge label="Payment required" styleType="destructive-outline" weight="semibold" />
                    )}

                    {workflowStatus === 'failed' && (
                        <Badge label="Workflow failed" styleType="destructive-filled" weight="semibold" />
                    )}
                </span>
            </div>

            <div className="flex justify-between gap-x-2 text-xs">
                <span>
                    {job?.startDate &&
                        `${job?.startDate?.toLocaleDateString()} ${job?.startDate?.toLocaleTimeString()}`}
                </span>

                <span>Duration: {formatExecutionDuration(duration)}</span>

                <span>{`${taskExecutionsCount} task${taskExecutionsCount > 1 ? 's' : ''} executed`}</span>
            </div>

            {actions && <div className="ml-auto flex items-center">{actions}</div>}
        </header>
    );
};

export default WorkflowExecutionsHeader;
