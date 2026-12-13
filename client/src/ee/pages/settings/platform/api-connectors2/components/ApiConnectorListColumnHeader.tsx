import {Skeleton} from '@/components/ui/skeleton';
import ListColumnSortButton, {LIST_COLUMN_HEADER_TEXT_CLASS_NAME} from '@/shared/components/list2/ListColumnSortButton';
import {LIST_COLUMN_HEADER_ROW_CLASS_NAME, ListSkeletonText} from '@/shared/components/list2/ListTable';
import {type ListSortI} from '@/shared/components/list2/listSort';
import {twMerge} from 'tailwind-merge';

import {
    API_CONNECTOR_ROW_AREA_CLASS_NAMES,
    API_CONNECTOR_ROW_GRID_CLASS_NAME,
    API_CONNECTOR_SORT_KEY_LABELS,
    type ApiConnectorSortKeyType,
    DEFAULT_API_CONNECTOR_SORT_DIRECTIONS,
    getApiConnectorSortDirectionLabel,
} from '../utils/apiConnectorList';

interface ApiConnectorListColumnHeaderProps {
    onColumnSortClick?: (key: ApiConnectorSortKeyType) => void;
    sort?: ListSortI<ApiConnectorSortKeyType>;
}

const ApiConnectorListColumnHeader = ({onColumnSortClick, sort}: ApiConnectorListColumnHeaderProps) => {
    const renderColumnLabel = (key: ApiConnectorSortKeyType) => {
        const label = API_CONNECTOR_SORT_KEY_LABELS[key];

        if (!onColumnSortClick || !sort) {
            return <span className={LIST_COLUMN_HEADER_TEXT_CLASS_NAME}>{label}</span>;
        }

        return (
            <ListColumnSortButton<ApiConnectorSortKeyType>
                defaultDirection={DEFAULT_API_CONNECTOR_SORT_DIRECTIONS[key]}
                directionLabel={getApiConnectorSortDirectionLabel}
                label={label}
                onSortClick={onColumnSortClick}
                sort={sort}
                sortKey={key}
            />
        );
    };

    return (
        <div className={twMerge(API_CONNECTOR_ROW_GRID_CLASS_NAME, LIST_COLUMN_HEADER_ROW_CLASS_NAME)}>
            <span className={API_CONNECTOR_ROW_AREA_CLASS_NAMES.expand} />

            <span className={API_CONNECTOR_ROW_AREA_CLASS_NAMES.name}>{renderColumnLabel('name')}</span>

            <span className={API_CONNECTOR_ROW_AREA_CLASS_NAMES.endpoints}>{renderColumnLabel('endpoints')}</span>

            <span className={twMerge(API_CONNECTOR_ROW_AREA_CLASS_NAMES.enabled, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}>
                Enabled
            </span>

            <span className={API_CONNECTOR_ROW_AREA_CLASS_NAMES.modified}>{renderColumnLabel('modified')}</span>

            <span className={API_CONNECTOR_ROW_AREA_CLASS_NAMES.menu} />
        </div>
    );
};

export const ApiConnectorSkeletonRow = () => (
    <>
        <span className={twMerge(API_CONNECTOR_ROW_AREA_CLASS_NAMES.expand, 'size-5')} />

        <div className={twMerge(API_CONNECTOR_ROW_AREA_CLASS_NAMES.name, 'gap-1')}>
            <ListSkeletonText className="w-40" />

            <ListSkeletonText className="h-3 w-28" />
        </div>

        <ListSkeletonText className={twMerge(API_CONNECTOR_ROW_AREA_CLASS_NAMES.endpoints, 'w-20')} />

        <Skeleton className={twMerge(API_CONNECTOR_ROW_AREA_CLASS_NAMES.enabled, 'h-5 w-9 rounded-full')} />

        <ListSkeletonText className={twMerge(API_CONNECTOR_ROW_AREA_CLASS_NAMES.modified, 'w-20')} />

        <span className={twMerge(API_CONNECTOR_ROW_AREA_CLASS_NAMES.menu, 'size-9')} />
    </>
);

export default ApiConnectorListColumnHeader;
