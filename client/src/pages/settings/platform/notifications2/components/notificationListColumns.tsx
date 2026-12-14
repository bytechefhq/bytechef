import Badge from '@/components/Badge/Badge';
import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import ListColumnSortButton, {LIST_COLUMN_HEADER_TEXT_CLASS_NAME} from '@/shared/components/list2/ListColumnSortButton';
import {type ListDataTableFeaturesType} from '@/shared/components/list2/ListDataTable';
import {LIST_ROW_NAME_BUTTON_CLASS_NAME} from '@/shared/components/list2/ListTable';
import {type ListSortI} from '@/shared/components/list2/listSort';
import {Notification, NotificationEventTypeEnum} from '@/shared/middleware/platform/notification';
import {createColumnHelper} from '@tanstack/react-table';
import {format} from 'date-fns';
import {EditIcon, EllipsisVerticalIcon, Trash2Icon} from 'lucide-react';

import {
    DEFAULT_NOTIFICATION_SORT_DIRECTIONS,
    NOTIFICATION_SORT_KEY_LABELS,
    NOTIFICATION_TYPE_LABELS,
    type NotificationSortKeyType,
    getNotificationSortDirectionLabel,
} from './notificationRowGrid';

const DATE_FORMAT = 'MMM d, yyyy';

const DATE_TIME_FORMAT = "MMM d, yyyy 'at' h:mm a";

const VISIBLE_EVENT_COUNT = 2;

export interface NotificationListColumnsPropsI {
    onColumnSortClick?: (key: NotificationSortKeyType) => void;
    onDeleteClick: (notification: Notification) => void;
    onEditClick: (notification: Notification) => void;
    sort?: ListSortI<NotificationSortKeyType>;
}

const columnHelper = createColumnHelper<ListDataTableFeaturesType, Notification>();

const getEventTypes = (notification: Notification) =>
    (notification.notificationEvents ?? [])
        .map((notificationEvent) => notificationEvent.type)
        .filter((eventType): eventType is NotificationEventTypeEnum => !!eventType);

export const getNotificationListColumns = ({
    onColumnSortClick,
    onDeleteClick,
    onEditClick,
    sort,
}: NotificationListColumnsPropsI) => {
    const renderSortableHeader = (key: NotificationSortKeyType) => {
        const label = NOTIFICATION_SORT_KEY_LABELS[key];

        if (!onColumnSortClick || !sort) {
            return <span className={LIST_COLUMN_HEADER_TEXT_CLASS_NAME}>{label}</span>;
        }

        return (
            <ListColumnSortButton<NotificationSortKeyType>
                defaultDirection={DEFAULT_NOTIFICATION_SORT_DIRECTIONS[key]}
                directionLabel={getNotificationSortDirectionLabel}
                label={label}
                onSortClick={onColumnSortClick}
                sort={sort}
                sortKey={key}
            />
        );
    };

    return columnHelper.columns([
        columnHelper.accessor('name', {
            cell: ({row}) => (
                <>
                    <button
                        className={LIST_ROW_NAME_BUTTON_CLASS_NAME}
                        onClick={() => onEditClick(row.original)}
                        type="button"
                    >
                        {row.original.name}
                    </button>

                    <span className="text-xs text-content-neutral-secondary">
                        {NOTIFICATION_TYPE_LABELS[row.original.type] ?? row.original.type}
                    </span>
                </>
            ),
            header: () => renderSortableHeader('name'),
        }),
        columnHelper.display({
            cell: ({row}) => {
                const eventTypes = getEventTypes(row.original);

                const visibleEventTypes = eventTypes.slice(0, VISIBLE_EVENT_COUNT);
                const hiddenEventTypes = eventTypes.slice(VISIBLE_EVENT_COUNT);

                return (
                    <>
                        {visibleEventTypes.map((eventType) => (
                            <Badge
                                className="truncate"
                                key={eventType}
                                label={eventType}
                                styleType="secondary-filled"
                                weight="semibold"
                            />
                        ))}

                        {hiddenEventTypes.length > 0 && (
                            <Tooltip>
                                <TooltipTrigger asChild>
                                    <span className="cursor-default" data-interactive>
                                        <Badge
                                            label={`+${hiddenEventTypes.length}`}
                                            styleType="secondary-filled"
                                            weight="semibold"
                                        />
                                    </span>
                                </TooltipTrigger>

                                <TooltipContent>{hiddenEventTypes.join(', ')}</TooltipContent>
                            </Tooltip>
                        )}
                    </>
                );
            },
            header: 'Events',
            id: 'events',
        }),
        columnHelper.accessor('lastModifiedBy', {
            cell: (info) => (
                <span className="truncate text-sm text-content-neutral-secondary">{info.getValue() || '-'}</span>
            ),
            header: 'Modified by',
            id: 'author',
        }),
        columnHelper.accessor('lastModifiedDate', {
            cell: ({row}) => {
                const {lastModifiedBy, lastModifiedDate} = row.original;

                if (!lastModifiedDate) {
                    return <span className="text-sm text-content-neutral-secondary">-</span>;
                }

                return (
                    <Tooltip>
                        <TooltipTrigger asChild>
                            <span
                                className="cursor-default text-sm whitespace-nowrap text-content-neutral-secondary tabular-nums"
                                data-interactive
                            >
                                <span className="sr-only">Modified </span>

                                {format(lastModifiedDate, DATE_FORMAT)}
                            </span>
                        </TooltipTrigger>

                        <TooltipContent>
                            {`Modified ${format(lastModifiedDate, DATE_TIME_FORMAT)}`}

                            {lastModifiedBy && ` by ${lastModifiedBy}`}
                        </TooltipContent>
                    </Tooltip>
                );
            },
            header: () => renderSortableHeader('modified'),
            id: 'date',
        }),
        columnHelper.display({
            cell: ({row}) => (
                <DropdownMenu>
                    <DropdownMenuTrigger asChild>
                        <Button
                            aria-label={`More actions for ${row.original.name}`}
                            icon={<EllipsisVerticalIcon />}
                            size="icon"
                            variant="ghost"
                        />
                    </DropdownMenuTrigger>

                    <DropdownMenuContent align="end">
                        <DropdownMenuItem icon={<EditIcon />} label="Edit" onClick={() => onEditClick(row.original)} />

                        <DropdownMenuSeparator />

                        <DropdownMenuItem
                            icon={<Trash2Icon />}
                            label="Delete"
                            onClick={() => onDeleteClick(row.original)}
                            variant="destructive"
                        />
                    </DropdownMenuContent>
                </DropdownMenu>
            ),
            id: 'menu',
        }),
    ]);
};
