import {type ListDataTableType} from '@/shared/components/list2/ListDataTable';
import {LIST_ROW_DATA_ATTRIBUTE} from '@/shared/components/list2/listViewTransition';
import isCollapsibleRowClick, {
    ROW_INTERACTIVE_SELECTORS,
} from '@/shared/components/mcp-server/utils/isCollapsibleRowClick';
import {flexRender} from '@tanstack/react-table';
import {twMerge} from 'tailwind-merge';

import {type ConnectedUserListItemI} from './connectedUserListColumns';
import {CONNECTED_USER_ROW_CELL_CLASS_NAMES, CONNECTED_USER_ROW_GRID_CLASS_NAME} from './connectedUserRowGrid';

const INTERACTIVE_SELECTORS = [
    ...ROW_INTERACTIVE_SELECTORS,
    '[role="dialog"]',
    '[role="alertdialog"]',
    '[role="menu"]',
];

interface ConnectedUserListRowsProps {
    table: ListDataTableType<ConnectedUserListItemI>;
}

const ConnectedUserListRows = ({table}: ConnectedUserListRowsProps) => (
    <>
        {table.getRowModel().rows.map((row) => {
            const {connectedUser, onOpen, selected} = row.original;

            return (
                <li
                    className="group/list-row border-b border-stroke-neutral-secondary bg-background last:border-b-0"
                    data-connected-user-id={connectedUser.id}
                    key={row.id}
                    {...{[LIST_ROW_DATA_ATTRIBUTE]: ''}}
                >
                    <div
                        className={twMerge(
                            CONNECTED_USER_ROW_GRID_CLASS_NAME,
                            'min-h-14 cursor-pointer py-2 transition-colors hover:bg-surface-neutral-primary-hover',
                            selected && 'bg-surface-neutral-primary-hover'
                        )}
                        onClick={(event) => {
                            if (isCollapsibleRowClick(event, INTERACTIVE_SELECTORS)) {
                                onOpen();
                            }
                        }}
                        role="presentation"
                    >
                        {row.getAllCells().map((cell) => (
                            <div
                                className={CONNECTED_USER_ROW_CELL_CLASS_NAMES[cell.column.id]}
                                data-interactive={cell.column.id === 'menu' ? '' : undefined}
                                key={cell.id}
                            >
                                {flexRender(cell.column.columnDef.cell, cell.getContext())}
                            </div>
                        ))}
                    </div>
                </li>
            );
        })}
    </>
);

export default ConnectedUserListRows;
