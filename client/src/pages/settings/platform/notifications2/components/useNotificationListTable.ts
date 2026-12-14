import {useListDataTable} from '@/shared/components/list2/ListDataTable';
import {type ListSortI} from '@/shared/components/list2/listSort';
import {Notification} from '@/shared/middleware/platform/notification';
import {useCallback, useEffect, useMemo, useRef} from 'react';

import {getNotificationListColumns} from './notificationListColumns';
import {type NotificationSortKeyType} from './notificationRowGrid';

interface UseNotificationListTableProps {
    notifications: Notification[];
    onColumnSortClick?: (key: NotificationSortKeyType) => void;
    onDeleteClick: (notification: Notification) => void;
    onEditClick: (notification: Notification) => void;
    sort?: ListSortI<NotificationSortKeyType>;
}

const getNotificationRowId = (notification: Notification, index: number) => String(notification.id ?? index);

const useNotificationListTable = ({
    notifications,
    onColumnSortClick,
    onDeleteClick,
    onEditClick,
    sort,
}: UseNotificationListTableProps) => {
    const deleteClickRef = useRef(onDeleteClick);
    const editClickRef = useRef(onEditClick);

    const handleDeleteClick = useCallback((notification: Notification) => deleteClickRef.current(notification), []);

    const handleEditClick = useCallback((notification: Notification) => editClickRef.current(notification), []);

    const columns = useMemo(
        () =>
            getNotificationListColumns({
                onColumnSortClick,
                onDeleteClick: handleDeleteClick,
                onEditClick: handleEditClick,
                sort,
            }),
        [handleDeleteClick, handleEditClick, onColumnSortClick, sort]
    );

    const table = useListDataTable({columns, data: notifications, getRowId: getNotificationRowId});

    useEffect(() => {
        deleteClickRef.current = onDeleteClick;
        editClickRef.current = onEditClick;
    }, [onDeleteClick, onEditClick]);

    return {handleEditClick, table};
};

export default useNotificationListTable;
