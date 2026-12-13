import {Skeleton} from '@/components/ui/skeleton';
import ListColumnSortButton, {LIST_COLUMN_HEADER_TEXT_CLASS_NAME} from '@/shared/components/list2/ListColumnSortButton';
import {LIST_COLUMN_HEADER_ROW_CLASS_NAME, ListSkeletonText} from '@/shared/components/list2/ListTable';
import {type ListSortI} from '@/shared/components/list2/listSort';
import {twMerge} from 'tailwind-merge';

import {
    CUSTOM_COMPONENT_ROW_AREA_CLASS_NAMES,
    CUSTOM_COMPONENT_ROW_GRID_CLASS_NAME,
    CUSTOM_COMPONENT_SORT_KEY_LABELS,
    type CustomComponentSortKeyType,
    DEFAULT_CUSTOM_COMPONENT_SORT_DIRECTIONS,
    getCustomComponentSortDirectionLabel,
} from './customComponentRowGrid';

interface CustomComponentListColumnHeaderProps {
    onColumnSortClick?: (key: CustomComponentSortKeyType) => void;
    sort?: ListSortI<CustomComponentSortKeyType>;
}

const CustomComponentListColumnHeader = ({onColumnSortClick, sort}: CustomComponentListColumnHeaderProps) => {
    const renderSortableColumn = (key: CustomComponentSortKeyType) => {
        const label = CUSTOM_COMPONENT_SORT_KEY_LABELS[key];

        if (!onColumnSortClick || !sort) {
            return <span className={LIST_COLUMN_HEADER_TEXT_CLASS_NAME}>{label}</span>;
        }

        return (
            <ListColumnSortButton<CustomComponentSortKeyType>
                defaultDirection={DEFAULT_CUSTOM_COMPONENT_SORT_DIRECTIONS[key]}
                directionLabel={getCustomComponentSortDirectionLabel}
                label={label}
                onSortClick={onColumnSortClick}
                sort={sort}
                sortKey={key}
            />
        );
    };

    return (
        <div className={twMerge(CUSTOM_COMPONENT_ROW_GRID_CLASS_NAME, LIST_COLUMN_HEADER_ROW_CLASS_NAME)}>
            <span className={CUSTOM_COMPONENT_ROW_AREA_CLASS_NAMES.expand} />

            <span className={twMerge(CUSTOM_COMPONENT_ROW_AREA_CLASS_NAMES.name, 'flex items-center')}>
                {renderSortableColumn('name')}
            </span>

            <span
                className={twMerge(CUSTOM_COMPONENT_ROW_AREA_CLASS_NAMES.language, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}
            >
                Language
            </span>

            <span className={twMerge(CUSTOM_COMPONENT_ROW_AREA_CLASS_NAMES.status, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}>
                Version
            </span>

            <span
                className={twMerge(CUSTOM_COMPONENT_ROW_AREA_CLASS_NAMES.enabled, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}
            >
                Enabled
            </span>

            <span className={CUSTOM_COMPONENT_ROW_AREA_CLASS_NAMES.date}>{renderSortableColumn('modified')}</span>

            <span className={CUSTOM_COMPONENT_ROW_AREA_CLASS_NAMES.menu} />
        </div>
    );
};

export const CustomComponentSkeletonRow = () => (
    <>
        <span className={twMerge(CUSTOM_COMPONENT_ROW_AREA_CLASS_NAMES.expand, 'size-5')} />

        <div className={twMerge(CUSTOM_COMPONENT_ROW_AREA_CLASS_NAMES.name, 'flex flex-col gap-1')}>
            <ListSkeletonText className="w-40" />

            <ListSkeletonText className="h-3 w-28" />
        </div>

        <Skeleton className={twMerge(CUSTOM_COMPONENT_ROW_AREA_CLASS_NAMES.language, 'h-5 w-16 rounded-full')} />

        <Skeleton className={twMerge(CUSTOM_COMPONENT_ROW_AREA_CLASS_NAMES.status, 'h-5 w-24 rounded-full')} />

        <Skeleton className={twMerge(CUSTOM_COMPONENT_ROW_AREA_CLASS_NAMES.enabled, 'h-5 w-9 rounded-full')} />

        <ListSkeletonText className={twMerge(CUSTOM_COMPONENT_ROW_AREA_CLASS_NAMES.date, 'w-20')} />

        <span className={twMerge(CUSTOM_COMPONENT_ROW_AREA_CLASS_NAMES.menu, 'size-9')} />
    </>
);

export default CustomComponentListColumnHeader;
