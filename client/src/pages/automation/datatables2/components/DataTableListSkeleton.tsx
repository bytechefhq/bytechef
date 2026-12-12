import {Skeleton} from '@/components/ui/skeleton';
import {
    DEFAULT_SERVER_SORT_DIRECTIONS,
    type ServerSortKeyType,
    getServerSortDirectionLabel,
    getServerSortKeyLabels,
} from '@/pages/automation/servers2/utils/serverStatus';
import ListColumnSortButton, {LIST_COLUMN_HEADER_TEXT_CLASS_NAME} from '@/shared/components/list2/ListColumnSortButton';
import {LIST_BODY_CLASS_NAME, LIST_CONTAINER_CLASS_NAME} from '@/shared/components/list2/ListToolbar';
import {type ListSortI} from '@/shared/components/list2/listSort';
import {twMerge} from 'tailwind-merge';

import {DATA_TABLE_ROW_AREA_CLASS_NAMES, DATA_TABLE_ROW_GRID_CLASS_NAME} from './dataTableRowGrid';

export const DATA_TABLE_COLUMNS_LABEL = 'Columns';

const SKELETON_ROW_COUNT = 8;

interface DataTableListColumnHeaderProps {
    onColumnSortClick?: (key: ServerSortKeyType) => void;
    sort?: ListSortI<ServerSortKeyType>;
}

export const DataTableListColumnHeader = ({onColumnSortClick, sort}: DataTableListColumnHeaderProps) => {
    const sortKeyLabels = getServerSortKeyLabels(DATA_TABLE_COLUMNS_LABEL);

    const renderSortableColumn = (key: ServerSortKeyType) => {
        const label = sortKeyLabels[key];

        if (!onColumnSortClick || !sort) {
            return <span className={LIST_COLUMN_HEADER_TEXT_CLASS_NAME}>{label}</span>;
        }

        return (
            <ListColumnSortButton<ServerSortKeyType>
                defaultDirection={DEFAULT_SERVER_SORT_DIRECTIONS[key]}
                directionLabel={getServerSortDirectionLabel}
                label={label}
                onSortClick={onColumnSortClick}
                sort={sort}
                sortKey={key}
            />
        );
    };

    return (
        <div
            className={twMerge(
                DATA_TABLE_ROW_GRID_CLASS_NAME,
                'hidden h-9 border-b border-stroke-neutral-secondary bg-surface-neutral-secondary @4xl/list2:grid'
            )}
        >
            <span className={twMerge(DATA_TABLE_ROW_AREA_CLASS_NAMES.name, 'flex items-center')}>
                {renderSortableColumn('name')}
            </span>

            <span className={twMerge(DATA_TABLE_ROW_AREA_CLASS_NAMES.columns, 'flex items-center')}>
                {renderSortableColumn('tools')}
            </span>

            <span className={twMerge(DATA_TABLE_ROW_AREA_CLASS_NAMES.tags, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}>
                Tags
            </span>

            <span className={DATA_TABLE_ROW_AREA_CLASS_NAMES.date}>{renderSortableColumn('modified')}</span>

            <span className={DATA_TABLE_ROW_AREA_CLASS_NAMES.menu} />
        </div>
    );
};

const DataTableListSkeleton = () => (
    <div
        aria-busy="true"
        aria-label="Loading data tables"
        className={twMerge(LIST_CONTAINER_CLASS_NAME, LIST_BODY_CLASS_NAME)}
    >
        <div className="overflow-hidden rounded-md border border-stroke-neutral-secondary">
            <DataTableListColumnHeader />

            {Array.from({length: SKELETON_ROW_COUNT}, (_, index) => (
                <div className="border-b border-stroke-neutral-secondary last:border-b-0" key={index}>
                    <div className={twMerge(DATA_TABLE_ROW_GRID_CLASS_NAME, 'min-h-12 py-2 @4xl/list2:py-1.5')}>
                        <Skeleton className={twMerge(DATA_TABLE_ROW_AREA_CLASS_NAMES.name, 'my-0.5 h-4 w-40')} />

                        <Skeleton className={twMerge(DATA_TABLE_ROW_AREA_CLASS_NAMES.columns, 'my-0.5 h-4 w-20')} />

                        <Skeleton className={twMerge(DATA_TABLE_ROW_AREA_CLASS_NAMES.tags, 'h-7 w-14 rounded-full')} />

                        <Skeleton className={twMerge(DATA_TABLE_ROW_AREA_CLASS_NAMES.date, 'my-0.5 h-4 w-20')} />

                        <span className={twMerge(DATA_TABLE_ROW_AREA_CLASS_NAMES.menu, 'size-9')} />
                    </div>
                </div>
            ))}
        </div>
    </div>
);

export default DataTableListSkeleton;
