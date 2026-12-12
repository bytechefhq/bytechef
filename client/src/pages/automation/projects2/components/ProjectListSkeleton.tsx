import {Skeleton} from '@/components/ui/skeleton';
import {LIST_BODY_CLASS_NAME, LIST_CONTAINER_CLASS_NAME} from '@/shared/components/list2/ListToolbar';
import {type ListSortI} from '@/shared/components/list2/listSort';
import {ArrowDownIcon, ArrowUpDownIcon, ArrowUpIcon} from 'lucide-react';
import {twMerge} from 'tailwind-merge';

import {
    DEFAULT_PROJECT_SORT_DIRECTIONS,
    PROJECT_SORT_KEY_LABELS,
    type ProjectSortKeyType,
    getProjectSortDirectionLabel,
} from '../utils/projectStatus';
import {PROJECT_ROW_AREA_CLASS_NAMES, PROJECT_ROW_GRID_CLASS_NAME} from './projectRowGrid';

const SKELETON_ROW_COUNT = 8;

interface ProjectListColumnHeaderProps {
    onColumnSortClick?: (key: ProjectSortKeyType) => void;
    sort?: ListSortI<ProjectSortKeyType>;
}

const COLUMN_HEADER_TEXT_CLASS_NAME =
    'inline-flex h-5 items-center text-xs font-medium tracking-wide text-content-neutral-secondary uppercase';

export const ProjectListColumnHeader = ({onColumnSortClick, sort}: ProjectListColumnHeaderProps) => {
    const renderSortableColumn = (key: ProjectSortKeyType) => {
        const label = PROJECT_SORT_KEY_LABELS[key];

        if (!onColumnSortClick || !sort) {
            return <span className={COLUMN_HEADER_TEXT_CLASS_NAME}>{label}</span>;
        }

        const isActive = sort.key === key;

        const nextDirection = isActive
            ? sort.direction === 'asc'
                ? 'desc'
                : 'asc'
            : DEFAULT_PROJECT_SORT_DIRECTIONS[key];

        let directionIcon = (
            <ArrowUpDownIcon
                aria-hidden="true"
                className="size-3 opacity-0 transition-opacity group-hover/sort:opacity-100 group-focus-visible/sort:opacity-100"
            />
        );

        if (isActive) {
            directionIcon =
                sort.direction === 'asc' ? (
                    <ArrowUpIcon aria-hidden="true" className="size-3" />
                ) : (
                    <ArrowDownIcon aria-hidden="true" className="size-3" />
                );
        }

        return (
            <button
                aria-label={`${label}: sort ${getProjectSortDirectionLabel(key, nextDirection).toLowerCase()}`}
                aria-pressed={isActive}
                className={twMerge(
                    COLUMN_HEADER_TEXT_CLASS_NAME,
                    'group/sort -mx-1.5 gap-1 rounded px-1.5 transition-colors hover:bg-surface-neutral-primary-hover hover:text-content-neutral-primary focus-visible:ring-2 focus-visible:ring-stroke-brand-focus focus-visible:outline-none',
                    isActive && 'text-content-brand-primary hover:text-content-brand-primary'
                )}
                onClick={() => onColumnSortClick(key)}
                title={`Sort ${getProjectSortDirectionLabel(key, nextDirection).toLowerCase()}`}
                type="button"
            >
                {label}

                {directionIcon}
            </button>
        );
    };

    const dateKey: ProjectSortKeyType = sort?.key === 'published' ? 'published' : 'modified';

    return (
        <div
            className={twMerge(
                PROJECT_ROW_GRID_CLASS_NAME,
                'hidden h-9 border-b border-stroke-neutral-secondary bg-surface-neutral-secondary @4xl/list2:grid'
            )}
        >
            <span className={PROJECT_ROW_AREA_CLASS_NAMES.expand} />

            <span className={twMerge(PROJECT_ROW_AREA_CLASS_NAMES.name, 'flex items-center')}>
                {renderSortableColumn('name')}
            </span>

            <span className={twMerge(PROJECT_ROW_AREA_CLASS_NAMES.counts, COLUMN_HEADER_TEXT_CLASS_NAME)}>
                Contents
            </span>

            <span className={twMerge(PROJECT_ROW_AREA_CLASS_NAMES.tags, COLUMN_HEADER_TEXT_CLASS_NAME)}>Tags</span>

            <span className={twMerge(PROJECT_ROW_AREA_CLASS_NAMES.status, COLUMN_HEADER_TEXT_CLASS_NAME)}>Status</span>

            <span className={PROJECT_ROW_AREA_CLASS_NAMES.date}>{renderSortableColumn(dateKey)}</span>

            <span className={PROJECT_ROW_AREA_CLASS_NAMES.menu} />
        </div>
    );
};

const ProjectListSkeleton = () => (
    <div
        aria-busy="true"
        aria-label="Loading projects"
        className={twMerge(LIST_CONTAINER_CLASS_NAME, LIST_BODY_CLASS_NAME)}
    >
        <div className="overflow-hidden rounded-md border border-stroke-neutral-secondary">
            <ProjectListColumnHeader />

            {Array.from({length: SKELETON_ROW_COUNT}, (_, index) => (
                <div className="border-b border-stroke-neutral-secondary last:border-b-0" key={index}>
                    <div className={twMerge(PROJECT_ROW_GRID_CLASS_NAME, 'min-h-12 py-2 @4xl/list2:py-1.5')}>
                        <Skeleton className={twMerge(PROJECT_ROW_AREA_CLASS_NAMES.expand, 'size-5')} />

                        <Skeleton className={twMerge(PROJECT_ROW_AREA_CLASS_NAMES.name, 'my-0.5 h-4 w-40')} />

                        <Skeleton className={twMerge(PROJECT_ROW_AREA_CLASS_NAMES.counts, 'my-0.5 h-4 w-28')} />

                        <Skeleton className={twMerge(PROJECT_ROW_AREA_CLASS_NAMES.tags, 'h-7 w-14 rounded-full')} />

                        <Skeleton className={twMerge(PROJECT_ROW_AREA_CLASS_NAMES.status, 'h-5 w-24')} />

                        <Skeleton className={twMerge(PROJECT_ROW_AREA_CLASS_NAMES.date, 'my-0.5 h-4 w-20')} />

                        <span className={twMerge(PROJECT_ROW_AREA_CLASS_NAMES.menu, 'size-9')} />
                    </div>
                </div>
            ))}
        </div>
    </div>
);

export default ProjectListSkeleton;
