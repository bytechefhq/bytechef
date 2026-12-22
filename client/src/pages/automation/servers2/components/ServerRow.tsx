import Switch from '@/components/Switch/Switch';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Skeleton} from '@/components/ui/skeleton';
import {LIST_ROW_DATA_ATTRIBUTE} from '@/shared/components/list2/listViewTransition';
import isCollapsibleRowClick, {
    ROW_INTERACTIVE_SELECTORS,
} from '@/shared/components/mcp-server/utils/isCollapsibleRowClick';
import {LIST_ROW_ARRIVED_CLASS_NAME} from '@/shared/hooks/useListArrival';
import {format} from 'date-fns';
import {AlertTriangleIcon} from 'lucide-react';
import {ReactNode} from 'react';
import {twMerge} from 'tailwind-merge';

import {SERVER_ROW_AREA_CLASS_NAMES, SERVER_ROW_GRID_CLASS_NAME} from './serverRowGrid';

const INTERACTIVE_SELECTORS = [
    ...ROW_INTERACTIVE_SELECTORS,
    '[role="dialog"]',
    '[role="menu"]',
    '[role="switch"]',
    'textarea',
];

const DATE_FORMAT = 'MMM d, yyyy';

const DATE_TIME_FORMAT = "MMM d, yyyy 'at' h:mm a";

interface ServerRowProps {
    arrived?: boolean;
    description?: string | null;
    enabled: boolean;
    enabledChangeDisabled?: boolean;
    enablePending?: boolean;
    id: string;
    lastModifiedDate?: Date | string | null;
    menu: ReactNode;
    name: string;
    nameAddon?: ReactNode;
    needsAttention?: boolean;
    onEnabledChange: (enabled: boolean) => void;
    onOpen: () => void;
    selected?: boolean;
    tags: ReactNode;
    toolCountLabel?: string;
    viewTransitionPrefix: string;
}

const ServerRow = ({
    arrived = false,
    description,
    enablePending = false,
    enabled,
    enabledChangeDisabled = false,
    id,
    lastModifiedDate,
    menu,
    name,
    nameAddon,
    needsAttention = false,
    onEnabledChange,
    onOpen,
    selected = false,
    tags,
    toolCountLabel,
    viewTransitionPrefix,
}: ServerRowProps) => {
    const date = lastModifiedDate ? new Date(lastModifiedDate) : undefined;

    const nameButton = (
        <button
            className={twMerge(
                'min-w-0 truncate rounded-sm text-left text-sm font-medium focus-visible:ring-2 focus-visible:ring-stroke-brand-focus focus-visible:outline-none',
                !enabled && 'text-content-neutral-secondary'
            )}
            onClick={onOpen}
            type="button"
        >
            {name}
        </button>
    );

    return (
        <li
            aria-current={selected ? 'true' : undefined}
            className="border-b border-stroke-neutral-secondary bg-background last:border-b-0"
            data-list-arrival={arrived || undefined}
            data-server-id={id}
            style={{viewTransitionName: `${viewTransitionPrefix}-${id}`}}
            {...{[LIST_ROW_DATA_ATTRIBUTE]: ''}}
        >
            <div
                className={twMerge(
                    SERVER_ROW_GRID_CLASS_NAME,
                    'min-h-12 cursor-pointer py-2 transition-colors hover:bg-surface-neutral-primary-hover @4xl/list2:py-1.5',
                    selected && 'bg-surface-neutral-primary-hover',
                    arrived && LIST_ROW_ARRIVED_CLASS_NAME
                )}
                onClick={(event) => {
                    if (isCollapsibleRowClick(event, INTERACTIVE_SELECTORS)) {
                        onOpen();
                    }
                }}
                role="presentation"
            >
                <div className={twMerge(SERVER_ROW_AREA_CLASS_NAMES.name, 'flex min-w-0 items-center gap-2')}>
                    {description ? (
                        <Tooltip>
                            <TooltipTrigger asChild>{nameButton}</TooltipTrigger>

                            <TooltipContent>{description}</TooltipContent>
                        </Tooltip>
                    ) : (
                        nameButton
                    )}

                    {nameAddon}
                </div>

                <div
                    className={twMerge(
                        SERVER_ROW_AREA_CLASS_NAMES.tools,
                        'flex items-center gap-1.5 text-sm tabular-nums',
                        needsAttention ? 'text-content-destructive-primary' : 'text-content-neutral-secondary'
                    )}
                >
                    {toolCountLabel === undefined ? (
                        <Skeleton className="h-4 w-14" data-testid="server-tool-count-skeleton" />
                    ) : (
                        <>
                            {needsAttention && <AlertTriangleIcon aria-hidden="true" className="size-3.5 flex-none" />}

                            <span className="truncate">{toolCountLabel}</span>

                            {needsAttention && <span className="sr-only">Needs attention</span>}
                        </>
                    )}
                </div>

                <div className={SERVER_ROW_AREA_CLASS_NAMES.tags} data-interactive>
                    {tags}
                </div>

                <div className={SERVER_ROW_AREA_CLASS_NAMES.date}>
                    {date ? (
                        <Tooltip>
                            <TooltipTrigger asChild>
                                <span
                                    className="cursor-default text-sm whitespace-nowrap text-content-neutral-secondary tabular-nums"
                                    data-interactive
                                >
                                    <span className="sr-only">Modified </span>

                                    {format(date, DATE_FORMAT)}
                                </span>
                            </TooltipTrigger>

                            <TooltipContent>{`Modified ${format(date, DATE_TIME_FORMAT)}`}</TooltipContent>
                        </Tooltip>
                    ) : (
                        <span className="text-sm text-content-neutral-secondary">—</span>
                    )}
                </div>

                <div className={SERVER_ROW_AREA_CLASS_NAMES.switch}>
                    <Switch
                        aria-label={`Enable ${name}`}
                        checked={enabled}
                        disabled={enablePending || enabledChangeDisabled}
                        onCheckedChange={onEnabledChange}
                    />
                </div>

                <div className={SERVER_ROW_AREA_CLASS_NAMES.menu}>{menu}</div>
            </div>
        </li>
    );
};

export default ServerRow;
