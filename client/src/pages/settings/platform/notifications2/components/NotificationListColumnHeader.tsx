import {Skeleton} from '@/components/ui/skeleton';
import {type ListDataTableType} from '@/shared/components/list2/ListDataTable';
import {LIST_COLUMN_HEADER_ROW_CLASS_NAME, ListSkeletonText} from '@/shared/components/list2/ListTable';
import {Notification} from '@/shared/middleware/platform/notification';
import {flexRender} from '@tanstack/react-table';
import {twMerge} from 'tailwind-merge';

import {
    NOTIFICATION_HEADER_CLASS_NAMES,
    NOTIFICATION_ROW_AREA_CLASS_NAMES,
    NOTIFICATION_ROW_GRID_CLASS_NAME,
} from './notificationRowGrid';

interface NotificationListColumnHeaderProps {
    table: ListDataTableType<Notification>;
}

const NotificationListColumnHeader = ({table}: NotificationListColumnHeaderProps) => (
    <div className={twMerge(NOTIFICATION_ROW_GRID_CLASS_NAME, LIST_COLUMN_HEADER_ROW_CLASS_NAME)}>
        {table.getHeaderGroups()[0]?.headers.map((header) => (
            <span className={NOTIFICATION_HEADER_CLASS_NAMES[header.column.id]} key={header.id}>
                {header.isPlaceholder ? null : flexRender(header.column.columnDef.header, header.getContext())}
            </span>
        ))}
    </div>
);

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
