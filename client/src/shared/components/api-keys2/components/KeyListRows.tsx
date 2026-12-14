import {type ListDataTableType} from '@/shared/components/list2/ListDataTable';
import {LIST_ROW_CLASS_NAME, LIST_ROW_CONTENT_CLASS_NAME, listRowAttributes} from '@/shared/components/list2/ListTable';
import {flexRender} from '@tanstack/react-table';
import {Fragment} from 'react';
import {twMerge} from 'tailwind-merge';

import {KEY_ROW_GRID_CLASS_NAME} from '../utils/keyList';
import {type KeyListRowI} from './keyListColumns';

interface KeyListRowsProps {
    table: ListDataTableType<KeyListRowI>;
    viewTransitionPrefix: string;
}

const KeyListRows = ({table, viewTransitionPrefix}: KeyListRowsProps) => (
    <>
        {table.getRowModel().rows.map((row) => (
            <li
                className={LIST_ROW_CLASS_NAME}
                data-key-id={row.original.id}
                key={row.id}
                {...listRowAttributes(`${viewTransitionPrefix}-${row.original.id}`)}
            >
                <div
                    className={twMerge(
                        KEY_ROW_GRID_CLASS_NAME,
                        LIST_ROW_CONTENT_CLASS_NAME,
                        'transition-colors hover:bg-surface-neutral-primary-hover'
                    )}
                >
                    {row.getAllCells().map((cell) => (
                        <Fragment key={cell.id}>{flexRender(cell.column.columnDef.cell, cell.getContext())}</Fragment>
                    ))}
                </div>
            </li>
        ))}
    </>
);

export default KeyListRows;
