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
import {
    LIST_ROW_CLASS_NAME,
    LIST_ROW_CONTENT_CLASS_NAME,
    LIST_ROW_HOVER_CLASS_NAME,
    LIST_ROW_NAME_BUTTON_CLASS_NAME,
    listRowAttributes,
} from '@/shared/components/list2/ListTable';
import isCollapsibleRowClick, {
    ROW_INTERACTIVE_SELECTORS,
} from '@/shared/components/mcp-server/utils/isCollapsibleRowClick';
import {Notification, NotificationEventTypeEnum} from '@/shared/middleware/platform/notification';
import {format} from 'date-fns';
import {EditIcon, EllipsisVerticalIcon, Trash2Icon} from 'lucide-react';
import {twMerge} from 'tailwind-merge';

import {
    NOTIFICATION_ROW_AREA_CLASS_NAMES,
    NOTIFICATION_ROW_GRID_CLASS_NAME,
    NOTIFICATION_TYPE_LABELS,
} from './notificationRowGrid';

const INTERACTIVE_SELECTORS = [...ROW_INTERACTIVE_SELECTORS, '[role="dialog"]', '[role="menu"]'];

const DATE_FORMAT = 'MMM d, yyyy';

const DATE_TIME_FORMAT = "MMM d, yyyy 'at' h:mm a";

const VISIBLE_EVENT_COUNT = 2;

interface NotificationRow2Props {
    notification: Notification;
    onDeleteClick: (notification: Notification) => void;
    onEditClick: (notification: Notification) => void;
}

const NotificationRow2 = ({notification, onDeleteClick, onEditClick}: NotificationRow2Props) => {
    const eventTypes = (notification.notificationEvents ?? [])
        .map((notificationEvent) => notificationEvent.type)
        .filter((eventType): eventType is NotificationEventTypeEnum => !!eventType);

    const visibleEventTypes = eventTypes.slice(0, VISIBLE_EVENT_COUNT);
    const hiddenEventTypes = eventTypes.slice(VISIBLE_EVENT_COUNT);

    const {lastModifiedBy, lastModifiedDate} = notification;

    return (
        <li className={LIST_ROW_CLASS_NAME} {...listRowAttributes(`notification-${notification.id}`)}>
            <div
                className={twMerge(
                    NOTIFICATION_ROW_GRID_CLASS_NAME,
                    LIST_ROW_CONTENT_CLASS_NAME,
                    LIST_ROW_HOVER_CLASS_NAME
                )}
                onClick={(event) => {
                    if (isCollapsibleRowClick(event, INTERACTIVE_SELECTORS)) {
                        onEditClick(notification);
                    }
                }}
                role="presentation"
            >
                <div className={twMerge(NOTIFICATION_ROW_AREA_CLASS_NAMES.name, 'flex flex-col items-start')}>
                    <button
                        className={LIST_ROW_NAME_BUTTON_CLASS_NAME}
                        onClick={() => onEditClick(notification)}
                        type="button"
                    >
                        {notification.name}
                    </button>

                    <span className="text-xs text-content-neutral-secondary">
                        {NOTIFICATION_TYPE_LABELS[notification.type] ?? notification.type}
                    </span>
                </div>

                <div className={NOTIFICATION_ROW_AREA_CLASS_NAMES.events}>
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
                </div>

                <div className={NOTIFICATION_ROW_AREA_CLASS_NAMES.author}>
                    <span className="truncate text-sm text-content-neutral-secondary">{lastModifiedBy || '-'}</span>
                </div>

                <div className={NOTIFICATION_ROW_AREA_CLASS_NAMES.date}>
                    {lastModifiedDate ? (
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
                    ) : (
                        <span className="text-sm text-content-neutral-secondary">-</span>
                    )}
                </div>

                <div className={NOTIFICATION_ROW_AREA_CLASS_NAMES.menu} data-interactive>
                    <DropdownMenu>
                        <DropdownMenuTrigger asChild>
                            <Button
                                aria-label={`More actions for ${notification.name}`}
                                icon={<EllipsisVerticalIcon />}
                                size="icon"
                                variant="ghost"
                            />
                        </DropdownMenuTrigger>

                        <DropdownMenuContent align="end">
                            <DropdownMenuItem
                                icon={<EditIcon />}
                                label="Edit"
                                onClick={() => onEditClick(notification)}
                            />

                            <DropdownMenuSeparator />

                            <DropdownMenuItem
                                icon={<Trash2Icon />}
                                label="Delete"
                                onClick={() => onDeleteClick(notification)}
                                variant="destructive"
                            />
                        </DropdownMenuContent>
                    </DropdownMenu>
                </div>
            </div>
        </li>
    );
};

export default NotificationRow2;
