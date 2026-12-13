import LazyLoadSVG from '@/components/LazyLoadSVG/LazyLoadSVG';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Collapsible} from '@/components/ui/collapsible';
import ListItemExpandButton from '@/shared/components/ListItemExpandButton';
import isCollapsibleRowClick, {
    ROW_INTERACTIVE_SELECTORS,
} from '@/shared/components/mcp-server/utils/isCollapsibleRowClick';
import {LIST_ROW_ARRIVED_CLASS_NAME} from '@/shared/hooks/useListArrival';
import {format} from 'date-fns';
import {ComponentIcon} from 'lucide-react';
import {type ReactNode} from 'react';
import {twMerge} from 'tailwind-merge';

import {CONNECTION_ROW_AREA_CLASS_NAMES, CONNECTION_ROW_GRID_CLASS_NAME} from './connectionRowGrid';

const INTERACTIVE_SELECTORS = [...ROW_INTERACTIVE_SELECTORS, '[role="menu"]', 'textarea', '[role="dialog"]'];

const CREATED_DATE_FORMAT = 'MMM d, yyyy';

const CREATED_DATE_TIME_FORMAT = "MMM d, yyyy 'at' h:mm a";

interface ConnectionRowFrameProps {
    arrived?: boolean;
    children: ReactNode;
    connectionId?: number;
    details: ReactNode;
    dialogs: ReactNode;
    expandLabel: string;
    isExpandable: boolean;
    onOpenChange: (open: boolean) => void;
    open: boolean;
}

const ConnectionRowFrame = ({
    arrived = false,
    children,
    connectionId,
    details,
    dialogs,
    expandLabel,
    isExpandable,
    onOpenChange,
    open,
}: ConnectionRowFrameProps) => (
    <li
        className="border-b border-stroke-neutral-secondary bg-background last:border-b-0"
        data-connection-row
        data-list-arrival={arrived || undefined}
        style={{viewTransitionName: `connection-${connectionId}`}}
    >
        <Collapsible onOpenChange={onOpenChange} open={open}>
            <div
                className={twMerge(
                    'group/list-row transition-colors',
                    open && isExpandable
                        ? 'bg-surface-neutral-secondary/20 dark:bg-surface-neutral-secondary/15'
                        : 'hover:bg-surface-neutral-primary-hover',
                    arrived && LIST_ROW_ARRIVED_CLASS_NAME
                )}
            >
                <div
                    className={twMerge(
                        CONNECTION_ROW_GRID_CLASS_NAME,
                        'min-h-12 py-2 @4xl/connections:py-1.5',
                        isExpandable && 'cursor-pointer'
                    )}
                    onClick={
                        isExpandable
                            ? (event) => {
                                  if (isCollapsibleRowClick(event, INTERACTIVE_SELECTORS)) {
                                      onOpenChange(!open);
                                  }
                              }
                            : undefined
                    }
                    role="presentation"
                >
                    <div className={CONNECTION_ROW_AREA_CLASS_NAMES.expand}>
                        {isExpandable && <ListItemExpandButton className="mr-0" label={expandLabel} />}
                    </div>

                    {children}
                </div>

                {details}
            </div>
        </Collapsible>

        {dialogs}
    </li>
);

interface ConnectionRowComponentIconProps {
    componentIcon?: string;
    componentTitle: string;
    nested?: boolean;
}

export const ConnectionRowComponentIcon = ({
    componentIcon,
    componentTitle,
    nested,
}: ConnectionRowComponentIconProps) => {
    if (nested) {
        return <span aria-hidden="true" className="size-5 flex-none" />;
    }

    return (
        <Tooltip>
            <TooltipTrigger asChild>
                <span aria-label={componentTitle} className="flex-none" role="img">
                    {componentIcon ? (
                        <LazyLoadSVG
                            className="size-5"
                            preloader={<ComponentIcon className="size-5" />}
                            src={componentIcon}
                        />
                    ) : (
                        <ComponentIcon className="size-5" />
                    )}
                </span>
            </TooltipTrigger>

            <TooltipContent>{componentTitle}</TooltipContent>
        </Tooltip>
    );
};

interface ConnectionCreatedDateCellProps {
    createdBy?: string;
    createdDate?: Date;
}

export const ConnectionCreatedDateCell = ({createdBy, createdDate}: ConnectionCreatedDateCellProps) => (
    <div className={CONNECTION_ROW_AREA_CLASS_NAMES.date}>
        {createdDate && (
            <Tooltip>
                <TooltipTrigger asChild>
                    <span
                        className="cursor-default text-sm whitespace-nowrap text-content-neutral-secondary tabular-nums"
                        data-interactive
                    >
                        <span className="sr-only">Created </span>

                        {format(createdDate, CREATED_DATE_FORMAT)}
                    </span>
                </TooltipTrigger>

                <TooltipContent>
                    {`Created ${format(createdDate, CREATED_DATE_TIME_FORMAT)}`}

                    {createdBy && ` by ${createdBy}`}
                </TooltipContent>
            </Tooltip>
        )}
    </div>
);

export default ConnectionRowFrame;
