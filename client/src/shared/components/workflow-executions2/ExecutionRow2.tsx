import Button from '@/components/Button/Button';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {
    LIST_ROW_CLASS_NAME,
    LIST_ROW_CONTENT_CLASS_NAME,
    LIST_ROW_HOVER_CLASS_NAME,
    LIST_ROW_NAME_BUTTON_CLASS_NAME,
} from '@/shared/components/list2/ListTable';
import isCollapsibleRowClick from '@/shared/components/mcp-server/utils/isCollapsibleRowClick';
import WorkflowExecutionBadge from '@/shared/components/workflow-executions/WorkflowExecutionBadge';
import {format} from 'date-fns';
import {ChevronDownIcon, ChevronRightIcon} from 'lucide-react';
import {type ReactNode} from 'react';
import {twMerge} from 'tailwind-merge';

import {EXECUTION_ROW_AREA_CLASS_NAMES, EXECUTION_ROW_GRID_CLASS_NAME} from './executionRowGrid';

const DATE_FORMAT = 'MMM d, h:mm:ss a';

const FULL_DATE_FORMAT = "EEEE, MMM d, yyyy 'at' h:mm:ss a";

export interface ExecutionRow2Props {
    children?: ReactNode;
    context?: ReactNode;
    detail?: ReactNode;
    duration?: string;
    expanded?: boolean;
    menu?: ReactNode;
    name?: string;
    onSelect: () => void;
    onToggleExpand?: () => void;
    startDate?: Date;
    status: string;
    version?: string;
}

const ExecutionRow2 = ({
    children,
    context,
    detail,
    duration,
    expanded = false,
    menu,
    name,
    onSelect,
    onToggleExpand,
    startDate,
    status,
    version,
}: ExecutionRow2Props) => (
    <li className={LIST_ROW_CLASS_NAME}>
        <div
            className={twMerge(EXECUTION_ROW_GRID_CLASS_NAME, LIST_ROW_CONTENT_CLASS_NAME, LIST_ROW_HOVER_CLASS_NAME)}
            onClick={(event) => {
                if (isCollapsibleRowClick(event)) {
                    onSelect();
                }
            }}
            role="presentation"
        >
            <div className={EXECUTION_ROW_AREA_CLASS_NAMES.expand}>
                {onToggleExpand && (
                    <Button
                        aria-expanded={expanded}
                        aria-label={expanded ? `Hide subflows of ${name}` : `Show subflows of ${name}`}
                        icon={expanded ? <ChevronDownIcon /> : <ChevronRightIcon />}
                        onClick={onToggleExpand}
                        size="iconXs"
                        variant="ghost"
                    />
                )}
            </div>

            <div className={EXECUTION_ROW_AREA_CLASS_NAMES.status}>
                <WorkflowExecutionBadge status={status} />
            </div>

            <div className={EXECUTION_ROW_AREA_CLASS_NAMES.name}>
                <button className={LIST_ROW_NAME_BUTTON_CLASS_NAME} onClick={onSelect} title={name} type="button">
                    {name || 'Unnamed workflow'}
                </button>
            </div>

            <div className={EXECUTION_ROW_AREA_CLASS_NAMES.context}>{context}</div>

            <div className={EXECUTION_ROW_AREA_CLASS_NAMES.detail}>{detail}</div>

            <div className={EXECUTION_ROW_AREA_CLASS_NAMES.version}>{version}</div>

            <div className={EXECUTION_ROW_AREA_CLASS_NAMES.duration}>{duration}</div>

            <div className={EXECUTION_ROW_AREA_CLASS_NAMES.date}>
                {startDate && (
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
                )}
            </div>

            <div className={EXECUTION_ROW_AREA_CLASS_NAMES.menu}>{menu}</div>
        </div>

        {expanded && children && (
            <ul
                aria-label={`Subflows of ${name}`}
                className="ml-6 border-t border-l border-stroke-neutral-secondary bg-surface-neutral-secondary/40"
            >
                {children}
            </ul>
        )}
    </li>
);

export default ExecutionRow2;
