import Button from '@/components/Button/Button';
import {Table, TableBody, TableCell, TableHead, TableHeader, TableRow} from '@/components/ui/table';
import WorkflowExecutionBadge from '@/shared/components/workflow-executions/WorkflowExecutionBadge';
import {
    EXECUTIONS_TABLE_CELL_CLASS_NAME,
    EXECUTIONS_TABLE_HEADER_CLASS_NAME,
    EXECUTIONS_TABLE_HEAD_CLASS_NAME,
    EXECUTIONS_TABLE_ROW_CLASS_NAME,
    EXECUTIONS_TABLE_STRIPED_ROW_CLASS_NAME,
    PINNED_CELL_CLASS_NAME,
    PINNED_HEAD_CLASS_NAME,
    PINNED_STRIPED_CELL_CLASS_NAME,
} from '@/shared/components/workflow-executions/workflowExecutionsTableClassNames';
import {WorkflowExecution} from '@/shared/middleware/automation/workflow/execution';
import {ChevronDownIcon, ChevronRightIcon} from 'lucide-react';
import {Fragment, ReactNode} from 'react';
import {twMerge} from 'tailwind-merge';

import {useWorkflowExecutionsTable} from '../hooks/useWorkflowExecutionsTable';
import {
    MAX_SUBFLOW_DEPTH,
    formatDateTime,
    getProjectVersion,
    getSubflowChildJobs,
    hasExpandedSubflow,
    wrapChildJob,
} from '../utils/workflowExecutionsTable';
import WorkflowExecutionSourceCell from './WorkflowExecutionSourceCell';
import WorkflowExecutionsDropdownMenu from './WorkflowExecutionsDropdownMenu';

interface ExecutionColumnI {
    anySourceOnly?: boolean;
    singleSourceOnly?: boolean;
    cell: (execution: WorkflowExecution) => ReactNode;
    cellClassName?: string;
    header: (depth: number, deploymentHeader: string) => ReactNode;
    headerClassName?: string;
    id: string;
    pinned?: boolean;
}

const getTimedExecution = (execution: WorkflowExecution) => execution.job ?? execution.triggerExecution;

const columns: ExecutionColumnI[] = [
    {
        cell: (execution) => (
            <WorkflowExecutionBadge status={execution.job?.status || execution.triggerExecution?.status || ''} />
        ),
        header: () => 'Status',
        id: 'status',
    },
    {
        cell: (execution) => execution.job?.label || execution.workflow?.label,
        header: (depth) => (depth > 0 ? 'Subflow' : 'Workflow'),
        id: 'workflow',
    },
    {
        anySourceOnly: true,
        cell: (execution) => <WorkflowExecutionSourceCell execution={execution} />,
        cellClassName: 'max-w-48',
        header: () => 'Source',
        id: 'source',
    },
    {
        cell: (execution) => execution.project?.name,
        cellClassName: 'max-w-40 truncate',
        header: () => 'Project',
        id: 'project',
    },
    {
        cell: (execution) => execution.sourceName || execution.projectDeployment?.name,
        cellClassName: 'max-w-48 truncate',
        header: (depth, deploymentHeader) => deploymentHeader,
        id: 'deployment',
        singleSourceOnly: true,
    },
    {
        cell: (execution) => {
            const projectVersion = getProjectVersion(execution);

            return projectVersion != null ? `V${projectVersion}` : '';
        },
        header: () => 'Version',
        id: 'version',
    },
    {
        cell: (execution) => {
            const timedExecution = getTimedExecution(execution);

            const startDate = timedExecution?.startDate?.getTime();
            const endDate = timedExecution?.endDate?.getTime();

            if (startDate && endDate && endDate >= startDate) {
                return `${Math.round(endDate - startDate)}ms`;
            }
        },
        header: () => 'Duration',
        id: 'duration',
    },
    {
        cell: (execution) => {
            const startDate = execution.job?.startDate || execution.triggerExecution?.startDate;

            return startDate ? formatDateTime(startDate) : null;
        },
        header: () => 'Start date',
        id: 'startDate',
    },
    {
        cell: (execution) => {
            const endDate = getTimedExecution(execution)?.endDate;

            return endDate ? formatDateTime(endDate) : null;
        },
        header: () => 'End date',
        id: 'endDate',
    },
    {
        cell: (execution) => <WorkflowExecutionsDropdownMenu execution={execution} />,
        cellClassName: 'text-center',
        header: () => <span className="sr-only">Actions</span>,
        headerClassName: 'text-center',
        id: 'actions',
        pinned: true,
    },
];

const getColumns = (showSourceIcon: boolean) =>
    columns.filter((column) => (showSourceIcon ? !column.singleSourceOnly : !column.anySourceOnly));

interface ExecutionTableHeaderProps {
    className?: string;
    deploymentHeader: string;
    depth?: number;
    showSourceIcon: boolean;
}

const ExecutionTableHeader = ({className, deploymentHeader, depth = 0, showSourceIcon}: ExecutionTableHeaderProps) => (
    <TableHeader className={twMerge(EXECUTIONS_TABLE_HEADER_CLASS_NAME, className)}>
        <TableRow>
            <TableHead className="w-9" />

            {getColumns(showSourceIcon).map((column) => (
                <TableHead
                    className={twMerge(
                        'w-4',
                        EXECUTIONS_TABLE_HEAD_CLASS_NAME,
                        column.pinned && PINNED_HEAD_CLASS_NAME,
                        column.headerClassName
                    )}
                    key={column.id}
                >
                    {column.header(depth, deploymentHeader)}
                </TableHead>
            ))}
        </TableRow>
    </TableHeader>
);

interface ExecutionRowsProps {
    deploymentHeader: string;
    depth: number;
    executions: WorkflowExecution[];
    expandedJobIds: Set<string>;
    onRowClick: (execution: WorkflowExecution) => void;
    onToggleExpand: (jobId: string) => void;
    seenJobIds: Set<string>;
    showSourceIcon: boolean;
}

const ExecutionRows = ({
    deploymentHeader,
    depth,
    executions,
    expandedJobIds,
    onRowClick,
    onToggleExpand,
    seenJobIds,
    showSourceIcon,
}: ExecutionRowsProps) => (
    <>
        {executions.map((execution, index) => {
            const jobId = execution.job?.id;

            const nextSeenJobIds = jobId != null ? new Set(seenJobIds).add(jobId) : seenJobIds;

            const childJobs = execution.job
                ? getSubflowChildJobs({job: execution.job, seenJobIds: nextSeenJobIds})
                : [];

            const expandable = depth < MAX_SUBFLOW_DEPTH && childJobs.length > 0;
            const expanded = jobId != null && expandedJobIds.has(jobId);

            const rowKey = jobId ?? `trigger_${execution.triggerExecution?.id ?? index}`;

            const isDeepestExpandedSubflow =
                expandable &&
                expanded &&
                !hasExpandedSubflow({childJobs, depth: depth + 1, expandedJobIds, seenJobIds: nextSeenJobIds});

            return (
                <Fragment key={`${depth}_${rowKey}`}>
                    <TableRow
                        className={twMerge(
                            EXECUTIONS_TABLE_ROW_CLASS_NAME,
                            !expandable && EXECUTIONS_TABLE_STRIPED_ROW_CLASS_NAME,
                            depth > 0 && 'border-b border-stroke-neutral-secondary',
                            expandable && 'border-b-0'
                        )}
                        onClick={() => onRowClick(execution)}
                    >
                        <TableCell className="w-9">
                            {expandable && (
                                <Button
                                    className={twMerge(
                                        expanded
                                            ? 'border-stroke-brand-secondary bg-surface-brand-secondary text-content-brand-primary'
                                            : 'border-stroke-neutral-secondary bg-surface-neutral-primary text-content-neutral-primary'
                                    )}
                                    icon={expanded ? <ChevronDownIcon /> : <ChevronRightIcon />}
                                    onClick={(event) => {
                                        event.stopPropagation();

                                        if (jobId != null) {
                                            onToggleExpand(jobId);
                                        }
                                    }}
                                    size="iconXxs"
                                    variant="outline"
                                />
                            )}
                        </TableCell>

                        {getColumns(showSourceIcon).map((column) => (
                            <TableCell
                                className={twMerge(
                                    EXECUTIONS_TABLE_CELL_CLASS_NAME,
                                    column.pinned && PINNED_CELL_CLASS_NAME,
                                    column.pinned && !expandable && PINNED_STRIPED_CELL_CLASS_NAME,
                                    column.cellClassName
                                )}
                                key={column.id}
                            >
                                {column.cell(execution)}
                            </TableCell>
                        ))}
                    </TableRow>

                    {expandable && expanded && (
                        <TableRow className="border-0 even:bg-surface-neutral-primary">
                            <TableCell className="py-0 pr-0 pl-9" colSpan={getColumns(showSourceIcon).length + 1}>
                                <Table
                                    className={twMerge(
                                        'border border-stroke-brand-secondary',
                                        depth > 0 && 'border-r-0 border-b-0'
                                    )}
                                >
                                    <ExecutionTableHeader
                                        className={twMerge(
                                            'border-stroke-brand-secondary text-content-neutral-secondary',
                                            isDeepestExpandedSubflow && 'text-content-brand-primary',
                                            expanded && 'border-r-0'
                                        )}
                                        deploymentHeader={deploymentHeader}
                                        depth={depth + 1}
                                        showSourceIcon={showSourceIcon}
                                    />

                                    <TableBody>
                                        <ExecutionRows
                                            deploymentHeader={deploymentHeader}
                                            depth={depth + 1}
                                            executions={childJobs.map((childJob) => wrapChildJob(childJob, execution))}
                                            expandedJobIds={expandedJobIds}
                                            onRowClick={onRowClick}
                                            onToggleExpand={onToggleExpand}
                                            seenJobIds={nextSeenJobIds}
                                            showSourceIcon={showSourceIcon}
                                        />
                                    </TableBody>
                                </Table>
                            </TableCell>
                        </TableRow>
                    )}
                </Fragment>
            );
        })}
    </>
);

interface WorkflowExecutionsTableProps {
    className?: string;
    deploymentHeader?: string;
    showSourceIcon?: boolean;
    workflowExecutions: WorkflowExecution[];
}

const WorkflowExecutionsTable = ({
    className,
    deploymentHeader = 'Deployment',
    showSourceIcon = false,
    workflowExecutions,
}: WorkflowExecutionsTableProps) => {
    const {expandedJobIds, handleRowClick, handleToggleExpand} = useWorkflowExecutionsTable();

    return (
        <div
            className={twMerge('w-full self-start p-4 pt-0 3xl:mx-auto 3xl:w-full', className)}
            data-testid="workflow-executions-table"
        >
            <Table>
                <ExecutionTableHeader deploymentHeader={deploymentHeader} showSourceIcon={showSourceIcon} />

                <TableBody>
                    <ExecutionRows
                        deploymentHeader={deploymentHeader}
                        depth={0}
                        executions={workflowExecutions}
                        expandedJobIds={expandedJobIds}
                        onRowClick={handleRowClick}
                        onToggleExpand={handleToggleExpand}
                        seenJobIds={new Set()}
                        showSourceIcon={showSourceIcon}
                    />
                </TableBody>
            </Table>
        </div>
    );
};

export default WorkflowExecutionsTable;
