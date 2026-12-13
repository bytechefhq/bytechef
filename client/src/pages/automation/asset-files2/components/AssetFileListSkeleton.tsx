import {Skeleton} from '@/components/ui/skeleton';
import ListColumnSortButton, {LIST_COLUMN_HEADER_TEXT_CLASS_NAME} from '@/shared/components/list2/ListColumnSortButton';
import {
    LIST_COLUMN_HEADER_ROW_CLASS_NAME,
    ListSkeletonText,
    ListTableSkeleton,
} from '@/shared/components/list2/ListTable';
import {type ListSortI} from '@/shared/components/list2/listSort';
import {twMerge} from 'tailwind-merge';

import {
    ASSET_FILE_ROW_AREA_CLASS_NAMES,
    ASSET_FILE_ROW_GRID_CLASS_NAME,
    ASSET_FILE_SORT_KEY_LABELS,
    type AssetFileSortKeyType,
    DEFAULT_ASSET_FILE_SORT_DIRECTIONS,
    getAssetFileSortDirectionLabel,
} from './assetFileRowGrid';

interface AssetFileListColumnHeaderProps {
    onColumnSortClick?: (key: AssetFileSortKeyType) => void;
    sort?: ListSortI<AssetFileSortKeyType>;
}

export const AssetFileListColumnHeader = ({onColumnSortClick, sort}: AssetFileListColumnHeaderProps) => {
    const renderSortableColumn = (key: AssetFileSortKeyType) => {
        const label = ASSET_FILE_SORT_KEY_LABELS[key];

        if (!onColumnSortClick || !sort) {
            return <span className={LIST_COLUMN_HEADER_TEXT_CLASS_NAME}>{label}</span>;
        }

        return (
            <ListColumnSortButton<AssetFileSortKeyType>
                defaultDirection={DEFAULT_ASSET_FILE_SORT_DIRECTIONS[key]}
                directionLabel={getAssetFileSortDirectionLabel}
                label={label}
                onSortClick={onColumnSortClick}
                sort={sort}
                sortKey={key}
            />
        );
    };

    return (
        <div className={twMerge(ASSET_FILE_ROW_GRID_CLASS_NAME, LIST_COLUMN_HEADER_ROW_CLASS_NAME)}>
            <span className={ASSET_FILE_ROW_AREA_CLASS_NAMES.name}>{renderSortableColumn('name')}</span>

            <span className={twMerge(ASSET_FILE_ROW_AREA_CLASS_NAMES.size, 'flex items-center')}>
                {renderSortableColumn('size')}
            </span>

            <span className={twMerge(ASSET_FILE_ROW_AREA_CLASS_NAMES.tags, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}>
                Tags
            </span>

            <span className={ASSET_FILE_ROW_AREA_CLASS_NAMES.date}>{renderSortableColumn('modified')}</span>

            <span className={ASSET_FILE_ROW_AREA_CLASS_NAMES.menu} />
        </div>
    );
};

const AssetFileListSkeleton = () => (
    <ListTableSkeleton
        columnHeader={<AssetFileListColumnHeader />}
        label="Loading files"
        renderSkeletonRow={() => (
            <>
                <ListSkeletonText className={twMerge(ASSET_FILE_ROW_AREA_CLASS_NAMES.name, 'w-48')} />

                <ListSkeletonText className={twMerge(ASSET_FILE_ROW_AREA_CLASS_NAMES.size, 'w-14')} />

                <Skeleton className={twMerge(ASSET_FILE_ROW_AREA_CLASS_NAMES.tags, 'h-7 w-16 rounded-full')} />

                <ListSkeletonText className={twMerge(ASSET_FILE_ROW_AREA_CLASS_NAMES.date, 'w-20')} />

                <span className={twMerge(ASSET_FILE_ROW_AREA_CLASS_NAMES.menu, 'size-9')} />
            </>
        )}
        rowGridClassName={ASSET_FILE_ROW_GRID_CLASS_NAME}
    />
);

export default AssetFileListSkeleton;
