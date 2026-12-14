import {LIST_COLUMN_HEADER_TEXT_CLASS_NAME} from '@/shared/components/list2/ListColumnSortButton';
import {type ListDataTableType} from '@/shared/components/list2/ListDataTable';
import {LIST_COLUMN_HEADER_ROW_CLASS_NAME} from '@/shared/components/list2/ListTable';
import {flexRender} from '@tanstack/react-table';
import {twMerge} from 'tailwind-merge';

import {
    REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES,
    REGISTERED_CLIENT_ROW_GRID_CLASS_NAME,
    type RegisteredClientColumnIdType,
    type RegisteredClientListItemI,
} from '../utils/registeredClientList';

interface RegisteredClientListColumnHeaderProps {
    table: ListDataTableType<RegisteredClientListItemI>;
}

const RegisteredClientListColumnHeader = ({table}: RegisteredClientListColumnHeaderProps) => (
    <div className={twMerge(REGISTERED_CLIENT_ROW_GRID_CLASS_NAME, LIST_COLUMN_HEADER_ROW_CLASS_NAME)}>
        {table.getHeaderGroups()[0]?.headers.map((header) => {
            const headerDefinition = header.column.columnDef.header;
            const areaClassName =
                REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES[header.column.id as RegisteredClientColumnIdType];

            return (
                <span
                    className={
                        typeof headerDefinition === 'string'
                            ? twMerge(areaClassName, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)
                            : areaClassName
                    }
                    key={header.id}
                >
                    {headerDefinition && !header.isPlaceholder
                        ? flexRender(headerDefinition, header.getContext())
                        : null}
                </span>
            );
        })}
    </div>
);

export default RegisteredClientListColumnHeader;
