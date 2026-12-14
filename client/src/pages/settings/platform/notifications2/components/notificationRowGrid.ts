import {LIST_COLUMN_HEADER_TEXT_CLASS_NAME} from '@/shared/components/list2/ListColumnSortButton';
import {
    type ListSortI,
    type SortDirectionType,
    compareOptionalDates,
    nameCollator,
} from '@/shared/components/list2/listSort';
import {Notification, NotificationTypeEnum} from '@/shared/middleware/platform/notification';
import {twMerge} from 'tailwind-merge';

export const NOTIFICATION_ROW_GRID_CLASS_NAME = [
    'grid grid-cols-[minmax(0,1fr)_auto_2.25rem] items-center gap-x-3 gap-y-1 px-3',
    '[grid-template-areas:"name_name_menu"_"events_date_."]',
    '@4xl/list2:grid-cols-[minmax(0,1fr)_16rem_10rem_7rem_2.25rem] @4xl/list2:[grid-template-areas:"name_events_author_date_menu"]',
].join(' ');

export const NOTIFICATION_ROW_AREA_CLASS_NAMES = {
    author: '[grid-area:author] hidden min-w-0 items-center @4xl/list2:flex',
    date: '[grid-area:date] flex items-center justify-self-end @4xl/list2:justify-self-start',
    events: '[grid-area:events] flex min-w-0 items-center gap-1',
    menu: '[grid-area:menu]',
    name: '[grid-area:name] min-w-0',
};

export const NOTIFICATION_HEADER_CLASS_NAMES: Record<string, string> = {
    author: twMerge(NOTIFICATION_ROW_AREA_CLASS_NAMES.author, LIST_COLUMN_HEADER_TEXT_CLASS_NAME),
    date: NOTIFICATION_ROW_AREA_CLASS_NAMES.date,
    events: twMerge(NOTIFICATION_ROW_AREA_CLASS_NAMES.events, LIST_COLUMN_HEADER_TEXT_CLASS_NAME),
    menu: NOTIFICATION_ROW_AREA_CLASS_NAMES.menu,
    name: twMerge(NOTIFICATION_ROW_AREA_CLASS_NAMES.name, 'flex items-center'),
};

export const NOTIFICATION_CELL_CLASS_NAMES: Record<string, string> = {
    author: NOTIFICATION_ROW_AREA_CLASS_NAMES.author,
    date: NOTIFICATION_ROW_AREA_CLASS_NAMES.date,
    events: NOTIFICATION_ROW_AREA_CLASS_NAMES.events,
    menu: NOTIFICATION_ROW_AREA_CLASS_NAMES.menu,
    name: twMerge(NOTIFICATION_ROW_AREA_CLASS_NAMES.name, 'flex flex-col items-start'),
};

export const NOTIFICATION_INTERACTIVE_COLUMN_IDS = ['menu'];

export type NotificationSortKeyType = 'modified' | 'name';

export const NOTIFICATION_SORT_KEYS: NotificationSortKeyType[] = ['name', 'modified'];

export const NOTIFICATION_SORT_KEY_LABELS: Record<NotificationSortKeyType, string> = {
    modified: 'Modified',
    name: 'Name',
};

export const DEFAULT_NOTIFICATION_SORT_DIRECTIONS: Record<NotificationSortKeyType, SortDirectionType> = {
    modified: 'desc',
    name: 'asc',
};

export const DEFAULT_NOTIFICATION_SORT: ListSortI<NotificationSortKeyType> = {direction: 'asc', key: 'name'};

export const NOTIFICATION_TYPE_LABELS: Record<NotificationTypeEnum, string> = {
    [NotificationTypeEnum.Email]: 'Email',
    [NotificationTypeEnum.Slack]: 'Slack',
    [NotificationTypeEnum.Webhook]: 'Webhook',
};

export const getNotificationSortDirectionLabel = (key: NotificationSortKeyType, direction: SortDirectionType) => {
    if (key === 'modified') {
        return direction === 'desc' ? 'Newest first' : 'Oldest first';
    }

    return direction === 'asc' ? 'A to Z' : 'Z to A';
};

export const matchesNotificationSearch = (notification: Notification, normalizedSearchText: string) =>
    [
        notification.name,
        NOTIFICATION_TYPE_LABELS[notification.type],
        notification.lastModifiedBy,
        ...(notification.notificationEvents ?? []).map((notificationEvent) => notificationEvent.type),
    ].some((value) => value?.toLowerCase().includes(normalizedSearchText));

export const compareNotifications = (
    firstNotification: Notification,
    secondNotification: Notification,
    sort: ListSortI<NotificationSortKeyType>
) => {
    const nameOrder = nameCollator.compare(firstNotification.name, secondNotification.name);

    if (sort.key === 'name') {
        return sort.direction === 'asc' ? nameOrder : -nameOrder;
    }

    return (
        compareOptionalDates(firstNotification.lastModifiedDate, secondNotification.lastModifiedDate, sort.direction) ||
        nameOrder
    );
};
