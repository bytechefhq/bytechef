import {Skeleton} from '@/components/ui/skeleton';
import {
    DEFAULT_PROJECT_SORT_DIRECTIONS,
    PROJECT_SORT_KEY_LABELS,
    type ProjectSortKeyType,
    getProjectSortDirectionLabel,
} from '@/pages/automation/projects2/utils/projectStatus';
import ListColumnSortButton, {LIST_COLUMN_HEADER_TEXT_CLASS_NAME} from '@/shared/components/list2/ListColumnSortButton';
import {LIST_BODY_CLASS_NAME, LIST_CONTAINER_CLASS_NAME} from '@/shared/components/list2/ListToolbar';
import {type ListSortI} from '@/shared/components/list2/listSort';
import {twMerge} from 'tailwind-merge';

import {INTEGRATION_ROW_AREA_CLASS_NAMES, INTEGRATION_ROW_GRID_CLASS_NAME} from './integrationRowGrid';

const SKELETON_ROW_COUNT = 8;

interface IntegrationListColumnHeaderProps {
    onColumnSortClick?: (key: ProjectSortKeyType) => void;
    sort?: ListSortI<ProjectSortKeyType>;
}

export const IntegrationListColumnHeader = ({onColumnSortClick, sort}: IntegrationListColumnHeaderProps) => {
    const renderSortableColumn = (key: ProjectSortKeyType) => {
        const label = PROJECT_SORT_KEY_LABELS[key];

        if (!onColumnSortClick || !sort) {
            return <span className={LIST_COLUMN_HEADER_TEXT_CLASS_NAME}>{label}</span>;
        }

        return (
            <ListColumnSortButton<ProjectSortKeyType>
                defaultDirection={DEFAULT_PROJECT_SORT_DIRECTIONS[key]}
                directionLabel={getProjectSortDirectionLabel}
                label={label}
                onSortClick={onColumnSortClick}
                sort={sort}
                sortKey={key}
            />
        );
    };

    const dateKey: ProjectSortKeyType = sort?.key === 'published' ? 'published' : 'modified';

    return (
        <div
            className={twMerge(
                INTEGRATION_ROW_GRID_CLASS_NAME,
                'hidden h-9 border-b border-stroke-neutral-secondary bg-surface-neutral-secondary @4xl/list2:grid'
            )}
        >
            <span className={INTEGRATION_ROW_AREA_CLASS_NAMES.expand} />

            <span className={twMerge(INTEGRATION_ROW_AREA_CLASS_NAMES.name, 'flex items-center')}>
                {renderSortableColumn('name')}
            </span>

            <span className={twMerge(INTEGRATION_ROW_AREA_CLASS_NAMES.counts, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}>
                Contents
            </span>

            <span className={twMerge(INTEGRATION_ROW_AREA_CLASS_NAMES.tags, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}>
                Tags
            </span>

            <span className={twMerge(INTEGRATION_ROW_AREA_CLASS_NAMES.status, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}>
                Status
            </span>

            <span className={INTEGRATION_ROW_AREA_CLASS_NAMES.date}>{renderSortableColumn(dateKey)}</span>

            <span className={INTEGRATION_ROW_AREA_CLASS_NAMES.menu} />
        </div>
    );
};

interface IntegrationListSkeletonProps {
    label?: string;
}

const IntegrationListSkeleton = ({label = 'Loading integrations'}: IntegrationListSkeletonProps) => (
    <div aria-busy="true" aria-label={label} className={twMerge(LIST_CONTAINER_CLASS_NAME, LIST_BODY_CLASS_NAME)}>
        <div className="overflow-hidden rounded-md border border-stroke-neutral-secondary">
            <IntegrationListColumnHeader />

            {Array.from({length: SKELETON_ROW_COUNT}, (_, index) => (
                <div className="border-b border-stroke-neutral-secondary last:border-b-0" key={index}>
                    <div className={twMerge(INTEGRATION_ROW_GRID_CLASS_NAME, 'min-h-12 py-2 @4xl/list2:py-1.5')}>
                        <Skeleton className={twMerge(INTEGRATION_ROW_AREA_CLASS_NAMES.expand, 'size-5')} />

                        <div className={twMerge(INTEGRATION_ROW_AREA_CLASS_NAMES.name, 'flex items-center gap-2')}>
                            <Skeleton className="size-5 rounded" />

                            <Skeleton className="my-0.5 h-4 w-40" />
                        </div>

                        <Skeleton className={twMerge(INTEGRATION_ROW_AREA_CLASS_NAMES.counts, 'my-0.5 h-4 w-40')} />

                        <Skeleton className={twMerge(INTEGRATION_ROW_AREA_CLASS_NAMES.tags, 'h-7 w-14 rounded-full')} />

                        <Skeleton className={twMerge(INTEGRATION_ROW_AREA_CLASS_NAMES.status, 'h-5 w-24')} />

                        <Skeleton className={twMerge(INTEGRATION_ROW_AREA_CLASS_NAMES.date, 'my-0.5 h-4 w-20')} />

                        <span className={twMerge(INTEGRATION_ROW_AREA_CLASS_NAMES.menu, 'size-9')} />
                    </div>
                </div>
            ))}
        </div>
    </div>
);

export default IntegrationListSkeleton;
