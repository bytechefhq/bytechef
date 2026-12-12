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

import {APP_EVENT_ROW_AREA_CLASS_NAMES, APP_EVENT_ROW_GRID_CLASS_NAME} from './appEventRowGrid';

export const APP_EVENT_FIELDS_LABEL = 'Fields';

const SKELETON_ROW_COUNT = 8;

interface AppEventListColumnHeaderProps {
    onColumnSortClick?: (key: ServerSortKeyType) => void;
    sort?: ListSortI<ServerSortKeyType>;
}

export const AppEventListColumnHeader = ({onColumnSortClick, sort}: AppEventListColumnHeaderProps) => {
    const sortKeyLabels = getServerSortKeyLabels(APP_EVENT_FIELDS_LABEL);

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
                APP_EVENT_ROW_GRID_CLASS_NAME,
                'hidden h-9 border-b border-stroke-neutral-secondary bg-surface-neutral-secondary @4xl/list2:grid'
            )}
        >
            <span className={twMerge(APP_EVENT_ROW_AREA_CLASS_NAMES.name, 'flex items-center')}>
                {renderSortableColumn('name')}
            </span>

            <span className={twMerge(APP_EVENT_ROW_AREA_CLASS_NAMES.fields, 'flex items-center')}>
                {renderSortableColumn('tools')}
            </span>

            <span className={APP_EVENT_ROW_AREA_CLASS_NAMES.date}>{renderSortableColumn('modified')}</span>

            <span className={APP_EVENT_ROW_AREA_CLASS_NAMES.menu} />
        </div>
    );
};

const AppEventListSkeleton = () => (
    <div
        aria-busy="true"
        aria-label="Loading app events"
        className={twMerge(LIST_CONTAINER_CLASS_NAME, LIST_BODY_CLASS_NAME)}
    >
        <div className="overflow-hidden rounded-md border border-stroke-neutral-secondary">
            <AppEventListColumnHeader />

            {Array.from({length: SKELETON_ROW_COUNT}, (_, index) => (
                <div className="border-b border-stroke-neutral-secondary last:border-b-0" key={index}>
                    <div className={twMerge(APP_EVENT_ROW_GRID_CLASS_NAME, 'min-h-12 py-2 @4xl/list2:py-1.5')}>
                        <Skeleton className={twMerge(APP_EVENT_ROW_AREA_CLASS_NAMES.name, 'my-0.5 h-4 w-40')} />

                        <Skeleton className={twMerge(APP_EVENT_ROW_AREA_CLASS_NAMES.fields, 'my-0.5 h-4 w-16')} />

                        <Skeleton className={twMerge(APP_EVENT_ROW_AREA_CLASS_NAMES.date, 'my-0.5 h-4 w-20')} />

                        <span className={twMerge(APP_EVENT_ROW_AREA_CLASS_NAMES.menu, 'size-9')} />
                    </div>
                </div>
            ))}
        </div>
    </div>
);

export default AppEventListSkeleton;
