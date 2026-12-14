import {LIST_COLUMN_HEADER_TEXT_CLASS_NAME} from '@/shared/components/list2/ListColumnSortButton';
import {type ListDataTableType} from '@/shared/components/list2/ListDataTable';
import {flexRender} from '@tanstack/react-table';
import {twMerge} from 'tailwind-merge';

import {type ConnectedUserListItemI} from './connectedUserListColumns';
import {CONNECTED_USER_ROW_AREA_CLASS_NAMES, CONNECTED_USER_ROW_GRID_CLASS_NAME} from './connectedUserRowGrid';

const AREA_CLASS_NAMES: Record<string, string> = CONNECTED_USER_ROW_AREA_CLASS_NAMES;

interface ConnectedUserListColumnHeaderProps {
    table: ListDataTableType<ConnectedUserListItemI>;
}

const ConnectedUserListColumnHeader = ({table}: ConnectedUserListColumnHeaderProps) => (
    <div
        className={twMerge(
            CONNECTED_USER_ROW_GRID_CLASS_NAME,
            'hidden h-9 border-b border-stroke-neutral-secondary bg-surface-neutral-secondary @4xl/list2:grid'
        )}
        role="row"
    >
        {table.getHeaderGroups()[0]?.headers.map((header) => {
            const columnHeader = header.column.columnDef.header;

            const textHeader = typeof columnHeader === 'string';

            return (
                <span
                    className={twMerge(
                        AREA_CLASS_NAMES[header.column.id],
                        textHeader && LIST_COLUMN_HEADER_TEXT_CLASS_NAME
                    )}
                    key={header.id}
                    role={textHeader ? 'columnheader' : undefined}
                >
                    {columnHeader && !header.isPlaceholder ? flexRender(columnHeader, header.getContext()) : null}
                </span>
            );
        })}
    </div>
);

export default ConnectedUserListColumnHeader;
