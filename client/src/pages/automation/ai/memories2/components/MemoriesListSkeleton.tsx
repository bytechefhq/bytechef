import {Skeleton} from '@/components/ui/skeleton';
import ListColumnSortButton, {LIST_COLUMN_HEADER_TEXT_CLASS_NAME} from '@/shared/components/list2/ListColumnSortButton';
import {
    LIST_COLUMN_HEADER_ROW_CLASS_NAME,
    ListSkeletonText,
    ListTableSkeleton,
} from '@/shared/components/list2/ListTable';
import {type ListSortI} from '@/shared/components/list2/listSort';
import {ReactNode} from 'react';
import {twMerge} from 'tailwind-merge';

import {
    DEFAULT_MEMORY_SORT_DIRECTIONS,
    MEMORY_ROW_AREA_CLASS_NAMES,
    MEMORY_SORT_KEY_LABELS,
    type MemorySortKeyType,
    getMemorySortDirectionLabel,
} from './memoryRowGrid';

export interface MemoryColumnI {
    area: keyof typeof MEMORY_ROW_AREA_CLASS_NAMES;
    label: string;
}

interface MemoriesListColumnHeaderProps {
    columns: MemoryColumnI[];
    gridClassName: string;
    onColumnSortClick?: (key: MemorySortKeyType) => void;
    sort?: ListSortI<MemorySortKeyType>;
}

export const MemoriesListColumnHeader = ({
    columns,
    gridClassName,
    onColumnSortClick,
    sort,
}: MemoriesListColumnHeaderProps) => {
    const renderSortableColumn = (key: MemorySortKeyType) => {
        const label = MEMORY_SORT_KEY_LABELS[key];

        if (!onColumnSortClick || !sort) {
            return <span className={LIST_COLUMN_HEADER_TEXT_CLASS_NAME}>{label}</span>;
        }

        return (
            <ListColumnSortButton<MemorySortKeyType>
                defaultDirection={DEFAULT_MEMORY_SORT_DIRECTIONS[key]}
                directionLabel={getMemorySortDirectionLabel}
                label={label}
                onSortClick={onColumnSortClick}
                sort={sort}
                sortKey={key}
            />
        );
    };

    return (
        <div className={twMerge(gridClassName, LIST_COLUMN_HEADER_ROW_CLASS_NAME)}>
            <span className={twMerge(MEMORY_ROW_AREA_CLASS_NAMES.name, 'flex items-center')}>
                {renderSortableColumn('title')}
            </span>

            <span className={MEMORY_ROW_AREA_CLASS_NAMES.type}>{renderSortableColumn('type')}</span>

            {columns.map((column) => (
                <span
                    className={twMerge(MEMORY_ROW_AREA_CLASS_NAMES[column.area], LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}
                    key={column.area}
                >
                    {column.label}
                </span>
            ))}

            <span className={MEMORY_ROW_AREA_CLASS_NAMES.date}>{renderSortableColumn('updated')}</span>

            <span className={MEMORY_ROW_AREA_CLASS_NAMES.menu} />
        </div>
    );
};

interface MemoriesListSkeletonProps {
    columns: MemoryColumnI[];
    gridClassName: string;
}

const MemoriesListSkeleton = ({columns, gridClassName}: MemoriesListSkeletonProps) => {
    const renderSkeletonRow = (): ReactNode => (
        <>
            <ListSkeletonText className={twMerge(MEMORY_ROW_AREA_CLASS_NAMES.name, 'w-40')} />

            <Skeleton className={twMerge(MEMORY_ROW_AREA_CLASS_NAMES.type, 'h-5 w-16 rounded-full')} />

            {columns.map((column) => (
                <ListSkeletonText
                    className={twMerge(MEMORY_ROW_AREA_CLASS_NAMES[column.area], 'w-32')}
                    key={column.area}
                />
            ))}

            <ListSkeletonText className={twMerge(MEMORY_ROW_AREA_CLASS_NAMES.date, 'w-20')} />

            <span className={twMerge(MEMORY_ROW_AREA_CLASS_NAMES.menu, 'size-9')} />
        </>
    );

    return (
        <ListTableSkeleton
            columnHeader={<MemoriesListColumnHeader columns={columns} gridClassName={gridClassName} />}
            label="Loading memories"
            renderSkeletonRow={renderSkeletonRow}
            rowGridClassName={gridClassName}
        />
    );
};

export default MemoriesListSkeleton;
