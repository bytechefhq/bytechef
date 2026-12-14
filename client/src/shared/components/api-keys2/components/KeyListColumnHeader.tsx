import ListColumnSortButton, {LIST_COLUMN_HEADER_TEXT_CLASS_NAME} from '@/shared/components/list2/ListColumnSortButton';
import {type ListDataTableType} from '@/shared/components/list2/ListDataTable';
import {LIST_COLUMN_HEADER_ROW_CLASS_NAME} from '@/shared/components/list2/ListTable';
import {type ListSortI} from '@/shared/components/list2/listSort';
import {flexRender} from '@tanstack/react-table';
import {twMerge} from 'tailwind-merge';

import {
    DEFAULT_KEY_SORT_DIRECTIONS,
    KEY_ROW_AREA_CLASS_NAMES,
    KEY_ROW_GRID_CLASS_NAME,
    KEY_SORT_KEY_LABELS,
    type KeySortKeyType,
    getKeySortDirectionLabel,
    isKeySortKey,
} from '../utils/keyList';
import {type KeyListRowI} from './keyListColumns';

const KEY_LIST_AREA_CLASS_NAMES: Record<string, string> = KEY_ROW_AREA_CLASS_NAMES;

interface KeyListColumnHeaderProps {
    onColumnSortClick?: (key: KeySortKeyType) => void;
    sort?: ListSortI<KeySortKeyType>;
    table: ListDataTableType<KeyListRowI>;
}

const KeyListColumnHeader = ({onColumnSortClick, sort, table}: KeyListColumnHeaderProps) => (
    <div className={twMerge(KEY_ROW_GRID_CLASS_NAME, LIST_COLUMN_HEADER_ROW_CLASS_NAME)}>
        {table.getHeaderGroups()[0]?.headers.map((header) => {
            const columnId = header.column.id;
            const areaClassName = KEY_LIST_AREA_CLASS_NAMES[columnId];

            if (header.isPlaceholder || !header.column.columnDef.header) {
                return <span className={areaClassName} key={header.id} />;
            }

            if (isKeySortKey(columnId)) {
                return (
                    <span className={areaClassName} key={header.id}>
                        {onColumnSortClick && sort ? (
                            <ListColumnSortButton<KeySortKeyType>
                                defaultDirection={DEFAULT_KEY_SORT_DIRECTIONS[columnId]}
                                directionLabel={getKeySortDirectionLabel}
                                label={KEY_SORT_KEY_LABELS[columnId]}
                                onSortClick={onColumnSortClick}
                                sort={sort}
                                sortKey={columnId}
                            />
                        ) : (
                            <span className={LIST_COLUMN_HEADER_TEXT_CLASS_NAME}>
                                {flexRender(header.column.columnDef.header, header.getContext())}
                            </span>
                        )}
                    </span>
                );
            }

            return (
                <span className={twMerge(areaClassName, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)} key={header.id}>
                    {flexRender(header.column.columnDef.header, header.getContext())}
                </span>
            );
        })}
    </div>
);

export default KeyListColumnHeader;
