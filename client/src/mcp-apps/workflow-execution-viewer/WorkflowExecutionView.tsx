import {twMerge} from 'tailwind-merge';

import {formatDuration, getDurationMillis, getTimelineSpan, toEpochMillis} from './executionTiming';
import {TaskExecutionDataI, TriggerExecutionDataI, WorkflowExecutionDataI} from './extractWorkflowExecutionData';

interface WorkflowExecutionViewProps {
    data: WorkflowExecutionDataI;
}

interface StatusBadgeProps {
    status?: string;
}

interface JsonBlockProps {
    label: string;
    value: unknown;
}

interface TaskExecutionRowProps {
    jobEndMillis?: number;
    jobStartMillis?: number;
    taskExecution: TaskExecutionDataI;
}

const STATUS_CLASS_NAMES: Record<string, string> = {
    COMPLETED: 'border-stroke-brand-secondary text-content-success',
    FAILED: 'border-stroke-destructive-secondary text-content-destructive',
};

const TIMELINE_BAR_CLASS_NAMES: Record<string, string> = {
    COMPLETED: 'bg-content-success',
    FAILED: 'bg-content-destructive',
};

function StatusBadge({status}: StatusBadgeProps) {
    return (
        <span
            className={twMerge(
                'shrink-0 rounded-md border border-stroke-neutral-secondary px-2 py-0.5 text-xs text-content-neutral-secondary',
                status && STATUS_CLASS_NAMES[status]
            )}
        >
            {status || 'UNKNOWN'}
        </span>
    );
}

function toJsonText(value: unknown): string {
    if (typeof value === 'string') {
        return value;
    }

    return JSON.stringify(value, null, 2);
}

function JsonBlock({label, value}: JsonBlockProps) {
    if (value === undefined) {
        return null;
    }

    return (
        <div className="flex flex-col gap-1">
            <span className="text-xs font-medium text-content-neutral-secondary">{label}</span>

            <pre className="m-0 max-h-60 overflow-auto rounded-md bg-surface-neutral-secondary p-2 text-xs break-words whitespace-pre-wrap">
                {toJsonText(value)}
            </pre>
        </div>
    );
}

function ErrorMessage({error}: {error?: string}) {
    if (!error) {
        return null;
    }

    return (
        <p className="rounded-md border border-stroke-destructive-secondary bg-surface-destructive-secondary px-3 py-2 text-content-destructive">
            {error}
        </p>
    );
}

function TriggerExecutionRow({trigger}: {trigger: TriggerExecutionDataI}) {
    return (
        <details className="rounded-md border border-stroke-neutral-secondary">
            <summary className="flex cursor-pointer items-center justify-between gap-2 px-3 py-2">
                <span className="truncate">
                    <span className="font-medium">Trigger</span>

                    {trigger.type && <span className="text-content-neutral-secondary">{` · ${trigger.type}`}</span>}
                </span>

                <StatusBadge status={trigger.status} />
            </summary>

            <div className="flex flex-col gap-2 border-t border-stroke-neutral-secondary px-3 py-2">
                <ErrorMessage error={trigger.error} />

                <JsonBlock label="Output" value={trigger.output} />
            </div>
        </details>
    );
}

function TaskExecutionRow({jobEndMillis, jobStartMillis, taskExecution}: TaskExecutionRowProps) {
    const duration = formatDuration(
        taskExecution.executionTime ?? getDurationMillis(taskExecution.startDate, taskExecution.endDate)
    );

    const timelineSpan = getTimelineSpan(jobStartMillis, jobEndMillis, taskExecution.startDate, taskExecution.endDate);

    return (
        <li>
            <details className="rounded-md border border-stroke-neutral-secondary">
                <summary className="flex cursor-pointer flex-col gap-1 px-3 py-2">
                    <span className="flex items-center justify-between gap-2">
                        <span className="truncate">
                            <span className="font-medium">{taskExecution.name || 'Unnamed task'}</span>

                            {taskExecution.type && (
                                <span className="text-content-neutral-secondary">{` · ${taskExecution.type}`}</span>
                            )}
                        </span>

                        <span className="flex shrink-0 items-center gap-2">
                            {duration && <span className="text-xs text-content-neutral-secondary">{duration}</span>}

                            <StatusBadge status={taskExecution.status} />
                        </span>
                    </span>

                    {timelineSpan && (
                        <span
                            aria-label={`${taskExecution.name || 'Task'} timeline`}
                            className="relative block h-1.5 w-full rounded-full bg-surface-neutral-secondary"
                            role="img"
                        >
                            <span
                                className={twMerge(
                                    'absolute block h-full rounded-full bg-content-brand-primary',
                                    taskExecution.status && TIMELINE_BAR_CLASS_NAMES[taskExecution.status]
                                )}
                                style={{
                                    left: `${timelineSpan.offsetPercent}%`,
                                    width: `${timelineSpan.widthPercent}%`,
                                }}
                            />
                        </span>
                    )}
                </summary>

                <div className="flex flex-col gap-2 border-t border-stroke-neutral-secondary px-3 py-2">
                    <ErrorMessage error={taskExecution.error} />

                    <JsonBlock label="Input" value={taskExecution.input} />

                    <JsonBlock label="Output" value={taskExecution.output} />
                </div>
            </details>
        </li>
    );
}

export default function WorkflowExecutionView({data}: WorkflowExecutionViewProps) {
    const jobStartMillis = toEpochMillis(data.startDate);
    const jobEndMillis =
        toEpochMillis(data.endDate) ??
        Math.max(
            ...data.taskExecutions.map(
                (taskExecution) => toEpochMillis(taskExecution.endDate) ?? toEpochMillis(taskExecution.startDate) ?? 0
            ),
            jobStartMillis ?? 0
        );

    const duration = formatDuration(getDurationMillis(data.startDate, data.endDate));

    return (
        <div className="flex h-full flex-col gap-4 overflow-auto bg-surface-neutral-primary p-4 text-sm text-content-neutral-primary">
            <header className="flex flex-col gap-1">
                <div className="flex flex-wrap items-center gap-2">
                    <h1 className="text-base font-semibold">
                        {data.workflowLabel || `Workflow execution ${data.id ?? ''}`.trim()}
                    </h1>

                    <StatusBadge status={data.status} />
                </div>

                <div className="flex flex-wrap gap-x-4 gap-y-1 text-xs text-content-neutral-secondary">
                    {data.projectName && <span>{data.projectName}</span>}

                    {data.id !== undefined && <span>{`Execution #${data.id}`}</span>}

                    {jobStartMillis !== undefined && (
                        <span>{`Started ${new Date(jobStartMillis).toLocaleString()}`}</span>
                    )}

                    {duration && <span>{`Took ${duration}`}</span>}
                </div>
            </header>

            <ErrorMessage error={data.error} />

            {data.trigger && <TriggerExecutionRow trigger={data.trigger} />}

            <section aria-label="Tasks" className="flex flex-col gap-2">
                <h2 className="text-xs font-semibold text-content-neutral-secondary">{`Tasks (${data.taskExecutions.length})`}</h2>

                {data.taskExecutions.length > 0 ? (
                    <ol className="flex flex-col gap-2">
                        {data.taskExecutions.map((taskExecution, index) => (
                            <TaskExecutionRow
                                jobEndMillis={jobEndMillis}
                                jobStartMillis={jobStartMillis}
                                key={index}
                                taskExecution={taskExecution}
                            />
                        ))}
                    </ol>
                ) : (
                    <span className="text-content-neutral-secondary">No tasks ran.</span>
                )}
            </section>
        </div>
    );
}
