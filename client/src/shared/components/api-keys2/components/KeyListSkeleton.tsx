import ListColumnSortButton, {LIST_COLUMN_HEADER_TEXT_CLASS_NAME} from '@/shared/components/list2/ListColumnSortButton';
import {
    LIST_COLUMN_HEADER_ROW_CLASS_NAME,
    ListSkeletonText,
    ListTableSkeleton,
} from '@/shared/components/list2/ListTable';
import {type ListSortI} from '@/shared/components/list2/listSort';
import {twMerge} from 'tailwind-merge';

import {
    DEFAULT_KEY_SORT_DIRECTIONS,
    KEY_ROW_AREA_CLASS_NAMES,
    KEY_ROW_GRID_CLASS_NAME,
    KEY_SORT_KEY_LABELS,
    type KeySortKeyType,
    getKeySortDirectionLabel,
} from '../utils/keyList';

interface KeyListColumnHeaderProps {
    keyColumnLabel: string;
    onColumnSortClick?: (key: KeySortKeyType) => void;
    sort?: ListSortI<KeySortKeyType>;
}

export const KeyListColumnHeader = ({keyColumnLabel, onColumnSortClick, sort}: KeyListColumnHeaderProps) => {
    const renderSortableColumn = (key: KeySortKeyType) => {
        const label = KEY_SORT_KEY_LABELS[key];

        if (!onColumnSortClick || !sort) {
            return <span className={LIST_COLUMN_HEADER_TEXT_CLASS_NAME}>{label}</span>;
        }

        return (
            <ListColumnSortButton<KeySortKeyType>
                defaultDirection={DEFAULT_KEY_SORT_DIRECTIONS[key]}
                directionLabel={getKeySortDirectionLabel}
                label={label}
                onSortClick={onColumnSortClick}
                sort={sort}
                sortKey={key}
            />
        );
    };

    return (
        <div className={twMerge(KEY_ROW_GRID_CLASS_NAME, LIST_COLUMN_HEADER_ROW_CLASS_NAME)}>
            <span className={KEY_ROW_AREA_CLASS_NAMES.name}>{renderSortableColumn('name')}</span>

            <span className={twMerge(KEY_ROW_AREA_CLASS_NAMES.key, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}>
                {keyColumnLabel}
            </span>

            <span className={KEY_ROW_AREA_CLASS_NAMES.created}>{renderSortableColumn('created')}</span>

            <span className={KEY_ROW_AREA_CLASS_NAMES.lastUsed}>{renderSortableColumn('lastUsed')}</span>

            <span className={twMerge(KEY_ROW_AREA_CLASS_NAMES.createdBy, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}>
                Created by
            </span>

            <span className={KEY_ROW_AREA_CLASS_NAMES.menu} />
        </div>
    );
};

interface KeyListSkeletonProps {
    keyColumnLabel: string;
    label: string;
}

const KeyListSkeleton = ({keyColumnLabel, label}: KeyListSkeletonProps) => (
    <ListTableSkeleton
        columnHeader={<KeyListColumnHeader keyColumnLabel={keyColumnLabel} />}
        label={label}
        renderSkeletonRow={() => (
            <>
                <ListSkeletonText className={twMerge(KEY_ROW_AREA_CLASS_NAMES.name, 'w-40')} />

                <ListSkeletonText className={twMerge(KEY_ROW_AREA_CLASS_NAMES.key, 'w-28')} />

                <ListSkeletonText className={twMerge(KEY_ROW_AREA_CLASS_NAMES.created, 'w-20')} />

                <ListSkeletonText className={twMerge(KEY_ROW_AREA_CLASS_NAMES.lastUsed, 'w-20')} />

                <ListSkeletonText className={twMerge(KEY_ROW_AREA_CLASS_NAMES.createdBy, 'w-32')} />

                <span className={twMerge(KEY_ROW_AREA_CLASS_NAMES.menu, 'size-9')} />
            </>
        )}
        rowGridClassName={KEY_ROW_GRID_CLASS_NAME}
    />
);

export default KeyListSkeleton;
