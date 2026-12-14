import {Collapsible, CollapsibleContent} from '@/components/ui/collapsible';
import RegisteredClientGrantsTable from '@/ee/pages/settings/platform/registered-clients/components/RegisteredClientGrantsTable';
import {type ListDataTableFeaturesType, type ListDataTableType} from '@/shared/components/list2/ListDataTable';
import {LIST_ROW_CLASS_NAME, LIST_ROW_CONTENT_CLASS_NAME, listRowAttributes} from '@/shared/components/list2/ListTable';
import isCollapsibleRowClick, {
    ROW_INTERACTIVE_SELECTORS,
} from '@/shared/components/mcp-server/utils/isCollapsibleRowClick';
import {type Row, flexRender} from '@tanstack/react-table';
import {Fragment, useState} from 'react';
import {twMerge} from 'tailwind-merge';

import {REGISTERED_CLIENT_ROW_GRID_CLASS_NAME, type RegisteredClientListItemI} from '../utils/registeredClientList';

const INTERACTIVE_SELECTORS = [...ROW_INTERACTIVE_SELECTORS, '[role="dialog"]', '[role="menu"]'];

interface RegisteredClientListRowProps {
    row: Row<ListDataTableFeaturesType, RegisteredClientListItemI>;
}

const RegisteredClientListRow = ({row}: RegisteredClientListRowProps) => {
    const [open, setOpen] = useState(false);

    const item = row.original;

    return (
        <li
            className={LIST_ROW_CLASS_NAME}
            data-registered-client-id={item.id}
            {...listRowAttributes(`registered-client-${item.id}`)}
        >
            <Collapsible onOpenChange={setOpen} open={open}>
                <div
                    className={twMerge(
                        'transition-colors',
                        open
                            ? 'bg-surface-neutral-secondary/20 dark:bg-surface-neutral-secondary/15'
                            : 'hover:bg-surface-neutral-primary-hover'
                    )}
                >
                    <div
                        className={twMerge(
                            REGISTERED_CLIENT_ROW_GRID_CLASS_NAME,
                            LIST_ROW_CONTENT_CLASS_NAME,
                            'cursor-pointer'
                        )}
                        onClick={(event) => {
                            if (isCollapsibleRowClick(event, INTERACTIVE_SELECTORS)) {
                                setOpen(!open);
                            }
                        }}
                        role="presentation"
                    >
                        {row.getAllCells().map((cell) => (
                            <Fragment key={cell.id}>
                                {flexRender(cell.column.columnDef.cell, cell.getContext())}
                            </Fragment>
                        ))}
                    </div>

                    <CollapsibleContent className="pr-3 pb-3 pl-12">
                        <div className="overflow-hidden rounded-md border border-stroke-neutral-secondary bg-background">
                            <RegisteredClientGrantsTable registeredClientId={item.id} />
                        </div>
                    </CollapsibleContent>
                </div>
            </Collapsible>
        </li>
    );
};

interface RegisteredClientListRowsProps {
    table: ListDataTableType<RegisteredClientListItemI>;
}

const RegisteredClientListRows = ({table}: RegisteredClientListRowsProps) => (
    <>
        {table.getRowModel().rows.map((row) => (
            <RegisteredClientListRow key={row.id} row={row} />
        ))}
    </>
);

export default RegisteredClientListRows;
