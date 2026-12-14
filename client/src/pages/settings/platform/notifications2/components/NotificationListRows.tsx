import {type ListDataTableType} from '@/shared/components/list2/ListDataTable';
import {
    LIST_ROW_CLASS_NAME,
    LIST_ROW_CONTENT_CLASS_NAME,
    LIST_ROW_HOVER_CLASS_NAME,
    listRowAttributes,
} from '@/shared/components/list2/ListTable';
import isCollapsibleRowClick, {
    ROW_INTERACTIVE_SELECTORS,
} from '@/shared/components/mcp-server/utils/isCollapsibleRowClick';
import {Notification} from '@/shared/middleware/platform/notification';
import {flexRender} from '@tanstack/react-table';
import {twMerge} from 'tailwind-merge';

import {
    NOTIFICATION_CELL_CLASS_NAMES,
    NOTIFICATION_INTERACTIVE_COLUMN_IDS,
    NOTIFICATION_ROW_GRID_CLASS_NAME,
} from './notificationRowGrid';

const INTERACTIVE_SELECTORS = [...ROW_INTERACTIVE_SELECTORS, '[role="dialog"]', '[role="menu"]'];

interface NotificationListRowsProps {
    onRowSelect: (notification: Notification) => void;
    table: ListDataTableType<Notification>;
}

const NotificationListRows = ({onRowSelect, table}: NotificationListRowsProps) => (
    <>
        {table.getRowModel().rows.map((row) => (
            <li className={LIST_ROW_CLASS_NAME} key={row.id} {...listRowAttributes(`notification-${row.original.id}`)}>
                <div
                    className={twMerge(
                        NOTIFICATION_ROW_GRID_CLASS_NAME,
                        LIST_ROW_CONTENT_CLASS_NAME,
                        LIST_ROW_HOVER_CLASS_NAME
                    )}
                    onClick={(event) => {
                        if (isCollapsibleRowClick(event, INTERACTIVE_SELECTORS)) {
                            onRowSelect(row.original);
                        }
                    }}
                    role="presentation"
                >
                    {row.getAllCells().map((cell) => (
                        <div
                            className={NOTIFICATION_CELL_CLASS_NAMES[cell.column.id]}
                            data-interactive={
                                NOTIFICATION_INTERACTIVE_COLUMN_IDS.includes(cell.column.id) ? '' : undefined
                            }
                            key={cell.id}
                        >
                            {flexRender(cell.column.columnDef.cell, cell.getContext())}
                        </div>
                    ))}
                </div>
            </li>
        ))}
    </>
);

export default NotificationListRows;
