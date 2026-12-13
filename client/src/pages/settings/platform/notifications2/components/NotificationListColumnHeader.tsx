import {Skeleton} from '@/components/ui/skeleton';
import ListColumnSortButton, {LIST_COLUMN_HEADER_TEXT_CLASS_NAME} from '@/shared/components/list2/ListColumnSortButton';
import {LIST_COLUMN_HEADER_ROW_CLASS_NAME, ListSkeletonText} from '@/shared/components/list2/ListTable';
import {type ListSortI} from '@/shared/components/list2/listSort';
import {twMerge} from 'tailwind-merge';

import {
    DEFAULT_NOTIFICATION_SORT_DIRECTIONS,
    NOTIFICATION_ROW_AREA_CLASS_NAMES,
    NOTIFICATION_ROW_GRID_CLASS_NAME,
    NOTIFICATION_SORT_KEY_LABELS,
    type NotificationSortKeyType,
    getNotificationSortDirectionLabel,
} from './notificationRowGrid';

interface NotificationListColumnHeaderProps {
    onColumnSortClick?: (key: NotificationSortKeyType) => void;
    sort?: ListSortI<NotificationSortKeyType>;
}

const NotificationListColumnHeader = ({onColumnSortClick, sort}: NotificationListColumnHeaderProps) => {
    const renderSortableColumn = (key: NotificationSortKeyType) => {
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

    return (
        <div className={twMerge(NOTIFICATION_ROW_GRID_CLASS_NAME, LIST_COLUMN_HEADER_ROW_CLASS_NAME)}>
            <span className={twMerge(NOTIFICATION_ROW_AREA_CLASS_NAMES.name, 'flex items-center')}>
                {renderSortableColumn('name')}
            </span>

            <span className={twMerge(NOTIFICATION_ROW_AREA_CLASS_NAMES.events, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}>
                Events
            </span>

            <span className={twMerge(NOTIFICATION_ROW_AREA_CLASS_NAMES.author, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}>
                Modified by
            </span>

            <span className={NOTIFICATION_ROW_AREA_CLASS_NAMES.date}>{renderSortableColumn('modified')}</span>

            <span className={NOTIFICATION_ROW_AREA_CLASS_NAMES.menu} />
        </div>
    );
};

export const NotificationSkeletonRow = () => (
    <>
        <div className={twMerge(NOTIFICATION_ROW_AREA_CLASS_NAMES.name, 'flex flex-col gap-1')}>
            <ListSkeletonText className="w-40" />

            <ListSkeletonText className="h-3 w-16" />
        </div>

        <div className={NOTIFICATION_ROW_AREA_CLASS_NAMES.events}>
            <Skeleton className="h-5 w-24 rounded-full" />

            <Skeleton className="h-5 w-20 rounded-full" />
        </div>

        <ListSkeletonText className={twMerge(NOTIFICATION_ROW_AREA_CLASS_NAMES.author, 'w-24')} />

        <ListSkeletonText className={twMerge(NOTIFICATION_ROW_AREA_CLASS_NAMES.date, 'w-20')} />

        <span className={twMerge(NOTIFICATION_ROW_AREA_CLASS_NAMES.menu, 'size-9')} />
    </>
);

export default NotificationListColumnHeader;
