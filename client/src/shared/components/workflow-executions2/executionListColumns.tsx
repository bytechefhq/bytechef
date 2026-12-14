import Button from '@/components/Button/Button';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {type ListDataTableFeaturesType} from '@/shared/components/list2/ListDataTable';
import {LIST_ROW_NAME_BUTTON_CLASS_NAME} from '@/shared/components/list2/ListTable';
import WorkflowExecutionBadge from '@/shared/components/workflow-executions/WorkflowExecutionBadge';
import {createColumnHelper} from '@tanstack/react-table';
import {format} from 'date-fns';
import {ChevronDownIcon, ChevronRightIcon} from 'lucide-react';
import {type ReactNode} from 'react';

const DATE_FORMAT = 'MMM d, h:mm:ss a';

const FULL_DATE_FORMAT = "EEEE, MMM d, yyyy 'at' h:mm:ss a";

export interface ExecutionListItemI {
    context?: ReactNode;
    detail?: ReactNode;
    duration?: string;
    id: string;
    menu?: ReactNode;
    name?: string;
    onSelect: () => void;
    startDate?: Date;
    status: string;
    subRows?: ExecutionListItemI[];
    version?: string;
}

export interface ExecutionListColumnLabelsI {
    contextLabel: string;
    detailLabel: string;
    nameLabel?: string;
}

const columnHelper = createColumnHelper<ListDataTableFeaturesType, ExecutionListItemI>();

export const getExecutionListColumns = ({
    contextLabel,
    detailLabel,
    nameLabel = 'Workflow',
}: ExecutionListColumnLabelsI) =>
    columnHelper.columns([
        columnHelper.display({
            cell: ({row}) => {
                if (!row.getCanExpand()) {
                    return null;
                }

                const expanded = row.getIsExpanded();

                return (
                    <Button
                        aria-expanded={expanded}
                        aria-label={`${expanded ? 'Hide' : 'Show'} subflows of ${row.original.name}`}
                        icon={expanded ? <ChevronDownIcon /> : <ChevronRightIcon />}
                        onClick={row.getToggleExpandedHandler()}
                        size="iconXs"
                        variant="ghost"
                    />
                );
            },
            id: 'expand',
        }),
        columnHelper.accessor('status', {
            cell: (info) => <WorkflowExecutionBadge status={info.getValue()} />,
            header: 'Status',
        }),
        columnHelper.accessor('name', {
            cell: ({row}) => (
                <button
                    className={LIST_ROW_NAME_BUTTON_CLASS_NAME}
                    onClick={row.original.onSelect}
                    title={row.original.name}
                    type="button"
                >
                    {row.original.name || 'Unnamed workflow'}
                </button>
            ),
            header: nameLabel,
        }),
        columnHelper.accessor('context', {cell: (info) => info.getValue(), header: contextLabel}),
        columnHelper.accessor('detail', {cell: (info) => info.getValue(), header: detailLabel}),
        columnHelper.accessor('version', {cell: (info) => info.getValue(), header: 'Version'}),
        columnHelper.accessor('duration', {cell: (info) => info.getValue(), header: 'Duration'}),
        columnHelper.accessor('startDate', {
            cell: (info) => {
                const startDate = info.getValue();

                if (!startDate) {
                    return null;
                }

                return (
                    <Tooltip>
                        <TooltipTrigger asChild>
                            <time
                                className="text-sm whitespace-nowrap text-content-neutral-secondary tabular-nums"
                                dateTime={startDate.toISOString()}
                            >
                                {format(startDate, DATE_FORMAT)}
                            </time>
                        </TooltipTrigger>

                        <TooltipContent>{format(startDate, FULL_DATE_FORMAT)}</TooltipContent>
                    </Tooltip>
                );
            },
            header: 'Started',
            id: 'date',
        }),
        columnHelper.display({cell: ({row}) => row.original.menu, id: 'menu'}),
    ]);
