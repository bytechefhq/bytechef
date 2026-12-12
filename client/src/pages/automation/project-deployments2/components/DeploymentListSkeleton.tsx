import {Skeleton} from '@/components/ui/skeleton';
import {LIST_BODY_CLASS_NAME, LIST_CONTAINER_CLASS_NAME} from '@/shared/components/list2/ListToolbar';
import {type ListSortI} from '@/shared/components/list2/listSort';
import {ArrowDownIcon, ArrowUpDownIcon, ArrowUpIcon} from 'lucide-react';
import {twMerge} from 'tailwind-merge';

import {
    DEFAULT_DEPLOYMENT_SORT_DIRECTIONS,
    DEPLOYMENT_SORT_KEY_LABELS,
    type DeploymentSortKeyType,
    getDeploymentSortDirectionLabel,
} from '../utils/deploymentStatus';
import {DEPLOYMENT_ROW_AREA_CLASS_NAMES, DEPLOYMENT_ROW_GRID_CLASS_NAME} from './deploymentRowGrid';

const SKELETON_ROW_COUNT = 6;

interface DeploymentListColumnHeaderProps {
    onColumnSortClick?: (key: DeploymentSortKeyType) => void;
    sort?: ListSortI<DeploymentSortKeyType>;
}

const COLUMN_HEADER_TEXT_CLASS_NAME =
    'inline-flex h-5 items-center text-xs font-medium tracking-wide text-content-neutral-secondary uppercase';

export const DeploymentListColumnHeader = ({onColumnSortClick, sort}: DeploymentListColumnHeaderProps) => {
    const renderSortableColumn = (key: DeploymentSortKeyType) => {
        const label = DEPLOYMENT_SORT_KEY_LABELS[key];

        if (!onColumnSortClick || !sort) {
            return <span className={COLUMN_HEADER_TEXT_CLASS_NAME}>{label}</span>;
        }

        const isActive = sort.key === key;

        const nextDirection = isActive
            ? sort.direction === 'asc'
                ? 'desc'
                : 'asc'
            : DEFAULT_DEPLOYMENT_SORT_DIRECTIONS[key];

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
                aria-label={`${label}: sort ${getDeploymentSortDirectionLabel(key, nextDirection).toLowerCase()}`}
                aria-pressed={isActive}
                className={twMerge(
                    COLUMN_HEADER_TEXT_CLASS_NAME,
                    'group/sort -mx-1.5 gap-1 rounded px-1.5 transition-colors hover:bg-surface-neutral-primary-hover hover:text-content-neutral-primary focus-visible:ring-2 focus-visible:ring-stroke-brand-focus focus-visible:outline-none',
                    isActive && 'text-content-brand-primary hover:text-content-brand-primary'
                )}
                onClick={() => onColumnSortClick(key)}
                title={`Sort ${getDeploymentSortDirectionLabel(key, nextDirection).toLowerCase()}`}
                type="button"
            >
                {label}

                {directionIcon}
            </button>
        );
    };

    return (
        <div
            className={twMerge(
                DEPLOYMENT_ROW_GRID_CLASS_NAME,
                'hidden h-9 border-b border-stroke-neutral-secondary bg-surface-neutral-secondary @4xl/list2:grid'
            )}
        >
            <span className={DEPLOYMENT_ROW_AREA_CLASS_NAMES.expand} />

            <span className={twMerge(DEPLOYMENT_ROW_AREA_CLASS_NAMES.name, 'flex items-center')}>
                {renderSortableColumn('name')}
            </span>

            <span className={twMerge(DEPLOYMENT_ROW_AREA_CLASS_NAMES.workflows, COLUMN_HEADER_TEXT_CLASS_NAME)}>
                Workflows
            </span>

            <span className={twMerge(DEPLOYMENT_ROW_AREA_CLASS_NAMES.tags, COLUMN_HEADER_TEXT_CLASS_NAME)}>Tags</span>

            <span className={DEPLOYMENT_ROW_AREA_CLASS_NAMES.version}>{renderSortableColumn('version')}</span>

            <span className={DEPLOYMENT_ROW_AREA_CLASS_NAMES.lastRun}>{renderSortableColumn('lastRun')}</span>

            <span className={twMerge(DEPLOYMENT_ROW_AREA_CLASS_NAMES.switch, COLUMN_HEADER_TEXT_CLASS_NAME)}>On</span>

            <span className={DEPLOYMENT_ROW_AREA_CLASS_NAMES.menu} />
        </div>
    );
};

const DeploymentListSkeleton = () => (
    <div
        aria-busy="true"
        aria-label="Loading deployments"
        className={twMerge(LIST_CONTAINER_CLASS_NAME, LIST_BODY_CLASS_NAME)}
    >
        <div className="overflow-hidden rounded-md border border-stroke-neutral-secondary">
            <DeploymentListColumnHeader />

            {Array.from({length: SKELETON_ROW_COUNT}, (_, index) => (
                <div className="border-b border-stroke-neutral-secondary last:border-b-0" key={index}>
                    <div className={twMerge(DEPLOYMENT_ROW_GRID_CLASS_NAME, 'min-h-12 py-2 @4xl/list2:py-1.5')}>
                        <Skeleton className={twMerge(DEPLOYMENT_ROW_AREA_CLASS_NAMES.expand, 'size-5')} />

                        <Skeleton className={twMerge(DEPLOYMENT_ROW_AREA_CLASS_NAMES.name, 'my-0.5 h-4 w-40')} />

                        <Skeleton className={twMerge(DEPLOYMENT_ROW_AREA_CLASS_NAMES.workflows, 'my-0.5 h-4 w-20')} />

                        <Skeleton className={twMerge(DEPLOYMENT_ROW_AREA_CLASS_NAMES.tags, 'h-7 w-14 rounded-full')} />

                        <Skeleton className={twMerge(DEPLOYMENT_ROW_AREA_CLASS_NAMES.version, 'h-5 w-10')} />

                        <Skeleton className={twMerge(DEPLOYMENT_ROW_AREA_CLASS_NAMES.lastRun, 'my-0.5 h-4 w-20')} />

                        <Skeleton className={twMerge(DEPLOYMENT_ROW_AREA_CLASS_NAMES.switch, 'h-5 w-9 rounded-full')} />

                        <span className={twMerge(DEPLOYMENT_ROW_AREA_CLASS_NAMES.menu, 'size-9')} />
                    </div>
                </div>
            ))}
        </div>
    </div>
);

export default DeploymentListSkeleton;
